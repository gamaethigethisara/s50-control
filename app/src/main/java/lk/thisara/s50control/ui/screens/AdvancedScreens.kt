package lk.thisara.s50control.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import lk.thisara.s50control.data.Cmd
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.InfoRow
import org.json.JSONArray
import org.json.JSONObject

/** Router eke settings categories (read-only). Wenas karanna "Full web admin panel" eka use karanna. */
private val categories = listOf(
    "Device information" to Cmd.DEVICE_INFO,
    "Mobile network / signal" to Cmd.SYS_INFO_NETWORK,
    "Neighbour cells" to Cmd.GET_NEIGHBOR_INFO,
    "APN" to Cmd.APN_CONFIG,
    "Network mode / roaming" to Cmd.NETWORKSET_MODE,
    "Data usage limits" to Cmd.FLOW_STATISTICS,
    "LAN / DHCP" to Cmd.NETWORK_CONFIG,
    "DHCP clients" to Cmd.DHCPCLIENT_INFO,
    "2.4G Wi-Fi advanced" to Cmd.WIRELESS_ADVANCE,
    "5G Wi-Fi advanced" to Cmd.WIRELESS5G_ADVANCE,
    "WPS" to Cmd.WPS_CONFIG,
    "Wi-Fi MAC filter" to Cmd.WIRELESS_MACFILTER,
    "Routing table" to Cmd.ROUTER_TABLE,
    "IP passthrough" to Cmd.IP_PASSTHROUGH,
    "VPN" to Cmd.VPN_CONFIG,
    "TR069" to Cmd.TR069_CONFIG,
    "SNMP" to Cmd.SNMP_SETTING,
    "Antenna" to Cmd.ANTENNA_MODE_SELECT,
    "SIP ALG" to Cmd.SIP_ALG_CONFIG,
    "DMZ" to Cmd.GET_DMZ,
    "UPnP" to Cmd.FW_UPNP_STATUS,
    "Static ARP binding" to Cmd.STATIC_ARP_BINDING,
    "DDoS protection" to Cmd.DDOS_PROTECTION,
    "Remote web port" to Cmd.REMOTE_WEBPORT_SETTING,
    "Access control" to Cmd.FW_ACCESS_CONTROL_SIMPLE,
    "Parental control" to Cmd.PARENT_CONTROL,
    "Scheduled restart" to Cmd.TIME_TO_RESTART,
    "Phone book" to Cmd.GET_PHONE_BOOK,
    "System log" to Cmd.SYS_LOG,
    "Global status" to Cmd.GETGLOBESTATUS,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedViewerScreen(vm: AppViewModel, onBack: () -> Unit) {
    var open by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Router settings") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
        LazyColumn {
            items(categories) { (label, cmd) ->
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                    Column {
                        androidx.compose.foundation.layout.Row(
                            Modifier.fillMaxWidth().clickable { open = if (open == cmd) null else cmd }.padding(16.dp),
                        ) {
                            Text(label, Modifier.weight(1f), fontWeight = FontWeight.Medium)
                            Icon(if (open == cmd) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                        }
                        if (open == cmd) CategoryBody(vm, cmd)
                    }
                }
            }
        }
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
                error = "Router: ${j.optString("message")}"
            } else rows = flatten(j).filter { (k, v) -> k !in setOf("success", "cmd") && v.isNotBlank() }
        } catch (e: Exception) { error = AppViewModel.friendly(e) }
    }
    HorizontalDivider()
    Column(Modifier.padding(16.dp)) {
        when {
            error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
            rows == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            rows!!.isEmpty() -> Text("Data naha (feature eka off wenna puluwan)")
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebPanelScreen(vm: AppViewModel, onBack: () -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }
    BackHandler { if (web?.canGoBack() == true) web?.goBack() else onBack() }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Web admin") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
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
                    webViewClient = WebViewClient()
                    loadUrl("http://${vm.api.host}/")
                    web = this
                }
            },
        )
    }
}
