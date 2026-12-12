package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.data.RouterApi
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.InfoRow
import lk.thisara.s50control.ui.SectionCard
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WifiScreen(vm: AppViewModel) {
    var w24 by remember { mutableStateOf<JSONObject?>(null) }
    var w5 by remember { mutableStateOf<JSONObject?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reload) {
        try {
            w24 = vm.router { wifi24() }
            w5 = vm.router { wifi5() }
            error = null
        } catch (e: Exception) { error = AppViewModel.friendly(e) }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Wi-Fi") })
        if (w24 == null && error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(Modifier.verticalScroll(rememberScrollState())) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
            w24?.let { WifiBandCard(vm, 24, it) { reload++ } }
            w5?.let { WifiBandCard(vm, 5, it) { reload++ } }
            Text(
                "Save karama router eka Wi-Fi eka restart karanawa. Name/password wenas kalot phone eka " +
                    "aluth details walin ayeth connect karanna ona.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun WifiBandCard(vm: AppViewModel, band: Int, data: JSONObject, onSaved: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val origSsid = remember(data) { RouterApi.tryB64Decode(data.optString("ssid")) }
    var ssid by remember(data) { mutableStateOf(origSsid) }
    var key by remember(data) { mutableStateOf(data.optString("key")) }
    var enabled by remember(data) { mutableStateOf(data.optString("wifiOpen") == "1") }
    var broadcast by remember(data) { mutableStateOf(data.optString("broadcast") == "1") }
    var showKey by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val changed = ssid != origSsid || key != data.optString("key") ||
        enabled != (data.optString("wifiOpen") == "1") || broadcast != (data.optString("broadcast") == "1")
    val valid = ssid.isNotBlank() && ssid.length <= 32 && key.length in 8..63

    SectionCard(if (band == 5) "5 GHz Wi-Fi" else "2.4 GHz Wi-Fi", Icons.Default.Wifi) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Wi-Fi ON", Modifier.weight(1f)); Switch(enabled, { enabled = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Name eka penna (broadcast)", Modifier.weight(1f)); Switch(broadcast, { broadcast = it })
        }
        OutlinedTextField(ssid, { ssid = it }, label = { Text("Wi-Fi name (SSID)") }, singleLine = true,
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            key, { key = it }, label = { Text("Password (8-63)") }, singleLine = true,
            isError = key.length !in 8..63,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                Row {
                    IconButton(onClick = { clipboard.setText(AnnotatedString(key)); vm.toast = "Password copy kala" }) {
                        Icon(Icons.Default.ContentCopy, "Copy")
                    }
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Show")
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        InfoRow("Channel", data.optString(if (band == 5) "wifi5Channel" else "wifi24Channel").trim())
        InfoRow("Security", if (data.optString("authenticationType") == "2") "WPA2-PSK" else "Type ${data.optString("authenticationType")}")
        InfoRow("MAC", data.optString("wifimac"))
        Spacer(Modifier.height(8.dp))
        Button(onClick = { confirm = true }, enabled = changed && valid && !saving, modifier = Modifier.fillMaxWidth()) {
            Text(if (saving) "Saving…" else "Save")
        }
    }

    if (confirm) {
        ConfirmDialog(
            title = "Wi-Fi settings save karannada?",
            text = "Router eke ${if (band == 5) "5G" else "2.4G"} Wi-Fi eka restart wenawa. Connect wela inna devices tika welawakata disconnect wenawa.",
            confirm = "Save",
            onConfirm = {
                saving = true
                vm.action("Wi-Fi settings save una") {
                    try {
                        val r = vm.router {
                            saveWifi(band, ssid.trim(), key, enabled, broadcast,
                                data.optString("authenticationType", "2"), data.optString("cipherSuite", "2"))
                        }
                        if (r.optString("message") != "0" && !r.optBoolean("success")) error("Router eka save eka reject kala")
                        kotlinx.coroutines.delay(8_000)
                        onSaved()
                    } finally { saving = false }
                }
            },
            onDismiss = { confirm = false },
        )
    }
}
