package lk.thisara.s50control.ui.screens

import androidx.compose.material.icons.outlined.AutoAwesome
import lk.thisara.s50control.ui.theme.Amber
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lk.thisara.s50control.data.BandLocker
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.rememberAppVisible
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.ErrorBanner
import lk.thisara.s50control.ui.GradientHeader
import lk.thisara.s50control.ui.HeaderStat
import lk.thisara.s50control.ui.StatusPill
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.theme.Gradients
import lk.thisara.s50control.ui.theme.Indigo
import lk.thisara.s50control.ui.theme.Teal
import org.json.JSONObject

private fun bandsLabel(bands: List<Int>) = bands.sorted().joinToString(" + ") { "B$it" }

@Composable
fun BandLockScreen(vm: AppViewModel, onBack: (() -> Unit)? = null, onFindBest: (() -> Unit)? = null) {
    val locker = vm.bandLocker
    var state by vm::bandState
    var signal by remember { mutableStateOf(vm.homeSignal) }
    var fastUntil by remember { mutableStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val selected = remember { mutableStateListOf<Int>() }
    var busy by remember { mutableStateOf(false) }
    var confirmLock by remember { mutableStateOf(false) }
    var confirmUnlock by remember { mutableStateOf(false) }

    val visible = rememberAppVisible()
    LaunchedEffect(reload, visible) {
        if (!visible) return@LaunchedEffect
        // Band settings and signal are read at the same time; the last values show meanwhile.
        state?.let { if (selected.isEmpty()) selected.addAll(it.lockedBands) }
        launch {
            try {
                val st = vm.router { locker.read() }
                state = st
                selected.clear(); selected.addAll(st.lockedBands)
                error = null
            } catch (e: Exception) { error = AppViewModel.friendly(e) }
        }
        while (true) {
            runCatching { signal = vm.router { signal() } }
            // Every 2 s for half a minute after a lock change, so the new band shows quickly.
            delay(if (System.currentTimeMillis() < fastUntil) 2_000 else 5_000)
        }
    }

    val st = state
    val serving = signal?.optString("currentband").orEmpty().split("-", ",", "+").mapNotNull { it.trim().toIntOrNull() }.distinct()

    fun lockNow() {
        val current = st ?: return
        busy = true
        vm.action("Locked to ${bandsLabel(selected)}") {
            try {
                vm.router { locker.lock(selected.toList(), current) }
                fastUntil = System.currentTimeMillis() + 30_000
                state = vm.router { locker.read() }
            } finally { busy = false }
        }
    }

    fun unlockNow() {
        val current = st ?: return
        busy = true
        vm.action("All bands unlocked") {
            try {
                vm.router { locker.unlockAll(current) }
                fastUntil = System.currentTimeMillis() + 30_000
                state = vm.router { locker.read() }
            } finally { busy = false }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        GradientHeader(
            title = "Band lock",
            subtitle = when {
                st == null -> "Loading…"
                st.locked -> "Locked to ${bandsLabel(st.lockedBands)}"
                else -> "Using all bands automatically"
            },
            colors = Gradients.Wifi,
            navigation = onBack?.let { back -> { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White) } } },
            actions = { IconButton(onClick = { reload++ }) { Icon(Icons.Outlined.Refresh, "Refresh", tint = Color.White) } },
        ) {
            val s = signal
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeaderStat("Connected on", if (serving.isEmpty()) "—" else bandsLabel(serving), Modifier.weight(1.3f))
                HeaderStat("RSRP", s?.optString("RSRP")?.ifBlank { null }?.let { "$it dBm" } ?: "—", Modifier.weight(1f))
                HeaderStat("SINR", s?.optString("SINR")?.ifBlank { null }?.let { "$it dB" } ?: "—", Modifier.weight(1f))
            }
        }

        if (st == null && error == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
        error?.let { ErrorBanner(it) }

        if (onFindBest != null) {
            AppCard("Find the best band automatically", Icons.Outlined.AutoAwesome, Amber,
                trailing = { if (vm.bandScan.running) StatusPill("Testing", Amber) }) {
                Text("Tests each band your SIM's network uses, measures speed and stability, and locks the best one.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onFindBest,
                    colors = ButtonDefaults.buttonColors(containerColor = Amber),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Outlined.AutoAwesome, null); Spacer(Modifier.width(8.dp))
                    Text(if (vm.bandScan.running) "View the running test" else "Start best band finder", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (st != null) {
            AppCard("Choose bands", Icons.Outlined.CellTower, Indigo,
                trailing = { StatusPill(if (st.locked) "Locked" else "Auto", if (st.locked) Indigo else Good) }) {
                Text("Tap the bands the router may use, then lock. A green dot means the router is on that band now.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                st.supported.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { b ->
                            BandButton(
                                band = b,
                                selected = b.number in selected,
                                inUse = b.number in serving,
                                locked = st.locked && b.number in st.lockedBands,
                                onClick = { if (b.number in selected) selected.remove(b.number) else selected.add(b.number) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { selected.clear(); selected.addAll(serving.filter { n -> st.supported.any { it.number == n } }) },
                        enabled = serving.isNotEmpty()) { Text("Select current") }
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
                    enabled = !busy && st.locked,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Outlined.LockOpen, null); Spacer(Modifier.width(8.dp)); Text("Unlock all bands")
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp), color = Indigo)
                Text("The router reconnects after a change, so the internet drops for a few seconds.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp))
            }
            CellLockCard(vm)
        }
        Spacer(Modifier.height(16.dp))
    }

    if (confirmLock) {
        ConfirmDialog(
            "Lock to ${bandsLabel(selected)}?",
            "If those bands have no signal here, you'll lose internet until you tap Unlock all bands or restart the router.",
            "Lock",
            icon = Icons.Outlined.Lock,
            onConfirm = { lockNow() },
            onDismiss = { confirmLock = false },
        )
    }
    if (confirmUnlock) {
        ConfirmDialog(
            "Unlock all bands?",
            "The router will go back to choosing bands automatically.",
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
                if (band.frequency.isNotEmpty()) Text(band.frequency, style = MaterialTheme.typography.bodySmall)
                Text(listOf(band.duplex, if (locked) "locked" else "").filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { " " },
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
