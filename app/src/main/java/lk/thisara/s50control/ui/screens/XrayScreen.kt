package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Lock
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
import lk.thisara.s50control.ui.ActionButton
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.rememberAppVisible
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
    var status by vm::xrayStatus
    var profiles by vm::xrayProfiles
    var plugin by vm::xrayPlugin
    var error by remember { mutableStateOf<String?>(null) }
    var ping by remember { mutableStateOf("—") }
    var ip by remember { mutableStateOf("—") }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<XrayApi.Profile?>(null) }
    var log by remember { mutableStateOf("") }
    var needPin by remember { mutableStateOf(false) }
    var verifyAsk by remember { mutableStateOf<Triple<String, String, XrayApi.NeedsVerification>?>(null) }

    val visible = rememberAppVisible()
    LaunchedEffect(refresh, visible, needPin) {
        if (!visible || needPin) return@LaunchedEffect
        // The panel's status check runs several commands on the router, so it is asked for only
        // every 15 s (30 s after an error), never while an action is running, and the profile
        // list only once here and after changes. Ping and public IP run only when tapped.
        // Status first, so the screen shows the tunnel state at once; the profile list and the plugin
        // version (which may ask the internet for the newest version) load after it in the background.
        val screen = this
        var first = true
        while (true) {
            var wait = 15_000L
            if (!busy) {
                try {
                    status = vm.xray.status(); error = null
                    if (first) {
                        first = false
                        screen.launch {
                            profiles = runCatching { vm.xray.profiles() }.getOrDefault(profiles)
                            if (plugin == null) plugin = runCatching { vm.xray.pluginVersion() }.getOrNull()
                        }
                    }
                } catch (e: XrayApi.PinRequired) {
                    needPin = true; error = null; return@LaunchedEffect
                } catch (e: XrayApi.PinLocked) {
                    error = e.message; wait = (e.seconds.coerceAtLeast(30) * 1000L)
                } catch (e: Exception) {
                    error = "Can't reach the Xray panel. " + AppViewModel.friendly(e); wait = 30_000L
                }
            }
            delay(wait)
        }
    }

    // Starting or switching the tunnel takes the router a few seconds, so look again soon after an
    // action instead of waiting for the next 15-second check.
    suspend fun followUp() {
        repeat(3) {
            delay(3_000)
            if (busy || needPin) return
            status = runCatching { vm.xray.status() }.getOrNull() ?: status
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
            } catch (e: XrayApi.PinRequired) {
                needPin = true
            } finally { busy = false }
            followUp()
        }
    }

    fun applyServer(name: String, link: String, verify: String? = null) {
        busy = true
        vm.action {
            try {
                log = vm.xray.apply(name, link, verify).take(400)
                vm.toast = "Server added and connected"
                status = runCatching { vm.xray.status() }.getOrNull() ?: status
                profiles = runCatching { vm.xray.profiles() }.getOrDefault(profiles)
            } catch (e: XrayApi.NeedsVerification) {
                verifyAsk = Triple(name, link, e)
            } catch (e: XrayApi.PinRequired) {
                needPin = true
            } finally { busy = false }
            followUp()
        }
    }

    val s = status
    val connected = s?.connected == true

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        GradientHeader(
            title = "Xray (router plugin)",
            subtitle = if (s == null) "Checking status…" else if (connected) "The router sends traffic through your server" else "The router's Xray tunnel is off",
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

        if (needPin) {
            PinCard(vm) { needPin = false; profiles = emptyList(); refresh++ }
        } else {

        AppCard("Controls", Icons.Outlined.Bolt, Violet) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("Start", Icons.Outlined.PlayArrow, Emerald,
                    onClick = { run("Xray started") { vm.xray.start() } },
                    enabled = !busy && !connected, modifier = Modifier.weight(1f))
                ActionButton("Stop", Icons.Outlined.Stop, Rose,
                    onClick = { run("Xray stopped") { vm.xray.stop() } },
                    enabled = !busy && s?.xray == "running", modifier = Modifier.weight(1f))
                ActionButton("Restart", Icons.Outlined.RestartAlt, Violet,
                    onClick = { run("Xray restarted") { vm.xray.restart() } },
                    enabled = !busy, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            SettingRow(Icons.Outlined.Bolt, Amber, "Start on boot", "Connect automatically when the router restarts",
                trailing = {
                    Switch(s?.autostart == true,
                        { on -> run(if (on) "Start on boot enabled" else "Start on boot disabled") { vm.xray.setAutostart(on) } },
                        enabled = s != null && !busy, colors = SwitchDefaults.colors(checkedTrackColor = Violet))
                })
            if (s?.udp != null) {
                SettingRow(Icons.Outlined.SportsEsports, Sky, "UDP through the tunnel",
                    "Games, calls and QUIC also go through the server",
                    trailing = {
                        Switch(s.udp,
                            { on -> run(if (on) "UDP routing on" else "UDP routing off") { vm.xray.setUdp(on) } },
                            enabled = !busy, colors = SwitchDefaults.colors(checkedTrackColor = Violet))
                    })
            }
        }

        AppCard("Connection test", Icons.Outlined.NetworkPing, Sky) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Latency", ping, Icons.Outlined.NetworkPing, Sky, Modifier.weight(1f))
                StatTile("Public IP", ip, Icons.Outlined.Public, Fuchsia, Modifier.weight(1.4f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("Ping", Icons.Outlined.NetworkPing, Sky,
                    onClick = { vm.action { ping = "…"; ping = vm.xray.ping() } }, modifier = Modifier.weight(1f))
                ActionButton("Check IP", Icons.Outlined.Public, Fuchsia,
                    onClick = { vm.action { ip = "…"; ip = vm.xray.publicIp() } }, modifier = Modifier.weight(1f))
            }
        }

        AppCard("Tunnel status", Icons.Outlined.Shield, Fuchsia) {
            InfoRow("Xray core", pretty(s?.xray))
            InfoRow("tun2socks", pretty(s?.tun2socks))
            InfoRow("tun0 interface", pretty(s?.tun0))
            InfoRow("Server", s?.server?.takeIf { it != "-" } ?: "—")
            plugin?.let { p ->
                InfoRow("Plugin version", p.current + if (p.updateAvailable) " · ${p.latest} available" else "")
                if (p.updateAvailable) Text("Update the plugin from the router's Xray panel (Web panel in Settings).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
                        if (p.detail.isNotBlank()) Text(p.detail, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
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

        AddProfileCard(busy) { name, link -> applyServer(name, link) }

        if (log.isNotBlank()) {
            AppCard("Last response", Icons.Outlined.Terminal, MaterialTheme.colorScheme.onSurfaceVariant) {
                Text(log, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
        }
        }
        Spacer(Modifier.height(16.dp))
    }

    verifyAsk?.let { (name, link, ask) ->
        AlertDialog(
            onDismissRequest = { verifyAsk = null },
            title = { Text("Verify the server by") },
            text = {
                Column {
                    Text("The router can check this server's certificate against either name. Choose the one your provider gave you.",
                        style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    if (ask.sni.isNotBlank() && ask.sni != ask.address) {
                        OutlinedButton(onClick = { verifyAsk = null; applyServer(name, link, "sni") },
                            modifier = Modifier.fillMaxWidth()) { Text("SNI: ${ask.sni}", maxLines = 1) }
                        Spacer(Modifier.height(8.dp))
                    }
                    OutlinedButton(onClick = { verifyAsk = null; applyServer(name, link, "address") },
                        modifier = Modifier.fillMaxWidth()) { Text("Address: ${ask.address}", maxLines = 1) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { verifyAsk = null }) { Text("Cancel") } },
        )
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
    val linkOk = trimmed.startsWith("vmess://") || trimmed.startsWith("vless://") || trimmed.startsWith("trojan://")

    AppCard("Add a server", Icons.Outlined.AddLink, Emerald) {
        OutlinedTextField(name, { name = it }, label = { Text("Profile name") }, singleLine = true,
            leadingIcon = { Icon(Icons.Outlined.Label, null) },
            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            link, { link = it }, label = { Text("vmess://, vless:// or trojan:// link") },
            isError = link.isNotBlank() && !linkOk,
            supportingText = { if (link.isNotBlank() && !linkOk) Text("The link must start with vmess://, vless:// or trojan://") },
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

/** Unlock card for the panel's 5-digit passcode (new Router Killer X panel). */
@Composable
private fun PinCard(vm: AppViewModel, onUnlocked: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var rememberPin by remember { mutableStateOf(true) }
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AppCard("Xray panel is locked", Icons.Outlined.Lock, Violet) {
        Text("The router's Xray panel now asks for its 5-digit passcode. Enter the passcode you set in the panel.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = { v -> pin = v.filter { it.isDigit() }.take(5); message = null },
            label = { Text("Passcode") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            isError = message != null,
            supportingText = { message?.let { Text(it) } },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(rememberPin, { rememberPin = it })
            Text("Remember on this phone", style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                working = true
                scope.launch {
                    try { vm.unlockXray(pin, rememberPin); onUnlocked() }
                    catch (e: Exception) { message = AppViewModel.friendly(e) }
                    finally { working = false }
                }
            },
            enabled = pin.length == 5 && !working,
            colors = ButtonDefaults.buttonColors(containerColor = Violet),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) { Text(if (working) "Unlocking…" else "Unlock", fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(6.dp))
        Text("Forgot it? The panel's passcode can only be reset from the router itself.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

