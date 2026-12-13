package lk.thisara.s50control.ui.screens

import lk.thisara.s50control.ui.EmptyState
import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.SettingsInputAntenna
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiPassword
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import lk.thisara.s50control.data.Cmd
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.glassBorder
import lk.thisara.s50control.ui.glassCardColors
import lk.thisara.s50control.ui.GradientHeader
import lk.thisara.s50control.ui.IconBubble
import lk.thisara.s50control.ui.InfoRow
import lk.thisara.s50control.ui.theme.Amber
import lk.thisara.s50control.ui.theme.Emerald
import lk.thisara.s50control.ui.theme.Fuchsia
import lk.thisara.s50control.ui.theme.Gradients
import lk.thisara.s50control.ui.theme.Indigo
import lk.thisara.s50control.ui.theme.Orange
import lk.thisara.s50control.ui.theme.Poor
import lk.thisara.s50control.ui.theme.Rose
import lk.thisara.s50control.ui.theme.Sky
import lk.thisara.s50control.ui.theme.Slate
import lk.thisara.s50control.ui.theme.Teal
import lk.thisara.s50control.ui.theme.Violet
import org.json.JSONArray
import org.json.JSONObject

private data class Category(val title: String, val cmd: Int, val icon: ImageVector, val color: Color)
private data class Group(val name: String, val items: List<Category>)

/** Router settings shown read-only. To change them, use the web admin panel. */
private val groups = listOf(
    Group("Device", listOf(
        Category("Device information", Cmd.DEVICE_INFO, Icons.Outlined.Info, Violet),
        Category("Global status", Cmd.GETGLOBESTATUS, Icons.Outlined.Dashboard, Indigo),
        Category("Scheduled restart", Cmd.TIME_TO_RESTART, Icons.Outlined.Schedule, Amber),
        Category("System log", Cmd.SYS_LOG, Icons.AutoMirrored.Outlined.List, Slate),
    )),
    Group("Mobile network", listOf(
        Category("Signal details", Cmd.SYS_INFO_NETWORK, Icons.Outlined.SignalCellularAlt, Indigo),
        Category("Neighbouring cells", Cmd.GET_NEIGHBOR_INFO, Icons.Outlined.Radar, Sky),
        Category("APN", Cmd.APN_CONFIG, Icons.Outlined.SimCard, Teal),
        Category("Network mode and roaming", Cmd.NETWORKSET_MODE, Icons.Outlined.CellTower, Indigo),
        Category("Data usage limits", Cmd.FLOW_STATISTICS, Icons.Outlined.BarChart, Orange),
        Category("Antenna", Cmd.ANTENNA_MODE_SELECT, Icons.Outlined.SettingsInputAntenna, Sky),
        Category("Phone book", Cmd.GET_PHONE_BOOK, Icons.Outlined.Contacts, Orange),
    )),
    Group("Local network", listOf(
        Category("LAN and DHCP", Cmd.NETWORK_CONFIG, Icons.Outlined.Lan, Teal),
        Category("DHCP clients", Cmd.DHCPCLIENT_INFO, Icons.Outlined.Devices, Emerald),
        Category("Routing table", Cmd.ROUTER_TABLE, Icons.Outlined.AccountTree, Slate),
        Category("IP passthrough", Cmd.IP_PASSTHROUGH, Icons.Outlined.SettingsEthernet, Teal),
        Category("VPN", Cmd.VPN_CONFIG, Icons.Outlined.VpnKey, Violet),
        Category("SIP ALG", Cmd.SIP_ALG_CONFIG, Icons.Outlined.Phone, Sky),
    )),
    Group("Wi-Fi", listOf(
        Category("2.4 GHz advanced", Cmd.WIRELESS_ADVANCE, Icons.Outlined.Wifi, Teal),
        Category("5 GHz advanced", Cmd.WIRELESS5G_ADVANCE, Icons.Outlined.Wifi, Sky),
        Category("WPS", Cmd.WPS_CONFIG, Icons.Outlined.WifiPassword, Amber),
        Category("MAC filter", Cmd.WIRELESS_MACFILTER, Icons.Outlined.Block, Rose),
    )),
    Group("Security", listOf(
        Category("DMZ", Cmd.GET_DMZ, Icons.Outlined.Public, Rose),
        Category("UPnP", Cmd.FW_UPNP_STATUS, Icons.Outlined.Hub, Emerald),
        Category("Static ARP binding", Cmd.STATIC_ARP_BINDING, Icons.Outlined.Link, Slate),
        Category("DDoS protection", Cmd.DDOS_PROTECTION, Icons.Outlined.Shield, Emerald),
        Category("Remote web access", Cmd.REMOTE_WEBPORT_SETTING, Icons.Outlined.Lock, Rose),
        Category("Access control", Cmd.FW_ACCESS_CONTROL_SIMPLE, Icons.Outlined.Security, Fuchsia),
        Category("Parental control", Cmd.PARENT_CONTROL, Icons.Outlined.FamilyRestroom, Orange),
    )),
    Group("Management", listOf(
        Category("TR-069", Cmd.TR069_CONFIG, Icons.Outlined.ManageAccounts, Slate),
        Category("SNMP", Cmd.SNMP_SETTING, Icons.Outlined.Router, Slate),
    )),
)

@Composable
fun AdvancedViewerScreen(vm: AppViewModel, onBack: () -> Unit) {
    var open by remember { mutableStateOf<Int?>(null) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            GradientHeader(
                title = "Router settings",
                subtitle = "Read-only view of every section",
                colors = Gradients.More,
                navigation = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White) }
                },
            )
        }
        groups.forEach { g ->
            item {
                Text(g.name.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, top = 18.dp, bottom = 6.dp))
            }
            items(g.items) { c ->
                Card(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = glassCardColors(),
                    border = glassBorder(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Column {
                        Row(
                            Modifier.fillMaxWidth().clickable { open = if (open == c.cmd) null else c.cmd }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconBubble(c.icon, c.color, 38)
                            Spacer(Modifier.width(12.dp))
                            Text(c.title, Modifier.weight(1f), fontWeight = FontWeight.Medium)
                            Icon(if (open == c.cmd) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (open == c.cmd) CategoryBody(vm, c.cmd)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun CategoryBody(vm: AppViewModel, cmd: Int) {
    var rows by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(cmd) {
        try {
            val j = vm.router { call(cmd) }
            if (j.has("success") && !j.optBoolean("success") && j.optString("message").isNotBlank()) {
                error = "Not available on this router (${j.optString("message")})"
            } else rows = flatten(j).filter { (k, v) -> k !in setOf("success", "cmd") && v.isNotBlank() }
        } catch (e: Exception) { error = AppViewModel.friendly(e) }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        when {
            error != null -> Text(error!!, color = Poor, style = MaterialTheme.typography.bodySmall)
            rows == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            rows!!.isEmpty() -> Text("Nothing configured here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> rows!!.forEach { (k, v) -> InfoRow(prettyKey(k), v) }
        }
    }
}

private fun flatten(o: Any?, prefix: String = ""): List<Pair<String, String>> = when (o) {
    is JSONObject -> o.keys().asSequence().flatMap { k -> flatten(o.opt(k), if (prefix.isEmpty()) k else "$prefix.$k").asSequence() }.toList()
    is JSONArray -> (0 until o.length()).flatMap { i -> flatten(o.opt(i), "$prefix[${i + 1}]") }
    null, JSONObject.NULL -> emptyList()
    else -> listOf(prefix to o.toString().trim())
}

private fun prettyKey(k: String) = k.replace('_', ' ')
    .replace(Regex("([a-z])([A-Z])"), "$1 $2")
    .replaceFirstChar { it.uppercase() }

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebPanelScreen(vm: AppViewModel, onBack: () -> Unit) {
    if (vm.demoMode) {
        Column(Modifier.fillMaxSize()) {
            GradientHeader(
                title = "Web admin",
                subtitle = "Demo mode",
                colors = Gradients.More,
                navigation = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White) }
                },
            )
            EmptyState(Icons.Outlined.Public, "The router's own web page opens here when you sign in to a real router.")
        }
        return
    }
    var web by remember { mutableStateOf<WebView?>(null) }
    BackHandler { if (web?.canGoBack() == true) web?.goBack() else onBack() }
    Column(Modifier.fillMaxSize()) {
        GradientHeader(
            title = "Web admin",
            subtitle = "http://${vm.api.host}",
            colors = Gradients.More,
            navigation = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White) }
            },
        )
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    // Stay on the router: links to any other address aren't opened here.
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean =
                            request.url.host != vm.api.host
                    }
                    loadUrl("http://${vm.api.host}/")
                    web = this
                }
            },
        )
    }
}
