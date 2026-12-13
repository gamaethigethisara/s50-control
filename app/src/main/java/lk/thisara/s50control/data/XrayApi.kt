package lk.thisara.s50control.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * The "Xray Control" plugin served on port 90 of the router (MrRaviya v1.1).
 * API: GET http://<host>:90/cgi-bin/control?action=<action>[&token=s50]
 * The panel sends "token=s50" with every write action.
 */
class XrayApi(var host: String = "192.168.8.1", var port: Int = 90) {

    /** Demo mode: answered by [DemoRouter], nothing goes to the network. */
    @Volatile var demo = false

    private val base get() = "http://$host:$port/cgi-bin/control"
    private val token = "s50"

    data class Status(
        val xray: String = "-",
        val tun2socks: String = "-",
        val tun0: String = "-",
        val protocol: String = "-",
        val network: String = "-",
        val server: String = "-",
        val autostart: Boolean = false,
        val runtime: String = "-",
    ) {
        val connected get() = xray == "running" && tun0 == "up"
    }

    data class Profile(val id: String, val name: String, val active: Boolean)

    suspend fun status(): Status {
        val j = JSONObject(get("$base?action=status"))
        return Status(
            xray = j.optString("xray", "-"),
            tun2socks = j.optString("tun2socks", "-"),
            tun0 = j.optString("tun0", "-"),
            protocol = j.optString("protocol", "-"),
            network = j.optString("network", "-"),
            server = j.optString("server", "-"),
            autostart = j.optString("autostart") == "1",
            runtime = j.optString("runtime", "0"),
        )
    }

    suspend fun start() = get("$base?action=start&token=$token")
    suspend fun stop() = get("$base?action=stop&token=$token")
    suspend fun restart() = get("$base?action=restart&token=$token")
    suspend fun setAutostart(on: Boolean) =
        get("$base?action=${if (on) "autostart_on" else "autostart_off"}&token=$token")

    suspend fun ping(): String = JSONObject(get("$base?action=ping")).optString("ping", "-")
    suspend fun publicIp(): String = JSONObject(get("$base?action=ip")).optString("ip", "-")

    suspend fun profiles(): List<Profile> {
        val j = JSONObject(get("$base?action=profile_list"))
        val arr = j.optJSONArray("profiles") ?: return emptyList()
        val activeId = j.optString("active", j.optString("current", ""))
        return (0 until arr.length()).map { i ->
            when (val p = arr.get(i)) {
                is JSONObject -> {
                    val id = p.optString("id", p.optString("name"))
                    Profile(
                        id = id,
                        name = p.optString("name", id),
                        active = p.optBoolean("active", false) || p.optString("active") == "1" || id == activeId,
                    )
                }
                else -> Profile(p.toString(), p.toString(), p.toString() == activeId)
            }
        }
    }

    suspend fun selectProfile(id: String) = get("$base?action=profile_select&id=${enc(id)}&token=$token")
    suspend fun deleteProfile(id: String) = get("$base?action=profile_delete&id=${enc(id)}&token=$token")

    /** Adds a vmess:// or vless:// link as a new profile and applies it. */
    suspend fun apply(name: String, link: String) =
        request("$base?action=apply&token=$token&name=${enc(name)}", "POST", link)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private suspend fun get(url: String) = request(url, "GET", null)

    private suspend fun request(url: String, method: String, body: String?): String = withContext(Dispatchers.IO) {
        if (demo) {
            val query = url.substringAfter('?', "").split('&').filter { it.isNotEmpty() }.associate {
                val kv = it.split('=', limit = 2)
                kv[0] to URLDecoder.decode(kv.getOrElse(1) { "" }, "UTF-8")
            }
            return@withContext DemoRouter.xray(query["action"].orEmpty(), query)
        }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8_000
            readTimeout = 20_000
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "text/plain; charset=UTF-8")
            }
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toByteArray()) }
            val s = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            s?.bufferedReader()?.use { it.readText() }?.trim() ?: ""
        } finally {
            conn.disconnect()
        }
    }
}
