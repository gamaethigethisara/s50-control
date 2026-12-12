package lk.thisara.s50control.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import lk.thisara.s50control.data.Prefs
import lk.thisara.s50control.data.RouterApi
import lk.thisara.s50control.data.XrayApi

class AppViewModel(app: Application) : AndroidViewModel(app) {

    val prefs = Prefs(app)
    val api = RouterApi(prefs.host)
    val xray = XrayApi(prefs.host)

    var loggedIn by mutableStateOf(false)
        private set
    var loggingIn by mutableStateOf(false)
        private set
    var loginError by mutableStateOf<String?>(null)
        private set

    /** Short message shown in a snackbar. */
    var toast by mutableStateOf<String?>(null)

    private var lastUser = ""
    private var lastPass = ""

    init {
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
            } catch (e: Exception) {
                loginError = friendly(e)
            } finally {
                loggingIn = false
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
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

    companion object {
        fun friendly(e: Throwable): String = when (e) {
            is java.net.SocketTimeoutException -> "The router is not responding. Please try again."
            is java.net.ConnectException, is java.net.UnknownHostException, is java.net.NoRouteToHostException ->
                "Can't reach the router. Make sure this phone is connected to the router's Wi-Fi."
            else -> e.message ?: e.javaClass.simpleName
        }
    }
}
