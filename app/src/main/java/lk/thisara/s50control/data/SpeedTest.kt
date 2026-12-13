package lk.thisara.s50control.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.random.Random

/**
 * Measures internet speed through the router, using Cloudflare's public speed-test endpoints.
 *
 * Every request is sent over the phone's Wi-Fi network on purpose, so the test goes through the
 * router even while Android thinks the Wi-Fi has no internet (it would otherwise switch the test
 * to mobile data while the router is changing band).
 */
class SpeedTest(private val context: Context) {

    data class Ping(val ms: Double?, val jitterMs: Double?, val loss: Double)
    data class Speed(val mbps: Double, val bytes: Long)

    class NoWifiException : Exception("Connect this phone to the router's Wi-Fi first.")

    companion object {
        private const val BASE = "https://speed.cloudflare.com"
    }

    fun wifiNetwork(): Network? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        @Suppress("DEPRECATION")
        return cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
    }

    private fun open(net: Network, url: String, timeoutMs: Int): HttpURLConnection =
        (net.openConnection(URL(url)) as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            useCaches = false
            setRequestProperty("Cache-Control", "no-store")
        }

    /** Round-trip time of small requests. The first one (connection set-up) is not counted. */
    suspend fun ping(net: Network, count: Int = 8): Ping = withContext(Dispatchers.IO) {
        val times = mutableListOf<Double>()
        var failed = 0
        repeat(count + 1) { i ->
            ensureActive()
            val t0 = SystemClock.elapsedRealtimeNanos()
            val ok = try {
                val c = open(net, "$BASE/__down?bytes=0", 3_000)
                try { c.inputStream.use { it.readBytes() }; c.responseCode in 200..299 } finally { c.disconnect() }
            } catch (e: IOException) { false }
            val ms = (SystemClock.elapsedRealtimeNanos() - t0) / 1e6
            if (i > 0) { if (ok) times += ms else failed++ }
            delay(120)
        }
        if (times.isEmpty()) return@withContext Ping(null, null, 1.0)
        val sorted = times.sorted()
        val median = sorted[sorted.size / 2]
        val jitter = if (times.size > 1) times.zipWithNext { a, b -> abs(a - b) }.average() else 0.0
        Ping(median, jitter, failed.toDouble() / count)
    }

    /** Downloads with several connections until [capBytes] or [maxMs], whichever comes first. */
    suspend fun download(net: Network, capBytes: Long, maxMs: Long = 10_000, streams: Int = 4): Speed =
        transfer(capBytes, maxMs) { total, deadline ->
            coroutineScope {
                repeat(streams) {
                    launch(Dispatchers.IO) {
                        val buf = ByteArray(64 * 1024)
                        while (isActive && SystemClock.elapsedRealtime() < deadline && total.get() < capBytes) {
                            val chunk = ((capBytes - total.get()) / streams).coerceIn(500_000, 8_000_000)
                            val c = try { open(net, "$BASE/__down?bytes=$chunk", 5_000) } catch (e: IOException) { delay(300); continue }
                            try {
                                c.inputStream.use { input ->
                                    while (isActive) {
                                        val n = input.read(buf)
                                        if (n < 0) break
                                        total.addAndGet(n.toLong())
                                        if (SystemClock.elapsedRealtime() >= deadline || total.get() >= capBytes) break
                                    }
                                }
                            } catch (e: IOException) {
                                delay(300)
                            } finally { c.disconnect() }
                        }
                    }
                }
            }
        }

    /** Uploads random data with a few connections until [capBytes] or [maxMs]. */
    suspend fun upload(net: Network, capBytes: Long, maxMs: Long = 8_000, streams: Int = 2): Speed =
        transfer(capBytes, maxMs) { total, deadline ->
            coroutineScope {
                val block = Random.nextBytes(64 * 1024)
                repeat(streams) {
                    launch(Dispatchers.IO) {
                        while (isActive && SystemClock.elapsedRealtime() < deadline && total.get() < capBytes) {
                            val chunk = ((capBytes - total.get()) / streams).coerceIn(250_000, 4_000_000).toInt()
                            val c = try { open(net, "$BASE/__up", 5_000) } catch (e: IOException) { delay(300); continue }
                            try {
                                c.requestMethod = "POST"
                                c.doOutput = true
                                c.setFixedLengthStreamingMode(chunk)
                                c.setRequestProperty("Content-Type", "application/octet-stream")
                                c.outputStream.use { out ->
                                    var sent = 0
                                    while (sent < chunk) {
                                        val n = minOf(block.size, chunk - sent)
                                        out.write(block, 0, n)
                                        sent += n
                                        total.addAndGet(n.toLong())
                                    }
                                }
                                c.responseCode
                            } catch (e: IOException) {
                                delay(300)
                            } finally { c.disconnect() }
                        }
                    }
                }
            }
        }

    /**
     * Runs [work] and measures its speed. The first 0.8 s (connections opening, TCP speeding up)
     * is left out of the figure so short tests aren't underestimated.
     */
    private suspend fun transfer(
        capBytes: Long, maxMs: Long,
        work: suspend (AtomicLong, Long) -> Unit,
    ): Speed = coroutineScope {
        val total = AtomicLong()
        val start = SystemClock.elapsedRealtime()
        val deadline = start + maxMs
        var warmBytes = -1L
        var warmAt = 0L
        val sampler = launch {
            delay(800)
            warmBytes = total.get(); warmAt = SystemClock.elapsedRealtime()
        }
        work(total, deadline)
        sampler.cancel()
        val end = SystemClock.elapsedRealtime()
        val bytes = total.get()
        val mbps = when {
            bytes < 100_000 -> 0.0
            warmBytes >= 0 && end - warmAt >= 500 && bytes > warmBytes -> (bytes - warmBytes) * 8.0 / ((end - warmAt) * 1000.0)
            else -> bytes * 8.0 / ((end - start).coerceAtLeast(1) * 1000.0)
        }
        Speed(mbps, bytes)
    }
}
