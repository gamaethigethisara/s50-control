package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NetworkCell
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import lk.thisara.s50control.data.Client
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.InfoRow
import lk.thisara.s50control.ui.SectionCard
import lk.thisara.s50control.ui.formatBytes
import lk.thisara.s50control.ui.theme.Fair
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.theme.Poor
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: AppViewModel) {
    var signal by remember { mutableStateOf<JSONObject?>(null) }
    var sys by remember { mutableStateOf<JSONObject?>(null) }
    var dev by remember { mutableStateOf<JSONObject?>(null) }
    var clients by remember { mutableStateOf<List<Client>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }

    LaunchedEffect(tick) {
        // Device info eka ekaparai; signal saha clients har 5 secondsakata.
        if (dev == null) runCatching { vm.router { deviceInfo() } }.onSuccess { dev = it }
        while (true) {
            try {
                signal = vm.router { signal() }
                sys = vm.router { sysInfo() }
                clients = vm.router { clients() }
                error = null
            } catch (e: Exception) {
                error = AppViewModel.friendly(e)
            }
            delay(5_000)
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Dashboard") },
            actions = { IconButton(onClick = { tick++ }) { Icon(Icons.Default.Refresh, "Refresh") } },
        )
        if (signal == null && error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxSize()) {
            error?.let { item { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) } }
            signal?.let { s -> item { SignalCard(s) } }
            sys?.let { s -> item { InternetCard(s, signal) } }
            item {
                SectionCard("Connected devices (${clients.size})", Icons.Default.Devices) {
                    if (clients.isEmpty()) Text("Devices naha", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    clients.forEach { c ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PhoneAndroid, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.name, fontWeight = FontWeight.Medium)
                                Text("${c.ip}  •  ${c.mac.uppercase()}", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(c.iface.uppercase(), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            dev?.let { d ->
                item {
                    SectionCard("Device", Icons.Default.Info) {
                        InfoRow("Model", d.optString("board_type"))
                        InfoRow("Firmware", d.optString("real_fwversion"))
                        InfoRow("Modem firmware", d.optString("module_softver"))
                        InfoRow("Hardware", d.optString("hwversion"))
                        InfoRow("Serial", d.optString("device_sn"))
                        InfoRow("IMEI", d.optString("module_imei"))
                        InfoRow("ICCID", d.optString("ICCID"))
                        InfoRow("Linux", d.optString("system_version"))
                        InfoRow("Free memory", d.optString("memoryFree"))
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SignalCard(s: JSONObject) {
    val rsrp = s.optString("RSRP").toIntOrNull()
    val sinr = s.optString("SINR").toIntOrNull()
    val lvl = s.optString("signal_lvl").toIntOrNull() ?: 0
    SectionCard("Mobile network", Icons.Default.NetworkCell) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SignalBars(lvl)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(s.optString("network_operator").ifBlank { "No operator" },
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${s.optString("network_type_str")}  •  Band ${s.optString("currentband")}  •  ${s.optString("bandwidth")} MHz",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Metric("RSRP", "${rsrp ?: "-"} dBm", rsrpColor(rsrp))
            Metric("SINR", "${sinr ?: "-"} dB", sinrColor(sinr))
            Metric("RSRQ", "${s.optString("RSRQ")} dB", null)
            Metric("RSSI", "${s.optString("RSSI")} dBm", null)
        }
        Spacer(Modifier.height(10.dp))
        InfoRow("Cell ID / PCI", "${s.optString("CELL_ID")} / ${s.optString("PCI")}")
        InfoRow("eNodeB", s.optString("ENODEBID"))
        InfoRow("EARFCN", s.optString("FREQ"))
        if (s.optString("ca_state") == "1") {
            InfoRow("Carrier Aggregation", "ON  (PCI ${s.optString("ca_pci")}, RSRP ${s.optString("ca_rsrp")})")
        }
    }
}

@Composable
private fun InternetCard(sys: JSONObject, signal: JSONObject?) {
    val rx = sys.optString("wanRxBytes").toDoubleOrNull() ?: 0.0
    val tx = sys.optString("wanTxBytes").toDoubleOrNull() ?: 0.0
    SectionCard("Internet", Icons.Default.Language) {
        InfoRow("Status", if (sys.optString("connectStatus") == "connect") "Connected ✅" else "Disconnected ❌")
        InfoRow("WAN IP", sys.optString("wanIP"))
        InfoRow("DNS", listOf(sys.optString("wanDNS"), sys.optString("wanDNS_2")).filter { it.isNotBlank() }.joinToString(", "))
        InfoRow("Uptime", sys.optString("uptime").substringAfter("up ").substringBefore(",").trim())
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.DataUsage, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("⬇ ${formatBytes(rx)}    ⬆ ${formatBytes(tx)}", fontWeight = FontWeight.Medium)
        }
        signal?.optString("max_dl_qam")?.takeIf { it.isNotBlank() }?.let {
            Text("Modulation: DL $it / UL ${signal.optString("max_ul_qam")}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Metric(label: String, value: String, color: Color?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, color = color ?: MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SignalBars(level: Int) {
    Row(verticalAlignment = Alignment.Bottom) {
        for (i in 1..5) {
            Box(
                Modifier.padding(horizontal = 2.dp).width(7.dp).height((8 + i * 7).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i <= level) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            )
        }
    }
}

private fun rsrpColor(v: Int?) = when {
    v == null -> null
    v >= -85 -> Good
    v >= -105 -> Fair
    else -> Poor
}

private fun sinrColor(v: Int?) = when {
    v == null -> null
    v >= 13 -> Good
    v >= 0 -> Fair
    else -> Poor
}
