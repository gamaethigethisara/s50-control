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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import lk.thisara.s50control.data.XrayApi
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.InfoRow
import lk.thisara.s50control.ui.SectionCard
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.theme.Poor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XrayScreen(vm: AppViewModel) {
    var status by remember { mutableStateOf<XrayApi.Status?>(null) }
    var profiles by remember { mutableStateOf<List<XrayApi.Profile>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var ping by remember { mutableStateOf("-") }
    var ip by remember { mutableStateOf("-") }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<XrayApi.Profile?>(null) }
    var log by remember { mutableStateOf("") }

    LaunchedEffect(refresh) {
        runCatching { profiles = vm.xray.profiles() }
        while (true) {
            try { status = vm.xray.status(); error = null }
            catch (e: Exception) { error = "Xray panel ekata connect wenna ba: " + AppViewModel.friendly(e) }
            delay(4_000)
        }
    }

    fun run(label: String, block: suspend () -> String) {
        busy = true
        vm.action {
            try {
                log = block().take(400)
                vm.toast = label
                status = runCatching { vm.xray.status() }.getOrNull() ?: status
                profiles = runCatching { vm.xray.profiles() }.getOrDefault(profiles)
            } finally { busy = false }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Xray / V2Ray") })
        Column(Modifier.verticalScroll(rememberScrollState())) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }

            val s = status
            SectionCard("Status", Icons.Default.VpnLock) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(if (s?.connected == true) Good else Poor))
                    Spacer(Modifier.width(10.dp))
                    Text(if (s?.connected == true) "Connected" else "Disconnected",
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                InfoRow("Xray", s?.xray ?: "-")
                InfoRow("tun2socks", s?.tun2socks ?: "-")
                InfoRow("tun0", s?.tun0 ?: "-")
                InfoRow("Protocol", s?.protocol ?: "-")
                InfoRow("Network", s?.network?.uppercase() ?: "-")
                InfoRow("Server", s?.server ?: "-")
                InfoRow("Runtime", if (s?.xray == "running") s.runtime else "-")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Router boot weddi auto start", Modifier.weight(1f))
                    Switch(s?.autostart == true, { on -> run(if (on) "Auto-start ON" else "Auto-start OFF") { vm.xray.setAutostart(on) } },
                        enabled = s != null && !busy)
                }
            }

            SectionCard("Control", Icons.Default.PowerSettingsNew) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { run("Start kala") { vm.xray.start() } }, enabled = !busy, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Good)) {
                        Icon(Icons.Default.PlayArrow, null); Text("Start")
                    }
                    Button(onClick = { run("Stop kala") { vm.xray.stop() } }, enabled = !busy, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Poor)) {
                        Icon(Icons.Default.Stop, null); Text("Stop")
                    }
                    FilledTonalButton(onClick = { run("Restart kala") { vm.xray.restart() } }, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.RestartAlt, null); Text("Restart")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.action { ping = "…"; ping = vm.xray.ping() } }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.NetworkPing, null); Spacer(Modifier.width(4.dp)); Text("Ping: $ping")
                    }
                    OutlinedButton(onClick = { vm.action { ip = "…"; ip = vm.xray.publicIp() } }, modifier = Modifier.weight(1f)) {
                        Text("Public IP: $ip")
                    }
                }
            }

            SectionCard("Profiles", Icons.Default.List) {
                if (profiles.isEmpty()) Text("Profiles naha", color = MaterialTheme.colorScheme.onSurfaceVariant)
                profiles.forEach { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (p.active) Icon(Icons.Default.CheckCircle, "Active", tint = Good, modifier = Modifier.size(20.dp))
                        else Spacer(Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(p.name, Modifier.weight(1f), fontWeight = if (p.active) FontWeight.Bold else FontWeight.Normal)
                        if (!p.active) {
                            OutlinedButton(onClick = { run("${p.name} activate kala") { vm.xray.selectProfile(p.id) } }, enabled = !busy) {
                                Text("Use")
                            }
                        }
                        IconButton(onClick = { deleteTarget = p }, enabled = !busy) { Icon(Icons.Default.Delete, "Delete") }
                    }
                }
            }

            AddProfileCard(busy) { name, link -> run("Profile eka add karala apply kala") { vm.xray.apply(name, link) } }

            if (log.isNotBlank()) {
                SectionCard("Last response") { Text(log, style = MaterialTheme.typography.bodySmall) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    deleteTarget?.let { p ->
        ConfirmDialog("Profile eka delete karannada?", "\"${p.name}\" profile eka router eken ain wenawa.", "Delete",
            onConfirm = { run("Delete kala") { vm.xray.deleteProfile(p.id) } },
            onDismiss = { deleteTarget = null })
    }
}

@Composable
private fun AddProfileCard(busy: Boolean, onApply: (String, String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    var name by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    val linkOk = link.trim().let { it.startsWith("vmess://") || it.startsWith("vless://") }

    SectionCard("Aluth server eka add karanna", Icons.Default.Add) {
        OutlinedTextField(name, { name = it }, label = { Text("Profile name") }, singleLine = true,
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            link, { link = it }, label = { Text("vmess:// or vless:// link") },
            isError = link.isNotBlank() && !linkOk, maxLines = 4,
            trailingIcon = {
                IconButton(onClick = { clipboard.getText()?.text?.let { link = it.trim() } }) {
                    Icon(Icons.Default.ContentPaste, "Paste")
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { onApply(name.trim(), link.trim()); name = ""; link = "" },
            enabled = !busy && name.isNotBlank() && linkOk,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Add & Apply") }
    }
}
