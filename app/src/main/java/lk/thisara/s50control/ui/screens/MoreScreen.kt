package lk.thisara.s50control.ui.screens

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
    var mode by remember { mutableStateOf<String?>(null) }
    var pendingMode by remember { mutableStateOf<String?>(null) }
    var upnp by remember { mutableStateOf<Boolean?>(null) }
    var confirmReboot by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { mode = vm.router { networkMode() }.optString("networkMode") }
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
            SettingRow(Icons.Outlined.Hub, Emerald, "UPnP",
                "Lets games and apps open ports automatically. Keep it off unless you need it.",
                trailing = {
                    Switch(upnp == true, { on ->
                        vm.action(if (on) "UPnP turned on" else "UPnP turned off") { vm.router { setUpnp(on) }; upnp = on }
                    }, enabled = upnp != null, colors = SwitchDefaults.colors(checkedTrackColor = Emerald))
                })
        }

        AppCard("Messages", Icons.Outlined.Forum, Orange) {
            SettingRow(Icons.Outlined.Forum, Orange, "SMS and USSD",
                "Read and send SMS, check your balance with USSD codes",
                onClick = { nav.navigate("messages") },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
        }

        AppCard("Advanced", Icons.Outlined.Tune, Sky) {
            SettingRow(Icons.Outlined.CellTower, Indigo, "Band lock",
                "Choose which LTE bands the router uses",
                onClick = { nav.navigate("bandlock") },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
            SettingRow(Icons.Outlined.Settings, Sky, "All router settings",
                "View APN, firewall, DHCP, VPN, logs and more",
                onClick = { nav.navigate("advanced") },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
            SettingRow(Icons.Outlined.Public, Teal, "Web admin panel",
                "Open the router's full web interface",
                onClick = { nav.navigate("web") },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
        }

        UpdateCard(vm)

        AppCard("Device", Icons.Outlined.RestartAlt, Rose) {
            SettingRow(Icons.Outlined.RestartAlt, Amber, "Restart router",
                "Internet and Wi-Fi will be down for 1–2 minutes",
                onClick = { confirmReboot = true },
                trailing = { Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) })
            SettingRow(Icons.AutoMirrored.Outlined.Logout, Rose, "Sign out",
                "Forget the saved password on this phone",
                onClick = { confirmLogout = true })
        }

        AppCard("About", Icons.Outlined.Info, Indigo) {
            InfoRow("App", "S50 Control")
            InfoRow("Version", vm.updater.currentVersion)
            InfoRow("Developer", "Thisara Sandeepa")
            InfoRow("Router", "ZLT S50 4G")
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
