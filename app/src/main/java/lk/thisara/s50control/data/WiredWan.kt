package lk.thisara.s50control.data

import org.json.JSONObject

/**
 * Where the router gets its internet: the 4G SIM, or a cable from another router into its
 * LAN4/WAN port. Web pages js/advance/netChange.js and js/advance/wiredSetting.js.
 *
 *  cmd 277 NETWORKMODE_SWITCH  GET -> networkMode;  POST {networkMode: "1" 4G SIM | "2" wired}
 *  cmd 302 BROADBAND_SETTING   GET/POST the wired WAN: LinkMode "linkIP" | "linkPPP",
 *      IpMode "dhcp" | "static", MTU 576–1500 (IP) / MRU 128–1492 (PPPoE), MacClone, NatEnable,
 *      IpAddr4, Submask4, Gateway4, FirstDns4, SecDns4 (static), UserName, PassWd (PPPoE).
 */
class WiredWan(private val api: RouterApi) {

    enum class Type(val label: String) { DHCP("DHCP"), STATIC("Static IP"), PPPOE("PPPoE") }

    data class Settings(
        val type: Type = Type.DHCP,
        val mtu: String = "1500",
        val mru: String = "1492",
        val ip: String = "",
        val mask: String = "",
        val gateway: String = "",
        val dns1: String = "",
        val dns2: String = "",
        val user: String = "",
        val pass: String = "",
        val macClone: String = "",
    )

    /** Wired WAN address details, when the router reports them. */
    data class Status(val ip: String, val gateway: String, val dns: String)

    private fun checkAllowed(j: JSONObject) {
        if (j.optString("message") == "LIMITED_ACCESS") {
            throw RouterApi.ApiException("This router account isn't allowed to change the internet source.")
        }
    }

    private fun checkOk(j: JSONObject, what: String) {
        checkAllowed(j)
        if (!j.optBoolean("success", false) && j.optString("message") != "0") {
            throw RouterApi.ApiException("The router didn't accept the $what")
        }
    }

    /** "1" = 4G SIM, "2" = wired, anything else as the router reports it. */
    suspend fun source(): String {
        val j = api.call(Cmd.NETWORKMODE_SWITCH)
        checkAllowed(j)
        return j.optString("networkMode").ifBlank { "1" }
    }

    suspend fun setSource(mode: String) {
        checkOk(api.call(Cmd.NETWORKMODE_SWITCH, "POST", mapOf("networkMode" to mode), timeoutMs = 20_000), "internet source")
    }

    suspend fun read(): Settings {
        val j = api.call(Cmd.BROADBAND_SETTING)
        checkAllowed(j)
        val type = when {
            j.optString("LinkMode") == "linkPPP" -> Type.PPPOE
            j.optString("IpMode") == "static" -> Type.STATIC
            else -> Type.DHCP
        }
        return Settings(
            type = type,
            mtu = j.optString("MTU").ifBlank { "1500" },
            mru = j.optString("MRU").ifBlank { "1492" },
            ip = j.optString("IpAddr4"),
            mask = j.optString("Submask4"),
            gateway = j.optString("Gateway4"),
            dns1 = j.optString("FirstDns4"),
            dns2 = j.optString("SecDns4"),
            user = j.optString("UserName"),
            pass = j.optString("PassWd"),
            macClone = j.optString("MacClone"),
        )
    }

    /** Saves the wired WAN like the web page does. NAT is always on, so the devices behind the S50 get internet. */
    suspend fun save(s: Settings) {
        val fields = mutableMapOf<String, Any?>(
            "IpVersion" to "IPv4",
            "NatEnable" to "1",
            "MacClone" to WifiBlocker.normalize(s.macClone).takeIf { it.length == 17 }.orEmpty(),
        )
        when (s.type) {
            Type.PPPOE -> {
                fields["LinkMode"] = "linkPPP"
                fields["MRU"] = s.mru
                fields["UserName"] = s.user
                fields["PassWd"] = s.pass
            }
            Type.DHCP, Type.STATIC -> {
                fields["LinkMode"] = "linkIP"
                fields["MTU"] = s.mtu
                fields["IpMode"] = if (s.type == Type.STATIC) "static" else "dhcp"
                if (s.type == Type.STATIC) {
                    fields["IpAddr4"] = s.ip
                    fields["Submask4"] = s.mask
                    fields["Gateway4"] = s.gateway
                    fields["FirstDns4"] = s.dns1
                    fields["SecDns4"] = s.dns2
                }
            }
        }
        checkOk(api.call(Cmd.BROADBAND_SETTING, "POST", fields, timeoutMs = 20_000), "wired settings")
    }

    suspend fun status(): Status? {
        // The web page reads these from its router-info reply; try the detailed status, then WAN info.
        val j = listOf(Cmd.SYS_INFO_NETWORK_DETAIL, Cmd.WAN_INFO).firstNotNullOfOrNull { cmd ->
            runCatching { api.call(cmd) }.getOrNull()?.takeIf { it.optString("wired_wan_ip").isNotBlank() }
        } ?: return null
        val ip = j.optString("wired_wan_ip")
        return Status(ip, j.optString("wired_wan_gateway"),
            listOf(j.optString("wired_wan_dns"), j.optString("wired_wan_dns2")).filter { it.isNotBlank() }.joinToString(", "))
    }
}
