package lk.thisara.s50control.ui.screens

import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import lk.thisara.s50control.data.SpeedLimiter
import lk.thisara.s50control.ui.theme.Rose
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.data.DeviceBlocker
import lk.thisara.s50control.data.WifiBlocker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material.icons.outlined.Block
import lk.thisara.s50control.ads.AdBanner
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
import androidx.compose.material.icons.outlined.Tune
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lk.thisara.s50control.data.Client
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.rememberAppVisible
import lk.thisara.s50control.ui.EmptyState
import lk.thisara.s50control.ui.ErrorBanner
import lk.thisara.s50control.ui.GradientHeader
import lk.thisara.s50control.ui.HeaderStat
import lk.thisara.s50control.ui.IconBubble
import lk.thisara.s50control.ui.InfoRow
import lk.thisara.s50control.ui.StatTile
import lk.thisara.s50control.ui.StatusPill
import lk.thisara.s50control.ui.routerMb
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
    var signal by vm::homeSignal
    val sys = vm.sys
    var dev by vm::homeDev
    var clients by vm::homeClients
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var blockState by vm::homeBlock
    var askBlock by remember { mutableStateOf<Client?>(null) }
    var limits by vm::homeLimits
    var limitFor by remember { mutableStateOf<Client?>(null) }
    var busyMac by remember { mutableStateOf<String?>(null) }
    var rulesFor by remember { mutableStateOf<Client?>(null) }
    var ruleMacs by vm::homeRuleMacs
    val context = LocalContext.current
    val myIp = remember(clients) { myWifiIp(context) }

    val visible = rememberAppVisible()
    LaunchedEffect(tick, visible) {
        if (!visible) return@LaunchedEffect
        // Signal and devices every 5 s, router health every 15 s. Every request runs at the same
        // time and each part of the screen updates as soon as its own answer arrives, so one slow
        // reply (the block list, speed limits) never holds back the rest.
        var round = 0
        val screen = this
        var extras: kotlinx.coroutines.Job? = null
        while (true) {
            val r = round
            try {
                coroutineScope {
                    launch {
                        runCatching { vm.router { signal() } }
                            .onSuccess { signal = it; error = null }
                            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; error = AppViewModel.friendly(it) }
                    }
                    if (dev == null || r % 3 == 0) launch { runCatching { vm.router { deviceInfo() } }.onSuccess { dev = it } }
                    launch { runCatching { vm.router { clients() } }.onSuccess { clients = it } }
                }
                // Block list, speed limits and rule tags change rarely: read them every 15 s (tags every
                // minute) in the background, so they never slow down the signal and device updates.
                if (r % 3 == 0 && extras?.isActive != true) extras = screen.launch {
                    launch { runCatching { vm.router { vm.deviceBlocker.state() } }.onSuccess { blockState = it } }
                    val now = clients
                    // Speed limits follow each device's MAC: move them to its current IP if it changed.
                    launch { runCatching { vm.router { vm.speedLimiter.sync(now) } }.onSuccess { limits = it } }
                    if (r % 12 == 0) launch { runCatching { vm.router { vm.deviceRules.macsWithRules() } }.onSuccess { ruleMacs = it } }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = AppViewModel.friendly(e)
            }
            round++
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
                    // Only shown when there's a problem; nothing is shown while online.
                    if (sys != null && !connected) {
                        StatusPill("Offline", Poor, onGradient = true)
                        Spacer(Modifier.width(10.dp))
                    }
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
        sys?.let { item { InternetCard(it, s) } }
        item { AdBanner(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
        dev?.let { item { HealthCard(Health.from(it)) } }
        item {
            DevicesCard(
                clients = clients,
                blocked = blockState?.blocked.orEmpty(),
                myIp = myIp,
                busyMac = busyMac,
                limits = limits,
                ruleMacs = ruleMacs,
                onLimit = { limitFor = it },
                onRules = { rulesFor = it },
                onBlock = { askBlock = it },
                onUnblock = { b ->
                    busyMac = b.mac
                    vm.action("${b.name.ifBlank { "Device" }} unblocked") {
                        try {
                            vm.router { vm.deviceBlocker.unblock(b) }
                            blockState = vm.router { vm.deviceBlocker.state() }
                        } finally { busyMac = null }
                    }
                },
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    limitFor?.let { c ->
        val current = limits.firstOrNull { it.enabled && WifiBlocker.normalize(it.mac) == WifiBlocker.normalize(c.mac) }
        SpeedLimitDialog(
            client = c,
            currentKBps = current?.kBps,
            onSave = { kBps ->
                limitFor = null
                busyMac = c.mac
                vm.action("${c.name} limited to ${formatMbps(SpeedLimiter.kBpsToMbps(kBps))}") {
                    try {
                        vm.router { vm.speedLimiter.set(c.mac, c.ip, c.name, kBps) }
                        limits = vm.router { vm.speedLimiter.limits() }
                    } finally { busyMac = null }
                }
            },
            onRemove = {
                limitFor = null
                busyMac = c.mac
                vm.action("Speed limit removed") {
                    try {
                        vm.router { vm.speedLimiter.remove(c.mac) }
                        limits = vm.router { vm.speedLimiter.limits() }
                    } finally { busyMac = null }
                }
            },
            onDismiss = { limitFor = null },
        )
    }

    rulesFor?.let { c ->
        DeviceRulesDialog(
            vm = vm,
            client = c,
            onChanged = {
                vm.action { ruleMacs = vm.router { vm.deviceRules.macsWithRules() } }
            },
            onDismiss = { rulesFor = null },
        )
    }

    askBlock?.let { c ->
        ConfirmDialog(
            title = "Block ${c.name}?",
            text = "It stays connected but can't use the internet until you unblock it. " +
                "Other devices aren't affected.",
            confirm = "Block",
            destructive = true,
            onConfirm = {
                askBlock = null
                busyMac = c.mac
                vm.action("${c.name} blocked") {
                    try {
                        vm.router { vm.deviceBlocker.block(c.mac, c.name) }
                        blockState = vm.router { vm.deviceBlocker.state() }
                    } finally { busyMac = null }
                }
            },
            onDismiss = { askBlock = null },
        )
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
    }
}

@Composable
private fun InternetCard(sys: JSONObject, signal: JSONObject?) {
    // Same counter the router's web page shows as "this startup" traffic (MB).
    val dlMb = signal?.optString("flow_dl")?.toDoubleOrNull()
    val ulMb = signal?.optString("flow_ul")?.toDoubleOrNull()
    AppCard("Data used", Icons.Outlined.Language, Teal) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Downloaded", routerMb(dlMb), Icons.Outlined.Download, Sky, Modifier.weight(1f))
            StatTile("Uploaded", routerMb(ulMb), Icons.Outlined.Upload, Violet, Modifier.weight(1f))
        }
    }
}

@Composable
private fun DevicesCard(
    clients: List<Client>,
    blocked: List<DeviceBlocker.Entry>,
    myIp: String?,
    busyMac: String?,
    limits: List<SpeedLimiter.Limit>,
    ruleMacs: Set<String>,
    onLimit: (Client) -> Unit,
    onRules: (Client) -> Unit,
    onBlock: (Client) -> Unit,
    onUnblock: (DeviceBlocker.Entry) -> Unit,
) {
    fun same(a: String, b: String) = WifiBlocker.normalize(a) == WifiBlocker.normalize(b)
    // This phone first, then by name; blocked devices last.
    val sorted = clients.sortedWith(compareBy<Client>(
        { c -> blocked.any { same(it.mac, c.mac) } },
        { c -> !(myIp != null && c.ip == myIp) },
        { c -> c.name.lowercase() },
    ))
    val offline = blocked.filter { b -> clients.none { same(it.mac, b.mac) } }

    AppCard("Connected devices", Icons.Outlined.Devices, Emerald,
        trailing = { StatusPill("${clients.size} online", Emerald) }) {
        if (clients.isEmpty()) EmptyState(Icons.Outlined.Devices, "No devices connected")
        sorted.forEachIndexed { i, c ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            val isMe = myIp != null && c.ip == myIp
            val block = blocked.firstOrNull { same(it.mac, c.mac) }
            val limit = limits.firstOrNull { it.enabled && same(it.mac, c.mac) }
            DeviceRow(
                name = c.name,
                detail = "${c.ip} · ${if (c.iface.startsWith("wlan", true)) "Wi-Fi" else c.iface.uppercase().ifBlank { "LAN" }}",
                icon = when {
                    block != null -> Icons.Outlined.Block
                    c.name.contains("phone", true) || c.name.contains("pixel", true) || c.name.contains("android", true) ||
                        c.name.contains("galaxy", true) || c.name.contains("iphone", true) -> Icons.Outlined.PhoneAndroid
                    else -> Icons.Outlined.Laptop
                },
                color = if (block != null) Rose else Emerald,
                tags = buildList {
                    if (isMe) add("This phone" to Indigo)
                    if (block != null) add("No internet" to Rose)
                    else if (limit != null) add("Max ${formatMbps(SpeedLimiter.kBpsToMbps(limit.kBps))}" to Amber)
                    if (block == null && ruleMacs.any { same(it, c.mac) }) add("Rules" to Violet)
                },
                busy = busyMac != null && same(busyMac, c.mac),
            ) {
                if (block != null) {
                    UnblockButton(enabled = busyMac == null) { onUnblock(block) }
                } else {
                    ActionIcon(Icons.Outlined.Tune, "Schedule, websites, fixed IP", Violet, enabled = busyMac == null) { onRules(c) }
                    Spacer(Modifier.width(8.dp))
                    ActionIcon(Icons.Outlined.Speed, "Speed limit", Amber, enabled = busyMac == null) { onLimit(c) }
                    if (!isMe) {
                        Spacer(Modifier.width(8.dp))
                        ActionIcon(Icons.Outlined.Block, "Block", Rose, enabled = busyMac == null) { onBlock(c) }
                    }
                }
            }
        }

        if (offline.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("BLOCKED · NOT CONNECTED", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            offline.forEach { b ->
                DeviceRow(
                    name = b.name.ifBlank { "Blocked device" },
                    detail = b.mac + if (b.viaWifi) " · blocked from Wi-Fi" else "",
                    icon = Icons.Outlined.Block,
                    color = Rose,
                    tags = emptyList(),
                    busy = busyMac != null && same(busyMac, b.mac),
                ) { UnblockButton(enabled = busyMac == null) { onUnblock(b) } }
            }
        }
    }
}

/** One device: icon, name with small status tags, one detail line, and its action buttons. */
@Composable
private fun DeviceRow(
    name: String,
    detail: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    tags: List<Pair<String, Color>>,
    busy: Boolean,
    actions: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBubble(icon, color, 42)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            if (tags.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { tags.forEach { (t, c) -> SmallTag(t, c) } }
            }
        }
        Spacer(Modifier.width(8.dp))
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        else Row(verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

@Composable
private fun SmallTag(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Square tinted icon button used for a device's actions. */
@Composable
private fun ActionIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, color: Color,
                       enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = color.copy(alpha = 0.12f), contentColor = color),
        modifier = Modifier.size(40.dp),
    ) { Icon(icon, label, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun UnblockButton(enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 14.dp),
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = Good.copy(alpha = 0.14f), contentColor = Good),
        modifier = Modifier.height(40.dp),
    ) { Text("Unblock", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
}

/** This phone's IPv4 address on Wi-Fi, to stop it from blocking itself. */
private fun myWifiIp(context: android.content.Context): String? {
    val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return null
    @Suppress("DEPRECATION")
    val net = cm.allNetworks.firstOrNull {
        cm.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
    } ?: return null
    return cm.getLinkProperties(net)?.linkAddresses
        ?.map { it.address }?.firstOrNull { it is java.net.Inet4Address }?.hostAddress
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

