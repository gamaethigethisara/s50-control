package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.data.Client
import lk.thisara.s50control.data.SpeedLimiter
import lk.thisara.s50control.ui.theme.Amber
import lk.thisara.s50control.ui.theme.Rose
import java.util.Locale

private val PRESETS = listOf(1.0, 2.0, 5.0, 10.0, 20.0)

fun formatMbps(mbps: Double): String =
    if (mbps % 1.0 == 0.0) "${mbps.toInt()} Mbps" else String.format(Locale.US, "%.1f Mbps", mbps)

/** Choose a speed limit (in Mbps) for one device. [currentKBps] is its limit now, if any. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeedLimitDialog(
    client: Client,
    currentKBps: Int?,
    onSave: (kBps: Int) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val start = currentKBps?.let { SpeedLimiter.kBpsToMbps(it) }
    var text by remember { mutableStateOf(start?.let { kotlin.math.round(it).toInt().coerceAtLeast(1).toString() } ?: "") }
    val mbps = text.toIntOrNull()?.toDouble()
    val valid = mbps != null && mbps >= 1 && mbps <= 1000

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Speed, null, tint = Amber) },
        title = { Text("Speed limit") },
        text = {
            Column {
                Text("${client.name} · ${client.ip}", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PRESETS.forEach { p ->
                        FilterChip(
                            selected = mbps == p,
                            onClick = { text = p.toInt().toString() },
                            label = { Text(formatMbps(p)) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() }.take(4) },
                    label = { Text("Max speed (whole Mbps)") },
                    singleLine = true,
                    isError = text.isNotEmpty() && !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "The router's QoS limits this device's download and upload to this speed. " +
                        "Other devices aren't affected. The device also gets a fixed IP address, so the limit keeps working " +
                        "when this app is closed.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(SpeedLimiter.mbpsToKBps(mbps!!)) }, enabled = valid) { Text("Save") }
        },
        dismissButton = {
            if (currentKBps != null) TextButton(onClick = onRemove) { Text("Remove limit", color = Rose) }
            else TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
