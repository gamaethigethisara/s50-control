package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.GradientHeader
import lk.thisara.s50control.ui.HeaderStat
import lk.thisara.s50control.ui.theme.Amber
import lk.thisara.s50control.ui.theme.Gradients
import lk.thisara.s50control.ui.theme.Indigo
import lk.thisara.s50control.ui.theme.Slate
import lk.thisara.s50control.ui.theme.Teal
import org.json.JSONObject

/**
 * Read-only queries used to learn how this modem (sl8563) locks bands. Every command here only
 * reads: "?" read forms, identity commands and the supported-command list. None of them changes
 * a setting.
 */
private val detectCommands = listOf(
    "ATI",
    "AT+CGMI",
    "AT+CGMM",
    "AT+CGMR",
    "AT+COPS?",
    "AT+CLAC",
    "AT+QCFG=\"band\"",
    "AT+QNWPREFCFG=\"lte_band\"",
    "AT*BAND?",
    "AT+BAND?",
    "AT^SYSCFGEX?",
    "AT+ZBAND?",
    "AT+GTACT?",
    "AT+SPLBAND?",
)

/** Commands that only read, safe to send without a confirmation. */
private fun isReadOnly(cmd: String): Boolean {
    val c = cmd.trim().uppercase()
    return c.endsWith("?") || c == "AT" || c == "ATI" || c in setOf("AT+CGMI", "AT+CGMM", "AT+CGMR", "AT+CLAC", "AT+CSQ") ||
        detectCommands.any { it.equals(cmd.trim(), ignoreCase = true) }
}

private data class AtResult(val command: String, val reply: String)

@Composable
fun BandLockScreen(vm: AppViewModel, onBack: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var signal by remember { mutableStateOf<JSONObject?>(null) }
    val detect = remember { mutableStateListOf<AtResult>() }
    var detecting by remember { mutableStateOf(false) }
    var routerBands by remember { mutableStateOf<String?>(null) }
    val log = remember { mutableStateListOf<AtResult>() }
    var input by remember { mutableStateOf("AT") }
    var sending by remember { mutableStateOf(false) }
    var confirmWrite by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { runCatching { signal = vm.router { signal() } } }

    fun send(cmd: String) {
        sending = true
        vm.action {
            try {
                val reply = runCatching { vm.router { sendAt(cmd) } }.getOrElse { "Error: " + AppViewModel.friendly(it) }
                log.add(0, AtResult(cmd, reply))
            } finally { sending = false }
        }
    }

    fun runDetect() {
        detecting = true
        detect.clear()
        vm.action {
            try {
                routerBands = runCatching { vm.router { bandInfoRaw() } }.getOrElse { "Error: " + AppViewModel.friendly(it) }
                for (c in detectCommands) {
                    val reply = runCatching { vm.router { sendAt(c) } }.getOrElse { "Error: " + AppViewModel.friendly(it) }
                    detect.add(AtResult(c, reply))
                }
            } finally { detecting = false }
        }
    }

    fun report(): String = buildString {
        appendLine("S50 Control ${vm.updater.currentVersion} - band lock detection")
        signal?.let { appendLine("Current band: ${it.optString("currentband")}  EARFCN: ${it.optString("FREQ")}  PCI: ${it.optString("PCI")}") }
        routerBands?.let { appendLine(it) }
        detect.forEach { appendLine(); appendLine("> ${it.command}"); appendLine(it.reply) }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        GradientHeader(
            title = "Band lock",
            subtitle = "Beta: finding this modem's band commands",
            colors = Gradients.Home,
            navigation = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White) } },
        ) {
            val s = signal
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeaderStat("Current band", s?.optString("currentband")?.ifBlank { null }?.let { "B" + it.replace("-", " + B") } ?: "—", Modifier.weight(1.3f))
                HeaderStat("EARFCN", s?.optString("FREQ")?.ifBlank { null } ?: "—", Modifier.weight(1f))
                HeaderStat("PCI", s?.optString("PCI")?.ifBlank { null } ?: "—", Modifier.weight(1f))
            }
        }

        AppCard("Why this is a beta", Icons.Outlined.Info, Indigo) {
            Text(
                "This router's firmware has no band lock page, and its modem (sl8563) uses its own AT commands. " +
                    "Tap Detect to ask the modem which commands it supports. Nothing is changed. " +
                    "Then share the report so the right lock command can be added to the app.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        AppCard("1. Detect the modem", Icons.Outlined.Search, Teal) {
            Button(
                onClick = { runDetect() }, enabled = !detecting,
                colors = ButtonDefaults.buttonColors(containerColor = Teal),
                shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text(if (detecting) "Detecting… ${detect.size}/${detectCommands.size}" else "Detect", fontWeight = FontWeight.SemiBold) }
            if (detecting) LinearProgressIndicator(
                progress = { detect.size / detectCommands.size.toFloat() },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp), color = Teal)
            if (detect.isNotEmpty() || routerBands != null) {
                Spacer(Modifier.height(12.dp))
                routerBands?.let { ResultBlock("Router band API", it) }
                detect.forEach { ResultBlock(it.command, it.reply) }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { clipboard.setText(AnnotatedString(report())); vm.toast = "Report copied. Paste it in the chat." },
                    enabled = !detecting, shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Outlined.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("Copy report")
                }
            }
        }

        AppCard("2. AT terminal", Icons.Outlined.Terminal, Slate) {
            Text("Send your own command to the modem. Commands that change settings ask first.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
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
        Spacer(Modifier.height(16.dp))
    }

    confirmWrite?.let { c ->
        ConfirmDialog(
            "Send this command?",
            "\"$c\" may change modem settings. A wrong command can drop the connection until the router restarts.",
            "Send",
            icon = Icons.Outlined.WarningAmber,
            destructive = true,
            onConfirm = { send(c) },
            onDismiss = { confirmWrite = null },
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("> $command", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodySmall, color = Amber)
        }
        Text(reply.ifBlank { "(no reply)" }, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
    }
}

