package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import lk.thisara.s50control.data.BandLocker
import lk.thisara.s50control.data.Operators
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.BandScan
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.ErrorBanner
import lk.thisara.s50control.ui.GradientHeader
import lk.thisara.s50control.ui.HeaderStat
import lk.thisara.s50control.ui.StatusPill
import lk.thisara.s50control.ui.bandSetLabel
import lk.thisara.s50control.ui.theme.Amber
import lk.thisara.s50control.ui.theme.Emerald
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.theme.Gradients
import lk.thisara.s50control.ui.theme.Indigo
import lk.thisara.s50control.ui.theme.Poor
import lk.thisara.s50control.ui.theme.Rose
import lk.thisara.s50control.ui.theme.Sky
import lk.thisara.s50control.ui.theme.Teal
import java.util.Locale

private fun mbps(v: Double) = if (v >= 100) "%.0f".format(Locale.US, v) else "%.1f".format(Locale.US, v)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BandScanScreen(vm: AppViewModel, onBack: () -> Unit) {
    val scan = vm.bandScan
    var supported by remember { mutableStateOf<List<BandLocker.Band>?>(null) }
    var networkName by remember { mutableStateOf("") }
    var operator by remember { mutableStateOf<Operators.Operator?>(null) }
    val chosen = remember { mutableStateListOf<Int>() }
    var mode by remember { mutableStateOf(BandScan.Mode.STANDARD) }
    var autoLock by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var confirmStart by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }

    fun pickOperator(op: Operators.Operator?, all: List<BandLocker.Band>) {
        operator = op
        chosen.clear()
        val nums = all.map { it.number }
        chosen.addAll(op?.bands?.filter { it in nums } ?: nums)
    }

    LaunchedEffect(Unit) {
        try {
            val st = vm.router { vm.bandLocker.read() }
            val name = runCatching { vm.router { signal() }.optString("network_operator") }.getOrDefault("")
            supported = st.supported
            networkName = name
            pickOperator(Operators.detect(name), st.supported)
        } catch (e: Exception) { loadError = AppViewModel.friendly(e) }
    }

    // Keep the screen on while testing, so the phone doesn't sleep and drop Wi-Fi.
    val view = LocalView.current
    DisposableEffect(scan.running) {
        view.keepScreenOn = scan.running
        onDispose { view.keepScreenOn = false }
    }

    val tests = scan.plannedTests(chosen.size, mode)
    val maxMb = tests * (mode.downMb + mode.upMb)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        GradientHeader(
            title = "Best band finder",
            subtitle = when {
                scan.running -> "Testing… keep this screen open"
                operator != null -> "SIM: ${operator!!.name}"
                networkName.isNotBlank() -> "SIM: $networkName"
                else -> "Finds the fastest, most stable band"
            },
            colors = Gradients.Wifi,
            navigation = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White) } },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeaderStat("Tests", if (scan.running || scan.finished) "${scan.testNumber}/${scan.testCount}" else "$tests", Modifier.weight(1f))
                HeaderStat("Data used", if (scan.running || scan.finished) "%.0f MB".format(Locale.US, scan.dataUsed / 1e6) else "≤ $maxMb MB", Modifier.weight(1.2f))
                HeaderStat("Best", scan.best?.label ?: "—", Modifier.weight(1.3f))
            }
        }

        loadError?.let { ErrorBanner(it) }
        scan.error?.let { ErrorBanner(it) }

        // ---------- While testing ----------
        if (scan.running) {
            AppCard("Testing", Icons.Outlined.Speed, Sky, trailing = { StatusPill("${scan.testNumber}/${scan.testCount}", Sky) }) {
                Text(scan.step.ifBlank { "Working…" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { scan.progress }, Modifier.fillMaxWidth(), color = Sky)
                Spacer(Modifier.height(10.dp))
                Text("The internet drops for a few seconds at each band change. Keep this screen open and the phone on the router's Wi-Fi.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { confirmStop = true }, modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium) {
                    Icon(Icons.Outlined.Stop, null, tint = Rose); Spacer(Modifier.width(8.dp)); Text("Stop and put the router back", color = Rose)
                }
            }
        }

        // ---------- Result ----------
        val best = scan.best
        if (!scan.running && scan.finished && best != null) {
            AppCard("Best result", Icons.Outlined.EmojiEvents, Amber,
                trailing = { StatusPill(if (scan.applied == best.label) "Applied" else "Not applied", if (scan.applied == best.label) Good else Amber) }) {
                Text(best.label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("↓ ${mbps(best.downMbps)} Mbps   ↑ ${mbps(best.upMbps)} Mbps   ${best.pingMs?.let { "%.0f ms".format(Locale.US, it) } ?: ""}",
                    style = MaterialTheme.typography.bodyLarge)
                val base = scan.baseline
                Spacer(Modifier.height(6.dp))
                Text(
                    when {
                        best.bands == null -> "Automatic was as good as any locked band, so the router stays on automatic. That keeps it free to pick the best tower as conditions change."
                        base != null && base.status == BandScan.Status.OK && base.score > 0 ->
                            "About ${((best.score / base.score - 1) * 100).toInt()} % better than automatic."
                        else -> "Automatic didn't connect well during the test."
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (scan.applied != best.label) {
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { scan.apply(vm.viewModelScope, best) }, modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = MaterialTheme.shapes.medium, colors = ButtonDefaults.buttonColors(containerColor = Indigo)) {
                        Text(if (best.bands == null) "Set the router to automatic" else "Lock to ${best.label}", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // ---------- Setup ----------
        if (!scan.running) {
            val all = supported
            AppCard("SIM network", Icons.Outlined.SimCard, Teal) {
                if (networkName.isNotBlank()) {
                    Text("The router shows: $networkName", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (Operators.ALL + listOf<Operators.Operator?>(null)).forEach { op ->
                        FilterChip(
                            selected = operator == op,
                            onClick = { all?.let { pickOperator(op, it) } },
                            label = { Text(op?.name ?: "Other") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Teal.copy(alpha = 0.16f), selectedLabelColor = Teal),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(operator?.note ?: "Unknown network: every band the router supports will be tested.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            AppCard("Bands to test", Icons.Outlined.CellTower, Indigo) {
                if (all == null && loadError == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                all?.let { list ->
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        list.forEach { b ->
                            val on = b.number in chosen
                            val usedByOperator = operator?.bands?.contains(b.number) ?: true
                            FilterChip(
                                selected = on,
                                onClick = { if (on) chosen.remove(b.number) else chosen.add(b.number) },
                                label = { Text("B${b.number} · ${b.frequency.removeSuffix(" MHz")}") },
                                enabled = usedByOperator || on,
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Indigo.copy(alpha = 0.16f), selectedLabelColor = Indigo),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        (if (operator != null) "Greyed bands aren't used by ${operator!!.name}. " else "") +
                            "Bands with no signal where you are get skipped automatically. " +
                            "The router can combine at most two bands (CA), so pairs of the fastest bands are tested.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            AppCard("How thorough", Icons.Outlined.Leaderboard, Emerald) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    BandScan.Mode.entries.forEachIndexed { i, m ->
                        SegmentedButton(selected = mode == m, onClick = { mode = m },
                            shape = SegmentedButtonDefaults.itemShape(i, BandScan.Mode.entries.size)) { Text(m.label) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    when (mode) {
                        BandScan.Mode.QUICK -> "Short tests, one run each. Fast and light on data."
                        BandScan.Mode.STANDARD -> "Recommended. The two best are tested twice so a lucky run can't win."
                        BandScan.Mode.THOROUGH -> "Longer tests for fast connections, the two best tested twice."
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Lock the best result when done", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("Off: the router goes back to how it was and you choose.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = autoLock, onCheckedChange = { autoLock = it })
                }
            }

            AppCard("Before you start", Icons.Outlined.Info, Amber) {
                Bullet("About $tests tests, roughly ${(tests * 45 + 59) / 60} minutes (combinations wait up to 45 s for CA to start).")
                Bullet("Uses up to about $maxMb MB of mobile data (less on slow bands).")
                Bullet("Keep this phone on the router's Wi-Fi and pause other downloads, or the results will be off.")
                Bullet("If Xray is running on the router, the test measures speed through your server.")
                Bullet("If you stop the test, the router goes back to the band setting it has now.")
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { confirmStart = true },
                    enabled = chosen.isNotEmpty() && supported != null,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = Indigo),
                ) {
                    Icon(Icons.Outlined.AutoAwesome, null); Spacer(Modifier.width(8.dp))
                    Text(if (scan.finished) "Test again" else "Find the best band", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // ---------- All results ----------
        if (scan.results.isNotEmpty()) {
            val top = scan.results.maxOfOrNull { it.score }?.takeIf { it > 0 } ?: 1.0
            AppCard("Results", Icons.Outlined.Speed, Sky) {
                scan.results.sortedWith(compareByDescending<BandScan.Trial> { it.score }).forEach { t ->
                    ResultRow(t, top, isBest = t == scan.best,
                        onUse = if (!scan.running && t.status == BandScan.Status.OK && scan.applied != t.label) {
                            { scan.apply(vm.viewModelScope, t) }
                        } else null)
                }
                Spacer(Modifier.height(4.dp))
                Text("Score = download + half of upload, lowered for high ping, jitter, lost requests, weak signal or a dropped connection.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (confirmStart) {
        ConfirmDialog(
            title = "Start the band test?",
            text = "The router will switch bands about $tests times. The internet drops for a few seconds each time, for everyone on this router. Up to about $maxMb MB of data.",
            confirm = "Start",
            onConfirm = { confirmStart = false; scan.start(vm.viewModelScope, chosen.toList(), mode, autoLock) },
            onDismiss = { confirmStart = false },
        )
    }
    if (confirmStop) {
        ConfirmDialog(
            title = "Stop the test?",
            text = "The router goes back to the band setting it had before the test.",
            confirm = "Stop",
            onConfirm = { confirmStop = false; scan.cancel() },
            onDismiss = { confirmStop = false },
        )
    }
}

@Composable
private fun Bullet(text: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Box(Modifier.padding(top = 7.dp).size(5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ResultRow(t: BandScan.Trial, top: Double, isBest: Boolean, onUse: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.label, style = MaterialTheme.typography.titleSmall, fontWeight = if (isBest) FontWeight.Bold else FontWeight.SemiBold)
            if (t.ca && t.connectedOn.size > 1) { Spacer(Modifier.width(6.dp)); StatusPill("CA", Teal) }
            if (isBest) { Spacer(Modifier.width(6.dp)); StatusPill("Best", Amber) }
            Spacer(Modifier.weight(1f))
            when (t.status) {
                BandScan.Status.OK -> Text("↓ ${mbps(t.downMbps)}  ↑ ${mbps(t.upMbps)} Mbps", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                BandScan.Status.NO_SIGNAL -> Text("No signal", color = Poor, style = MaterialTheme.typography.bodyMedium)
                BandScan.Status.NOT_APPLIED -> Text("Lock didn't apply", color = Poor, style = MaterialTheme.typography.bodyMedium)
                BandScan.Status.NO_INTERNET -> Text("No internet", color = Poor, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (t.status == BandScan.Status.OK) {
            Spacer(Modifier.height(5.dp))
            val frac = (t.score / top).toFloat().coerceIn(0.02f, 1f)
            LinearProgressIndicator(progress = { frac }, Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                color = if (isBest) Amber else Indigo, trackColor = MaterialTheme.colorScheme.surfaceVariant)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val parts = buildList {
                    t.pingMs?.let { add("%.0f ms".format(Locale.US, it)) }
                    t.jitterMs?.let { add("±%.0f".format(Locale.US, it)) }
                    t.rsrp?.let { add("RSRP $it") }
                    t.sinr?.let { add("SINR $it") }
                    if (t.loss > 0) add("${(t.loss * 100).toInt()} % lost")
                    if (t.dropped) add("unstable")
                    if ((t.bands == null || t.bands.size > 1) && !t.ca) add("no CA")
                    if (t.runs > 1) add("${t.runs} runs")
                    if (t.bands == null && t.connectedOn.isNotEmpty()) add("on ${bandSetLabel(t.connectedOn)}")
                }
                Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                if (onUse != null) TextButton(onClick = onUse) { Text("Use") }
            }
        }
    }
}
