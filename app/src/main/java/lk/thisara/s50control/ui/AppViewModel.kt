package lk.thisara.s50control.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import lk.thisara.s50control.data.BandLocker
import lk.thisara.s50control.data.DataPlan
import lk.thisara.s50control.data.Prefs
import lk.thisara.s50control.data.RouterApi
import lk.thisara.s50control.data.Updater
import lk.thisara.s50control.data.XrayApi

class AppViewModel(app: Application) : AndroidViewModel(app) {

    val prefs = Prefs(app)
    val api = RouterApi(prefs.host)
    val xray = XrayApi(prefs.host)
    val updater = Updater(app)
    val bandLocker = BandLocker({ cmd -> router { sendAt(cmd) } }, prefs)

    // ---------- App updates ----------
    var update by mutableStateOf<Updater.Release?>(null)
        private set
    var checkingUpdate by mutableStateOf(false)
        private set
    /** Download progress 0..1 while an update downloads, otherwise null. */
    var downloadProgress by mutableStateOf<Float?>(null)
        private set
    /** True once the person closed the update prompt; the Settings card still offers it. */
    var updatePromptDismissed by mutableStateOf(false)

    var loggedIn by mutableStateOf(false)
        private set
    var loggingIn by mutableStateOf(false)
        private set
    var loginError by mutableStateOf<String?>(null)
        private set

    /** CPU and memory usage samples for the Home screen graph (kept while the app runs). */
    val cpuHistory = mutableStateListOf<Float>()
    val memHistory = mutableStateListOf<Float>()

    fun addHealthSample(cpu: Float?, mem: Float?, max: Int) {
        if (cpu != null) { cpuHistory.add(cpu); while (cpuHistory.size > max) cpuHistory.removeAt(0) }
        if (mem != null) { memHistory.add(mem); while (memHistory.size > max) memHistory.removeAt(0) }
    }

    // ---------- Traffic poller: runs while signed in, feeds speed and data usage ----------
    val dataPlan = DataPlan(app)
    /** Latest router status (cmd 0), refreshed every 2 seconds while signed in. */
    var sys by mutableStateOf<org.json.JSONObject?>(null)
        private set
    /** Bumped on every reading so screens showing data-plan numbers recompose. */
    var usageTick by mutableStateOf(0)
        private set
    private var poller: Job? = null

    private fun startPoller() {
        poller?.cancel()
        poller = viewModelScope.launch {
            while (isActive) {
                runCatching { router { sysInfo() } }.onSuccess { j ->
                    sys = j
                    val rx = j.optString("wanRxBytes").toLongOrNull()
                    val tx = j.optString("wanTxBytes").toLongOrNull()
                    if (rx != null && tx != null) {
                        addTrafficSample(rx, tx, 60)
                        dataPlan.addReading(rx, tx)
                        usageTick++
                    }
                }
                delay(2_000)
            }
        }
    }

    override fun onCleared() {
        dataPlan.save()
        super.onCleared()
    }

    // ---------- Live speed (from the router's WAN byte counters) ----------
    var speedDown by mutableStateOf<Double?>(null)
        private set
    var speedUp by mutableStateOf<Double?>(null)
        private set
    val speedDownHistory = mutableStateListOf<Double>()
    val speedUpHistory = mutableStateListOf<Double>()
    private var lastRx = -1L
    private var lastTx = -1L
    private var lastAt = 0L

    /** Turns two readings of the byte counters into bits per second. */
    fun addTrafficSample(rxBytes: Long, txBytes: Long, max: Int) {
        val now = System.currentTimeMillis()
        if (lastAt > 0 && rxBytes >= lastRx && txBytes >= lastTx) {
            val secs = (now - lastAt) / 1000.0
            // Skip gaps (for example after leaving the Home screen) so one sample isn't a long average.
            if (secs > 0.3 && secs < 10) {
                val down = (rxBytes - lastRx) * 8 / secs
                val up = (txBytes - lastTx) * 8 / secs
                speedDown = down; speedUp = up
                speedDownHistory.add(down); while (speedDownHistory.size > max) speedDownHistory.removeAt(0)
                speedUpHistory.add(up); while (speedUpHistory.size > max) speedUpHistory.removeAt(0)
            }
        }
        // A counter that went backwards (router restart or wrap) just restarts the measurement.
        lastRx = rxBytes; lastTx = txBytes; lastAt = now
    }

    /** Short message shown in a snackbar. */
    var toast by mutableStateOf<String?>(null)

    private var lastUser = ""
    private var lastPass = ""

    init {
        checkForUpdates(manual = false)
        if (prefs.remember && prefs.password.isNotEmpty()) {
            login(prefs.host, prefs.username, prefs.password, true)
        }
    }

    fun login(host: String, user: String, pass: String, remember: Boolean) {
        loggingIn = true
        loginError = null
        viewModelScope.launch {
            try {
                api.host = host.trim()
                xray.host = host.trim()
                api.login(user.trim(), pass)
                lastUser = user.trim(); lastPass = pass
                prefs.host = host.trim()
                prefs.username = user.trim()
                prefs.remember = remember
                prefs.password = if (remember) pass else ""
                loggedIn = true
                startPoller()
            } catch (e: Exception) {
                loginError = friendly(e)
            } finally {
                loggingIn = false
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            poller?.cancel()
            dataPlan.save()
            api.logout()
            prefs.password = ""
            loggedIn = false
        }
    }

    /**
     * Runs a router API call. If the session has expired, signs in again once and retries.
     */
    suspend fun <T> router(block: suspend RouterApi.() -> T): T {
        return try {
            api.block()
        } catch (e: RouterApi.AuthException) {
            if (lastUser.isEmpty()) { loggedIn = false; throw e }
            api.login(lastUser, lastPass)
            api.block()
        }
    }

    /** Runs a background action from the UI and shows the result in a snackbar. */
    fun action(success: String? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                if (success != null) toast = success
            } catch (e: Exception) {
                toast = friendly(e)
            }
        }
    }

    fun checkForUpdates(manual: Boolean) {
        if (checkingUpdate) return
        checkingUpdate = true
        viewModelScope.launch {
            try {
                update = updater.checkForUpdate()
                if (manual) {
                    updatePromptDismissed = false
                    if (update == null) toast = "You're on the latest version"
                }
            } catch (e: Exception) {
                if (manual) toast = "Couldn't check for updates. Check your internet connection."
            } finally {
                checkingUpdate = false
            }
        }
    }

    fun downloadAndInstall() {
        val release = update ?: return
        if (downloadProgress != null) return
        if (!updater.canInstall()) {
            toast = "Allow installs from S50 Control, then tap Update again"
            runCatching { updater.openInstallPermissionSettings() }
            return
        }
        downloadProgress = 0f
        viewModelScope.launch {
            try {
                val apk = updater.download(release) { p -> downloadProgress = p }
                updater.install(apk)
            } catch (e: Exception) {
                toast = "Download failed. " + (e.message ?: "Try again.")
            } finally {
                downloadProgress = null
            }
        }
    }

    companion object {
        fun friendly(e: Throwable): String = when (e) {
            is java.net.SocketTimeoutException -> "The router is not responding. Please try again."
            is java.net.ConnectException, is java.net.UnknownHostException, is java.net.NoRouteToHostException ->
                "Can't reach the router. Make sure this phone is connected to the router's Wi-Fi."
            else -> e.message ?: e.javaClass.simpleName
        }
    }
}
