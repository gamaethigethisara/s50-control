package lk.thisara.s50control.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Per-device rules that live on the router, so they keep working when the app is closed.
 * All keyed by MAC address (web pages js/config/dhcpSetting.js, js/parent/parentTime.js, js/parent/parentUrl.js):
 *
 *  Fixed IP (DHCP reservation), cmd 115 STATIC_LEASE:
 *    GET -> {datas:[{ip, mac}]};  POST {success:true, datas}
 *  Internet schedule, cmd 385 PARENTAL_CONTROL_TIME (max 32):
 *    GET {getfun:true} -> {datas:[{enableRule, mac, startTime "HH:MM", endTime, scheduleDays "1,2,..,0" (0 = Sunday)}]}
 *    POST {success:true, datas} then POST cmd 20 to apply. The router calls the window "time limit" with
 *    "blackout" days: the device has no internet inside it.
 *  Website block, cmd 383 PARENTAL_CONTROL_URL:
 *    GET {getfun:true} -> {datas:[{mac, url, enableRule, enableLink:false, ippro:"all"}]}; POST like 385, then cmd 20.
 *  Parental control master switch, cmd 391 PARENT_MODEL: {enable:"1"|"0"}. Switched on when a rule is added.
 */
class DeviceRules(private val api: RouterApi) {

    data class Schedule(val start: String, val end: String, val days: List<Int>, val enabled: Boolean)

    data class State(
        val fixedIp: String?,
        val schedules: List<Schedule>,
        val sites: List<String>,
    )

    companion object {
        private const val MAX_RULES = 32
        /** Router day numbers: 1 = Monday … 6 = Saturday, 0 = Sunday. */
        val DAYS = listOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 0 to "Sun")
        private val TIME = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
        fun validTime(t: String) = TIME.matches(t)
        fun cleanSite(s: String): String = s.trim().lowercase()
            .removePrefix("https://").removePrefix("http://").removePrefix("www.")
            .substringBefore('/').filter { it.isLetterOrDigit() || it == '.' || it == '-' }.take(60)
    }

    private fun mac(m: String) = WifiBlocker.normalize(m)

    private fun checkAllowed(j: JSONObject, what: String) {
        if (j.optString("message") == "LIMITED_ACCESS") {
            throw RouterApi.ApiException("This router account isn't allowed to change $what.")
        }
    }

    private fun JSONObject.list(): MutableList<JSONObject> {
        val arr = optJSONArray("datas") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.toMutableList()
    }

    private fun ok(r: JSONObject) = r.optBoolean("success", false) || r.optString("message") == "0"

    private suspend fun getList(cmd: Int, what: String, getfun: Boolean = true): MutableList<JSONObject> {
        val j = api.call(cmd, "GET", if (getfun) mapOf("getfun" to true) else emptyMap())
        checkAllowed(j, what)
        return j.list()
    }

    private suspend fun saveList(cmd: Int, list: List<JSONObject>, what: String, apply: Boolean) {
        val r = api.call(cmd, "POST", mapOf("success" to true, "datas" to JSONArray(list)), timeoutMs = 20_000)
        checkAllowed(r, what)
        if (!ok(r)) throw RouterApi.ApiException("The router rejected the $what change")
        if (apply) {
            val a = api.call(Cmd.APPLY_FILTER, "POST", timeoutMs = 20_000)
            checkAllowed(a, what)
        }
    }

    private suspend fun ensureParentalOn() {
        val j = api.call(Cmd.PARENT_MODEL)
        if (j.optString("enable") != "1") {
            val r = api.call(Cmd.PARENT_MODEL, "POST", mapOf("enable" to "1"), timeoutMs = 20_000)
            checkAllowed(r, "parental control")
        }
    }

    // ---------- read ----------

    suspend fun state(deviceMac: String): State {
        val m = mac(deviceMac)
        val ip = runCatching { getList(Cmd.STATIC_LEASE, "fixed IPs", getfun = false) }.getOrDefault(mutableListOf())
            .firstOrNull { mac(it.optString("mac")) == m }?.optString("ip")?.ifBlank { null }
        val sched = runCatching { getList(Cmd.PARENTAL_CONTROL_TIME, "internet schedules") }.getOrDefault(mutableListOf())
            .filter { mac(it.optString("mac")) == m }
            .map { r ->
                Schedule(r.optString("startTime"), r.optString("endTime"),
                    r.optString("scheduleDays").split(',').mapNotNull { it.trim().toIntOrNull() },
                    r.opt("enableRule")?.toString() != "false")
            }
        val sites = runCatching { getList(Cmd.PARENTAL_CONTROL_URL, "website blocks") }.getOrDefault(mutableListOf())
            .filter { mac(it.optString("mac")) == m }.map { it.optString("url") }.filter { it.isNotBlank() }
        return State(ip, sched, sites)
    }

    /** MACs that have any schedule or website rule, to show a tag on the device list. */
    suspend fun macsWithRules(): Set<String> {
        val t = runCatching { getList(Cmd.PARENTAL_CONTROL_TIME, "internet schedules") }.getOrDefault(mutableListOf())
        val u = runCatching { getList(Cmd.PARENTAL_CONTROL_URL, "website blocks") }.getOrDefault(mutableListOf())
        return (t + u).filter { it.opt("enableRule")?.toString() != "false" }.map { mac(it.optString("mac")) }.toSet()
    }

    // ---------- fixed IP ----------

    /** Reserves [ip] for the device so it always gets the same address (keeps IP-based limits on it). */
    suspend fun reserveIp(deviceMac: String, ip: String) {
        val m = mac(deviceMac)
        require(m.length == 17) { "This device has no valid MAC address" }
        require(ip.isNotBlank()) { "This device has no IP address" }
        val list = getList(Cmd.STATIC_LEASE, "fixed IPs", getfun = false)
        if (list.any { mac(it.optString("mac")) == m && it.optString("ip") == ip }) return
        val rest = list.filterNot { mac(it.optString("mac")) == m || it.optString("ip") == ip }.toMutableList()
        if (rest.size >= MAX_RULES) throw RouterApi.ApiException("The router's fixed IP list is full.")
        rest += JSONObject().put("ip", ip).put("mac", m)
        saveList(Cmd.STATIC_LEASE, rest, "fixed IP", apply = false)
    }

    suspend fun releaseIp(deviceMac: String) {
        val m = mac(deviceMac)
        val list = getList(Cmd.STATIC_LEASE, "fixed IPs", getfun = false)
        val rest = list.filterNot { mac(it.optString("mac")) == m }
        if (rest.size != list.size) saveList(Cmd.STATIC_LEASE, rest, "fixed IP", apply = false)
    }

    // ---------- schedule ----------

    /** Replaces the device's internet-off windows with [schedules] (empty removes them all). */
    suspend fun setSchedules(deviceMac: String, schedules: List<Schedule>) {
        val m = mac(deviceMac)
        require(m.length == 17) { "This device has no valid MAC address" }
        schedules.forEach {
            require(validTime(it.start) && validTime(it.end)) { "Use times like 21:00" }
            require(it.start < it.end) { "The end time must be after the start time (same day)" }
            require(it.days.isNotEmpty()) { "Choose at least one day" }
        }
        val list = getList(Cmd.PARENTAL_CONTROL_TIME, "internet schedules")
        val rest = list.filterNot { mac(it.optString("mac")) == m }.toMutableList()
        if (rest.size + schedules.size > MAX_RULES) throw RouterApi.ApiException("The router's schedule list is full ($MAX_RULES rules).")
        schedules.forEach { s ->
            rest += JSONObject()
                .put("enableRule", s.enabled)
                .put("mac", m)
                .put("startTime", s.start)
                .put("endTime", s.end)
                .put("scheduleDays", s.days.distinct().joinToString(","))
        }
        if (schedules.isNotEmpty()) ensureParentalOn()
        saveList(Cmd.PARENTAL_CONTROL_TIME, rest, "internet schedule", apply = true)
    }

    // ---------- websites ----------

    /** Replaces the device's blocked websites (keywords or domains, e.g. "youtube.com"). */
    suspend fun setSites(deviceMac: String, sites: List<String>) {
        val m = mac(deviceMac)
        require(m.length == 17) { "This device has no valid MAC address" }
        val clean = sites.map { cleanSite(it) }.filter { it.length >= 2 }.distinct()
        val list = getList(Cmd.PARENTAL_CONTROL_URL, "website blocks")
        val rest = list.filterNot { mac(it.optString("mac")) == m }.toMutableList()
        if (rest.size + clean.size > MAX_RULES) throw RouterApi.ApiException("The router's website block list is full ($MAX_RULES rules).")
        clean.forEach { u ->
            rest += JSONObject().put("mac", m).put("url", u).put("enableRule", true)
                .put("enableLink", false).put("ippro", "all")
        }
        if (clean.isNotEmpty()) ensureParentalOn()
        saveList(Cmd.PARENTAL_CONTROL_URL, rest, "website block", apply = true)
    }
}
