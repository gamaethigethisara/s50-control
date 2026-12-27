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
 * cmd 25 only keeps the MAC-to-IP record: on this firmware neither it nor the parental-control speed
 * list (cmd 382) slows anything. The limit itself is applied with QoS rules (cmd 280), see [applyQos].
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
        applyQos(list, before)
        val applied = api.call(Cmd.APPLY_FILTER, "POST", timeoutMs = 20_000)
        checkAllowed(applied)
    }

    private fun mbpsOf(rule: JSONObject): Int =
        ((rule.optString("maxSpeed").toIntOrNull() ?: 125) / 125.0).let { kotlin.math.round(it).toInt() }.coerceAtLeast(1)

    private fun wantedRules(list: List<JSONObject>) =
        list.filter { macOf(it) != null && it.opt("enableRule")?.toString() != "false" }

    /**
     * Applies the limits with the router's QoS (cmd 280), the only per-device limiter that actually
     * slows a device on this firmware. QoS works in whole Mbps, with separate download and upload:
     *  GET/POST {cmd:280, subcmd:0} -> qosSw "1"/"0", upBandwidth, downBandwidth (link totals, Mbps)
     *  GET/POST {cmd:280, subcmd:1} -> datas:[{ip, port:"All", upBandwidth, downBandwidth,
     *                                          maxUpBandwidth, maxDownBandwidth}]  (Mbps)
     * When QoS is off the app switches it on with 1000 Mbps totals, so no other device is slowed,
     * and switches it off again when its last rule is gone. Rules for other IPs are kept.
     * Copies an earlier app version put in the parental-control speed list (cmd 382) are removed.
     */
    private suspend fun applyQos(list: List<JSONObject>, before: List<JSONObject>) {
        val managedIps = (before + list).filter { macOf(it) != null }.map { it.optString("ip") }.toSet()
        val wanted = wantedRules(list)

        val global = api.call(Cmd.QOS_CONFIG, "GET", mapOf("subcmd" to 0))
        checkAllowed(global)
        val rulesReply = api.call(Cmd.QOS_CONFIG, "GET", mapOf("subcmd" to 1))
        checkAllowed(rulesReply)
        val arr = rulesReply.optJSONArray("datas") ?: JSONArray()
        val others = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .filterNot { it.optString("ip") in managedIps }
        val merged = others + wanted.map {
            val mbps = mbpsOf(it).toString()
            JSONObject()
                .put("ip", it.optString("ip"))
                .put("port", "All")
                .put("upBandwidth", mbps)
                .put("downBandwidth", mbps)
                .put("maxUpBandwidth", mbps)
                .put("maxDownBandwidth", mbps)
        }

        val qosOn = global.optString("qosSw") == "1"
        if (merged.isNotEmpty() && !qosOn) {
            val r = api.call(Cmd.QOS_CONFIG, "POST", mapOf("subcmd" to 0, "qosSw" to "1",
                "upBandwidth" to "1000", "downBandwidth" to "1000"), timeoutMs = 20_000)
            checkAllowed(r)
        }
        val r = api.call(Cmd.QOS_CONFIG, "POST", mapOf("subcmd" to 1, "datas" to JSONArray(merged)), timeoutMs = 20_000)
        checkAllowed(r)
        if (!r.optBoolean("success", false) && r.optString("message") != "0") {
            throw RouterApi.ApiException("The router rejected the QoS speed limit")
        }
        if (merged.isEmpty() && qosOn && global.optString("upBandwidth") == "1000" && global.optString("downBandwidth") == "1000") {
            api.call(Cmd.QOS_CONFIG, "POST", mapOf("subcmd" to 0, "qosSw" to "0"), timeoutMs = 20_000)
        }

        // Clean up copies an earlier version wrote to the parental-control list.
        runCatching {
            val p = api.call(Cmd.PARENTAL_CONTROL_SPEED, "GET", mapOf("getfun" to true))
            val pa = p.optJSONArray("datas") ?: JSONArray()
            val all = (0 until pa.length()).mapNotNull { pa.optJSONObject(it) }
            val keep = all.filterNot { it.optString("ip") in managedIps }
            if (keep.size != all.size) {
                api.call(Cmd.PARENTAL_CONTROL_SPEED, "POST", mapOf("success" to true, "datas" to JSONArray(keep)), timeoutMs = 20_000)
            }
        }
    }

    /** True when the router's QoS doesn't match the limits (set by an earlier app version, or changed). */
    private suspend fun qosOutOfStep(list: List<JSONObject>): Boolean {
        val wanted = wantedRules(list)
        val global = api.call(Cmd.QOS_CONFIG, "GET", mapOf("subcmd" to 0))
        if (wanted.isNotEmpty() && global.optString("qosSw") != "1") return true
        val arr = api.call(Cmd.QOS_CONFIG, "GET", mapOf("subcmd" to 1)).optJSONArray("datas") ?: JSONArray()
        val have = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .associate { it.optString("ip") to it.optString("maxDownBandwidth") }
        return wanted.any { have[it.optString("ip")] != mbpsOf(it).toString() }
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
        // Give the device a fixed IP so the QoS rule (which the router keys by IP) stays on it
        // even while the app is closed. Best effort: the limit is already saved.
        runCatching { DeviceRules(api).reserveIp(m, ip) }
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
            if (qosOutOfStep(list)) applyQos(list, before)
        }
        return list.mapNotNull { toLimit(it) }
    }
}
