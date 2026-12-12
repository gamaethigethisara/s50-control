package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.data.BandLocker
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.glassBorder
import lk.thisara.s50control.ui.glassCardColors
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.GradientHeader
import lk.thisara.s50control.ui.HeaderStat
import lk.thisara.s50control.ui.StatusPill
import lk.thisara.s50control.ui.theme.Amber
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.theme.Gradients
import lk.thisara.s50control.ui.theme.Indigo
import lk.thisara.s50control.ui.theme.Slate
import lk.thisara.s50control.ui.theme.Teal
import org.json.JSONObject

/** Read-only queries for the diagnostic report. None of them changes a setting. */
private val detectCommands = listOf(
    "ATI", "AT+CGMI", "AT+CGMM", "AT+CGMR", "AT+COPS?", "AT+CLAC",
    "AT+QCFG=\"band\"", "AT+QNWPREFCFG=\"lte_band\"", "AT*BAND?", "AT+BAND?",
    "AT^SYSCFGEX?", "AT+ZBAND?", "AT+GTACT?", "AT+SPLBAND?",
)

private fun isReadOnly(cmd: String): Boolean {
    val c = cmd.trim().uppercase()
    return c.endsWith("?") || c == "AT" || c in setOf("ATI", "AT+CGMI", "AT+CGMM", "AT+CGMR", "AT+CLAC", "AT+CSQ") ||
        detectCommands.any { it.equals(cmd.trim(), ignoreCase = true) }
}

private data class AtResult(val command: String, val reply: String)

private fun bandsLabel(bands: List<Int>) = bands.sorted().joinToString(" + ") { "B$it" }

@Composable
fun BandLockScreen(vm: AppViewModel, onBack: () -> Unit) {
    val locker = vm.bandLocker
    var signal by remember { mutableStateOf<JSONObject?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val selected = remember { mutableStateListOf<Int>().apply { addAll(locker.lockedBands) } }
    var locked by remember { mutableStateOf(locker.lockedBands) }
    var busy by remember { mutableStateOf(false) }
    var confirmLock by remember { mutableStateOf(false) }
    var confirmUnlock by remember { mutableStateOf(false) }
    var unsupported by remember { mutableStateOf(vm.prefs.bandMethod == BandLocker.Method.NONE.key) }
    var toolsOpen by remember { mutableStateOf(false) }

    LaunchedEffect(refresh) { runCatching { signal = vm.router { signal() } } }

    val serving = signal?.optString("currentband").orEmpty().split("-").mapNotNull { it.trim().toIntOrNull() }

    fun lockNow() {
        busy = true
        vm.action {
            try {
                locker.lock(selected.toList())
                locked = locker.lockedBands
                vm.toast = "Locked to ${bandsLabel(locked)}"
                kotlinx.coroutines.delay(6_000); refresh++
            } catch (e: BandLocker.NotSupported) {
                unsupported = true; vm.toast = e.message
            } finally { busy = false }
        }
    }

    fun unlockNow() {
        busy = true
        vm.action {
            try {
                locker.unlockAll()
                locked = emptyList(); selected.clear()
                vm.toast = "All bands unlocked"
                kotlinx.coroutines.delay(6_000); refresh++
            } catch (e: BandLocker.NotSupported) {
                unsupported = true; vm.toast = e.message
            } finally { busy = false }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        GradientHeader(
            title = "Band lock",
            subtitle = if (locked.isEmpty()) "Using all bands automatically" else "Locked to ${bandsLabel(locked)}",
            colors = Gradients.Home,
            navigation = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White) } },
        ) {
            val s = signal
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeaderStat("Connected on", if (serving.isEmpty()) "—" else bandsLabel(serving), Modifier.weight(1.3f))
                HeaderStat("RSRP", s?.optString("RSRP")?.ifBlank { null }?.let { "$it dBm" } ?: "—", Modifier.weight(1f))
                HeaderStat("SINR", s?.optString("SINR")?.ifBlank { null }?.let { "$it dB" } ?: "—", Modifier.weight(1f))
            }
        }

        if (unsupported) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(MaterialTheme.shapes.medium).background(Amber.copy(alpha = 0.12f)).padding(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(Icons.Outlined.WarningAmber, null, tint = Amber)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Band lock isn't available on this modem yet", fontWeight = FontWeight.SemiBold)
                    Text("The modem didn't answer to a known lock command, so nothing was changed. " +
                        "Open Advanced tools, run Detect and share the report so support can be added.",
                        style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { locker.forgetDetection(); unsupported = false }) { Text("Try again") }
                }
            }
        }

        AppCard("Choose bands", Icons.Outlined.CellTower, Indigo,
            trailing = { StatusPill(if (locked.isEmpty()) "Auto" else "Locked", if (locked.isEmpty()) Good else Indigo) }) {
            Text("Tap the bands the router may use, then lock. A green dot means the router is using that band now.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            BandLocker.BANDS.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { b ->
                        BandButton(
                            band = b,
                            selected = b.number in selected,
                            inUse = b.number in serving,
                            locked = b.number in locked,
                            onClick = { if (b.number in selected) selected.remove(b.number) else selected.add(b.number) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { selected.clear(); selected.addAll(serving) }, enabled = serving.isNotEmpty()) { Text("Select current") }
                TextButton(onClick = { selected.clear() }) { Text("Clear") }
            }
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = { confirmLock = true },
                enabled = !busy && selected.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = Indigo),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(Icons.Outlined.Lock, null); Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        busy -> "Working…"
                        selected.isEmpty() -> "Select a band"
                        else -> "Lock to ${bandsLabel(selected)}"
                    },
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { confirmUnlock = true },
                enabled = !busy,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Outlined.LockOpen, null); Spacer(Modifier.width(8.dp)); Text("Unlock all bands")
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp), color = Indigo)
        }

        // Advanced tools: detection report and AT terminal, folded away by default.
        Card(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp),
            shape = MaterialTheme.shapes.large,
            colors = glassCardColors(),
                    border = glassBorder(),
        ) {
            Row(
                Modifier.fillMaxWidth().clickable { toolsOpen = !toolsOpen }.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Terminal, null, tint = Slate)
                Spacer(Modifier.width(12.dp))
                Text("Advanced tools", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(if (toolsOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
            }
        }
        if (toolsOpen) {
            DetectCard(vm, signal)
            TerminalCard(vm)
        }
        Spacer(Modifier.height(16.dp))
    }

    if (confirmLock) {
        ConfirmDialog(
            "Lock to ${bandsLabel(selected)}?",
            "The connection will drop for a few seconds. If those bands have no signal here, you'll lose internet " +
                "until you tap Unlock all bands or restart the router.",
            "Lock",
            icon = Icons.Outlined.Lock,
            onConfirm = { lockNow() },
            onDismiss = { confirmLock = false },
        )
    }
    if (confirmUnlock) {
        ConfirmDialog(
            "Unlock all bands?",
            "The router will go back to choosing bands automatically. The connection will drop for a few seconds.",
            "Unlock",
            icon = Icons.Outlined.LockOpen,
            onConfirm = { unlockNow() },
            onDismiss = { confirmUnlock = false },
        )
    }
}

@Composable
private fun BandButton(
    band: BandLocker.Band,
    selected: Boolean,
    inUse: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = if (band.duplex == "TDD") Teal else Indigo
    Card(
        modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("B${band.number}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        color = if (selected) accent else MaterialTheme.colorScheme.onSurface)
                    if (inUse) {
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Good))
                    }
                }
                Text(band.frequency, style = MaterialTheme.typography.bodySmall)
                Text(band.duplex + if (locked) " · locked" else "", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(
                Modifier.size(24.dp).clip(CircleShape).background(if (selected) accent else MaterialTheme.colorScheme.outlineVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(Icons.Outlined.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun DetectCard(vm: AppViewModel, signal: JSONObject?) {
    val clipboard = LocalClipboardManager.current
    val results = remember { mutableStateListOf<AtResult>() }
    var running by remember { mutableStateOf(false) }
    var routerBands by remember { mutableStateOf<String?>(null) }

    fun report() = buildString {
        appendLine("S50 Control ${vm.updater.currentVersion} - band lock detection")
        signal?.let { appendLine("Current band: ${it.optString("currentband")}  EARFCN: ${it.optString("FREQ")}  PCI: ${it.optString("PCI")}") }
        routerBands?.let { appendLine(it) }
        results.forEach { appendLine(); appendLine("> ${it.command}"); appendLine(it.reply) }
    }

    AppCard("Detect the modem", Icons.Outlined.Search, Teal) {
        Text("Sends read-only questions to the modem. Nothing is changed.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                running = true; results.clear()
                vm.action {
                    try {
                        routerBands = runCatching { vm.router { bandInfoRaw() } }.getOrElse { "Error: " + AppViewModel.friendly(it) }
                        for (c in detectCommands) {
                            results.add(AtResult(c, runCatching { vm.router { sendAt(c) } }.getOrElse { "Error: " + AppViewModel.friendly(it) }))
                        }
                    } finally { running = false }
                }
            },
            enabled = !running,
            colors = ButtonDefaults.buttonColors(containerColor = Teal),
            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().height(48.dp),
        ) { Text(if (running) "Detecting… ${results.size}/${detectCommands.size}" else "Detect") }
        routerBands?.let { ResultBlock("Router band API", it) }
        results.forEach { ResultBlock(it.command, it.reply) }
        if (results.isNotEmpty() && !running) {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { clipboard.setText(AnnotatedString(report())); vm.toast = "Report copied" },
                shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
            ) { Icon(Icons.Outlined.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("Copy report") }
        }
    }
}

@Composable
private fun TerminalCard(vm: AppViewModel) {
    val log = remember { mutableStateListOf<AtResult>() }
    var input by remember { mutableStateOf("AT") }
    var sending by remember { mutableStateOf(false) }
    var confirmWrite by remember { mutableStateOf<String?>(null) }

    fun send(cmd: String) {
        sending = true
        vm.action {
            try {
                log.add(0, AtResult(cmd, runCatching { vm.router { sendAt(cmd) } }.getOrElse { "Error: " + AppViewModel.friendly(it) }))
            } finally { sending = false }
        }
    }

    AppCard("AT terminal", Icons.Outlined.Terminal, Slate) {
        OutlinedTextField(
            input, { input = it }, label = { Text("AT command") }, singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            trailingIcon = {
                IconButton(
                    onClick = { val c = input.trim(); if (isReadOnly(c)) send(c) else confirmWrite = c },
                    enabled = !sending && input.isNotBlank(),
                ) { Icon(Icons.AutoMirrored.Outlined.Send, "Send") }
            },
            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("AT+CSQ", "AT+COPS?", "AT+CGMR", "AT+CLAC").forEach { q ->
                SuggestionChip(onClick = { input = q }, label = { Text(q, fontFamily = FontFamily.Monospace) })
            }
        }
        if (sending) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        log.forEach { ResultBlock(it.command, it.reply) }
    }

    confirmWrite?.let { c ->
        ConfirmDialog(
            "Send this command?",
            "\"$c\" may change modem settings. A wrong command can drop the connection until the router restarts.",
            "Send", icon = Icons.Outlined.WarningAmber, destructive = true,
            onConfirm = { send(c) }, onDismiss = { confirmWrite = null },
        )
    }
}

@Composable
private fun ResultBlock(command: String, reply: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .padding(10.dp),
    ) {
        Text("> $command", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodySmall, color = Amber)
        Text(reply.ifBlank { "(no reply)" }, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
    }
}
