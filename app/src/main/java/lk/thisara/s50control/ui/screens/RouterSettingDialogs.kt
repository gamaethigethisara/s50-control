package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.theme.Emerald
import lk.thisara.s50control.ui.theme.Indigo
import lk.thisara.s50control.ui.theme.Rose
import org.json.JSONObject

private val ipRegex = Regex("""^((25[0-5]|2[0-4]\d|1?\d?\d)\.){3}(25[0-5]|2[0-4]\d|1?\d?\d)$""")

@Composable
private fun SwitchLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked, onChange)
    }
}

/** DMZ: forward all incoming traffic to one device. */
@Composable
fun DmzDialog(vm: AppViewModel, current: JSONObject?, onDone: (JSONObject) -> Unit, onDismiss: () -> Unit) {
    var on by remember { mutableStateOf(current?.optString("enabled") == "1") }
    var ip by remember { mutableStateOf(current?.optString("ip").orEmpty()) }
    val valid = !on || ipRegex.matches(ip.trim())
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Lan, null, tint = Rose) },
        title = { Text("DMZ host") },
        text = {
            Column {
                Text("Sends all incoming internet traffic to one device. It exposes that device, so use it only when you need it.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                SwitchLine("Enable DMZ", on) { on = it }
                if (on) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(ip, { ip = it.trim() }, label = { Text("Device IP address") }, singleLine = true,
                        placeholder = { Text("192.168.8.100") }, isError = !valid,
                        supportingText = { if (!valid) Text("Enter a valid IP address") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.action("DMZ saved") {
                    vm.router { setDmz(on, ip.trim()) }
                    onDone(JSONObject().put("enabled", if (on) "1" else "0").put("ip", ip.trim()))
                }
                onDismiss()
            }, enabled = valid) { Text("Save", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** HTTPS port for reaching the admin page from outside the home network. */
@Composable
fun RemotePortDialog(vm: AppViewModel, current: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var port by remember { mutableStateOf(current) }
    val n = port.toIntOrNull()
    val valid = n != null && n in 1..65535 && n != 80
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Lock, null, tint = Indigo) },
        title = { Text("Remote access port") },
        text = {
            Column {
                Text("The HTTPS port used to open the admin page from outside your network. From home you can keep using the normal address.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(port, { port = it.filter(Char::isDigit).take(5) }, label = { Text("Port") }, singleLine = true,
                    isError = port.isNotEmpty() && !valid,
                    supportingText = { Text("1–65535, not 80") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.action("Remote access port saved") { vm.router { setRemotePort(n!!) }; onDone(port) }
                onDismiss()
            }, enabled = valid) { Text("Save", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private val weekdays = listOf("1" to "Mon", "2" to "Tue", "3" to "Wed", "4" to "Thu", "5" to "Fri", "6" to "Sat", "7" to "Sun")

/** Automatic restart on chosen days at a set time. */
@Composable
fun RestartScheduleDialog(vm: AppViewModel, current: JSONObject?, onDone: (JSONObject) -> Unit, onDismiss: () -> Unit) {
    var on by remember { mutableStateOf(current?.optString("timrRestartSwitch") == "1") }
    var hour by remember { mutableIntStateOf(current?.optString("restartHour")?.toIntOrNull() ?: 3) }
    var minute by remember { mutableIntStateOf(current?.optString("restartMinute")?.toIntOrNull() ?: 0) }
    val days = remember {
        mutableStateListOf<String>().apply {
            addAll(current?.optString("restartWeek").orEmpty().map { it.toString() }.filter { it in "1234567" })
        }
    }
    val valid = !on || days.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Schedule, null, tint = Indigo) },
        title = { Text("Scheduled restart") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("A regular restart can keep the connection stable.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                SwitchLine("Restart automatically", on) { on = it }
                if (on) {
                    Spacer(Modifier.height(12.dp))
                    Text("Time", style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Stepper(hour, 0, 23) { hour = it }
                        Text(":", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp))
                        Stepper(minute, 0, 55, step = 5) { minute = it }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Days", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        weekdays.take(4).forEach { (v, label) -> DayChip(label, v in days) { if (v in days) days.remove(v) else days.add(v) } }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        weekdays.drop(4).forEach { (v, label) -> DayChip(label, v in days) { if (v in days) days.remove(v) else days.add(v) } }
                        TextButton(onClick = { days.clear(); days.addAll(weekdays.map { it.first }) }) { Text("Every day") }
                    }
                    if (days.isEmpty()) Text("Choose at least one day", color = Rose, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val chosen = days.toList()
                vm.action(if (on) "Restart scheduled for %02d:%02d".format(hour, minute) else "Scheduled restart turned off") {
                    vm.router { setRestartSchedule(on, hour, minute, chosen) }
                    onDone(JSONObject().put("timrRestartSwitch", if (on) "1" else "0")
                        .put("restartHour", "%02d".format(hour)).put("restartMinute", "%02d".format(minute))
                        .put("restartWeek", chosen.sorted().joinToString("")))
                }
                onDismiss()
            }, enabled = valid) { Text("Save", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun DayChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@Composable
private fun Stepper(value: Int, min: Int, max: Int, step: Int = 1, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { onChange(if (value - step < min) max - (max % step) else value - step) }, shape = CircleShape) { Text("−") }
        Text("%02d".format(value), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp))
        OutlinedButton(onClick = { onChange(if (value + step > max) min else value + step) }, shape = CircleShape) { Text("+") }
    }
}

/** The router's Traffic Settings: monthly statistics, limit, warning level and cut-off. */
@Composable
fun TrafficSettingsDialog(vm: AppViewModel, current: JSONObject, onDone: () -> Unit, onDismiss: () -> Unit) {
    var on by remember { mutableStateOf(current.optString("flow_statistics_switch") == "1") }
    var total by remember { mutableStateOf(current.optString("usr_total_flow").takeIf { (it.toDoubleOrNull() ?: 0.0) > 0 } ?: "") }
    var totalUnit by remember { mutableStateOf(current.optString("totalFlowUnit").ifBlank { "GB" }.uppercase()) }
    var used by remember { mutableStateOf(current.optString("sys_used_flow").ifBlank { "0" }) }
    var usedUnit by remember { mutableStateOf(current.optString("usedFlowUnit").ifBlank { "GB" }.uppercase()) }
    var warn by remember { mutableStateOf(current.optString("usr_flow_warning_percent").takeIf { (it.toIntOrNull() ?: 0) > 0 } ?: "90") }
    var stop by remember { mutableStateOf(current.optString("internet_limit_switch") == "1") }

    val totalOk = !on || (total.toDoubleOrNull()?.let { it >= 1 && it <= 9999 } == true)
    val warnOk = !on || (warn.toIntOrNull()?.let { it in 1..100 } == true)
    val usedOk = !on || used.toDoubleOrNull() != null

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.CalendarMonth, null, tint = Emerald) },
        title = { Text("Traffic settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("The router counts monthly usage itself, even when this app is closed.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                SwitchLine("Record monthly usage", on) { on = it }
                if (on) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(total, { total = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Monthly plan") },
                            singleLine = true, isError = !totalOk, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        Spacer(Modifier.width(8.dp))
                        UnitPicker(totalUnit) { totalUnit = it }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(used, { used = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Already used") },
                            singleLine = true, isError = !usedOk, modifier = Modifier.weight(1f),
                            supportingText = { Text("Correct it to match your operator") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        Spacer(Modifier.width(8.dp))
                        UnitPicker(usedUnit) { usedUnit = it }
                    }
                    OutlinedTextField(warn, { warn = it.filter(Char::isDigit).take(3) }, label = { Text("Warn me at (%)") },
                        singleLine = true, isError = !warnOk, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Spacer(Modifier.height(8.dp))
                    SwitchLine("Stop internet at the limit", stop) { stop = it }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.action("Traffic settings saved") {
                    vm.router {
                        setFlowStats(current, on, total.ifBlank { current.optString("usr_total_flow") }, totalUnit,
                            used.ifBlank { "0" }, usedUnit, warn.ifBlank { "90" }, stop)
                    }
                    onDone()
                }
                onDismiss()
            }, enabled = totalOk && warnOk && usedOk) { Text("Save", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitPicker(unit: String, onChange: (String) -> Unit) {
    val options = listOf("MB", "GB")
    SingleChoiceSegmentedButtonRow {
        options.forEachIndexed { i, u ->
            SegmentedButton(selected = unit == u, onClick = { onChange(u) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size)) { Text(u) }
        }
    }
}
