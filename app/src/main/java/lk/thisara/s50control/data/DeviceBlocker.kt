package lk.thisara.s50control.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Blocks one device's internet with the router's firewall MAC filter, without touching Wi-Fi,
 * so every other device stays connected (the Wi-Fi MAC filter restarts the Wi-Fi for everyone).
 *
 * Router commands (web pages js/firewall/macFilter.js and defaultMac.js):
 *  GET  {cmd:23, getfun:true}          -> {datas:[{enableRule, enableLink, ippro, mac, remark}]}
 *  POST {cmd:23, success:true, datas}   saves the rule list
 *  GET  {cmd:30}                        -> {datas:[{acceptAll:"true"|"false", ippro:"IPV4"}, {.. "IPV6"}]}
 *  POST {cmd:20}                        applies the firewall rules
 *
 * With the default policy "accept all" (acceptAll = "true", the factory setting) every listed MAC is
 * dropped: a blacklist. If the router is set to "reject all" the list is an allow-list instead, and
 * blocking is refused so nothing gets unblocked by mistake.
 *
 * Devices blocked by an earlier app version through the Wi-Fi MAC filter are still shown and can be
 * unblocked; that one change restarts the Wi-Fi.
 */
class DeviceBlocker(private val api: RouterApi, private val wifi: WifiBlocker) {

    /** [viaWifi]: blocked with the old Wi-Fi MAC filter, not the firewall. */
    data class Entry(val mac: String, val name: String, val viaWifi: Boolean = false)

    data class State(val blocked: List<Entry>, val allowListMode: Boolean)

    private data class Defaults(val ipv4Accept: Boolean, val ipv6Accept: Boolean)

    companion object {
        private const val MAX_RULES = 32
    }

    private fun checkAllowed(j: JSONObject) {
        if (j.optString("message") == "LIMITED_ACCESS") {
            throw RouterApi.ApiException("This router account isn't allowed to change the device block list.")
        }
    }

    private suspend fun defaults(): Defaults {
        val j = api.call(Cmd.MAC_DEFAULT_FILTER)
        checkAllowed(j)
        val d = j.optJSONArray("datas")
        fun accept(i: Int) = d?.optJSONObject(i)?.optString("acceptAll", "true") != "false"
        return Defaults(accept(0), accept(1))
    }

    private suspend fun rules(): MutableList<JSONObject> {
        val j = api.call(Cmd.MAC_FILTER, "GET", mapOf("getfun" to true))
        checkAllowed(j)
        val arr = j.optJSONArray("datas") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.toMutableList()
    }

    private fun macOf(rule: JSONObject) = WifiBlocker.normalize(rule.optString("mac"))
    private fun enabled(rule: JSONObject) = rule.opt("enableRule")?.toString() != "false"

    private suspend fun save(list: List<JSONObject>) {
        val reply = api.call(Cmd.MAC_FILTER, "POST", mapOf("success" to true, "datas" to JSONArray(list)), timeoutMs = 20_000)
        checkAllowed(reply)
        if (!reply.optBoolean("success", false) && reply.optString("message") != "0") {
            throw RouterApi.ApiException("The router rejected the change")
        }
        val applied = api.call(Cmd.APPLY_FILTER, "POST", timeoutMs = 20_000)
        checkAllowed(applied)
        if (!applied.optBoolean("success", false) && applied.optString("message") != "0") {
            throw RouterApi.ApiException("The router saved the rule but couldn't apply it")
        }
    }

    suspend fun state(): State {
        val def = defaults()
        val fw = if (def.ipv4Accept) rules().filter { enabled(it) }
            .map { Entry(macOf(it), it.optString("remark")) } else emptyList()
        val old = runCatching { wifi.state().blocked }.getOrDefault(emptyList())
            .map { Entry(it.mac, it.name, viaWifi = true) }
        return State((fw + old).filter { it.mac.length == 17 }.distinctBy { it.mac }, allowListMode = !def.ipv4Accept)
    }

    suspend fun block(mac: String, name: String) {
        val m = WifiBlocker.normalize(mac)
        require(m.length == 17) { "This device has no valid MAC address" }
        val def = defaults()
        if (!def.ipv4Accept) {
            throw RouterApi.ApiException("The router's MAC filter is set to allow only listed devices, so blocking isn't available.")
        }
        val label = name.replace(Regex("[^A-Za-z0-9 ._-]"), "").take(30).ifBlank { "Blocked" }
        val list = rules().filterNot { macOf(it) == m }.toMutableList()
        val protocols = buildList { add("IPV4"); if (def.ipv6Accept) add("IPV6") }
        if (list.size + protocols.size > MAX_RULES) throw RouterApi.ApiException("The router's block list is full ($MAX_RULES rules).")
        protocols.forEach { p ->
            list += JSONObject()
                .put("enableRule", true)
                .put("enableLink", false)
                .put("ippro", p)
                .put("mac", m)
                .put("remark", label)
        }
        save(list)
    }

    suspend fun unblock(entry: Entry) {
        if (entry.viaWifi) { wifi.unblock(entry.mac); return }
        val list = rules()
        val rest = list.filterNot { macOf(it) == entry.mac }
        if (rest.size != list.size) save(rest)
    }
}
