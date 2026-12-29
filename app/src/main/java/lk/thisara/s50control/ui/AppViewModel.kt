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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import lk.thisara.s50control.BuildConfig
import lk.thisara.s50control.data.BandLocker
import lk.thisara.s50control.data.Prefs
import lk.thisara.s50control.data.RouterApi
import lk.thisara.s50control.data.Updater
import lk.thisara.s50control.data.XrayApi

class AppViewModel(app: Application) : AndroidViewModel(app) {

    val prefs = Prefs(app)
    val api = RouterApi(prefs.host)
    val xray = XrayApi(prefs.host).also { x -> x.savedPin = { prefs.xrayPin } }
    val updater = Updater(app)
    val bandLocker = BandLocker(api)
    val wifiBlocker = lk.thisara.s50control.data.WifiBlocker(api)
    val deviceBlocker = lk.thisara.s50control.data.DeviceBlocker(api, wifiBlocker)
    val speedLimiter = lk.thisara.s50control.data.SpeedLimiter(api)
    val wiredWan = lk.thisara.s50control.data.WiredWan(api)
    val deviceRules = lk.thisara.s50control.data.DeviceRules(api)
    val cellLocker = lk.thisara.s50control.data.CellLocker(api)
    val bandScan = BandScan(this, lk.thisara.s50control.data.SpeedTest(app))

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
    /** True while the app shows sample data instead of a real router. */
    var demoMode by mutableStateOf(false)
        private set
    var loggingIn by mutableStateOf(false)
        private set
    var loginError by mutableStateOf<String?>(null)
        private set

    // ---------- Traffic poller: runs while signed in, feeds speed and data usage ----------
    /** Latest router status (cmd 0), refreshed every 2 seconds while signed in. */
    var sys by mutableStateOf<org.json.JSONObject?>(null)
        private set
    private var poller: Job? = null

    // ---------- Last values per screen ----------
    // Kept here (not in the screens) so switching tabs shows the last data at once while a fresh
    // read runs in the background, instead of an empty "Loading…" screen every time.
    var homeSignal by mutableStateOf<org.json.JSONObject?>(null)
    var homeDev by mutableStateOf<org.json.JSONObject?>(null)
    var homeClients by mutableStateOf<List<lk.thisara.s50control.data.Client>>(emptyList())
    var homeBlock by mutableStateOf<lk.thisara.s50control.data.DeviceBlocker.State?>(null)
    var homeLimits by mutableStateOf<List<lk.thisara.s50control.data.SpeedLimiter.Limit>>(emptyList())
    var homeRuleMacs by mutableStateOf<Set<String>>(emptySet())
    var bandState by mutableStateOf<BandLocker.State?>(null)
    var xrayStatus by mutableStateOf<XrayApi.Status?>(null)
    var xrayProfiles by mutableStateOf<List<XrayApi.Profile>>(emptyList())
    var xrayPlugin by mutableStateOf<XrayApi.PluginVersion?>(null)

    private fun clearCache() {
        homeSignal = null; homeDev = null; homeClients = emptyList(); homeBlock = null
        homeLimits = emptyList(); homeRuleMacs = emptySet(); bandState = null
        xrayStatus = null; xrayProfiles = emptyList(); xrayPlugin = null
    }

    private var appVisible = true

    /** Called from the UI: polling runs only while the app is on screen. */
    fun setAppVisible(visible: Boolean) {
        if (visible == appVisible) return
        appVisible = visible
        if (!loggedIn) return
        if (visible) startPoller() else { poller?.cancel(); poller = null }
    }

    private fun startPoller() {
        poller?.cancel()
        if (!appVisible) return
        poller = viewModelScope.launch {
            while (isActive) {
                runCatching { router { sysInfo() } }.onSuccess { j ->
                    sys = j
                    val rx = j.optString("wanRxBytes").toLongOrNull()
                    val tx = j.optString("wanTxBytes").toLongOrNull()
                    if (rx != null && tx != null) addTrafficSample(rx, tx, 60)
                }
                delay(2_000)
            }
        }
    }

    // ---------- Live speed (from the router's WAN byte counters) ----------
    var speedDown by mutableStateOf<Double?>(null)
        private set
    var speedUp by mutableStateOf<Double?>(null)
        private set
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
            }
        }
        // A counter that went backwards (router restart or wrap) just restarts the measurement.
        lastRx = rxBytes; lastTx = txBytes; lastAt = now
    }

    /** Appearance setting: "system", "light" or "dark". */
    var themeMode by mutableStateOf(prefs.themeMode)
        private set

    fun updateThemeMode(mode: String) {
        themeMode = mode
        prefs.themeMode = mode
    }

    /** Short message shown in a snackbar. */
    var toast by mutableStateOf<String?>(null)

    private var lastUser = ""
    private var lastPass = ""

    init {
        // Only the GitHub build updates itself; the Play build is updated by Google Play.
        if (BuildConfig.SELF_UPDATE) checkForUpdates(manual = false)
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
                if (xray.host != host.trim()) { xray.reset(); clearCache() }
                xray.host = host.trim()
                api.login(user.trim(), pass)
                lastUser = user.trim(); lastPass = pass
                prefs.host = host.trim()
                prefs.username = user.trim()
                prefs.remember = remember && prefs.canStorePassword
                prefs.password = if (remember && prefs.canStorePassword) pass else ""
                loggedIn = true
                startPoller()
            } catch (e: Exception) {
                loginError = friendly(e)
            } finally {
                loggingIn = false
            }
        }
    }

    /** Opens the app with sample data, for trying it without a router. Nothing is saved or sent. */
    fun startDemo() {
        api.demo = true
        xray.demo = true
        demoMode = true
        loginError = null
        loggedIn = true
        toast = "Demo mode: sample data, no router needed"
        startPoller()
    }

    fun logout() {
        bandScan.cancel()
        if (demoMode) {
            poller?.cancel(); poller = null
            api.demo = false
            xray.demo = false
            demoMode = false
            speedDown = null; speedUp = null; sys = null
            clearCache()
            loggedIn = false
            return
        }
        viewModelScope.launch {
            poller?.cancel()
            api.logout()
            prefs.password = ""
            prefs.xrayPin = ""
            xray.reset()
            clearCache()
            loggedIn = false
        }
    }

    /**
     * Runs a router API call. If the session has expired, signs in again once and retries.
     */
    suspend fun <T> router(block: suspend RouterApi.() -> T): T {
        val sessionUsed = api.sessionId
        return try {
            api.block()
        } catch (e: RouterApi.AuthException) {
            if (lastUser.isEmpty()) { loggedIn = false; throw e }
            // Several screens poll at once; only the first caller signs in again,
            // the others reuse the new session.
            reloginLock.withLock {
                if (api.sessionId == sessionUsed || api.sessionId.isBlank()) api.login(lastUser, lastPass)
            }
            api.block()
        }
    }

    private val reloginLock = Mutex()

    /** Runs a background action from the UI and shows the result in a snackbar. */
    /** Signs in to the Xray panel; saves the passcode (encrypted) only when [remember] is on. */
    suspend fun unlockXray(pin: String, remember: Boolean) {
        xray.login(pin)
        prefs.xrayPin = if (remember && prefs.canStorePassword) pin else ""
    }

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
        if (!BuildConfig.SELF_UPDATE || checkingUpdate) return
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
