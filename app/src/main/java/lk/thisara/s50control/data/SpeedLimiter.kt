package lk.thisara.s50control.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Per-device speed limits with the router's firewall speed limit (cmd 25, web page
 * js/firewall/speedLimit.js):
 *  GET  {cmd:25, getfun:true}        -> {datas:[{enableRule, ip, maxSpeed (kB/s), remark, ippro}]}
 *  POST {cmd:25, success:true, datas} then POST {cmd:20} to apply.
 *
 * The router can only limit an IP address. To make a limit follow the device, the app writes the
 * device's MAC at the start of the rule's remark ("AA:BB:CC:DD:EE:FF Phone") and, whenever it
 * sees the device on a new IP, moves the rule to that IP. If the old IP now belongs to a different
 * device while the limited one is away, the rule is switched off so it can't slow the wrong device.
 * The MAC lives on the router, so nothing is stored in the app.
 *
 * The same limit is also written to the parental-control speed limit (cmd 382, js/parent/parentSpeed.js,
 * same shape without a remark, 1–10000 kB/s), because firmwares differ in which of the two lists
 * they actually enforce. Only entries for IPs this app manages are touched there. Parental-control
 * limits only work while parental control is switched on (cmd 391 `enable`), so the app switches
 * it on when it adds a limit; with no URL or time rules that changes nothing else.
 */
class SpeedLimiter(private val api: RouterApi) {

    data class Limit(val mac: String, val ip: String, val kBps: Int, val name: String, val enabled: Boolean)

    companion object {
        private val MAC_AT_START = Regex("^([0-9A-Fa-f]{2}(?::[0-9A-Fa-f]{2}){5})\\s*(.*)$")
        private const val MAX_RULES = 32

        fun mbpsToKBps(mbps: Double): Int = (mbps * 125).toInt().coerceIn(1, 125_000)
        fun kBpsToMbps(kBps: Int): Double = kBps / 125.0
    }

    private fun checkAllowed(j: JSONObject) {
        if (j.optString("message") == "LIMITED_ACCESS") {
            throw RouterApi.ApiException("This router account isn't allowed to change speed limits.")
        }
    }

    private suspend fun rules(): MutableList<JSONObject> {
        val j = api.call(Cmd.SPEED_LIMIT, "GET", mapOf("getfun" to true))
        checkAllowed(j)
        val arr = j.optJSONArray("datas") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.toMutableList()
    }

    private fun macOf(rule: JSONObject): String? =
        MAC_AT_START.find(rule.optString("remark").trim())?.groupValues?.get(1)?.let { WifiBlocker.normalize(it) }

    private fun toLimit(rule: JSONObject): Limit? {
        val mac = macOf(rule) ?: return null
        val name = MAC_AT_START.find(rule.optString("remark").trim())?.groupValues?.get(2).orEmpty()
        return Limit(mac, rule.optString("ip"), rule.optString("maxSpeed").toIntOrNull() ?: 0, name,
            rule.opt("enableRule")?.toString() != "false")
    }

    private fun copy(list: List<JSONObject>) = list.map { JSONObject(it.toString()) }

    private suspend fun save(list: List<JSONObject>, before: List<JSONObject>) {
        val reply = api.call(Cmd.SPEED_LIMIT, "POST", mapOf("success" to true, "datas" to JSONArray(list)), timeoutMs = 20_000)
        checkAllowed(reply)
        if (!reply.optBoolean("success", false) && reply.optString("message") != "0") {
            throw RouterApi.ApiException("The router rejected the speed limit")
        }
        runCatching { mirrorToParental(list, before) }
        val applied = api.call(Cmd.APPLY_FILTER, "POST", timeoutMs = 20_000)
        checkAllowed(applied)
    }

    /** Keeps the parental-control speed list in step with the limits this app manages. */
    private suspend fun mirrorToParental(list: List<JSONObject>, before: List<JSONObject>) {
        val managedIps = (before + list).filter { macOf(it) != null }.map { it.optString("ip") }.toSet()
        val wanted = list.filter { macOf(it) != null && it.opt("enableRule")?.toString() != "false" }
        val j = api.call(Cmd.PARENTAL_CONTROL_SPEED, "GET", mapOf("getfun" to true))
        checkAllowed(j)
        val arr = j.optJSONArray("datas") ?: JSONArray()
        val others = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .filterNot { it.optString("ip") in managedIps }
        val merged = others + wanted.map {
            JSONObject()
                .put("enableRule", true)
                .put("ip", it.optString("ip"))
                .put("maxSpeed", ((it.optString("maxSpeed").toIntOrNull() ?: 1).coerceIn(1, 10_000)).toString())
                .put("ippro", "IPV4")
        }
        val reply = api.call(Cmd.PARENTAL_CONTROL_SPEED, "POST",
            mapOf("success" to true, "datas" to JSONArray(merged.take(MAX_RULES))), timeoutMs = 20_000)
        checkAllowed(reply)
        if (wanted.isNotEmpty()) {
            val mode = api.call(Cmd.PARENT_MODEL)
            if (mode.optString("enable") != "1") {
                checkAllowed(api.call(Cmd.PARENT_MODEL, "POST", mapOf("enable" to "1"), timeoutMs = 20_000))
            }
        }
    }

    /** Limits the app manages (rules whose remark starts with a MAC). */
    suspend fun limits(): List<Limit> = rules().mapNotNull { toLimit(it) }

    suspend fun set(mac: String, ip: String, name: String, kBps: Int) {
        val m = WifiBlocker.normalize(mac)
        require(m.length == 17) { "This device has no valid MAC address" }
        require(ip.isNotBlank()) { "This device has no IP address" }
        val label = name.replace(Regex("[^A-Za-z0-9 ._-]"), "").take(20)
        val all = rules()
        val before = copy(all)
        val list = all.filterNot { macOf(it) == m || (it.optString("ip") == ip && it.optString("ippro", "IPV4") == "IPV4") }
            .toMutableList()
        if (list.size >= MAX_RULES) throw RouterApi.ApiException("The router's speed limit list is full ($MAX_RULES rules).")
        list += JSONObject()
            .put("enableRule", true)
            .put("ip", ip)
            .put("maxSpeed", kBps.toString())
            .put("remark", "$m $label".trim())
            .put("ippro", "IPV4")
        save(list, before)
    }

    suspend fun remove(mac: String) {
        val m = WifiBlocker.normalize(mac)
        val list = rules()
        val rest = list.filterNot { macOf(it) == m }
        if (rest.size != list.size) save(rest, copy(list))
    }

    /**
     * Moves each limit to its device's current IP, and switches a limit off while its old IP is
     * used by another device. Returns the limits after any change.
     */
    suspend fun sync(clients: List<Client>): List<Limit> {
        val list = rules()
        val before = copy(list)
        var changed = false
        val ipOwner = clients.associate { it.ip to WifiBlocker.normalize(it.mac) }
        for (rule in list) {
            val mac = macOf(rule) ?: continue
            val device = clients.firstOrNull { WifiBlocker.normalize(it.mac) == mac }
            val ip = rule.optString("ip")
            val on = rule.opt("enableRule")?.toString() != "false"
            when {
                device != null && device.ip.isNotBlank() && (device.ip != ip || !on) -> {
                    rule.put("ip", device.ip).put("enableRule", true); changed = true
                }
                device == null && on && ipOwner[ip] != null && ipOwner[ip] != mac -> {
                    rule.put("enableRule", false); changed = true
                }
            }
        }
        if (changed) save(list, before)
        else runCatching {
            // Limits set before the parental-control copy existed: add the copy once.
            val j = api.call(Cmd.PARENTAL_CONTROL_SPEED, "GET", mapOf("getfun" to true))
            val arr = j.optJSONArray("datas") ?: JSONArray()
            val have = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                .associate { it.optString("ip") to it.optString("maxSpeed") }
            val missing = list.any {
                macOf(it) != null && it.opt("enableRule")?.toString() != "false" &&
                    have[it.optString("ip")] != ((it.optString("maxSpeed").toIntOrNull() ?: 1).coerceIn(1, 10_000)).toString()
            }
            val parentalOff = list.any { macOf(it) != null && it.opt("enableRule")?.toString() != "false" } &&
                api.call(Cmd.PARENT_MODEL).optString("enable") != "1"
            if (missing || parentalOff) {
                mirrorToParental(list, before)
                api.call(Cmd.APPLY_FILTER, "POST", timeoutMs = 20_000)
            }
        }
        return list.mapNotNull { toLimit(it) }
    }
}
