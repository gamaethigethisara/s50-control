package lk.thisara.s50control.data

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Demo mode: answers the app's router and Xray calls with sample data, so the app can be
 * tried without a ZLT S50 (for example by a Google Play reviewer). Nothing is sent anywhere.
 * Changes made in demo mode are kept in memory until the demo is closed.
 */
object DemoRouter {

    private val startedAt = System.currentTimeMillis()

    private fun b64(s: String) = Base64.encodeToString(s.toByteArray(), Base64.NO_WRAP)
    private fun ok() = JSONObject().put("success", true).put("message", "0")
    private fun obj(vararg pairs: Pair<String, Any>) = JSONObject().apply { pairs.forEach { (k, v) -> put(k, v) } }

    // ---------- Settings that the demo lets you change ----------
    private val network = obj("networkMode" to "6", "dialMode" to "1", "roamingEnable" to "0", "flightMode" to "0", "success" to true)
    private val upnp = obj("upnpSwitch" to "0", "success" to true)
    private val ddos = obj("ddosSwich" to "1", "success" to true)
    private val dmz = obj("enabled" to "0", "ip" to "", "success" to true)
    private val remote = obj("remotePort" to "8443", "success" to true)
    private val wps = obj("wlan2g_wps_switch" to "0", "success" to true)
    private val restart = obj("timrRestartSwitch" to "1", "restartHour" to "03", "restartMinute" to "30",
        "restartSecond" to "00", "restartWeek" to "7", "success" to true)
    private val flow = obj(
        "flow_statistics_switch" to "1", "usr_total_flow" to "100", "totalFlowUnit" to "GB",
        "sys_used_flow" to "37.4", "usedFlowUnit" to "GB", "usr_flow_warning_percent" to "90",
        "usr_set_used_flow_switch" to "0", "internet_limit_switch" to "0",
        "sysSmsSwitch" to "0", "sysPhone" to "", "sysSmsData" to "", "success" to true,
    )
    private val wifi24 = obj("wifiOpen" to "1", "broadcast" to "1", "ssid" to b64("Demo-Home"), "key" to "demo-pass-2024",
        "authenticationType" to "2", "cipherSuite" to "2", "wifimac" to "02a1b2c3d4e5", "wifi24Channel" to "6", "success" to true)
    private val wifi5 = obj("wifiOpen" to "1", "broadcast" to "1", "ssid" to b64("Demo-Home-5G"), "key" to "demo-pass-2024",
        "authenticationType" to "2", "cipherSuite" to "2", "wifimac" to "02a1b2c3d4e6", "wifi5Channel" to "36", "success" to true)
    private val bands = obj("all_band_4g" to "1A000000095", "band_4g_switch" to "0", "band_4g_mask" to "",
        "band_3g_switch" to "0", "band_3g_mask" to "", "success" to true)

    /** Demo Wi-Fi MAC filter, per band ("1" = 2.4 GHz, "0" = 5 GHz). */
    private val macFilter = mutableMapOf("1" to JSONObject().put("macfilter", "close").put("maclist", JSONArray()),
        "0" to JSONObject().put("macfilter", "close").put("maclist", JSONArray()))

    private fun demoBlocked(): Set<String> = macFilter.values.filter { it.optString("macfilter") == "deny" }
        .flatMap { d -> d.optJSONArray("maclist")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).optString("mac") } } ?: emptyList() }
        .map { WifiBlocker.normalize(it) }.toSet()

    /** Demo firewall MAC filter (cmd 23) and its default policy (cmd 30). */
    private var fwRules = JSONArray()
    private var speedRules = JSONArray()
    private var parentalSpeed = JSONArray()
    private var parentalOn = "0"
    private var staticLeases = JSONArray()
    private var timeRules = JSONArray()
    private var urlRules = JSONArray()
    private var cellLock = obj("lte_lock_sw" to "0", "lte_lock_freq" to "", "lte_lock_pci" to "", "lock_4g_flag" to "1")
    private var internetSource = "1"
    private val broadband = obj("LinkMode" to "linkIP", "IpMode" to "dhcp", "MTU" to "1500", "MRU" to "1492",
        "NatEnable" to "1", "MacClone" to "", "success" to true)
    private val qosGlobal = JSONObject().put("qosSw", "0").put("upBandwidth", "").put("downBandwidth", "")
    private var qosRules = JSONArray()
    private val fwDefaults = JSONArray(listOf(
        JSONObject().put("enableRule", true).put("acceptAll", "true").put("ippro", "IPV4"),
        JSONObject().put("enableRule", true).put("acceptAll", "true").put("ippro", "IPV6"),
    ))

    private val sms = mutableListOf(
        Triple("3", "Demo Mobile", "Your data balance is 62.6 GB, valid until 31 December."),
        Triple("2", "Demo Mobile", "Thank you for recharging. Your 100 GB plan is now active."),
        Triple("1", "+94 77 000 0000", "Hi! This is a sample message in demo mode."),
    )
    private val unread = mutableSetOf("3")

    private var xrayRunning = true
    private var xrayAutostart = true
    private var activeProfile = "sg-1"
    private val profiles = linkedMapOf("sg-1" to "Singapore", "in-1" to "India")

    /** Bands the demo router is "connected" on: B3+B8 normally, or the locked bands that have signal. */
    private fun demoServing(): List<Int> {
        if (bands.optString("band_4g_switch") != "1") return listOf(3, 8)
        val locked = BandLocker.bandsFromHex(bands.optString("band_4g_mask"))
        // In the demo, B5 and B38/B40 have no signal; the router aggregates at most two bands.
        return locked.filter { it !in setOf(5, 38, 40) }.take(2)
    }

    private fun copyIn(target: JSONObject, extra: Map<String, Any?>, vararg keys: String) {
        keys.forEach { k -> extra[k]?.let { target.put(k, it.toString()) } }
    }

    // ---------- Router web API ----------

    @Synchronized
    fun respond(cmd: Int, method: String, extra: Map<String, Any?>): JSONObject {
        val post = method == "POST"
        val secs = (System.currentTimeMillis() - startedAt) / 1000
        return when (cmd) {
            Cmd.SYS_INFO -> obj(
                "connectStatus" to if (network.optString("flightMode") == "1" || network.optString("dialMode") == "0") "disconnect" else "connect",
                // Counters grow at a few Mbit/s so the live speed moves.
                "wanRxBytes" to (52_000_000_000L + secs * 2_400_000L + (secs % 7) * 900_000L).toString(),
                "wanTxBytes" to (5_300_000_000L + secs * 260_000L + (secs % 5) * 70_000L).toString(),
                "uptime" to "10:42:11 up 3 days, 4:05,  load average: 0.21, 0.18, 0.12",
                "success" to true,
            )
            Cmd.SYS_INFO_NETWORK -> obj(
                "network_operator" to "Demo Mobile", "network_type_str" to "4G LTE", "signal_lvl" to "4",
                "RSRP" to (-86 - (secs % 4)).toString(), "RSRQ" to "-9", "SINR" to (15 - (secs % 3)).toString(),
                "currentband" to demoServing().joinToString("-"), "ca_state" to if (demoServing().size > 1) "1" else "0",
                "flow_dl" to String.format(Locale.US, "%.1f", 49_600.0 + secs * 2.3), "flow_ul" to String.format(Locale.US, "%.1f", 5_050.0 + secs * 0.25),
                "success" to true,
            )
            Cmd.DEVICE_INFO -> obj(
                "real_device" to "ZLT S50 (demo)", "cpu_usage" to (12 + secs % 9).toString(), "cpuload" to "0.21, 0.18, 0.12",
                "memory" to "124520 kB, 58212 kB, 21004 kB", "flash_total" to "131072", "flash_availeble" to "48210",
                "imei" to "000000000000000", "softwarever" to "demo", "success" to true,
            )
            Cmd.DHCPCLIENT_INFO -> obj("dhcp_list_info" to JSONArray(listOf(
                obj("hostname" to "Pixel-5", "ip" to "192.168.8.100", "mac" to "02:11:22:33:44:01", "interface" to "wlan"),
                obj("hostname" to "Living-room-TV", "ip" to "192.168.8.101", "mac" to "02:11:22:33:44:02", "interface" to "wlan"),
                obj("hostname" to "Laptop", "ip" to "192.168.8.102", "mac" to "02:11:22:33:44:03", "interface" to "wlan"),
                obj("hostname" to "Game-console", "ip" to "192.168.8.103", "mac" to "02:11:22:33:44:04", "interface" to "wlan"),
            ).filter { WifiBlocker.normalize(it.optString("mac")) !in demoBlocked() }), "success" to true)
            Cmd.MAC_FILTER -> if (post) {
                (extra["datas"] as? JSONArray)?.let { fwRules = JSONArray(it.toString()) }
                ok()
            } else obj("datas" to fwRules, "success" to true)
            Cmd.SPEED_LIMIT -> if (post) {
                (extra["datas"] as? JSONArray)?.let { speedRules = JSONArray(it.toString()) }
                ok()
            } else obj("datas" to speedRules, "success" to true)
            Cmd.NETWORKMODE_SWITCH -> if (post) { internetSource = extra["networkMode"]?.toString() ?: internetSource; ok() }
                else obj("networkMode" to internetSource, "success" to true)
            Cmd.BROADBAND_SETTING -> if (post) {
                copyIn(broadband, extra, "LinkMode", "IpMode", "MTU", "MRU", "IpAddr4", "Submask4", "Gateway4",
                    "FirstDns4", "SecDns4", "UserName", "PassWd", "MacClone", "NatEnable"); ok()
            } else broadband
            Cmd.QOS_CONFIG -> {
                val sub = extra["subcmd"]?.toString() ?: "0"
                if (sub == "1") {
                    if (post) { (extra["datas"] as? JSONArray)?.let { qosRules = JSONArray(it.toString()) }; ok() }
                    else obj("datas" to qosRules, "success" to true)
                } else {
                    if (post) { copyIn(qosGlobal, extra, "qosSw", "upBandwidth", "downBandwidth"); ok() }
                    else JSONObject(qosGlobal.toString()).put("success", true)
                }
            }
            Cmd.PARENT_MODEL -> if (post) { parentalOn = extra["enable"]?.toString() ?: parentalOn; ok() }
                else obj("enable" to parentalOn, "success" to true)
            Cmd.SYS_INFO_NETWORK_DETAIL -> obj("PCI" to "214", "FREQ" to "1650", "ENODEBID" to "61234", "CELL_ID" to "2",
                "RSRP" to "-92", "SINR" to "14", "success" to true)
            Cmd.STATIC_LEASE -> if (post) { (extra["datas"] as? JSONArray)?.let { staticLeases = JSONArray(it.toString()) }; ok() }
                else obj("datas" to staticLeases, "success" to true)
            Cmd.PARENTAL_CONTROL_TIME -> if (post) { (extra["datas"] as? JSONArray)?.let { timeRules = JSONArray(it.toString()) }; ok() }
                else obj("datas" to timeRules, "success" to true)
            Cmd.PARENTAL_CONTROL_URL -> if (post) { (extra["datas"] as? JSONArray)?.let { urlRules = JSONArray(it.toString()) }; ok() }
                else obj("datas" to urlRules, "success" to true)
            Cmd.LTE_CELL_LOCK -> if (post) { copyIn(cellLock, extra, "lte_lock_sw", "lte_lock_freq", "lte_lock_pci"); ok() }
                else JSONObject(cellLock.toString()).put("success", true)
            Cmd.PARENTAL_CONTROL_SPEED -> if (post) {
                (extra["datas"] as? JSONArray)?.let { parentalSpeed = JSONArray(it.toString()) }
                ok()
            } else obj("datas" to parentalSpeed, "success" to true)
            Cmd.MAC_DEFAULT_FILTER -> obj("datas" to fwDefaults, "success" to true)
            Cmd.APPLY_FILTER -> ok()
            // Demo: the laptop is still in the DHCP list but has left the Wi-Fi.
            Cmd.WIFI24G_LIST_INFO -> obj("wlan24g_wifi_info" to "", "success" to true)
            Cmd.WIFI5G_LIST_INFO -> obj("wlan5g_wifi_info" to JSONArray(listOf(
                obj("mac" to "02:11:22:33:44:01", "ip" to "192.168.8.100", "user" to "Pixel-5"),
                obj("mac" to "02:11:22:33:44:02", "ip" to "192.168.8.101", "user" to "Living-room-TV"),
                obj("mac" to "02:11:22:33:44:04", "ip" to "192.168.8.103", "user" to "Game-console"),
            )), "success" to true)
            Cmd.WIRELESS_MACFILTER -> {
                val sub = extra["subcmd"]?.toString() ?: "1"
                if (post) {
                    (extra["datas"] as? JSONObject)?.let { macFilter[sub] = JSONObject(it.toString()) }
                    ok()
                } else obj("datas" to macFilter[sub]!!, "success" to true)
            }

            Cmd.WIRELESS_CONFIG, Cmd.WIRELESS5G_CONFIG -> {
                val w = if (cmd == Cmd.WIRELESS_CONFIG) wifi24 else wifi5
                if (post) { copyIn(w, extra, "wifiOpen", "broadcast", "ssid", "key", "cipherSuite", "authenticationType"); ok() } else w
            }
            Cmd.NETWORKSET_MODE -> if (post) { copyIn(network, extra, "networkMode"); ok() } else network
            Cmd.AUTO_DIAL -> if (post) { copyIn(network, extra, "dialMode"); ok() } else network
            Cmd.DATA_ROAMING -> if (post) { copyIn(network, extra, "roamingEnable"); ok() } else network
            Cmd.FLIGHT_MODE_INFO -> if (post) { copyIn(network, extra, "flightMode"); ok() } else network
            Cmd.FW_UPNP_STATUS -> if (post) { copyIn(upnp, extra, "upnpSwitch"); ok() } else upnp
            Cmd.DDOS_PROTECTION -> if (post) { copyIn(ddos, extra, "ddosSwich"); ok() } else ddos
            Cmd.NETWORK_SERVICE -> if (post) { copyIn(dmz, extra, "enabled", "ip"); ok() } else dmz
            Cmd.REMOTE_WEBPORT_SETTING -> if (post) { copyIn(remote, extra, "remotePort"); ok() } else remote
            Cmd.WPS_CONFIG -> if (post) { copyIn(wps, extra, "wlan2g_wps_switch"); ok() } else wps
            Cmd.TIME_TO_RESTART -> if (post) {
                copyIn(restart, extra, "timrRestartSwitch", "restartHour", "restartMinute", "restartSecond", "restartWeek"); ok()
            } else restart
            Cmd.FLOW_STATISTICS -> if (post) {
                copyIn(flow, extra, "flow_statistics_switch", "usr_total_flow", "totalFlowUnit", "sys_used_flow", "usedFlowUnit",
                    "usr_flow_warning_percent", "internet_limit_switch"); ok()
            } else flow
            Cmd.LOCK_BAND -> if (post) {
                bands.put("band_4g_switch", extra["band4gRadio"]?.toString() ?: "0")
                bands.put("band_4g_mask", extra["lock4gBand"]?.toString().orEmpty())
                ok()
            } else bands

            Cmd.SMS_INFO -> if (post) { unread.remove(extra["index"]?.toString()); ok() } else obj(
                "sms_list" to JSONArray(sms.mapIndexed { i, (index, phone, text) ->
                    obj("index" to index, "phone" to phone, "content" to text,
                        "date" to "2026-12-${13 - i} 0${8 + i}:15", "read" to if (index in unread) "0" else "1")
                }), "success" to true)
            Cmd.SMS_DELETE -> { sms.removeAll { it.first == extra["index"]?.toString() }; ok() }
            Cmd.SMS_SEND -> ok()
            Cmd.USSD_SEND -> if (post) ok() else obj(
                "ussd_str" to "Demo balance: Rs. 250.00. Data: 62.6 GB, valid until 31/12.", "success" to true)
            Cmd.SEND_AT -> obj("flag" to "OK", "success" to true)
            Cmd.SYS_REBOOT, Cmd.LOGOUT -> ok()

            // Settings that are only shown read-only on the "All router settings" screen.
            Cmd.APN_CONFIG -> obj("profileName" to "Demo APN", "apn" to "internet", "authType" to "None", "success" to true)
            Cmd.NETWORK_CONFIG -> obj("lanIp" to "192.168.8.1", "netmask" to "255.255.255.0",
                "dhcpStart" to "192.168.8.100", "dhcpEnd" to "192.168.8.200", "success" to true)
            Cmd.GETGLOBESTATUS -> obj("simStatus" to "ready", "network" to "4G", "wifiClients" to "3", "success" to true)
            else -> obj("success" to true, "note" to "Sample data (demo mode)")
        }
    }

    // ---------- Xray plugin ----------

    @Synchronized
    fun xray(action: String, params: Map<String, String>): String = when (action) {
        "status" -> obj(
            "xray" to if (xrayRunning) "running" else "stopped",
            "tun2socks" to if (xrayRunning) "running" else "stopped",
            "tun0" to if (xrayRunning) "up" else "down",
            "protocol" to "vless", "network" to "ws", "server" to "demo.example.com",
            "autostart" to if (xrayAutostart) "1" else "0",
            "runtime" to ((System.currentTimeMillis() - startedAt) / 1000 + 5_400).toString(),
        ).toString()
        "start", "restart" -> { xrayRunning = true; ok().toString() }
        "stop" -> { xrayRunning = false; ok().toString() }
        "autostart_on" -> { xrayAutostart = true; ok().toString() }
        "autostart_off" -> { xrayAutostart = false; ok().toString() }
        "ping" -> obj("ping" to if (xrayRunning) "48 ms" else "-").toString()
        "ip" -> obj("ip" to if (xrayRunning) "203.0.113.24" else "198.51.100.7").toString()
        "profile_list" -> obj(
            "profiles" to JSONArray(profiles.map { (id, name) -> obj("id" to id, "name" to name) }),
            "active" to activeProfile,
        ).toString()
        "profile_select" -> { params["id"]?.let { if (it in profiles) activeProfile = it }; ok().toString() }
        "profile_delete" -> { params["id"]?.let { if (it != activeProfile) profiles.remove(it) }; ok().toString() }
        "apply" -> {
            val id = "p${profiles.size + 1}"
            profiles[id] = params["name"]?.ifBlank { null } ?: "New server"
            activeProfile = id; xrayRunning = true
            ok().toString()
        }
        else -> ok().toString()
    }
}
