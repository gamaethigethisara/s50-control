package lk.thisara.s50control.ui.screens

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
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.StatusPill
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.theme.Sky
import lk.thisara.s50control.ui.theme.Violet

/** Samples kept for the live speed graph (2 s apart, so about 2 minutes). */
const val SPEED_HISTORY = 60

/** Formats bits per second as Kbps / Mbps. */
fun formatSpeed(bps: Double): Pair<String, String> = when {
    bps >= 1_000_000 -> (if (bps >= 100_000_000) "%.0f" else "%.1f").format(bps / 1_000_000) to "Mbps"
    bps >= 1_000 -> "%.0f".format(bps / 1_000) to "Kbps"
    else -> "%.0f".format(bps) to "bps"
}

fun speedText(bps: Double) = formatSpeed(bps).let { "${it.first} ${it.second}" }

@Composable
fun SpeedCard(down: Double?, up: Double?, downHistory: List<Double>, upHistory: List<Double>) {
    val peakDown = downHistory.maxOrNull() ?: 0.0
    val peakUp = upHistory.maxOrNull() ?: 0.0
    val avgDown = if (downHistory.isEmpty()) 0.0 else downHistory.average()
    AppCard("Live speed", Icons.Outlined.Speed, Sky,
        trailing = { StatusPill(if (down == null) "Measuring…" else "Live", Good) }) {

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SpeedTile("Download", down, Icons.Outlined.ArrowDownward, Sky, Modifier.weight(1f))
            SpeedTile("Upload", up, Icons.Outlined.ArrowUpward, Violet, Modifier.weight(1f))
        }

        Spacer(Modifier.height(14.dp))
        SpeedGraph(downHistory, upHistory)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Dot(Sky); Text(" Download", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(14.dp))
            Dot(Violet); Text(" Upload", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text("Last 2 minutes", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("Peak download", speedText(peakDown), Modifier.weight(1f))
            MiniStat("Peak upload", speedText(peakUp), Modifier.weight(1f))
            MiniStat("Average", speedText(avgDown), Modifier.weight(1f))
        }
        Text("Total traffic of every device using this router, measured every 2 seconds.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun SpeedTile(label: String, bps: Double?, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, modifier: Modifier) {
    val (value, unit) = if (bps == null) "—" to "" else formatSpeed(bps)
    Card(modifier, shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.10f))) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = color)
                Spacer(Modifier.width(4.dp))
                Text(unit, style = MaterialTheme.typography.bodyMedium, color = color, modifier = Modifier.padding(bottom = 4.dp))
            }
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
        contentAlignment = Alignment.TopStart,
    ) {
        Canvas(Modifier.fillMaxWidth().height(110.dp).padding(horizontal = 8.dp, vertical = 10.dp)) {
            for (f in listOf(0.25f, 0.5f, 0.75f)) {
                drawLine(grid, Offset(0f, size.height * f), Offset(size.width, size.height * f), strokeWidth = 1f)
            }
            fun points(values: List<Double>): List<Offset> {
                val step = size.width / (SPEED_HISTORY - 1)
                val start = (SPEED_HISTORY - values.size) * step
                return values.mapIndexed { i, v -> Offset(start + i * step, size.height * (1f - (v / max).toFloat().coerceIn(0f, 1f))) }
            }
            fun series(values: List<Double>, color: Color, fill: Boolean) {
                if (values.size < 2) return
                val pts = points(values)
                val line = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
                if (fill) {
                    val area = Path().apply {
                        addPath(line); lineTo(pts.last().x, size.height); lineTo(pts.first().x, size.height); close()
                    }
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
private fun MiniStat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
}
