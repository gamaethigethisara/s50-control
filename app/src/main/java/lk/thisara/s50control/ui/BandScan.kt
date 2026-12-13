package lk.thisara.s50control.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lk.thisara.s50control.data.BandLocker
import lk.thisara.s50control.data.SpeedTest
import org.json.JSONObject
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Best-band finder: locks the router to each band (and the best pairs), measures speed and
 * stability for each, and locks the winner.
 *
 * Order of tests:
 *  1. Automatic (all bands) - the baseline to beat.
 *  2. Each chosen band on its own. Bands with no signal here are skipped.
 *  3. Pairs of the three fastest single bands (carrier aggregation). The ZLT S50 aggregates at
 *     most two bands, so three-band sets are not tested.
 *  4. Standard/Thorough: the two best are tested again and averaged, so one lucky run can't win.
 *
 * A band setting only replaces Automatic when it is at least 10 % better. If the test is
 * cancelled or fails, the router goes back to the band setting it had before.
 */
class BandScan(private val vm: AppViewModel, private val speed: SpeedTest) {

    enum class Mode(val label: String, val downMb: Int, val upMb: Int, val confirm: Boolean) {
        QUICK("Quick", 8, 2, false),
        STANDARD("Standard", 15, 4, true),
        THOROUGH("Thorough", 30, 8, true),
    }

    enum class Status { OK, NO_SIGNAL, NOT_APPLIED, NO_INTERNET }

    data class Trial(
        /** null = automatic (all bands). */
        val bands: List<Int>?,
        val status: Status,
        val connectedOn: List<Int> = emptyList(),
        val ca: Boolean = false,
        val downMbps: Double = 0.0,
        val upMbps: Double = 0.0,
        val pingMs: Double? = null,
        val jitterMs: Double? = null,
        val loss: Double = 0.0,
        val rsrp: Int? = null,
        val sinr: Int? = null,
        val dropped: Boolean = false,
        val runs: Int = 1,
    ) {
        val label: String get() = bands?.let { bandSetLabel(it) } ?: "Automatic"

        /** Speed, lowered for an unstable connection. Higher is better. */
        val score: Double get() {
            if (status != Status.OK) return 0.0
            var s = downMbps + 0.5 * upMbps
            if (loss > 0) s *= 1 - loss.coerceAtMost(0.6)
            if ((jitterMs ?: 0.0) > 40) s *= 0.9
            if ((pingMs ?: 0.0) > 120) s *= 0.9
            if (sinr != null && sinr < 0) s *= 0.9
            if (rsrp != null && rsrp < -110) s *= 0.9
            if (dropped) s *= 0.7
            return s
        }
    }

    var running by mutableStateOf(false); private set
    var finished by mutableStateOf(false); private set
    var step by mutableStateOf(""); private set
    var progress by mutableFloatStateOf(0f); private set
    var testNumber by mutableIntStateOf(0); private set
    var testCount by mutableIntStateOf(0); private set
    var dataUsed by mutableLongStateOf(0L); private set
    var error by mutableStateOf<String?>(null); private set
    var best by mutableStateOf<Trial?>(null); private set
    var baseline by mutableStateOf<Trial?>(null); private set
    /** What the router was left on: the winner's label, or null when nothing was changed. */
    var applied by mutableStateOf<String?>(null); private set
    val results = mutableStateListOf<Trial>()

    private var job: Job? = null

    /** Number of tests for [bands], for the estimate before starting. */
    fun plannedTests(bandCount: Int, mode: Mode): Int {
        val top = minOf(bandCount, 3)
        val pairs = top * (top - 1) / 2
        return 1 + bandCount + pairs + if (mode.confirm) 2 else 0
    }

    fun start(scope: CoroutineScope, bands: List<Int>, mode: Mode, autoLock: Boolean) {
        if (running) return
        running = true; finished = false; error = null; best = null; baseline = null; applied = null
        results.clear(); dataUsed = 0; testNumber = 0; progress = 0f; step = "Starting…"
        testCount = plannedTests(bands.size, mode)
        job = scope.launch { run(bands.sorted(), mode, autoLock) }
    }

    fun cancel() { job?.cancel() }

    /** Locks a result the person picked from the list. */
    fun apply(scope: CoroutineScope, trial: Trial) {
        if (running) return
        scope.launch {
            try {
                step = "Switching to ${trial.label}…"
                val st = vm.router { vm.bandLocker.read() }
                if (trial.bands == null) vm.router { vm.bandLocker.unlockAll(st) }
                else vm.router { vm.bandLocker.lock(trial.bands, st) }
                applied = trial.label
                vm.toast = if (trial.bands == null) "Router set to automatic" else "Locked to ${trial.label}"
            } catch (e: Exception) {
                vm.toast = AppViewModel.friendly(e)
            }
        }
    }

    private suspend fun run(bands: List<Int>, mode: Mode, autoLock: Boolean) {
        val demo = vm.demoMode
        val original = try { vm.router { vm.bandLocker.read() } } catch (e: Exception) {
            error = AppViewModel.friendly(e); running = false; finished = true; return
        }
        val net = if (demo) null else speed.wifiNetwork()
        if (!demo && net == null) {
            error = SpeedTest.NoWifiException().message; running = false; finished = true; return
        }
        var changed = false
        try {
            // 1. Automatic, as it is now.
            baseline = test(null, original, mode, net).also { results += it }
            changed = true
            // 2. Each band on its own.
            for (b in bands) results += test(listOf(b), original, mode, net)
            // 3. Pairs of the three fastest single bands. The router aggregates at most two
            //    bands (2CA), so a three-band lock would never be faster than the best pair.
            val top = results.filter { it.status == Status.OK && it.bands?.size == 1 }
                .sortedByDescending { it.score }.take(3).map { it.bands!!.first() }.sorted()
            val combos = buildList {
                for (i in top.indices) for (j in i + 1 until top.size) add(listOf(top[i], top[j]))
            }
            testCount = 1 + bands.size + combos.size + if (mode.confirm) 2 else 0
            for (c in combos) results += test(c, original, mode, net)
            // 4. Test the two best again and average them.
            if (mode.confirm) {
                val leaders = results.filter { it.status == Status.OK }.sortedByDescending { it.score }.take(2)
                for (l in leaders) {
                    val again = test(l.bands, original, mode, net)
                    val i = results.indexOf(l)
                    results[i] = average(l, again)
                }
            }
            testCount = testNumber

            val ok = results.filter { it.status == Status.OK }
            if (ok.isEmpty()) {
                error = "No band gave a working internet connection. The router was put back as it was."
                return
            }
            val auto = results.firstOrNull { it.bands == null }?.takeIf { it.status == Status.OK }
            val winner = ok.maxBy { it.score }
            // Only leave automatic when a fixed setting is clearly better.
            val pick = if (auto != null && winner.bands != null && winner.score < auto.score * 1.10) auto else winner
            best = pick

            step = "Finishing…"
            if (autoLock) {
                if (pick.bands == null) vm.router { vm.bandLocker.unlockAll(original) }
                else vm.router { vm.bandLocker.lock(pick.bands, original) }
                applied = pick.label
                changed = false
            }
        } catch (e: CancellationException) {
            error = "Test stopped. The router was put back as it was."
            throw e
        } catch (e: Exception) {
            error = AppViewModel.friendly(e) + " The router was put back as it was."
        } finally {
            if (changed && applied == null) withContext(NonCancellable) { restore(original) }
            step = ""
            progress = 1f
            running = false
            finished = true
        }
    }

    private suspend fun restore(original: BandLocker.State) {
        step = "Putting the router back…"
        runCatching {
            if (original.locked) vm.router { vm.bandLocker.lock(original.lockedBands, original) }
            else vm.router { vm.bandLocker.unlockAll(original) }
        }
    }

    private fun average(a: Trial, b: Trial): Trial {
        if (b.status != Status.OK) return a.copy(dropped = true, runs = a.runs + 1)
        fun avg(x: Double?, y: Double?) = if (x == null) y else if (y == null) x else (x + y) / 2
        return a.copy(
            downMbps = (a.downMbps + b.downMbps) / 2, upMbps = (a.upMbps + b.upMbps) / 2,
            pingMs = avg(a.pingMs, b.pingMs), jitterMs = avg(a.jitterMs, b.jitterMs),
            loss = (a.loss + b.loss) / 2,
            rsrp = avg(a.rsrp?.toDouble(), b.rsrp?.toDouble())?.roundToInt(),
            sinr = avg(a.sinr?.toDouble(), b.sinr?.toDouble())?.roundToInt(),
            dropped = a.dropped || b.dropped, runs = a.runs + 1,
        )
    }

    private fun servingBands(s: JSONObject?) =
        s?.optString("currentband").orEmpty().split("-", ",", "+").mapNotNull { it.trim().toIntOrNull() }.distinct()

    private fun hasCa(s: JSONObject?) = s?.optString("ca_state") == "1" && servingBands(s).size > 1

    private fun intOf(s: JSONObject?, key: String) = s?.optString(key)?.trim()?.toDoubleOrNull()?.roundToInt()

    private suspend fun test(bands: List<Int>?, original: BandLocker.State, mode: Mode, net: android.net.Network?): Trial {
        val demo = vm.demoMode
        testNumber++
        progress = (testNumber - 1).toFloat() / testCount.coerceAtLeast(testNumber)
        val label = bands?.let { bandSetLabel(it) } ?: "Automatic"

        step = "Switching to $label…"
        if (bands == null) vm.router { vm.bandLocker.unlockAll(original) } else vm.router { vm.bandLocker.lock(bands, original) }
        delay(if (demo) 800 else 5_000)

        // Wait until the router is online on the requested bands.
        step = "Waiting for $label to connect…"
        val deadline = System.currentTimeMillis() + if (demo) 3_000 else 50_000
        var sig: JSONObject? = null
        var onWrongBand = false
        while (System.currentTimeMillis() < deadline) {
            val s = runCatching { vm.router { signal() } }.getOrNull()
            val online = runCatching { vm.router { sysInfo() } }.getOrNull()?.optString("connectStatus") == "connect"
            val serving = servingBands(s)
            if (online && serving.isNotEmpty()) {
                if (bands == null || bands.containsAll(serving)) { sig = s; break }
                onWrongBand = true
            }
            delay(if (demo) 400 else 2_000)
        }
        if (sig == null) return Trial(bands, if (onWrongBand) Status.NOT_APPLIED else Status.NO_SIGNAL)
        delay(if (demo) 300 else 3_000) // let the connection settle

        // Carrier aggregation often starts some seconds after the connection, and the extra band
        // is usually switched on only while data is flowing. So wait for it, with a small
        // download now and then to wake it up, before measuring.
        if ((bands == null || bands.size > 1) && !hasCa(sig)) {
            step = "Waiting for CA on $label…"
            val started = System.currentTimeMillis()
            val waitMs = if (demo) 1_500L else if (bands == null) 30_000L else 45_000L
            var nudges = 0
            while (System.currentTimeMillis() - started < waitMs) {
                val elapsed = System.currentTimeMillis() - started
                if (!demo && net != null && (nudges == 0 || (nudges == 1 && elapsed > waitMs / 2))) {
                    nudges++
                    runCatching { dataUsed += speed.download(net, 2_000_000L, 4_000, 2).bytes }
                }
                val s = runCatching { vm.router { signal() } }.getOrNull()
                if (hasCa(s) && (bands == null || bands.containsAll(servingBands(s)))) { sig = s; break }
                delay(if (demo) 300 else 2_000)
            }
            // CA is up: give it a few seconds to settle before the speed test.
            if (hasCa(sig)) delay(if (demo) 200 else 4_000)
        }
        sig!!

        val serving = servingBands(sig)
        val ca = hasCa(sig)
        val rsrp1 = intOf(sig, "RSRP"); val sinr1 = intOf(sig, "SINR")

        val result: Trial
        if (demo) {
            step = "Testing speed on $label…"
            delay(1_500)
            val one = mapOf(1 to 24.0, 3 to 36.0, 5 to 11.0, 8 to 15.0, 40 to 21.0, 41 to 33.0)
            val sum = serving.sumOf { one[it] ?: 10.0 } * if (serving.size > 1) 0.85 else 1.0
            val down = sum * (0.9 + Random.nextDouble() * 0.2)
            result = Trial(bands, Status.OK, serving, ca, down, down * 0.22, 32.0 + Random.nextDouble() * 12,
                4.0 + Random.nextDouble() * 6, 0.0, rsrp1, sinr1)
        } else {
            net!!
            step = "Checking ping on $label…"
            val ping = speed.ping(net)
            if (ping.ms == null) return Trial(bands, Status.NO_INTERNET, serving, ca, rsrp = rsrp1, sinr = sinr1)
            step = "Testing download on $label…"
            val down = speed.download(net, mode.downMb * 1_000_000L)
            dataUsed += down.bytes
            step = "Testing upload on $label…"
            val up = speed.upload(net, mode.upMb * 1_000_000L)
            dataUsed += up.bytes
            val after = runCatching { vm.router { signal() } }.getOrNull()
            val stillOnline = runCatching { vm.router { sysInfo() } }.getOrNull()?.optString("connectStatus") == "connect"
            val rsrp2 = intOf(after, "RSRP"); val sinr2 = intOf(after, "SINR")
            // CA counts if it was on before or after the speed test (it can start under load).
            val servingAll = (serving + servingBands(after).filter { bands == null || it in bands }).distinct()
            result = Trial(
                bands, Status.OK, servingAll, ca || hasCa(after), down.mbps, up.mbps, ping.ms, ping.jitterMs, ping.loss,
                rsrp = listOfNotNull(rsrp1, rsrp2).takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
                sinr = listOfNotNull(sinr1, sinr2).takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
                dropped = !stillOnline || servingBands(after).let { it.isNotEmpty() && bands != null && !bands.containsAll(it) },
            )
        }
        return result
    }
}

/** "B3", "B3 + B8", ... */
fun bandSetLabel(bands: List<Int>): String = bands.sorted().joinToString(" + ") { "B$it" }
