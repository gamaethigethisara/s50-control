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
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.EmptyState
import lk.thisara.s50control.ui.ErrorBanner
import lk.thisara.s50control.ui.GradientHeader
import lk.thisara.s50control.ui.HeaderStat
import lk.thisara.s50control.ui.IconBubble
import lk.thisara.s50control.ui.InfoRow
import lk.thisara.s50control.ui.StatTile
import lk.thisara.s50control.ui.StatusPill
import lk.thisara.s50control.ui.formatBytes
import lk.thisara.s50control.ui.theme.Amber
import lk.thisara.s50control.ui.theme.Emerald
import lk.thisara.s50control.ui.theme.Fair
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.theme.Gradients
import lk.thisara.s50control.ui.theme.Indigo
import lk.thisara.s50control.ui.theme.Poor
import lk.thisara.s50control.ui.theme.Sky
import lk.thisara.s50control.ui.theme.Teal
import lk.thisara.s50control.ui.theme.Violet
import org.json.JSONObject

@Composable
fun HomeScreen(vm: AppViewModel) {
    var signal by remember { mutableStateOf<JSONObject?>(null) }
    val sys = vm.sys
    var dev by remember { mutableStateOf<JSONObject?>(null) }
    var clients by remember { mutableStateOf<List<Client>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }

    LaunchedEffect(tick) {
        // Live values, including CPU and memory, refresh every 5 seconds.
        while (true) {
            try {
                val d = vm.router { deviceInfo() }
                dev = d
                Health.from(d).let { h -> vm.addHealthSample(h.cpuPercent, h.memPercent, HISTORY_SIZE) }
                signal = vm.router { signal() }
                clients = vm.router { clients() }
                error = null
            } catch (e: Exception) {
                error = AppViewModel.friendly(e)
            }
            delay(5_000)
        }
    }

    val connected = sys?.optString("connectStatus") == "connect"
    val s = signal

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            GradientHeader(
                title = s?.optString("network_operator")?.ifBlank { null } ?: "S50 Router",
                subtitle = dev?.optString("real_device")?.let { "$it • ${s?.optString("network_type_str") ?: ""}" }
                    ?: "Loading…",
                colors = Gradients.Home,
                actions = {
                    IconButton(onClick = { tick++ }) { Icon(Icons.Outlined.Refresh, "Refresh", tint = Color.White) }
                },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(if (connected) "Online" else if (sys == null) "Checking…" else "Offline",
                        if (connected) Good else Poor, onGradient = true)
                    Spacer(Modifier.width(10.dp))
                    SignalBars(s?.optString("signal_lvl")?.toIntOrNull() ?: 0)
                    bandLabel(s)?.let { label ->
                        Spacer(Modifier.width(10.dp))
                        BandPill(label)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HeaderStat("↓ Download", vm.speedDown?.let { speedText(it) } ?: "—", Modifier.weight(1f))
                    HeaderStat("↑ Upload", vm.speedUp?.let { speedText(it) } ?: "—", Modifier.weight(1f))
                    HeaderStat("Devices", clients.size.toString(), Modifier.weight(0.7f))
                }
            }
        }

        if (s == null && error == null) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
        error?.let { item { ErrorBanner(it) } }

        s?.let { item { SignalCard(it) } }
        sys?.let { item { InternetCard(it) } }
        dev?.let { item { HealthCard(Health.from(it), vm.cpuHistory, vm.memHistory) } }
        item { DevicesCard(clients) }
        dev?.let { item { DeviceCard(it) } }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SignalCard(s: JSONObject) {
    val rsrp = s.optString("RSRP").toIntOrNull()
    val sinr = s.optString("SINR").toIntOrNull()
    val rsrq = s.optString("RSRQ").toIntOrNull()
    AppCard("Mobile signal", Icons.Outlined.CellTower, Indigo,
        trailing = { StatusPill(quality(rsrp, sinr).first, quality(rsrp, sinr).second) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("RSRP", "${rsrp ?: "—"} dBm", Icons.Outlined.SignalCellularAlt, rsrpColor(rsrp) ?: Indigo, Modifier.weight(1f))
            StatTile("SINR", "${sinr ?: "—"} dB", Icons.Outlined.Speed, sinrColor(sinr) ?: Indigo, Modifier.weight(1f))
            StatTile("RSRQ", "${rsrq ?: "—"} dB", Icons.Outlined.SignalCellularAlt, rsrqColor(rsrq) ?: Indigo, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        MeterRow("Signal strength", rsrp, -120, -70, rsrpColor(rsrp) ?: Indigo)
        MeterRow("Signal quality", sinr, -5, 25, sinrColor(sinr) ?: Indigo)
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(6.dp))
        InfoRow("Network", s.optString("network_type_str"))
        InfoRow("Band", "B${s.optString("currentband").replace("-", " + B")}  •  ${s.optString("bandwidth")} MHz")
        InfoRow("Cell ID / PCI", "${s.optString("CELL_ID")} / ${s.optString("PCI")}")
        InfoRow("eNodeB ID", s.optString("ENODEBID"))
        InfoRow("EARFCN", s.optString("FREQ"))
        InfoRow("RSSI", "${s.optString("RSSI")} dBm")
        if (s.optString("ca_state") == "1") {
            InfoRow("Carrier aggregation", "Active • PCI ${s.optString("ca_pci")} • ${s.optString("ca_rsrp")} dBm")
        }
    }
}

@Composable
private fun InternetCard(sys: JSONObject) {
    val uptime = sys.optString("uptime").substringAfter("up ").substringBefore(",").trim()
    AppCard("Internet", Icons.Outlined.Language, Teal) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Public WAN IP", sys.optString("wanIP").ifBlank { "—" }, Icons.Outlined.Public, Teal, Modifier.weight(1.4f))
            StatTile("Uptime", uptime.ifBlank { "—" }, Icons.Outlined.Schedule, Amber, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        val rx = sys.optString("wanRxBytes").toDoubleOrNull() ?: 0.0
        val tx = sys.optString("wanTxBytes").toDoubleOrNull() ?: 0.0
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Downloaded", formatBytes(rx), Icons.Outlined.Download, Sky, Modifier.weight(1f))
            StatTile("Uploaded", formatBytes(tx), Icons.Outlined.Upload, Violet, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        InfoRow("Primary DNS", sys.optString("wanDNS"))
        InfoRow("Secondary DNS", sys.optString("wanDNS_2"))
    }
}

@Composable
private fun DevicesCard(clients: List<Client>) {
    AppCard("Connected devices", Icons.Outlined.Devices, Emerald,
        trailing = { StatusPill("${clients.size} online", Emerald) }) {
        if (clients.isEmpty()) EmptyState(Icons.Outlined.Devices, "No devices connected")
        clients.forEachIndexed { i, c ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val phone = c.name.contains("phone", true) || c.name.contains("pixel", true) ||
                    c.name.contains("android", true) || c.name.contains("galaxy", true) || c.name.contains("iphone", true)
                IconBubble(if (phone) Icons.Outlined.PhoneAndroid else Icons.Outlined.Laptop, Emerald, 40)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.name, fontWeight = FontWeight.SemiBold)
                    Text(c.ip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(c.mac.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(if (c.iface.equals("wlan", true)) "Wi-Fi" else c.iface.uppercase().ifBlank { "LAN" }, Teal)
            }
        }
    }
}

@Composable
private fun DeviceCard(d: JSONObject) {
    AppCard("Router details", Icons.Outlined.Info, Violet) {
        InfoRow("Model", d.optString("board_type"))
        InfoRow("Firmware", d.optString("real_fwversion"))
        InfoRow("Modem firmware", d.optString("module_softver"))
        InfoRow("Hardware", d.optString("hwversion"))
        InfoRow("Serial number", d.optString("device_sn"))
        InfoRow("IMEI", d.optString("module_imei"))
        InfoRow("ICCID", d.optString("ICCID"))
        InfoRow("Operating system", d.optString("system_version"))
        InfoRow("Build date", d.optString("build_date").replace("_", " "))
    }
}

@Composable
private fun MeterRow(label: String, value: Int?, min: Int, max: Int, color: Color) {
    val fraction = if (value == null) 0f else ((value - min).toFloat() / (max - min)).coerceIn(0.03f, 1f)
    Column(Modifier.padding(vertical = 4.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f))
            Text("${(fraction * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = color)
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(color.copy(alpha = 0.15f))) {
            Box(Modifier.fillMaxWidth(fraction).height(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
        }
    }
}

/**
 * Serving band(s) from the signal reply: "currentband" is "3" or "3-8" (primary-secondary).
 * With carrier aggregation active (ca_state = 1) every aggregated band is shown with "CA".
 */
private fun bandLabel(s: JSONObject?): String? {
    if (s == null) return null
    val bands = s.optString("currentband").split("-", ",", "+").mapNotNull { it.trim().toIntOrNull() }.distinct()
    if (bands.isEmpty()) return null
    val ca = s.optString("ca_state") == "1"
    return if (ca && bands.size > 1) bands.joinToString(" + ") { "B$it" } + " · CA"
    else if (ca) "B${bands.first()} · CA" else "B${bands.first()}"
}

@Composable
private fun BandPill(label: String) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.2f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.CellTower, null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun SignalBars(level: Int) {
    Row(verticalAlignment = Alignment.Bottom) {
        for (i in 1..5) {
            Box(
                Modifier.padding(horizontal = 1.5.dp).width(5.dp).height((6 + i * 4).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i <= level) Color.White else Color.White.copy(alpha = 0.3f))
            )
        }
    }
}

private fun quality(rsrp: Int?, sinr: Int?): Pair<String, Color> {
    if (rsrp == null) return "Unknown" to Fair
    return when {
        rsrp >= -85 && (sinr ?: 0) >= 13 -> "Excellent" to Good
        rsrp >= -95 && (sinr ?: 0) >= 5 -> "Good" to Good
        rsrp >= -105 -> "Fair" to Fair
        else -> "Weak" to Poor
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

private fun rsrqColor(v: Int?) = when {
    v == null -> null
    v >= -10 -> Good
    v >= -15 -> Fair
    else -> Poor
}

