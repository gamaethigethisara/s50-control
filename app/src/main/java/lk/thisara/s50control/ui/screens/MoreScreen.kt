package lk.thisara.s50control.ui.screens

import androidx.compose.material.icons.outlined.Cable
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.ui.platform.LocalUriHandler
import lk.thisara.s50control.BuildConfig
import lk.thisara.s50control.ads.AdPrivacyRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Wifi
import lk.thisara.s50control.ui.theme.Violet
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Palette
import org.json.JSONObject
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.AirplanemodeActive
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.GradientHeader
import lk.thisara.s50control.ui.InfoRow
import lk.thisara.s50control.ui.SettingRow
import androidx.compose.material3.TextButton
import lk.thisara.s50control.ui.StatusPill
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.UpdateCard
import lk.thisara.s50control.ui.theme.Amber
import lk.thisara.s50control.ui.theme.Emerald
import lk.thisara.s50control.ui.theme.Gradients
import lk.thisara.s50control.ui.theme.Indigo
import lk.thisara.s50control.ui.theme.Orange
import lk.thisara.s50control.ui.theme.Rose
import lk.thisara.s50control.ui.theme.Sky
import lk.thisara.s50control.ui.theme.Slate
import lk.thisara.s50control.ui.theme.Teal

private data class Mode(val value: String, val title: String, val subtitle: String)

private val networkModes = listOf(
    Mode("6", "Automatic", "Best available: 4G, 3G or 2G"),
    Mode("24", "4G / 3G", "Prefer 4G, fall back to 3G"),
    Mode("3", "4G only", "Fastest; no fallback"),
    Mode("11", "3G only", "WCDMA"),
    Mode("10", "2G only", "GSM, for calls and SMS"),
)

@Composable
fun MoreScreen(vm: AppViewModel, nav: NavController) {
    val uriHandler = LocalUriHandler.current
    var mode by remember { mutableStateOf<String?>(null) }
    var pendingMode by remember { mutableStateOf<String?>(null) }
    var upnp by remember { mutableStateOf<Boolean?>(null) }
    var confirmReboot by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    var mobileData by remember { mutableStateOf<Boolean?>(null) }
    var roaming by remember { mutableStateOf<Boolean?>(null) }
    var airplane by remember { mutableStateOf<Boolean?>(null) }
    var confirmAirplane by remember { mutableStateOf<Boolean?>(null) }
    var ddos by remember { mutableStateOf<Boolean?>(null) }
    var wps by remember { mutableStateOf<Boolean?>(null) }
    var dmz by remember { mutableStateOf<JSONObject?>(null) }
    var remotePort by remember { mutableStateOf<String?>(null) }
    var restart by remember { mutableStateOf<JSONObject?>(null) }
    var showDmz by remember { mutableStateOf(false) }
    var showPort by remember { mutableStateOf(false) }
    var showRestart by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching {
            val n = vm.router { networkMode() }
            mode = n.optString("networkMode")
            mobileData = n.optString("dialMode") == "1"
            roaming = n.optString("roamingEnable") == "1"
            airplane = n.optString("flightMode") == "1"
        }
        runCatching { ddos = vm.router { ddos() }.optString("ddosSwich") == "1" }
        runCatching { dmz = vm.router { dmz() } }
        runCatching { wps = vm.router { wps() }.optString("wlan2g_wps_switch") == "1" }
        runCatching { remotePort = vm.router { remotePort() }.optString("remotePort") }
        runCatching { restart = vm.router { restartSchedule() } }
        runCatching {
            val u = vm.router { upnp() }
            upnp = (u.optString("upnpSwitch").ifBlank { u.optString("upnp_switch") }) == "1"
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        GradientHeader(
            title = "Settings",
            subtitle = "Signed in as ${vm.prefs.username} • ${vm.api.host}",
            colors = Gradients.More,
        )

        AppCard("Mobile connection", Icons.Outlined.SignalCellularAlt, Teal) {
            SettingRow(Icons.Outlined.Cable, Indigo, "Internet source", "4G SIM, or a cable from another router",
                onClick = { nav.navigate("internet") },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
            SettingRow(Icons.Outlined.SwapVert, Teal, "Mobile data", "Turn the SIM's internet on or off",
                trailing = {
                    Switch(mobileData == true, { on ->
                        val before = mobileData; mobileData = on
                        vm.action(if (on) "Mobile data on" else "Mobile data off") {
                            try { vm.router { setMobileData(on) } } catch (e: Exception) { mobileData = before; throw e }
                        }
                    }, enabled = mobileData != null, colors = SwitchDefaults.colors(checkedTrackColor = Teal))
                })
            SettingRow(Icons.Outlined.Public, Sky, "Data roaming", "Use data on other networks; may cost more abroad",
                trailing = {
                    Switch(roaming == true, { on ->
                        val before = roaming; roaming = on
                        vm.action(if (on) "Roaming on" else "Roaming off") {
                            try { vm.router { setRoaming(on) } } catch (e: Exception) { roaming = before; throw e }
                        }
                    }, enabled = roaming != null, colors = SwitchDefaults.colors(checkedTrackColor = Sky))
                })
            SettingRow(Icons.Outlined.AirplanemodeActive, Amber, "Airplane mode", "Turns the mobile radio off; Wi-Fi keeps working",
                trailing = {
                    Switch(airplane == true, { on -> confirmAirplane = on },
                        enabled = airplane != null, colors = SwitchDefaults.colors(checkedTrackColor = Amber))
                })
        }

        AppCard("Network mode", Icons.Outlined.CellTower, Indigo) {
            networkModes.forEach { m ->
                Row(
                    Modifier.fillMaxWidth()
                        .selectable(selected = mode == m.value, onClick = { if (mode != m.value) pendingMode = m.value })
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = mode == m.value, onClick = null,
                        colors = RadioButtonDefaults.colors(selectedColor = Indigo))
                    Spacer(Modifier.padding(6.dp))
                    Column {
                        Text(m.title, fontWeight = if (mode == m.value) FontWeight.SemiBold else FontWeight.Normal)
                        Text(m.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        AppCard("Security", Icons.Outlined.Security, Emerald) {
            // One-look check of the settings that most often leave a home router open.
            val checked = upnp != null && ddos != null && dmz != null
            val issues = buildList<Pair<String, () -> Unit>> {
                if (wps == true) add("WPS is on: anyone near the router can join with the button or a PIN" to {
                    vm.action("WPS turned off") { vm.router { setWps(false) }; wps = false }
                })
                if (upnp == true) add("UPnP is on: apps can open ports to the internet by themselves" to {
                    vm.action("UPnP turned off") { vm.router { setUpnp(false) }; upnp = false }
                })
                if (dmz?.optString("enabled") == "1") add("DMZ is on: ${dmz?.optString("ip")} is fully open to the internet" to {
                    val ip = dmz?.optString("ip").orEmpty()
                    vm.action("DMZ turned off") { vm.router { setDmz(false, ip) }; dmz = vm.router { dmz() } }
                })
                if (ddos == false) add("DDoS protection is off" to {
                    vm.action("DDoS protection on") { vm.router { setDdos(true) }; ddos = true }
                })
            }
            SettingRow(Icons.Outlined.Shield, if (issues.isEmpty()) Good else Amber, "Security check",
                when { !checked -> "Checking…"; issues.isEmpty() -> "All good"; issues.size == 1 -> "1 thing to fix"; else -> "${issues.size} things to fix" },
                trailing = { if (checked) StatusPill(if (issues.isEmpty()) "Safe" else "Fix", if (issues.isEmpty()) Good else Amber) })
            issues.forEach { (text, fix) ->
                Row(Modifier.fillMaxWidth().padding(start = 54.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = fix) { Text("Fix", color = Amber, fontWeight = FontWeight.SemiBold) }
                }
            }
            SettingRow(Icons.Outlined.Hub, Emerald, "UPnP",
                "Lets games and apps open ports automatically. Keep it off unless you need it.",
                trailing = {
                    Switch(upnp == true, { on ->
                        vm.action(if (on) "UPnP turned on" else "UPnP turned off") { vm.router { setUpnp(on) }; upnp = on }
                    }, enabled = upnp != null, colors = SwitchDefaults.colors(checkedTrackColor = Emerald))
                })
            SettingRow(Icons.Outlined.Shield, Emerald, "DDoS protection", "Blocks floods of junk traffic from the internet",
                trailing = {
                    Switch(ddos == true, { on ->
                        val before = ddos; ddos = on
                        vm.action(if (on) "DDoS protection on" else "DDoS protection off") {
                            try { vm.router { setDdos(on) } } catch (e: Exception) { ddos = before; throw e }
                        }
                    }, enabled = ddos != null, colors = SwitchDefaults.colors(checkedTrackColor = Emerald))
                })
            SettingRow(Icons.Outlined.Lan, Rose, "DMZ host",
                when { dmz == null -> "Loading…"; dmz?.optString("enabled") == "1" -> "On · ${dmz?.optString("ip")}"; else -> "Off" },
                onClick = { if (dmz != null) showDmz = true },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
            SettingRow(Icons.Outlined.Lock, Indigo, "Remote access port",
                remotePort?.let { "HTTPS port $it" } ?: "Loading…",
                onClick = { if (remotePort != null) showPort = true },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
        }

        AppCard("Wi-Fi", Icons.Outlined.Wifi, Teal) {
            SettingRow(Icons.Outlined.Wifi, Teal, "Wi-Fi networks",
                "Names, passwords, on/off and WPS for 2.4 GHz and 5 GHz",
                onClick = { nav.navigate("wifi") },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
        }

        AppCard("Messages", Icons.Outlined.Forum, Orange) {
            SettingRow(Icons.Outlined.Forum, Orange, "SMS and USSD",
                "Read and send SMS, check your balance with USSD codes",
                onClick = { nav.navigate("messages") },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
        }

        AppCard("Advanced", Icons.Outlined.Tune, Sky) {
            SettingRow(Icons.Outlined.Settings, Sky, "All router settings",
                "View APN, firewall, DHCP, VPN, logs and more",
                onClick = { nav.navigate("advanced") },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
            SettingRow(Icons.Outlined.Public, Teal, "Web admin panel",
                "Open the router's full web interface",
                onClick = { nav.navigate("web") },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
        }

        AppCard("Appearance", Icons.Outlined.Palette, Violet) {
            Text("Choose how the app looks.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            ThemePicker(vm.themeMode) { vm.updateThemeMode(it) }
        }

        if (BuildConfig.SELF_UPDATE) UpdateCard(vm)

        AppCard("Device", Icons.Outlined.RestartAlt, Rose) {
            SettingRow(Icons.Outlined.Schedule, Indigo, "Scheduled restart",
                restart?.let { r ->
                    if (r.optString("timrRestartSwitch") == "1") {
                        val names = mapOf('1' to "Mon", '2' to "Tue", '3' to "Wed", '4' to "Thu", '5' to "Fri", '6' to "Sat", '7' to "Sun")
                        val d = r.optString("restartWeek")
                        "${r.optString("restartHour")}:${r.optString("restartMinute")} · " +
                            (if (d.length == 7) "every day" else d.mapNotNull { names[it] }.joinToString(", "))
                    } else "Off"
                } ?: "Loading…",
                onClick = { if (restart != null) showRestart = true },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
            SettingRow(Icons.Outlined.RestartAlt, Amber, "Restart router",
                "Internet and Wi-Fi will be down for 1–2 minutes",
                onClick = { confirmReboot = true },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
            if (vm.demoMode) {
                SettingRow(Icons.AutoMirrored.Outlined.Logout, Rose, "Exit demo",
                    "Go back to the sign-in screen",
                    onClick = { vm.logout() })
            } else {
                SettingRow(Icons.AutoMirrored.Outlined.Logout, Rose, "Sign out",
                    "Forget the saved password on this phone",
                    onClick = { confirmLogout = true })
            }
        }

        AppCard("About", Icons.Outlined.Info, Indigo) {
            InfoRow("App", "S50 Control")
            InfoRow("Version", vm.updater.currentVersion)
            InfoRow("Developer", "Thisara Sandeepa")
            InfoRow("Works with", "ZLT S50 4G router")
            SettingRow(Icons.Outlined.Policy, Indigo, "Privacy policy", "What the app does with your data",
                onClick = { runCatching { uriHandler.openUri(BuildConfig.PRIVACY_URL) } },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
            AdPrivacyRow()
            Spacer(Modifier.height(8.dp))
            Text("S50 Control is an independent app. It is not made by, endorsed by or affiliated with ZLT, " +
                "Tozed or any mobile operator. Product names belong to their owners.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("S50 Control ${vm.updater.currentVersion}", style = MaterialTheme.typography.labelSmall, color = Slate)
            Text("Developed by Thisara Sandeepa", style = MaterialTheme.typography.labelSmall, color = Slate)
            Text("© 2026 Thisara Sandeepa. All rights reserved.", style = MaterialTheme.typography.labelSmall, color = Slate)
        }
        Spacer(Modifier.height(8.dp))
    }

    pendingMode?.let { m ->
        val target = networkModes.first { it.value == m }
        ConfirmDialog(
            "Switch to ${target.title}?",
            "The mobile connection will reconnect, so the internet will drop for a short time.",
            "Switch",
            icon = Icons.Outlined.CellTower,
            onConfirm = {
                vm.action("Network mode changed to ${target.title}") {
                    val r = vm.router { setNetworkMode(m) }
                    if (!r.optBoolean("success", true) && r.optString("message") != "0") error("The router rejected the change")
                    mode = m
                }
            },
            onDismiss = { pendingMode = null },
        )
    }

    confirmAirplane?.let { on ->
        ConfirmDialog(
            if (on) "Turn on airplane mode?" else "Turn off airplane mode?",
            if (on) "The router disconnects from the mobile network, so there will be no internet until you turn it off. Wi-Fi keeps working."
            else "The router reconnects to the mobile network.",
            if (on) "Turn on" else "Turn off",
            icon = Icons.Outlined.AirplanemodeActive,
            destructive = on,
            onConfirm = {
                val before = airplane; airplane = on
                vm.action(if (on) "Airplane mode on" else "Airplane mode off") {
                    try { vm.router { setAirplaneMode(on) } } catch (e: Exception) { airplane = before; throw e }
                }
            },
            onDismiss = { confirmAirplane = null },
        )
    }
    if (showDmz) DmzDialog(vm, dmz, onDone = { dmz = it }, onDismiss = { showDmz = false })
    if (showPort) RemotePortDialog(vm, remotePort.orEmpty(), onDone = { remotePort = it }, onDismiss = { showPort = false })
    if (showRestart) RestartScheduleDialog(vm, restart, onDone = { restart = it }, onDismiss = { showRestart = false })

    if (confirmReboot) {
        ConfirmDialog(
            "Restart the router?",
            "Internet and Wi-Fi will be unavailable for 1–2 minutes. If VPN start-on-boot is on, it will reconnect automatically.",
            "Restart",
            icon = Icons.Outlined.RestartAlt,
            destructive = true,
            onConfirm = { vm.action("Restarting… sign in again in about 2 minutes") { vm.router { reboot() } } },
            onDismiss = { confirmReboot = false },
        )
    }

    if (confirmLogout) {
        ConfirmDialog(
            "Sign out?",
            "You will need to enter the router password again next time.",
            "Sign out",
            icon = Icons.AutoMirrored.Outlined.Logout,
            onConfirm = { vm.logout() },
            onDismiss = { confirmLogout = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemePicker(mode: String, onChange: (String) -> Unit) {
    val options = listOf(
        Triple("system", "System", Icons.Outlined.PhoneAndroid),
        Triple("light", "Light", Icons.Outlined.LightMode),
        Triple("dark", "Dark", Icons.Outlined.DarkMode),
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (value, label, icon) ->
            SegmentedButton(
                selected = mode == value,
                onClick = { onChange(value) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                icon = { Icon(icon, null, Modifier.size(18.dp)) },
            ) { Text(label) }
        }
    }
}
