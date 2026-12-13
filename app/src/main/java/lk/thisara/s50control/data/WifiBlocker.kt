package lk.thisara.s50control.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Blocks devices from the router's Wi-Fi with its wireless MAC filter (cmd 278), the same
 * setting as the web page "Wi-Fi MAC filter" (js/config/wifiList24g.js).
 *
 * GET  {cmd:278, subcmd:"1"}  (2.4 GHz)  or  subcmd:"0"  (5 GHz)
 *      -> {datas:{macfilter:"close"|"allow"|"deny", maclist:[{mac:"AA:BB:..", remarks:".."}]}}
 * POST {cmd:278, subcmd, success:true, datas:{macfilter, maclist}}
 *
 * "deny" makes the list a blacklist. A blocked device is put on both bands' lists so it can't
 * simply move to the other network. When the last device is unblocked the filter is turned off.
 */
class WifiBlocker(private val api: RouterApi) {

    data class Entry(val mac: String, val name: String)

    /** [blocked]: devices on the blacklist. [whitelist]: the router allows only listed devices. */
    data class State(val blocked: List<Entry>, val whitelist: Boolean)

    private data class BandList(val subcmd: String, val mode: String, val list: List<Entry>)

    companion object {
        private val BANDS = listOf("1", "0") // 2.4 GHz, 5 GHz

        fun normalize(mac: String): String =
            mac.filter { it.isLetterOrDigit() }.uppercase().chunked(2).joinToString(":")
    }

    private fun checkAllowed(j: JSONObject) {
        if (j.optString("message") == "LIMITED_ACCESS") {
            throw RouterApi.ApiException("This router account isn't allowed to change the Wi-Fi block list.")
        }
    }

    private suspend fun read(subcmd: String): BandList {
        val j = api.call(Cmd.WIRELESS_MACFILTER, "GET", mapOf("subcmd" to subcmd))
        checkAllowed(j)
        val d = j.optJSONObject("datas")
        val mode = d?.optString("macfilter")?.ifBlank { null } ?: "close"
        val arr = d?.optJSONArray("maclist") ?: JSONArray()
        val list = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val mac = normalize(o.optString("mac"))
            if (mac.isEmpty()) null else Entry(mac, o.optString("remarks"))
        }
        return BandList(subcmd, mode, list)
    }

    private suspend fun write(subcmd: String, mode: String, list: List<Entry>) {
        val datas = JSONObject()
            .put("macfilter", mode)
            .put("maclist", JSONArray(list.map { JSONObject().put("mac", it.mac).put("remarks", it.name) }))
        val reply = api.call(Cmd.WIRELESS_MACFILTER, "POST",
            mapOf("subcmd" to subcmd, "success" to true, "datas" to datas), timeoutMs = 20_000)
        checkAllowed(reply)
        if (!reply.optBoolean("success", false) && reply.optString("message") != "0") {
            throw RouterApi.ApiException("The router rejected the change")
        }
    }

    suspend fun state(): State {
        val bands = BANDS.map { read(it) }
        val blocked = bands.filter { it.mode == "deny" }.flatMap { it.list }.distinctBy { it.mac }
        return State(blocked, whitelist = bands.any { it.mode == "allow" })
    }

    suspend fun block(mac: String, name: String) {
        val m = normalize(mac)
        require(m.length == 17) { "This device has no valid MAC address" }
        val bands = BANDS.map { read(it) }
        if (bands.any { it.mode == "allow" }) {
            throw RouterApi.ApiException("The router's Wi-Fi is set to allow only listed devices, so blocking isn't available.")
        }
        val label = name.replace(Regex("[^A-Za-z0-9 ._-]"), "").take(30).ifBlank { "Blocked" }
        for (b in bands) {
            // An inactive ("close") list is not in use, so it's replaced rather than switched on.
            val keep = if (b.mode == "deny") b.list.filterNot { it.mac == m } else emptyList()
            write(b.subcmd, "deny", keep + Entry(m, label))
        }
    }

    suspend fun unblock(mac: String) {
        val m = normalize(mac)
        for (b in BANDS.map { read(it) }) {
            if (b.mode != "deny" || b.list.none { it.mac == m }) continue
            val rest = b.list.filterNot { it.mac == m }
            write(b.subcmd, if (rest.isEmpty()) "close" else "deny", rest)
        }
    }
}
