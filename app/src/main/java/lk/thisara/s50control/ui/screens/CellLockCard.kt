package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import lk.thisara.s50control.data.CellLocker
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.InfoRow
import lk.thisara.s50control.ui.StatusPill
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.theme.Teal

/** Lock the router to the cell (tower sector) it is on now, or unlock. */
@Composable
fun CellLockCard(vm: AppViewModel) {
    var state by remember { mutableStateOf<CellLocker.State?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var confirmLock by remember { mutableStateOf<CellLocker.Cell?>(null) }
    var confirmUnlock by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        try { state = vm.router { vm.cellLocker.read() }; error = null }
        catch (e: Exception) { error = AppViewModel.friendly(e) }
    }

    val st = state
    AppCard("Cell lock", Icons.Outlined.PinDrop, Teal,
        trailing = { st?.let { StatusPill(if (it.locked != null) "Locked" else "Auto", if (it.locked != null) Teal else Good) } }) {
        Text("Keeps the router on one tower sector, so it doesn't hop to a weaker or busier one. " +
            "Lock while the speed is good.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        when {
            error != null -> Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            st == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            else -> {
                InfoRow("Now on", st.current?.let { "PCI ${it.pci} · EARFCN ${it.earfcn}" } ?: "—")
                st.enodeb?.let { InfoRow("Tower (eNB)", it + (st.cellId?.let { c -> " · cell $c" } ?: "")) }
                st.locked?.let { InfoRow("Locked to", "PCI ${it.pci} · EARFCN ${it.earfcn}") }
                Spacer(Modifier.height(8.dp))
                val cur = st.current
                Button(
                    onClick = { confirmLock = cur },
                    enabled = !busy && cur != null && cur != st.locked,
                    colors = ButtonDefaults.buttonColors(containerColor = Teal),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Outlined.Lock, null); Spacer(Modifier.width(8.dp))
                    Text("Lock to this cell", fontWeight = FontWeight.SemiBold)
                }
                if (st.locked != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { confirmUnlock = true },
                        enabled = !busy,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) { Icon(Icons.Outlined.LockOpen, null); Spacer(Modifier.width(8.dp)); Text("Unlock cell") }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp), color = Teal)
            }
        }
    }

    confirmLock?.let { cell ->
        ConfirmDialog(
            "Lock to PCI ${cell.pci}?",
            "If this tower sector goes down or gets weak, the router has no internet until you unlock it here " +
                "(or reset the router).",
            "Lock",
            icon = Icons.Outlined.CellTower,
            onConfirm = {
                busy = true
                vm.action("Locked to PCI ${cell.pci}") {
                    try { vm.router { vm.cellLocker.lock(cell) }; delay(8_000); reload++ } finally { busy = false }
                }
            },
            onDismiss = { confirmLock = null },
        )
    }
    if (confirmUnlock) {
        ConfirmDialog(
            "Unlock the cell?",
            "The router will choose towers automatically again.",
            "Unlock",
            icon = Icons.Outlined.LockOpen,
            onConfirm = {
                busy = true
                vm.action("Cell unlocked") {
                    try { vm.router { vm.cellLocker.unlock() }; delay(8_000); reload++ } finally { busy = false }
                }
            },
            onDismiss = { confirmUnlock = false },
        )
    }
}
