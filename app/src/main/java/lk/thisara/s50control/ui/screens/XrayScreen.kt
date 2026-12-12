package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.NetworkPing
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import lk.thisara.s50control.data.XrayApi
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.EmptyState
import lk.thisara.s50control.ui.ErrorBanner
import lk.thisara.s50control.ui.GradientHeader
import lk.thisara.s50control.ui.HeaderStat
import lk.thisara.s50control.ui.IconBubble
import lk.thisara.s50control.ui.InfoRow
import lk.thisara.s50control.ui.SettingRow
import lk.thisara.s50control.ui.StatTile
import lk.thisara.s50control.ui.StatusPill
import lk.thisara.s50control.ui.theme.Amber
import lk.thisara.s50control.ui.theme.Emerald
import lk.thisara.s50control.ui.theme.Fuchsia
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.theme.Gradients
import lk.thisara.s50control.ui.theme.Poor
import lk.thisara.s50control.ui.theme.Rose
import lk.thisara.s50control.ui.theme.Sky
import lk.thisara.s50control.ui.theme.Violet

@Composable
fun XrayScreen(vm: AppViewModel) {
    var status by remember { mutableStateOf<XrayApi.Status?>(null) }
    var profiles by remember { mutableStateOf<List<XrayApi.Profile>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var ping by remember { mutableStateOf("—") }
    var ip by remember { mutableStateOf("—") }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<XrayApi.Profile?>(null) }
    var log by remember { mutableStateOf("") }

    LaunchedEffect(refresh) {
        runCatching { profiles = vm.xray.profiles() }
        while (true) {
            try { status = vm.xray.status(); error = null }
            catch (e: Exception) { error = "Can't reach the Xray panel. " + AppViewModel.friendly(e) }
            delay(4_000)
        }
    }

    fun run(done: String, block: suspend () -> String) {
        busy = true
        vm.action {
            try {
                log = block().take(400)
                vm.toast = done
                status = runCatching { vm.xray.status() }.getOrNull() ?: status
                profiles = runCatching { vm.xray.profiles() }.getOrDefault(profiles)
            } finally { busy = false }
        }
    }

    val s = status
    val connected = s?.connected == true

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        GradientHeader(
            title = "VPN (Xray)",
            subtitle = if (s == null) "Checking status…" else if (connected) "Traffic is routed through your server" else "VPN tunnel is not running",
            colors = Gradients.Xray,
        ) {
            StatusPill(if (connected) "Connected" else if (s == null) "Checking…" else "Disconnected",
                if (connected) Good else Poor, onGradient = true)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeaderStat("Protocol", s?.protocol?.uppercase()?.takeIf { it != "-" } ?: "—", Modifier.weight(1f))
                HeaderStat("Transport", s?.network?.uppercase()?.takeIf { it != "-" } ?: "—", Modifier.weight(1f))
                HeaderStat("Uptime", if (s?.xray == "running") s.runtime else "—", Modifier.weight(1f))
            }
        }

        error?.let { ErrorBanner(it) }

        AppCard("Controls", Icons.Outlined.Bolt, Violet) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { run("VPN started") { vm.xray.start() } }, enabled = !busy && !connected,
                    modifier = Modifier.weight(1f).height(48.dp), shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald)) {
                    Icon(Icons.Outlined.PlayArrow, null, Modifier.size(20.dp)); Spacer(Modifier.width(4.dp)); Text("Start")
                }
                Button(onClick = { run("VPN stopped") { vm.xray.stop() } }, enabled = !busy && s?.xray == "running",
                    modifier = Modifier.weight(1f).height(48.dp), shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = Rose)) {
                    Icon(Icons.Outlined.Stop, null, Modifier.size(20.dp)); Spacer(Modifier.width(4.dp)); Text("Stop")
                }
                Button(onClick = { run("VPN restarted") { vm.xray.restart() } }, enabled = !busy,
                    modifier = Modifier.weight(1f).height(48.dp), shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = Violet)) {
                    Icon(Icons.Outlined.RestartAlt, null, Modifier.size(20.dp)); Spacer(Modifier.width(4.dp)); Text("Restart")
                }
            }
            Spacer(Modifier.height(8.dp))
            SettingRow(Icons.Outlined.Bolt, Amber, "Start on boot", "Connect automatically when the router restarts",
                trailing = {
                    Switch(s?.autostart == true,
                        { on -> run(if (on) "Start on boot enabled" else "Start on boot disabled") { vm.xray.setAutostart(on) } },
                        enabled = s != null && !busy, colors = SwitchDefaults.colors(checkedTrackColor = Violet))
                })
        }

        AppCard("Connection test", Icons.Outlined.NetworkPing, Sky) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Latency", ping, Icons.Outlined.NetworkPing, Sky, Modifier.weight(1f))
                StatTile("Public IP", ip, Icons.Outlined.Public, Fuchsia, Modifier.weight(1.4f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.action { ping = "…"; ping = vm.xray.ping() } },
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.weight(1f)) { Text("Test latency") }
                OutlinedButton(onClick = { vm.action { ip = "…"; ip = vm.xray.publicIp() } },
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.weight(1f)) { Text("Check IP") }
            }
        }

        AppCard("Tunnel status", Icons.Outlined.Shield, Fuchsia) {
            InfoRow("Xray core", pretty(s?.xray))
            InfoRow("tun2socks", pretty(s?.tun2socks))
            InfoRow("tun0 interface", pretty(s?.tun0))
            InfoRow("Server", s?.server?.takeIf { it != "-" } ?: "—")
        }

        AppCard("Server profiles", Icons.Outlined.Storage, Violet,
            trailing = { StatusPill("${profiles.size} saved", Violet) }) {
            if (profiles.isEmpty()) EmptyState(Icons.Outlined.Dns, "No saved servers yet")
            profiles.forEachIndexed { i, p ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBubble(if (p.active) Icons.Outlined.CheckCircle else Icons.Outlined.Dns, if (p.active) Good else Violet, 38)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontWeight = FontWeight.SemiBold)
                        Text(if (p.active) "In use" else "Saved", style = MaterialTheme.typography.bodySmall,
                            color = if (p.active) Good else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!p.active) {
                        OutlinedButton(onClick = { run("Switched to ${p.name}") { vm.xray.selectProfile(p.id) } },
                            enabled = !busy, shape = MaterialTheme.shapes.medium) { Text("Use") }
                    }
                    IconButton(onClick = { deleteTarget = p }, enabled = !busy) {
                        Icon(Icons.Outlined.Delete, "Delete profile", tint = Rose)
                    }
                }
            }
        }

        AddProfileCard(busy) { name, link -> run("Server added and applied") { vm.xray.apply(name, link) } }

        if (log.isNotBlank()) {
            AppCard("Last response", Icons.Outlined.Terminal, MaterialTheme.colorScheme.onSurfaceVariant) {
                Text(log, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    deleteTarget?.let { p ->
        ConfirmDialog("Delete \"${p.name}\"?", "This server profile will be removed from the router.", "Delete",
            icon = Icons.Outlined.Delete, destructive = true,
            onConfirm = { run("Profile deleted") { vm.xray.deleteProfile(p.id) } },
            onDismiss = { deleteTarget = null })
    }
}

@Composable
private fun AddProfileCard(busy: Boolean, onApply: (String, String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    var name by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    val trimmed = link.trim()
    val linkOk = trimmed.startsWith("vmess://") || trimmed.startsWith("vless://")

    AppCard("Add a server", Icons.Outlined.AddLink, Emerald) {
        OutlinedTextField(name, { name = it }, label = { Text("Profile name") }, singleLine = true,
            leadingIcon = { Icon(Icons.Outlined.Label, null) },
            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            link, { link = it }, label = { Text("vmess:// or vless:// link") },
            isError = link.isNotBlank() && !linkOk,
            supportingText = { if (link.isNotBlank() && !linkOk) Text("The link must start with vmess:// or vless://") },
            maxLines = 4,
            trailingIcon = {
                IconButton(onClick = { clipboard.getText()?.text?.let { link = it.trim() } }) {
                    Icon(Icons.Outlined.ContentPaste, "Paste from clipboard")
                }
            },
            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { onApply(name.trim(), trimmed); name = ""; link = "" },
            enabled = !busy && name.isNotBlank() && linkOk,
            colors = ButtonDefaults.buttonColors(containerColor = Emerald),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) { Text("Add and connect", fontWeight = FontWeight.SemiBold) }
    }
}

private fun pretty(v: String?): String = when (v) {
    null, "", "-" -> "—"
    "running" -> "Running"
    "up" -> "Up"
    "down" -> "Down"
    "stopped" -> "Stopped"
    else -> v.replaceFirstChar { it.uppercase() }
}

