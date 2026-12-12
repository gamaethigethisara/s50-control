package lk.thisara.s50control.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.GradientHeader
import lk.thisara.s50control.ui.HeaderStat
import lk.thisara.s50control.ui.InfoRow
import lk.thisara.s50control.ui.StatTile
import lk.thisara.s50control.ui.StatusPill
import lk.thisara.s50control.ui.formatBytes
import lk.thisara.s50control.ui.theme.Amber
import lk.thisara.s50control.ui.theme.Emerald
import lk.thisara.s50control.ui.theme.Fair
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.theme.Gradients
import lk.thisara.s50control.ui.theme.Poor
import lk.thisara.s50control.ui.theme.Sky
import lk.thisara.s50control.ui.theme.Teal
import lk.thisara.s50control.ui.theme.Violet
import java.time.format.DateTimeFormatter

private val dateFmt = DateTimeFormatter.ofPattern("d MMM")

@Composable
fun DataScreen(vm: AppViewModel) {
    @Suppress("UNUSED_VARIABLE") val tick = vm.usageTick // recompose on every reading
    val plan = vm.dataPlan
    var editPlan by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    val used = plan.periodTotal
    val hasPlan = plan.planGb > 0f
    val fraction = if (hasPlan) (used.toDouble() / plan.planBytes).toFloat() else 0f
    val left = (plan.planBytes - used).coerceAtLeast(0)
    val usageColor = when { !hasPlan -> Teal; fraction < 0.7f -> Good; fraction < 0.9f -> Fair; else -> Poor }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        GradientHeader(
            title = "Data usage",
            subtitle = "${plan.periodStart.format(dateFmt)} – ${plan.periodEnd.format(dateFmt)} billing period",
            colors = Gradients.Data,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeaderStat("Used", formatBytes(used.toDouble()), Modifier.weight(1f))
                HeaderStat(if (hasPlan) "Left" else "Plan", if (hasPlan) formatBytes(left.toDouble()) else "Not set", Modifier.weight(1f))
                HeaderStat("Days left", plan.daysLeft.toString(), Modifier.weight(0.8f))
            }
        }

        // ---- Plan ----
        AppCard("Data plan", Icons.Outlined.DataUsage, Emerald,
            trailing = {
                if (hasPlan) StatusPill(
                    when { fraction < 0.7f -> "On track"; fraction < 1f -> "Running low"; else -> "Limit reached" }, usageColor)
            }) {
            if (hasPlan) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UsageRing(fraction, usageColor)
                    Spacer(Modifier.width(18.dp))
                    Column {
                        Text(formatBytes(used.toDouble()), style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold, color = usageColor)
                        Text("of ${trimGb(plan.planGb)} GB used", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Text("${formatBytes(left.toDouble())} left", fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(14.dp))
                val daily = if (plan.daysElapsed > 0) used / plan.daysElapsed else used
                val allowance = if (plan.daysLeft > 0) left / plan.daysLeft else left
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Daily average", formatBytes(daily.toDouble()), Icons.Outlined.ShowChart, Sky, Modifier.weight(1f))
                    StatTile("Can use per day", formatBytes(allowance.toDouble()), Icons.Outlined.Schedule, Violet, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                val projected = plan.projectedTotal
                val over = projected > plan.planBytes
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                        .background((if (over) Poor else Good).copy(alpha = 0.10f)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.TrendingUp, null, tint = if (over) Poor else Good)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (over) "At this rate you'll use about ${formatBytes(projected.toDouble())} and run out before ${plan.periodEnd.format(dateFmt)}."
                        else "At this rate you'll use about ${formatBytes(projected.toDouble())} by ${plan.periodEnd.format(dateFmt)}.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(8.dp))
                InfoRow("Renews on", "${plan.periodEnd.format(dateFmt)} (day ${plan.resetDay} of each month)")
            } else {
                Text("Add your package size and renewal day to see how much data is left and how fast you're using it.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                InfoRow("Used this period", formatBytes(used.toDouble()))
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { editPlan = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald),
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.weight(1f).height(48.dp),
                ) { Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(if (hasPlan) "Edit plan" else "Set data plan", maxLines = 1) }
                OutlinedButton(
                    onClick = { confirmReset = true },
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.weight(1f).height(48.dp),
                ) { Icon(Icons.Outlined.RestartAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Reset count", maxLines = 1) }
            }
        }

        // ---- This period breakdown ----
        AppCard("This period", Icons.Outlined.CalendarMonth, Teal) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Downloaded", formatBytes(plan.periodRx.toDouble()), Icons.Outlined.Download, Sky, Modifier.weight(1f))
                StatTile("Uploaded", formatBytes(plan.periodTx.toDouble()), Icons.Outlined.Upload, Violet, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            SplitBar(plan.periodRx, plan.periodTx)
        }

        // ---- Live speed ----
        AppCard("Live speed", Icons.Outlined.ShowChart, Sky,
            trailing = { StatusPill(if (vm.speedDown == null) "Measuring…" else "Live", Good) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Download", vm.speedDown?.let { speedText(it) } ?: "—", Icons.Outlined.Download, Sky, Modifier.weight(1f))
                StatTile("Upload", vm.speedUp?.let { speedText(it) } ?: "—", Icons.Outlined.Upload, Violet, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            SpeedGraph(vm.speedDownHistory, vm.speedUpHistory)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Dot(Sky); Text(" Download", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(14.dp))
                Dot(Violet); Text(" Upload", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text("Last 2 minutes", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // ---- Since router start ----
        val sys = vm.sys
        AppCard("Since the router started", Icons.Outlined.Router, Amber) {
            val rx = sys?.optString("wanRxBytes")?.toDoubleOrNull() ?: 0.0
            val tx = sys?.optString("wanTxBytes")?.toDoubleOrNull() ?: 0.0
            InfoRow("Downloaded", formatBytes(rx))
            InfoRow("Uploaded", formatBytes(tx))
            InfoRow("Total", formatBytes(rx + tx))
            InfoRow("Running for", sys?.optString("uptime")?.substringAfter("up ")?.substringBefore(",")?.trim().orEmpty())
        }

        Text(
            "Usage is counted from the router's own traffic counters, so it includes every connected device. " +
                "It may differ a little from your operator's figures.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
        Spacer(Modifier.height(8.dp))
    }

    if (editPlan) PlanDialog(vm, onDismiss = { editPlan = false })
    if (confirmReset) {
        ConfirmDialog(
            "Reset this period's count?",
            "Usage for this billing period starts again from zero. Use this if it doesn't match your operator.",
            "Reset", icon = Icons.Outlined.RestartAlt,
            onConfirm = { plan.resetPeriod(); vm.toast = "Usage count reset" },
            onDismiss = { confirmReset = false },
        )
    }
}

@Composable
private fun PlanDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val plan = vm.dataPlan
    var gb by remember { mutableStateOf(if (plan.planGb > 0) trimGb(plan.planGb) else "") }
    var day by remember { mutableIntStateOf(plan.resetDay) }
    val gbValue = gb.toFloatOrNull()
    val valid = gbValue != null && gbValue > 0f && gbValue < 100_000f

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.DataUsage, null, tint = Emerald) },
        title = { Text("Your data plan") },
        text = {
            Column {
                OutlinedTextField(
                    gb, { gb = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Package size (GB)") }, singleLine = true,
                    placeholder = { Text("40") },
                    isError = gb.isNotEmpty() && !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                Text("Renews on day $day of each month", style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { if (day > 1) day-- }, shape = CircleShape) { Text("−") }
                    Text(day.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 20.dp))
                    OutlinedButton(onClick = { if (day < 28) day++ }, shape = CircleShape) { Text("+") }
                }
                Text("Pick 1–28. Use the day your operator resets the package.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                plan.planGb = gbValue ?: 0f
                plan.resetDay = day
                vm.toast = "Data plan saved"
                onDismiss()
            }, enabled = valid) { Text("Save", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun UsageRing(fraction: Float, color: Color) {
    val sweep by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(800), label = "ring")
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(104.dp)) {
            val stroke = 12.dp.toPx()
            val inset = stroke / 2
            val arc = Size(size.width - stroke, size.height - stroke)
            drawArc(track, -90f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
            drawArc(color, -90f, 360f * sweep, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text("${(fraction * 100).toInt()}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun SplitBar(rx: Long, tx: Long) {
    val total = (rx + tx).coerceAtLeast(1)
    val down = rx.toFloat() / total
    Column {
        Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape)) {
            if (down > 0f) Box(Modifier.weight(down.coerceAtLeast(0.001f)).height(10.dp).background(Sky))
            if (down < 1f) Box(Modifier.weight((1f - down).coerceAtLeast(0.001f)).height(10.dp).background(Violet))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text("Download ${(down * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = Sky, modifier = Modifier.weight(1f))
            Text("Upload ${((1f - down) * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = Violet)
        }
    }
}

@Composable
private fun SpeedGraph(down: List<Double>, up: List<Double>) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val max = maxOf(down.maxOrNull() ?: 0.0, up.maxOrNull() ?: 0.0, 1_000_000.0) * 1.15
    Box(
        Modifier.fillMaxWidth().height(110.dp).clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    ) {
        Canvas(Modifier.fillMaxWidth().height(110.dp).padding(horizontal = 8.dp, vertical = 10.dp)) {
            for (f in listOf(0.25f, 0.5f, 0.75f)) {
                drawLine(grid, Offset(0f, size.height * f), Offset(size.width, size.height * f), strokeWidth = 1f)
            }
            fun series(values: List<Double>, color: Color, fill: Boolean) {
                if (values.size < 2) return
                val step = size.width / (SPEED_HISTORY - 1)
                val start = (SPEED_HISTORY - values.size) * step
                val pts = values.mapIndexed { i, v -> Offset(start + i * step, size.height * (1f - (v / max).toFloat().coerceIn(0f, 1f))) }
                val line = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
                if (fill) {
                    val area = Path().apply { addPath(line); lineTo(pts.last().x, size.height); lineTo(pts.first().x, size.height); close() }
                    drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0.02f))))
                }
                drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            }
            series(down, Sky, fill = true)
            series(up, Violet, fill = false)
        }
        Text(speedText(max / 1.15), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 10.dp, top = 4.dp))
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
}

private fun trimGb(v: Float): String = if (v % 1f == 0f) v.toInt().toString() else v.toString()
