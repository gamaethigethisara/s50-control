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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.delay
import lk.thisara.s50control.data.Cmd
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.ErrorBanner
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
import lk.thisara.s50control.ui.theme.Slate
import lk.thisara.s50control.ui.theme.Teal
import lk.thisara.s50control.ui.theme.Violet
import org.json.JSONObject

/** Router values in MB (as the router reports them) shown as MB or GB. */
private fun mbText(mb: Double?): String = when {
    mb == null -> "—"
    mb >= 1024 -> "%.2f GB".format(mb / 1024)
    else -> "%.1f MB".format(mb)
}

private fun withUnit(value: String, unit: String): Double? {
    val v = value.toDoubleOrNull() ?: return null
    return when (unit.uppercase()) { "GB" -> v * 1024; "KB" -> v / 1024; else -> v }
}

@Composable
fun DataScreen(vm: AppViewModel, nav: NavController) {
    var net by remember { mutableStateOf<JSONObject?>(null) }       // cmd 205
    var stats by remember { mutableStateOf<JSONObject?>(null) }     // cmd 355
    var extra by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) } // cmd 18 / 203
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload) {
        // Extra router records are fetched once; the main figures refresh every 10 seconds.
        val more = mutableListOf<Pair<String, String>>()
        for (cmd in listOf(Cmd.FLOW_INFO, Cmd.FLOW_MONITORING)) {
            runCatching { vm.router { call(cmd) } }.onSuccess { j ->
                if (j.optBoolean("success", true)) more += routerFields(j)
            }
        }
        extra = more
        while (true) {
            try {
                net = vm.router { signal() }
                stats = vm.router { call(Cmd.FLOW_STATISTICS) }
                error = null
            } catch (e: Exception) { error = AppViewModel.friendly(e) }
            delay(10_000)
        }
    }

    val sys = vm.sys
    val dlMb = net?.optString("flow_dl")?.toDoubleOrNull()
    val ulMb = net?.optString("flow_ul")?.toDoubleOrNull()
    val sessionMb = if (dlMb != null && ulMb != null) dlMb + ulMb else null
    val monthMb = net?.optString("mon_total_flow")?.toDoubleOrNull()
    val uptime = sys?.optString("uptime")?.substringAfter("up ")?.substringBefore(",")?.trim().orEmpty()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        GradientHeader(
            title = "Data usage",
            subtitle = "Recorded by the router",
            colors = Gradients.Data,
            actions = { IconButton(onClick = { reload++ }) { Icon(Icons.Outlined.Refresh, "Refresh", tint = Color.White) } },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeaderStat("Since start", mbText(sessionMb), Modifier.weight(1f))
                HeaderStat("This month", mbText(monthMb), Modifier.weight(1f))
                HeaderStat("Running for", uptime.ifBlank { "—" }, Modifier.weight(1f))
            }
        }
        if (net == null && error == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
        error?.let { ErrorBanner(it) }

        // ---- Since the router started (router's own counters) ----
        AppCard("Since the router started", Icons.Outlined.Router, Teal) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Downloaded", mbText(dlMb), Icons.Outlined.Download, Sky, Modifier.weight(1f))
                StatTile("Uploaded", mbText(ulMb), Icons.Outlined.Upload, Violet, Modifier.weight(1f))
            }
            if (dlMb != null && ulMb != null) {
                Spacer(Modifier.height(12.dp))
                SplitBar(dlMb, ulMb)
            }
            Spacer(Modifier.height(8.dp))
            InfoRow("Total", mbText(sessionMb))
            InfoRow("Running for", uptime)
            sys?.let {
                InfoRow("WAN bytes received", formatBytes(it.optString("wanRxBytes").toDoubleOrNull() ?: 0.0))
                InfoRow("WAN bytes sent", formatBytes(it.optString("wanTxBytes").toDoubleOrNull() ?: 0.0))
                InfoRow("Packets received / sent", "${it.optString("wanRxPackets")} / ${it.optString("wanTxPackets")}")
            }
            Text("The router resets these counters when it restarts.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp))
        }

        // ---- Router's traffic statistics (monthly counter and limit) ----
        stats?.let { st -> TrafficStatsCard(st, monthMb, onOpenWeb = { nav.navigate("web") }) }

        // ---- Any other traffic records the router keeps ----
        if (extra.isNotEmpty()) {
            AppCard("Other router records", Icons.Outlined.BarChart, Slate) {
                extra.forEach { (k, v) -> InfoRow(k, v) }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun TrafficStatsCard(st: JSONObject, monthMb: Double?, onOpenWeb: () -> Unit) {
    val on = st.optString("flow_statistics_switch") == "1"
    val limitOn = st.optString("internet_limit_switch") == "1"
    val usedMb = withUnit(st.optString("sys_used_flow"), st.optString("usedFlowUnit")) ?: monthMb
    val totalMb = withUnit(st.optString("usr_total_flow"), st.optString("totalFlowUnit"))?.takeIf { it > 0 }
    val warnPct = st.optString("usr_flow_warning_percent").toIntOrNull()?.takeIf { it > 0 }
    val fraction = if (usedMb != null && totalMb != null) (usedMb / totalMb).toFloat() else null
    val color = when { fraction == null -> Emerald; fraction < 0.7f -> Good; fraction < 0.9f -> Fair; else -> Poor }

    AppCard("Monthly traffic statistics", Icons.Outlined.CalendarMonth, Emerald,
        trailing = { StatusPill(if (on) "On" else "Off", if (on) Good else Slate) }) {
        if (!on) {
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                    .background(Amber.copy(alpha = 0.12f)).padding(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(Icons.Outlined.Info, null, tint = Amber)
                Spacer(Modifier.width(10.dp))
                Text("The router isn't recording monthly usage yet. Turn on traffic statistics in the web admin " +
                    "(Internet Function → Traffic Settings) and the figures will show here.",
                    style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(10.dp))
            Button(onClick = onOpenWeb, colors = ButtonDefaults.buttonColors(containerColor = Emerald),
                shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Icon(Icons.Outlined.Public, null); Spacer(Modifier.width(8.dp)); Text("Open web admin")
            }
        } else {
            if (fraction != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UsageRing(fraction, color)
                    Spacer(Modifier.width(18.dp))
                    Column {
                        Text(mbText(usedMb), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = color)
                        Text("of ${mbText(totalMb)} used", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Text("${mbText((totalMb!! - usedMb!!).coerceAtLeast(0.0))} left", fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(10.dp))
            } else {
                InfoRow("Used this month", mbText(usedMb))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(6.dp))
            InfoRow("Monthly limit", if (totalMb != null) mbText(totalMb) else "Not set")
            InfoRow("Warn at", warnPct?.let { "$it%" } ?: "—")
            InfoRow("Stop internet at limit", if (limitOn) "On" else "Off")
        }
    }
}

/** Non-empty, human-readable fields from a router response. */
private fun routerFields(j: JSONObject): List<Pair<String, String>> {
    val skip = setOf("success", "cmd", "message", "sessionId")
    return j.keys().asSequence().filter { it !in skip }.mapNotNull { k ->
        val v = j.opt(k)
        if (v is JSONObject || v is org.json.JSONArray) null
        else v?.toString()?.trim()?.takeIf { it.isNotEmpty() && it != "null" }?.let { pretty(k) to it }
    }.toList()
}

private fun pretty(k: String) = k.replace('_', ' ')
    .replace(Regex("([a-z])([A-Z])"), "$1 $2")
    .replaceFirstChar { it.uppercase() }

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
private fun SplitBar(dl: Double, ul: Double) {
    val total = (dl + ul).coerceAtLeast(0.0001)
    val down = (dl / total).toFloat()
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

