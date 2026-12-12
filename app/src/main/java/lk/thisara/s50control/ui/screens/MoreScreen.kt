package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.SectionCard

private val networkModes = listOf(
    "6" to "Auto (4G/3G/2G)",
    "24" to "4G / 3G",
    "3" to "4G Only",
    "11" to "3G Only",
    "10" to "2G Only",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(vm: AppViewModel, nav: NavController) {
    var mode by remember { mutableStateOf<String?>(null) }
    var pendingMode by remember { mutableStateOf<String?>(null) }
    var upnp by remember { mutableStateOf<Boolean?>(null) }
    var confirmReboot by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { mode = vm.router { networkMode() }.optString("networkMode") }
        runCatching {
            val u = vm.router { upnp() }
            upnp = (u.optString("upnpSwitch").ifBlank { u.optString("upnp_switch") }) == "1"
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("More") })
        Column(Modifier.verticalScroll(rememberScrollState())) {

            SectionCard("Network mode", Icons.Default.CellTower) {
                networkModes.forEach { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = mode == value, onClick = { if (mode != value) pendingMode = value }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = mode == value, onClick = { if (mode != value) pendingMode = value })
                        Text(label)
                    }
                }
            }

            SectionCard("Security", Icons.Default.Security) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("UPnP")
                        Text("Games / apps walata auto port open karanna. Ona nathnam OFF thiyanna.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(upnp == true, { on ->
                        vm.action(if (on) "UPnP ON" else "UPnP OFF") { vm.router { setUpnp(on) }; upnp = on }
                    }, enabled = upnp != null)
                }
            }

            SectionCard("Advanced", Icons.Default.Settings) {
                ListItem(
                    headlineContent = { Text("All router settings (view)") },
                    supportingContent = { Text("APN, firewall, DHCP, VPN, TR069, logs…") },
                    leadingContent = { Icon(Icons.Default.Build, null) },
                    trailingContent = { Icon(Icons.Default.ChevronRight, null) },
                    modifier = Modifier.selectable(false, onClick = { nav.navigate("advanced") }),
                )
                ListItem(
                    headlineContent = { Text("Full web admin panel") },
                    supportingContent = { Text("Router eke original page eka - okkoma settings wenas karanna") },
                    leadingContent = { Icon(Icons.Default.Public, null) },
                    trailingContent = { Icon(Icons.Default.ChevronRight, null) },
                    modifier = Modifier.selectable(false, onClick = { nav.navigate("web") }),
                )
            }

            SectionCard("Device", Icons.Default.RestartAlt) {
                Button(onClick = { confirmReboot = true }, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                    Icon(Icons.Default.RestartAlt, null); Text("  Reboot router")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { vm.logout() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Filled.Logout, null); Text("  Logout")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    pendingMode?.let { m ->
        ConfirmDialog(
            "Network mode wenas karannada?",
            "${networkModes.first { it.first == m }.second} ta maru wenawa. Internet eka podi welawakata disconnect wenawa.",
            "Change",
            onConfirm = {
                vm.action("Network mode eka wenas kala") {
                    val r = vm.router { setNetworkMode(m) }
                    if (!r.optBoolean("success", true) && r.optString("message") != "0") error("Router eka reject kala")
                    mode = m
                }
            },
            onDismiss = { pendingMode = null },
        )
    }

    if (confirmReboot) {
        ConfirmDialog(
            "Router eka reboot karannada?",
            "Internet saha Wi-Fi winadi 1-2 kata nathi wenawa. Xray auto-start ON nam eka ayeth patan gannawa.",
            "Reboot",
            onConfirm = { vm.action("Reboot wenawa… winadi 2kin ayeth login wenna") { vm.router { reboot() } } },
            onDismiss = { confirmReboot = false },
        )
    }
}
