package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.data.Client
import lk.thisara.s50control.data.DeviceRules
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.theme.Indigo
import lk.thisara.s50control.ui.theme.Rose
import lk.thisara.s50control.ui.theme.Sky
import lk.thisara.s50control.ui.theme.Violet

private fun daysLabel(days: List<Int>): String = when (days.toSet()) {
    (0..6).toSet() -> "Every day"
    (1..5).toSet() -> "Mon–Fri"
    setOf(0, 6) -> "Sat, Sun"
    else -> DeviceRules.DAYS.filter { it.first in days }.joinToString(", ") { it.second }
}

/** Time input that adds the colon for the user: "2130" -> "21:30". */
private fun tidyTime(v: String): String {
    val d = v.filter { it.isDigit() }.take(4)
    return if (d.length <= 2) d else d.substring(0, 2) + ":" + d.substring(2)
}

/**
 * Rules for one device that the router keeps by itself, so they work with the app closed:
 * internet-off times, blocked websites and a fixed IP address.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceRulesDialog(vm: AppViewModel, client: Client, onChanged: () -> Unit, onDismiss: () -> Unit) {
    var state by remember { mutableStateOf<DeviceRules.State?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { androidx.compose.runtime.mutableIntStateOf(0) }

    val schedules = remember { mutableStateListOf<DeviceRules.Schedule>() }
    val sites = remember { mutableStateListOf<String>() }
    var start by remember { mutableStateOf("21:00") }
    var end by remember { mutableStateOf("23:59") }
    val days = remember { mutableStateListOf(0, 1, 2, 3, 4, 5, 6) }
    var site by remember { mutableStateOf("") }

    LaunchedEffect(reload) {
        try {
            val st = vm.router { vm.deviceRules.state(client.mac) }
            state = st
            schedules.clear(); schedules.addAll(st.schedules)
            sites.clear(); sites.addAll(st.sites)
            error = null
        } catch (e: Exception) { error = AppViewModel.friendly(e) }
    }

    fun run(msg: String, block: suspend () -> Unit) {
        busy = true
        vm.action(msg) {
            try { vm.router { block() }; reload++; onChanged() } finally { busy = false }
        }
    }

    val st = state
    val timesOk = DeviceRules.validTime(start) && DeviceRules.validTime(end) && start < end && days.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Tune, null, tint = Indigo) },
        title = { Text(client.name, maxLines = 1) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Text("${client.ip} · ${client.mac}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("These rules are saved on the router and keep working when the app is closed.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (busy || (st == null && error == null)) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

                if (st != null) {
                    // ---- Internet schedule ----
                    Section(Icons.Outlined.Schedule, Violet, "No internet during")
                    if (schedules.isEmpty()) Hint("No times set: internet all day.")
                    schedules.forEachIndexed { i, s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${s.start}–${s.end} · ${daysLabel(s.days)}", Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = {
                                val rest = schedules.toList().filterIndexed { j, _ -> j != i }
                                run("Time removed") { vm.deviceRules.setSchedules(client.mac, rest) }
                            }, enabled = !busy) { Icon(Icons.Outlined.Close, "Remove", tint = Rose) }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(start, { start = tidyTime(it) }, Modifier.weight(1f), label = { Text("From") },
                            singleLine = true, isError = !DeviceRules.validTime(start),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(end, { end = tidyTime(it) }, Modifier.weight(1f), label = { Text("To") },
                            singleLine = true, isError = !DeviceRules.validTime(end),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DeviceRules.DAYS.forEach { (n, label) ->
                            FilterChip(selected = n in days, onClick = { if (n in days) days.remove(n) else days.add(n) },
                                label = { Text(label) })
                        }
                    }
                    if (start >= end && DeviceRules.validTime(start) && DeviceRules.validTime(end)) {
                        Hint("Times are within one day: for 22:00–06:00 add 22:00–23:59 and 00:00–06:00.")
                    }
                    TextButton(
                        onClick = {
                            val all = schedules.toList() + DeviceRules.Schedule(start, end, days.toList(), true)
                            run("Internet off $start–$end") { vm.deviceRules.setSchedules(client.mac, all) }
                        },
                        enabled = !busy && timesOk,
                    ) { Text("Add time", fontWeight = FontWeight.SemiBold) }

                    HorizontalDivider(Modifier.padding(vertical = 6.dp))

                    // ---- Websites ----
                    Section(Icons.Outlined.Language, Rose, "Blocked websites")
                    if (sites.isEmpty()) Hint("No websites blocked.")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        sites.forEach { s ->
                            InputChip(
                                selected = false,
                                onClick = {
                                    val rest = sites.toList() - s
                                    run("$s unblocked") { vm.deviceRules.setSites(client.mac, rest) }
                                },
                                label = { Text(s) },
                                trailingIcon = { Icon(Icons.Outlined.Close, "Remove", Modifier.size(16.dp)) },
                                enabled = !busy,
                            )
                        }
                    }
                    val clean = DeviceRules.cleanSite(site)
                    fun addSite() {
                        if (clean.length < 2 || clean in sites) return
                        val all = sites.toList() + clean
                        site = ""
                        run("$clean blocked") { vm.deviceRules.setSites(client.mac, all) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(site, { site = it }, Modifier.weight(1f),
                            label = { Text("Website or word, e.g. tiktok.com") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done))
                        TextButton(onClick = { addSite() }, enabled = !busy && clean.length >= 2 && clean !in sites) { Text("Block") }
                    }
                    Hint("Works for sites the router can see by name; apps using their own secure DNS may still get through.")

                    HorizontalDivider(Modifier.padding(vertical = 6.dp))

                    // ---- Fixed IP ----
                    Section(Icons.Outlined.PushPin, Sky, "Fixed IP address")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(st.fixedIp?.let { "Always $it" } ?: "Off", style = MaterialTheme.typography.bodyMedium)
                            Hint("Keeps speed limits and other IP rules on this device.")
                        }
                        Switch(
                            checked = st.fixedIp != null,
                            onCheckedChange = { on ->
                                if (on) run("${client.ip} fixed for ${client.name}") { vm.deviceRules.reserveIp(client.mac, client.ip) }
                                else run("Fixed IP removed") { vm.deviceRules.releaseIp(client.mac) }
                            },
                            enabled = !busy && client.ip.isNotBlank(),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun Section(icon: ImageVector, color: Color, title: String) {
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
