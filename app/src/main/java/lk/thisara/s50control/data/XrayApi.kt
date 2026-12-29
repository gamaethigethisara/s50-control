package lk.thisara.s50control.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * The Xray plugin on port 90 of the router. Two versions exist:
 *
 * New "Router Killer X Panel" (MrRaviya / WhiteG0d, Dec 2026):
 *  - API at /api?action=<action>; reads are GET, changes are POST with an octet-stream body.
 *  - Locked by a 5-digit passcode. GET pin_state -> {mode: "login" | "create" | "skip" | "authenticated",
 *    retry_after}. POST pin_login with the passcode as body -> {ok:true} and a session cookie.
 *    Without the cookie every call answers 401 "ERROR: Enter your PIN."; too many wrong passcodes -> 429.
 *  - start / stop / restart / autostart_on|off / udp_on|off (POST), status, ping, ip, profile_list (GET),
 *    profile_select / profile_delete (POST, body = profile id),
 *    apply (POST, body = link, &name=; 409 {code:"select_server_address", sni, address} asks which
 *    name to verify the server with, then retry with &verify=sni|address). Errors start with "ERROR:".
 *
 * Old "Xray Control" v1.1: GET /cgi-bin/control?action=<action>[&token=s50], no login.
 */
class XrayApi(var host: String = "192.168.8.1", var port: Int = 90) {

    /** Demo mode: answered by [DemoRouter], nothing goes to the network. */
    @Volatile var demo = false

    /** Returns the passcode saved on this phone, if any, for signing in again by itself. */
    var savedPin: () -> String? = { null }

    class PinRequired(message: String = "Enter the Xray panel passcode") : Exception(message)
    class PinLocked(val seconds: Int) : Exception("Too many wrong passcodes. Try again in $seconds s.")
    class NeedsVerification(val sni: String, val address: String) : Exception("Choose how to verify the server")
    class PanelError(message: String) : Exception(message)

    data class Status(
        val xray: String = "-",
        val tun2socks: String = "-",
        val tun0: String = "-",
        val protocol: String = "-",
        val network: String = "-",
        val server: String = "-",
        val autostart: Boolean = false,
        val runtime: String = "-",
        /** UDP routing through the tunnel; null on the old panel. */
        val udp: Boolean? = null,
    ) {
        val connected get() = xray == "running" && (tun0 == "up" || udp == false)
    }

    data class Profile(val id: String, val name: String, val active: Boolean, val detail: String = "")

    private var newPanel: Boolean? = null
    @Volatile private var cookie: String? = null
    private val loginLock = Mutex()

    /** Forget the detected version and session, e.g. after the router address changes. */
    fun reset() { newPanel = null; cookie = null }

    private val root get() = "http://$host:$port"
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private class Reply(val code: Int, val body: String, val cookies: List<String>)

    private suspend fun raw(url: String, method: String, body: String?): Reply = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8_000
            readTimeout = 25_000
            useCaches = false
            instanceFollowRedirects = false
            cookie?.let { setRequestProperty("Cookie", it) }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/octet-stream")
            }
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toByteArray()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }?.trim() ?: ""
            val cookies = conn.headerFields.entries.filter { it.key.equals("Set-Cookie", true) }
                .flatMap { it.value }.map { it.substringBefore(';').trim() }.filter { it.contains('=') }
            Reply(code, text, cookies)
        } catch (e: java.io.IOException) {
            conn.disconnect() // a broken connection must not be reused
            throw e
        }
    }

    private suspend fun isNewPanel(): Boolean {
        newPanel?.let { return it }
        val r = runCatching { raw("$root/api?action=pin_state", "GET", null) }.getOrNull()
        val yes = r != null && r.code == 200 && r.body.trimStart().startsWith("{")
        newPanel = yes
        return yes
    }

    /** "login" (passcode needed), "authenticated", "create", "skip"; null on the old panel. */
    suspend fun pinState(): String? {
        if (demo || !isNewPanel()) return null
        val r = raw("$root/api?action=pin_state", "GET", null)
        val j = runCatching { JSONObject(r.body) }.getOrNull() ?: return null
        return j.optString("mode")
    }

    /** Signs in to the new panel with the 5-digit passcode. */
    suspend fun login(pin: String) {
        if (demo || !isNewPanel()) return
        val r = raw("$root/api?action=pin_login", "POST", pin)
        when {
            r.code == 429 -> throw PinLocked(runCatching { JSONObject(r.body).optInt("retry_after") }.getOrDefault(60))
            r.code !in 200..299 || r.body.startsWith("ERROR", true) ->
                throw PinRequired(r.body.removePrefix("ERROR:").trim().replace("PIN", "passcode").ifBlank { "Wrong passcode" })
            runCatching { JSONObject(r.body).optBoolean("ok") }.getOrDefault(false) != true ->
                throw PinRequired("Wrong passcode")
        }
        if (r.cookies.isNotEmpty()) cookie = r.cookies.joinToString("; ")
    }

    /** One call to the new panel, signing in again with the saved passcode once if the session ran out. */
    private suspend fun api(action: String, post: Boolean, body: String? = null, extra: String = ""): Reply {
        val url = "$root/api?action=${enc(action)}$extra"
        var r = raw(url, if (post) "POST" else "GET", if (post) (body ?: "") else null)
        if (r.code == 401) {
            val pin = savedPin()?.takeIf { it.isNotBlank() } ?: throw PinRequired()
            loginLock.withLock { login(pin) }
            r = raw(url, if (post) "POST" else "GET", if (post) (body ?: "") else null)
            if (r.code == 401) throw PinRequired()
        }
        if (r.code == 429) throw PinLocked(runCatching { JSONObject(r.body).optInt("retry_after") }.getOrDefault(60))
        return r
    }

    private fun Reply.textOrThrow(): String {
        if (code !in 200..299 || body.startsWith("ERROR", true)) {
            throw PanelError(body.removePrefix("ERROR:").trim().ifBlank { "The Xray panel answered $code" })
        }
        return body
    }

    // ---------- Old panel ----------

    private suspend fun old(action: String, params: String = "", write: Boolean = false, body: String? = null): String {
        val url = "$root/cgi-bin/control?action=$action$params${if (write) "&token=s50" else ""}"
        return raw(url, if (body != null) "POST" else "GET", body).body
    }

    private fun demoCall(action: String, params: Map<String, String> = emptyMap()): String =
        DemoRouter.xray(action, params)

    // ---------- Public API ----------

    suspend fun status(): Status {
        val text = when {
            demo -> demoCall("status")
            isNewPanel() -> api("status", post = false).textOrThrow()
            else -> old("status")
        }
        val j = JSONObject(text)
        return Status(
            xray = j.optString("xray", "-"),
            tun2socks = j.optString("tun2socks", "-"),
            tun0 = j.optString("tun0", "-"),
            protocol = j.optString("protocol", "-"),
            network = j.optString("network", "-"),
            server = j.optString("server", "-"),
            autostart = j.optString("autostart") == "1",
            runtime = j.optString("runtime", "0"),
            udp = if (j.has("udp")) j.optString("udp") != "0" else null,
        )
    }

    private suspend fun command(action: String): String = when {
        demo -> demoCall(action)
        isNewPanel() -> api(action, post = true).textOrThrow()
        else -> old(action, write = true)
    }

    suspend fun start() = command("start")
    suspend fun stop() = command("stop")
    suspend fun restart() = command("restart")
    suspend fun setAutostart(on: Boolean) = command(if (on) "autostart_on" else "autostart_off")
    /** New panel only: send UDP (games, calls, QUIC) through the tunnel too. */
    suspend fun setUdp(on: Boolean) = command(if (on) "udp_on" else "udp_off")

    /**
     * New panel only: the plugin's version and whether a newer one is offered (action ota_version).
     * The reply's field names aren't documented, so common ones are tried; null when unknown.
     */
    data class PluginVersion(val current: String, val latest: String?) {
        val updateAvailable get() = latest != null && latest != current
    }

    suspend fun pluginVersion(): PluginVersion? {
        if (demo || !isNewPanel()) return null
        val r = api("ota_version", post = false)
        if (r.code !in 200..299) return null
        val j = runCatching { JSONObject(r.body) }.getOrNull()
            ?: return r.body.trim().takeIf { it.length in 1..24 && !it.startsWith("ERROR", true) }?.let { PluginVersion(it, null) }
        fun pick(vararg k: String) = k.firstNotNullOfOrNull { key -> j.optString(key).takeIf { it.isNotBlank() && it != "null" } }
        val cur = pick("current", "local", "version", "installed", "current_version", "local_version") ?: return null
        val latest = pick("latest", "remote", "new", "latest_version", "remote_version", "available")
        return PluginVersion(cur, latest)
    }

    suspend fun ping(): String {
        val t = when { demo -> demoCall("ping"); isNewPanel() -> api("ping", false).textOrThrow(); else -> old("ping") }
        return JSONObject(t).optString("ping", "-")
    }

    suspend fun publicIp(): String {
        val t = when { demo -> demoCall("ip"); isNewPanel() -> api("ip", false).textOrThrow(); else -> old("ip") }
        return JSONObject(t).optString("ip", "-")
    }

    suspend fun profiles(): List<Profile> {
        val t = when {
            demo -> demoCall("profile_list")
            isNewPanel() -> api("profile_list", false).textOrThrow()
            else -> old("profile_list")
        }
        val j = JSONObject(t)
        val arr = j.optJSONArray("profiles") ?: return emptyList()
        val activeId = j.optString("active", j.optString("current", ""))
        return (0 until arr.length()).map { i ->
            when (val p = arr.get(i)) {
                is JSONObject -> {
                    val id = p.optString("id", p.optString("name"))
                    val detail = listOf(p.optString("protocol"), p.optString("network"), p.optString("server"))
                        .filter { it.isNotBlank() && it != "-" }.joinToString(" · ")
                    Profile(
                        id = id,
                        name = p.optString("name", id),
                        active = p.optBoolean("current", false) || p.optBoolean("active", false) ||
                            p.optString("active") == "1" || (activeId.isNotEmpty() && id == activeId),
                        detail = detail,
                    )
                }
                else -> Profile(p.toString(), p.toString(), p.toString() == activeId)
            }
        }
    }

    suspend fun selectProfile(id: String): String = when {
        demo -> demoCall("profile_select", mapOf("id" to id))
        isNewPanel() -> api("profile_select", post = true, body = id).textOrThrow()
        else -> old("profile_select", "&id=${enc(id)}", write = true)
    }

    suspend fun deleteProfile(id: String): String = when {
        demo -> demoCall("profile_delete", mapOf("id" to id))
        isNewPanel() -> api("profile_delete", post = true, body = id).textOrThrow()
        else -> old("profile_delete", "&id=${enc(id)}", write = true)
    }

    /**
     * Adds a vmess://, vless:// or trojan:// link as a profile and connects to it. On the new panel the
     * router may first ask whether to verify the server by its SNI or its address: then
     * [NeedsVerification] is thrown and the call is repeated with [verify] = "sni" or "address".
     */
    suspend fun apply(name: String, link: String, verify: String? = null): String {
        if (demo) return demoCall("apply", mapOf("name" to name))
        if (!isNewPanel()) return old("apply", "&name=${enc(name)}", write = true, body = link)
        val extra = "&name=${enc(name)}" + (verify?.let { "&verify=${enc(it)}" } ?: "")
        val r = api("apply", post = true, body = link, extra = extra)
        if (r.code == 409 && verify == null) {
            val j = runCatching { JSONObject(r.body) }.getOrNull()
            if (j?.optString("code") == "select_server_address") {
                throw NeedsVerification(j.optString("sni"), j.optString("address"))
            }
        }
        return r.textOrThrow()
    }

    @Suppress("unused")
    private fun decode(s: String) = URLDecoder.decode(s, "UTF-8")
}
