package lk.thisara.s50control.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * ZLT S50 web API client.
 *
 * Every call made by the router web UI goes to a single endpoint:
 *   POST http://<host>/cgi-bin/http.cgi   body = JSON { cmd, method: "GET"|"POST", sessionId, ... }
 *
 * Sign-in flow (from the router's login.js):
 *   1. {cmd:232, method:"GET", sessionId:""}            -> { token }
 *   2. {cmd:100, method:"POST", username, passwd: sha256(token + password)} -> { sessionId }
 */
class RouterApi(var host: String = "192.168.8.1") {

    var sessionId: String = ""
        private set

    /** Demo mode: every call is answered by [DemoRouter] and nothing goes to the network. */
    @Volatile var demo = false

    class AuthException : IOException("Session expired. Please log in again.")
    class ApiException(msg: String) : IOException(msg)

    private val cgiUrl get() = "http://$host/cgi-bin/http.cgi"

    // ---------- Low level ----------

    suspend fun call(cmd: Int, method: String = "GET", extra: Map<String, Any?> = emptyMap(),
                     timeoutMs: Int = 10_000): JSONObject = withContext(Dispatchers.IO) {
        if (demo) return@withContext DemoRouter.respond(cmd, method, extra)
        val body = JSONObject().apply {
            put("cmd", cmd)
            put("method", method)
            put("sessionId", sessionId)
            put("language", "EN")
            extra.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
        }
        val text = post(cgiUrl, body.toString(), timeoutMs)
        val json = try { JSONObject(text.trim()) } catch (e: Exception) {
            throw ApiException("Unexpected response from router")
        }
        if (json.optString("message") == "NO_AUTH") throw AuthException()
        json
    }

    private fun post(url: String, body: String, timeoutMs: Int): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray()) }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            return stream?.bufferedReader()?.use { it.readText() } ?: ""
        } catch (e: java.io.IOException) {
            conn.disconnect() // a broken connection must not be reused
            throw e
        }
    }

    // ---------- Auth ----------

    suspend fun login(username: String, password: String) {
        // Keep the old session until the new one is ready, so calls in flight aren't sent without one.
        val tokenResp = call(Cmd.GET_NEXT_LOGIN_TIME, "GET", mapOf("sessionId" to ""))
        val token = tokenResp.optString("token")
        val resp = call(Cmd.LOGIN, "POST", mapOf(
            "username" to username,
            "passwd" to sha256(token + password),
            "isAutoUpgrade" to "0",
            "subcmd" to 0,
            "sessionId" to "",
        ))
        if (resp.optString("login_fail") == "fail" || resp.optString("login_fail2") == "fail") {
            val left = resp.optString("login_times")
            val wait = resp.optString("login_time")
            throw ApiException(
                if (resp.optString("login_fail2") == "fail" || left == "3")
                    "Too many attempts. Try again in ${wait}s."
                else "Wrong username or password. Attempts left: $left"
            )
        }
        val sid = resp.optString("sessionId")
        if (!resp.optBoolean("success", false) || sid.isBlank()) { sessionId = ""; throw ApiException("Login failed") }
        sessionId = sid
    }

    suspend fun logout() {
        runCatching { call(Cmd.LOGOUT, "POST") }
        sessionId = ""
    }

    // ---------- Read ----------

    suspend fun signal(): JSONObject = call(Cmd.SYS_INFO_NETWORK)
    suspend fun sysInfo(): JSONObject = call(Cmd.SYS_INFO)
    suspend fun deviceInfo(): JSONObject = call(Cmd.DEVICE_INFO)
    suspend fun globalStatus(): JSONObject = call(Cmd.GETGLOBESTATUS)
    suspend fun wifi24(): JSONObject = call(Cmd.WIRELESS_CONFIG)
    suspend fun wifi5(): JSONObject = call(Cmd.WIRELESS5G_CONFIG)
    suspend fun networkMode(): JSONObject = call(Cmd.NETWORKSET_MODE)
    suspend fun upnp(): JSONObject = call(Cmd.FW_UPNP_STATUS)

    /**
     * Devices connected right now.
     *
     * The DHCP list (cmd 223) keeps a device until its IP lease runs out, hours after it has left
     * the Wi-Fi. So Wi-Fi devices are checked against the routers' lists of stations that are
     * associated now: cmd 224 (2.4 GHz, "wlan24g_wifi_info") and cmd 225 (5 GHz, "wlan5g_wifi_info").
     * An empty list comes back as "". Wired (LAN) devices can only come from the DHCP list.
     * If the station lists can't be read, the DHCP list is used as it is.
     */
    suspend fun clients(): List<Client> = kotlinx.coroutines.coroutineScope {
        // The three lists are asked for at the same time.
        val wifi = async { runCatching { wifiStations() }.getOrNull() }
        val arr = call(Cmd.DHCPCLIENT_INFO).optJSONArray("dhcp_list_info") ?: JSONArray()
        val dhcp = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Client(
                name = o.optString("hostname").takeUnless { it.isBlank() || it == "*" } ?: "Unknown device",
                ip = o.optString("ip"),
                mac = o.optString("mac"),
                iface = o.optString("interface"),
            )
        }
        val stations = wifi.await() ?: return@coroutineScope dhcp
        val key = { mac: String -> mac.filter { it.isLetterOrDigit() }.lowercase() }
        val online = stations.associateBy { key(it.mac) }
        val result = dhcp.filter { c -> !c.iface.startsWith("wlan", true) || key(c.mac) in online }.toMutableList()
        // Wi-Fi devices with a fixed IP never ask DHCP, so they are only in the station lists.
        stations.filter { s -> result.none { key(it.mac) == key(s.mac) } }.forEach { result += it }
        result
    }

    /** Wi-Fi stations associated now (both bands), or null when the router doesn't give the lists. */
    private suspend fun wifiStations(): List<Client>? {
        val bands = listOf(Cmd.WIFI24G_LIST_INFO to "wlan24g_wifi_info", Cmd.WIFI5G_LIST_INFO to "wlan5g_wifi_info")
        val out = mutableListOf<Client>()
        var known = 0
        val replies = kotlinx.coroutines.coroutineScope { bands.map { (cmd, _) -> async { call(cmd) } }.map { it.await() } }
        for ((idx, band) in bands.withIndex()) {
            val field = band.second
            val j = replies[idx]
            when (val v = j.opt(field)) {
                is JSONArray -> {
                    known++
                    for (i in 0 until v.length()) {
                        val o = v.optJSONObject(i) ?: continue
                        out += Client(
                            name = o.optString("user").takeUnless { it.isBlank() || it == "*" } ?: "Unknown device",
                            ip = o.optString("ip"),
                            mac = o.optString("mac"),
                            iface = "wlan",
                        )
                    }
                }
                is String -> known++ // "" = nobody on this band
                else -> {}
            }
        }
        return if (known == bands.size) out else null
    }

    // ---------- Write ----------

    /** band = 24 or 5. The router restarts Wi-Fi, so connected devices drop briefly. */
    suspend fun saveWifi(band: Int, ssid: String, key: String, enabled: Boolean, broadcast: Boolean,
                         authType: String, cipher: String): JSONObject {
        val cmd = if (band == 5) Cmd.WIRELESS5G_CONFIG else Cmd.WIRELESS_CONFIG
        return call(cmd, "POST", mapOf(
            "subcmd" to 0,
            "wifiOpen" to if (enabled) "1" else "0",
            "broadcast" to if (broadcast) "1" else "0",
            "ssid" to b64(ssid),
            "key" to key,
            "cipherSuite" to cipher,
            "authenticationType" to authType,
        ), timeoutMs = 20_000)
    }

    suspend fun setNetworkMode(mode: String): JSONObject =
        call(Cmd.NETWORKSET_MODE, "POST", mapOf("networkMode" to mode, "mode5g" to "0"))

    suspend fun setUpnp(on: Boolean): JSONObject =
        call(Cmd.FW_UPNP_STATUS, "POST", mapOf("upnpSwitch" to if (on) "1" else "0"))

    suspend fun reboot() {
        runCatching { call(Cmd.SYS_REBOOT, "POST", mapOf("rebootType" to 1), timeoutMs = 5_000) }
    }

    // ---------- SMS ----------

    suspend fun smsList(page: Int = 1): List<Sms> {
        val resp = call(Cmd.SMS_INFO, "GET", mapOf("page_num" to page, "subcmd" to 0))
        // The field holding the SMS list can differ between firmware builds,
        // so use the first JSON array in the response.
        val arr = findFirstArray(resp) ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val rawContent = o.firstString("content", "sms_content", "text", "message")
            Sms(
                index = o.firstString("index", "id"),
                phone = o.firstString("phone", "phoneNo", "number", "sender", "address"),
                content = tryB64Decode(rawContent),
                date = o.firstString("date", "time", "receive_time", "datetime"),
                unread = o.firstString("read", "status", "isRead").let { it == "0" || it.equals("unread", true) },
            )
        }
    }

    suspend fun smsMarkRead(index: String) = call(Cmd.SMS_INFO, "POST", mapOf("index" to index))
    suspend fun smsDelete(index: String) = call(Cmd.SMS_DELETE, "POST", mapOf("index" to index, "subcmd" to 0))
    suspend fun smsSend(phone: String, text: String) =
        call(Cmd.SMS_SEND, "POST", mapOf("phoneNo" to phone, "content" to b64(text)), timeoutMs = 30_000)

    // ---------- USSD ----------

    /** Sends a USSD code and waits (up to ~20 s) for the network's reply. */
    suspend fun ussd(code: String): String {
        val r = call(Cmd.USSD_SEND, "POST", mapOf("subcmd" to "0", "ussd_code" to code), timeoutMs = 15_000)
        if (r.optString("message") != "0" && !r.optBoolean("success", false)) {
            throw ApiException("USSD send failed")
        }
        for (attempt in 1..10) {
            kotlinx.coroutines.delay(2_000)
            val res = call(Cmd.USSD_SEND, "GET")
            when (res.optString("message")) {
                "506" -> throw ApiException("USSD error from network")
                "507" -> continue
            }
            var text = res.firstString("ussd_str", "content", "ussd_content", "result", "reply", "data")
            if (text.isBlank()) {
                // Unknown field name: take the first text field that is not metadata.
                val skip = setOf("success", "cmd", "message", "need_reply", "sessionId")
                text = res.keys().asSequence().filter { it !in skip }
                    .map { res.optString(it) }.firstOrNull { it.length > 3 } ?: ""
            }
            if (text.isNotBlank()) return tryB64Decode(text)
        }
        throw ApiException("No USSD reply (timeout)")
    }

    // ---------- Router settings (payloads taken from the router's own web pages) ----------

    /** True if a POST reply means the router accepted the change. */
    fun accepted(r: JSONObject): Boolean =
        r.optBoolean("success", false) || r.optString("message") == "0" ||
            (!r.has("success") && !r.has("message"))

    private suspend fun post(cmd: Int, fields: Map<String, Any?>): JSONObject {
        val r = call(cmd, "POST", fields, timeoutMs = 20_000)
        if (!accepted(r)) throw ApiException(r.optString("message").takeIf { it.isNotBlank() && it != "1" }
            ?.let { "The router rejected the change ($it)" } ?: "The router rejected the change")
        return r
    }

    suspend fun setMobileData(on: Boolean) = post(Cmd.AUTO_DIAL, mapOf("dialMode" to if (on) "1" else "0"))
    suspend fun setRoaming(on: Boolean) = post(Cmd.DATA_ROAMING, mapOf("roamingEnable" to if (on) "1" else "0"))
    suspend fun setAirplaneMode(on: Boolean) = post(Cmd.FLIGHT_MODE_INFO, mapOf("flightMode" to if (on) "1" else "0"))

    suspend fun wps(): JSONObject = call(Cmd.WPS_CONFIG, "GET", mapOf("subcmd" to 0))
    suspend fun setWps(on: Boolean) = post(Cmd.WPS_CONFIG, mapOf("subcmd" to 0, "wlan2g_wps_switch" to if (on) "1" else "0"))

    suspend fun ddos(): JSONObject = call(Cmd.DDOS_PROTECTION)
    suspend fun setDdos(on: Boolean) = post(Cmd.DDOS_PROTECTION, mapOf("ddosSwich" to if (on) "1" else "0"))

    suspend fun dmz(): JSONObject = call(Cmd.NETWORK_SERVICE, "GET", mapOf("subcmd" to 6, "success" to true))
    suspend fun setDmz(on: Boolean, ip: String) =
        post(Cmd.NETWORK_SERVICE, mapOf("subcmd" to 6, "success" to true, "enabled" to if (on) "1" else "0", "ip" to ip))

    suspend fun remotePort(): JSONObject = call(Cmd.REMOTE_WEBPORT_SETTING)
    suspend fun setRemotePort(port: Int) = post(Cmd.REMOTE_WEBPORT_SETTING, mapOf("remotePort" to port.toString()))

    suspend fun restartSchedule(): JSONObject = call(Cmd.TIME_TO_RESTART)
    /** days: "1".."6" = Monday..Saturday, "7" = Sunday. */
    suspend fun setRestartSchedule(on: Boolean, hour: Int, minute: Int, days: List<String>) = post(
        Cmd.TIME_TO_RESTART,
        if (on) mapOf(
            "timrRestartSwitch" to "1",
            "restartHour" to "%02d".format(hour), "restartMinute" to "%02d".format(minute), "restartSecond" to "00",
            "restartWeek" to days.sorted().joinToString(""),
        ) else mapOf("timrRestartSwitch" to "0"),
    )

    suspend fun flowStats(): JSONObject = call(Cmd.FLOW_STATISTICS)
    /** Same fields the router's Traffic Settings page sends; unknown ones keep their current values. */
    suspend fun setFlowStats(current: JSONObject, on: Boolean, total: String, totalUnit: String,
                             used: String, usedUnit: String, warnPercent: String, stopAtLimit: Boolean,
                             usedEdited: Boolean = false) = post(
        Cmd.FLOW_STATISTICS, mapOf(
            "flow_statistics_switch" to if (on) "1" else "0",
            "usr_total_flow" to total, "totalFlowUnit" to totalUnit,
            "sys_used_flow" to used, "usedFlowUnit" to usedUnit,
            "usr_flow_warning_percent" to warnPercent,
            // The router's page sets this to "1" when the user corrects the used amount by hand.
            "usr_set_used_flow_switch" to if (usedEdited) "1" else current.optString("usr_set_used_flow_switch", "0"),
            "internet_limit_switch" to if (stopAtLimit) "1" else "0",
            "sysSmsSwitch" to current.optString("sysSmsSwitch", "0"),
            "sysPhone" to current.optString("sysPhone", ""),
            "sysSmsData" to current.optString("sysSmsData", ""),
        ),
    )

    // ---------- Modem AT commands ----------

    /**
     * Sends one AT command to the modem through the router (same call as the router's AT page):
     * {cmd:270, method:"POST", atInfo: base64(command)} -> { flag: <modem reply> }.
     */
    suspend fun sendAt(command: String): String {
        val r = call(Cmd.SEND_AT, "POST", mapOf("atInfo" to b64(command)), timeoutMs = 20_000)
        val reply = r.firstString("flag", "result", "atResult", "data")
        return tryB64Decode(reply).trim().ifBlank { r.toString() }
    }

    /** Raw router responses for its band commands; used only to learn what this firmware supports. */
    suspend fun bandInfoRaw(): String {
        val parts = mutableListOf<String>()
        for ((name, cmd) in listOf("GET_SUPPORT_BANDS (157)" to Cmd.GET_SUPPORT_BANDS, "LOCK_BAND (161)" to Cmd.LOCK_BAND)) {
            parts += "$name: " + runCatching { call(cmd).toString() }.getOrElse { "error: ${it.message}" }
        }
        return parts.joinToString("\n")
    }

    // ---------- helpers ----------

    companion object {
        fun sha256(s: String): String =
            MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

        fun b64(s: String): String = Base64.encodeToString(s.toByteArray(), Base64.NO_WRAP)

        fun b64Decode(s: String): String = String(Base64.decode(s, Base64.DEFAULT))

        /** Decodes Base64 text; returns the input unchanged if it is not Base64. */
        fun tryB64Decode(s: String): String {
            if (s.isBlank() || !Regex("^[A-Za-z0-9+/=\\s]+$").matches(s) || s.length % 4 != 0) return s
            return runCatching {
                val d = b64Decode(s)
                if (d.any { it.isISOControl() && it != '\n' && it != '\r' && it != '\t' }) s else d
            }.getOrDefault(s)
        }

        fun findFirstArray(o: JSONObject): JSONArray? {
            val it = o.keys()
            while (it.hasNext()) {
                val v = o.opt(it.next())
                if (v is JSONArray) return v
            }
            return null
        }
    }
}

fun JSONObject.firstString(vararg keys: String): String {
    for (k in keys) {
        val v = optString(k, "")
        if (v.isNotBlank() && v != "null") return v
    }
    return ""
}

data class Client(val name: String, val ip: String, val mac: String, val iface: String)

data class Sms(val index: String, val phone: String, val content: String, val date: String, val unread: Boolean)

/** RequestCmd numbers from the router's main.js. */
object Cmd {
    const val SYS_INFO = 0
    const val WIRELESS_CONFIG = 2
    const val NETWORK_CONFIG = 3
    const val SYS_REBOOT = 6
    const val SMS_INFO = 12
    const val SMS_SEND = 13
    const val SMS_DELETE = 14
    const val SYS_LOG = 17
    const val FLOW_INFO = 18
    const val LOGIN = 100
    const val LOGOUT = 101
    const val WPS_CONFIG = 132
    const val GET_SUPPORT_BANDS = 157
    const val LOCK_BAND = 161
    const val ROUTER_TABLE = 164
    const val NETWORK_TOOLS = 168
    const val NETWORK_SERVICE = 172
    const val SYS_INFO_NETWORK = 205
    const val FLOW_MONITORING = 203
    const val DEVICE_INFO = 207
    const val LAN_INFO = 208
    const val WIRELESS5G_CONFIG = 211
    const val TR069_CONFIG = 212
    const val APN_CONFIG = 213
    const val GET_DMZ = 214
    const val FW_UPNP = 215
    const val STATIC_ARP_BINDING = 216
    const val NETWORKSET_MODE = 218
    const val DATA_ROAMING = 220
    const val AUTO_DIAL = 222
    const val DHCPCLIENT_INFO = 223
    const val FLIGHT_MODE_INFO = 226
    const val WIRELESS_ADVANCE = 230
    const val WIRELESS5G_ADVANCE = 231
    const val GET_NEXT_LOGIN_TIME = 232
    const val IP_PASSTHROUGH = 251
    const val TIME_TO_RESTART = 263
    const val SEND_AT = 270
    const val VPN_CONFIG = 272
    const val DDOS_PROTECTION = 275
    const val WIRELESS_MACFILTER = 278
    const val NETWORKMODE_SWITCH = 277
    const val BROADBAND_SETTING = 302
    const val WAN_INFO = 206
    const val SYS_INFO_NETWORK_DETAIL = 1002
    const val WIFI24G_LIST_INFO = 224
    const val WIFI5G_LIST_INFO = 225
    const val APPLY_FILTER = 20
    const val MAC_FILTER = 23
    const val SPEED_LIMIT = 25
    const val PARENTAL_CONTROL_SPEED = 382
    const val PARENT_MODEL = 391
    const val STATIC_LEASE = 115
    const val PARENTAL_CONTROL_TIME = 385
    const val PARENTAL_CONTROL_URL = 383
    const val LTE_CELL_LOCK = 160
    const val QOS_CONFIG = 280
    const val MAC_DEFAULT_FILTER = 30
    const val GET_NEIGHBOR_INFO = 282
    const val FW_UPNP_STATUS = 333
    const val REMOTE_WEBPORT_SETTING = 334
    const val ANTENNA_MODE_SELECT = 343
    const val SNMP_SETTING = 344
    const val FW_ACCESS_CONTROL_SIMPLE = 345
    const val USSD_SEND = 350
    const val FLOW_STATISTICS = 355
    const val GET_PHONE_BOOK = 361
    const val PARENT_CONTROL = 397
    const val SIP_ALG_CONFIG = 399
    const val GETGLOBESTATUS = 1003
}
