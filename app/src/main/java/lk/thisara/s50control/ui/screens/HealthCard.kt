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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.StatusPill
import lk.thisara.s50control.ui.theme.Fair
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.theme.Poor
import lk.thisara.s50control.ui.theme.Sky
import lk.thisara.s50control.ui.theme.Violet
import org.json.JSONObject

/** CPU, memory and storage figures parsed from the router's device-info response (cmd 207). */
data class Health(
    val cpuPercent: Float?,
    val load1: Float?, val load5: Float?, val load15: Float?,
    val memTotalKb: Long?, val memFreeKb: Long?, val memCacheKb: Long?,
    val flashTotalKb: Long?, val flashFreeKb: Long?,
) {
    /** Memory really held by programs: total minus free minus reclaimable cache. */
    val memUsedKb: Long? get() = if (memTotalKb == null || memFreeKb == null) null
        else (memTotalKb - memFreeKb - (memCacheKb ?: 0)).coerceAtLeast(0)
    val memPercent: Float? get() = memUsedKb?.let { u -> memTotalKb?.takeIf { it > 0 }?.let { u * 100f / it } }
    val flashUsedKb: Long? get() = if (flashTotalKb == null || flashFreeKb == null) null else flashTotalKb - flashFreeKb
    val flashPercent: Float? get() = flashUsedKb?.let { u -> flashTotalKb?.takeIf { it > 0 }?.let { u * 100f / it } }

    companion object {
        private fun kb(s: String) = Regex("""\d+""").find(s)?.value?.toLongOrNull()

        fun from(d: JSONObject): Health {
            // "memory": "total kB, free kB, cache kB, ..." as shown on the router's Device page.
            val mem = d.optString("memory").split(",").map { kb(it) }
            val loads = d.optString("cpuload").split(",").map { it.trim().toFloatOrNull() }
            return Health(
                cpuPercent = d.optString("cpu_usage").toFloatOrNull(),
                load1 = loads.getOrNull(0), load5 = loads.getOrNull(1), load15 = loads.getOrNull(2),
                memTotalKb = mem.getOrNull(0),
                memFreeKb = mem.getOrNull(1) ?: kb(d.optString("memoryFree")),
                memCacheKb = mem.getOrNull(2),
                flashTotalKb = kb(d.optString("flash_total")),
                flashFreeKb = kb(d.optString("flash_availeble")),
            )
        }
    }
}

private fun levelColor(p: Float?) = when {
    p == null -> Color.Gray
    p < 60 -> Good
    p < 85 -> Fair
    else -> Poor
}

private fun levelText(p: Float?) = when {
    p == null -> "—"
    p < 60 -> "Normal"
    p < 85 -> "Busy"
    else -> "High"
}

private fun mb(kb: Long?) = if (kb == null) "—" else if (kb >= 1024 * 1024) "%.1f GB".format(kb / 1048576f) else "%.0f MB".format(kb / 1024f)

@Composable
fun HealthCard(h: Health, cpuHistory: List<Float>, memHistory: List<Float>) {
    val worst = listOfNotNull(h.cpuPercent, h.memPercent).maxOrNull()
    AppCard("Router health", Icons.Outlined.MonitorHeart, Violet,
        trailing = { StatusPill(if (worst == null) "Checking…" else if (worst < 60) "Healthy" else if (worst < 85) "Busy" else "Overloaded", levelColor(worst)) }) {

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Gauge("CPU", h.cpuPercent, "${levelText(h.cpuPercent)}")
            Gauge("Memory", h.memPercent, "${mb(h.memUsedKb)} used")
            Gauge("Storage", h.flashPercent, "${mb(h.flashFreeKb)} free")
        }

        Spacer(Modifier.height(16.dp))
        Text("Last few minutes", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Sparkline(cpuHistory, memHistory)
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            LegendDot(Violet, "CPU"); Spacer(Modifier.width(16.dp)); LegendDot(Sky, "Memory")
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(10.dp))

        UsageBar("Memory", h.memPercent,
            "${mb(h.memUsedKb)} in use · ${mb(h.memFreeKb)} free · ${mb(h.memCacheKb)} cache · ${mb(h.memTotalKb)} total")
        Spacer(Modifier.height(10.dp))
        UsageBar("Storage", h.flashPercent, "${mb(h.flashUsedKb)} used of ${mb(h.flashTotalKb)}")
        Spacer(Modifier.height(10.dp))
        if (h.load1 != null) {
            Text("System load (1 · 5 · 15 min)", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("%.2f · %.2f · %.2f".format(h.load1, h.load5 ?: 0f, h.load15 ?: 0f),
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text("How many tasks were waiting for the processor on average. Higher means the router is busier.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Gauge(label: String, percent: Float?, caption: String) {
    val target = (percent ?: 0f).coerceIn(0f, 100f) / 100f
    val sweep by animateFloatAsState(target, animationSpec = tween(700), label = "gauge")
    val color = levelColor(percent)
    val track = MaterialTheme.colorScheme.surfaceVariant
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(88.dp)) {
                val stroke = 9.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 135f, 270f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                drawArc(color, 135f, 270f * sweep, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (percent == null) "—" else "${percent.toInt()}%", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, color = color)
            }
        }
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center)
    }
}

@Composable
private fun Sparkline(cpu: List<Float>, mem: List<Float>) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier.fillMaxWidth().height(70.dp).clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center,
    ) {
        if (cpu.size < 2 && mem.size < 2) {
            Text("Collecting data…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Canvas(Modifier.fillMaxWidth().height(70.dp).padding(horizontal = 8.dp, vertical = 8.dp)) {
            for (f in listOf(0.25f, 0.5f, 0.75f)) {
                drawLine(grid, Offset(0f, size.height * f), Offset(size.width, size.height * f), strokeWidth = 1f)
            }
            fun line(values: List<Float>, color: Color) {
                if (values.size < 2) return
                val step = size.width / (HISTORY_SIZE - 1)
                val start = (HISTORY_SIZE - values.size) * step
                val path = Path()
                values.forEachIndexed { i, v ->
                    val x = start + i * step
                    val y = size.height * (1f - v.coerceIn(0f, 100f) / 100f)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            }
            line(mem, Sky)
            line(cpu, Violet)
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
    Spacer(Modifier.width(6.dp))
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun UsageBar(label: String, percent: Float?, detail: String) {
    val color = levelColor(percent)
    val fraction by animateFloatAsState(((percent ?: 0f) / 100f).coerceIn(0f, 1f), tween(700), label = "bar")
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(if (percent == null) "—" else "${percent.toInt()}%", style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold, color = color)
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(color.copy(alpha = 0.15f))) {
            Box(Modifier.fillMaxWidth(fraction).height(8.dp).clip(CircleShape).background(color))
        }
        Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 3.dp))
    }
}

/** Number of samples kept for the history graph (5 s apart, so about 5 minutes). */
const val HISTORY_SIZE = 60
