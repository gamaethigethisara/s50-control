package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiFind
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material.icons.outlined.WifiProtectedSetup
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.data.RouterApi
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.ErrorBanner
import lk.thisara.s50control.ui.GradientHeader
import lk.thisara.s50control.ui.HeaderStat
import lk.thisara.s50control.ui.InfoRow
import lk.thisara.s50control.ui.SettingRow
import lk.thisara.s50control.ui.StatusPill
import lk.thisara.s50control.ui.theme.Amber
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.theme.Gradients
import lk.thisara.s50control.ui.theme.Poor
import lk.thisara.s50control.ui.theme.Sky
import lk.thisara.s50control.ui.theme.Teal
import org.json.JSONObject

@Composable
fun WifiScreen(vm: AppViewModel, onBack: (() -> Unit)? = null) {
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

    fun on(j: JSONObject?) = j?.optString("wifiOpen") == "1"

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        GradientHeader(
            title = "Wi-Fi",
            subtitle = "Network names and passwords",
            colors = Gradients.Wifi,
            navigation = onBack?.let { back -> { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White) } } },
            actions = { IconButton(onClick = { reload++ }) { Icon(Icons.Outlined.Refresh, "Refresh", tint = Color.White) } },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeaderStat("2.4 GHz", if (w24 == null) "…" else if (on(w24)) "On" else "Off", Modifier.weight(1f))
                HeaderStat("5 GHz", if (w5 == null) "…" else if (on(w5)) "On" else "Off", Modifier.weight(1f))
            }
        }
        if (w24 == null && error == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
        error?.let { ErrorBanner(it) }
        w24?.let { WifiBandCard(vm, 24, it) { reload++ } }
        w5?.let { WifiBandCard(vm, 5, it) { reload++ } }
        if (w24 != null) WpsCard(vm)
        Row(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.padding(4.dp))
            Text(
                "Saving restarts that Wi-Fi band. If you change the name or password, reconnect your " +
                    "devices using the new details.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun WifiBandCard(vm: AppViewModel, band: Int, data: JSONObject, onSaved: () -> Unit) {
    val context = LocalContext.current
    val accent = if (band == 5) Sky else Teal
    val origSsid = remember(data) { RouterApi.tryB64Decode(data.optString("ssid")) }
    val origKey = data.optString("key")
    val origOn = data.optString("wifiOpen") == "1"
    val origBroadcast = data.optString("broadcast") == "1"

    var ssid by remember(data) { mutableStateOf(origSsid) }
    var key by remember(data) { mutableStateOf(origKey) }
    var enabled by remember(data) { mutableStateOf(origOn) }
    var broadcast by remember(data) { mutableStateOf(origBroadcast) }
    var showKey by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val changed = ssid != origSsid || key != origKey || enabled != origOn || broadcast != origBroadcast
    val ssidOk = ssid.isNotBlank() && ssid.length <= 32
    val keyOk = key.length in 8..63
    val bandName = if (band == 5) "5 GHz" else "2.4 GHz"
    val switchColors = SwitchDefaults.colors(checkedTrackColor = accent)

    AppCard(
        "$bandName network", if (enabled) Icons.Outlined.Wifi else Icons.Outlined.WifiOff, accent,
        trailing = { StatusPill(if (origOn) "Active" else "Off", if (origOn) Good else Poor) },
    ) {
        SettingRow(Icons.Outlined.Wifi, accent, "Wi-Fi enabled", "Turn this band on or off",
            trailing = { Switch(enabled, { enabled = it }, colors = switchColors) })
        SettingRow(Icons.Outlined.WifiFind, accent, "Visible network", "Show the name to nearby devices",
            trailing = { Switch(broadcast, { broadcast = it }, colors = switchColors) })
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            ssid, { ssid = it }, label = { Text("Network name (SSID)") }, singleLine = true,
            isError = !ssidOk, supportingText = { Text("${ssid.length}/32") },
            leadingIcon = { Icon(Icons.Outlined.Wifi, null) },
            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            key, { key = it }, label = { Text("Password") }, singleLine = true,
            isError = !keyOk,
            supportingText = { Text(if (keyOk) "Strength: ${strength(key)}" else "Use 8 to 63 characters") },
            leadingIcon = { Icon(Icons.Outlined.Lock, null) },
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                Row {
                    IconButton(onClick = { copySensitive(context, key); vm.toast = "Password copied" }) {
                        Icon(Icons.Outlined.ContentCopy, "Copy password")
                    }
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            if (showKey) "Hide password" else "Show password")
                    }
                }
            },
            shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(6.dp))
        InfoRow("Channel", data.optString(if (band == 5) "wifi5Channel" else "wifi24Channel").trim().ifBlank { "Auto" })
        InfoRow("Security", if (data.optString("authenticationType") == "2") "WPA2-Personal" else "Type ${data.optString("authenticationType")}")
        InfoRow("MAC address", data.optString("wifimac").chunked(2).joinToString(":"))
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { confirm = true },
            enabled = changed && ssidOk && keyOk && !saving,
            colors = ButtonDefaults.buttonColors(containerColor = accent),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
            Icon(Icons.Outlined.Save, null)
            Spacer(Modifier.padding(4.dp))
            Text(if (saving) "Saving…" else if (changed) "Save changes" else "No changes", fontWeight = FontWeight.SemiBold)
        }
    }

    if (confirm) {
        ConfirmDialog(
            title = "Save $bandName settings?",
            text = "The $bandName Wi-Fi will restart and connected devices will drop for a few seconds.",
            confirm = "Save",
            icon = Icons.Outlined.Wifi,
            onConfirm = {
                saving = true
                vm.action("$bandName settings saved") {
                    try {
                        val r = vm.router {
                            saveWifi(band, ssid.trim(), key, enabled, broadcast,
                                data.optString("authenticationType", "2"), data.optString("cipherSuite", "2"))
                        }
                        if (r.optString("message") != "0" && !r.optBoolean("success")) error("The router rejected the change")
                        kotlinx.coroutines.delay(8_000)
                        onSaved()
                    } finally { saving = false }
                }
            },
            onDismiss = { confirm = false },
        )
    }
}

@Composable
private fun WpsCard(vm: AppViewModel) {
    var wps by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) { runCatching { wps = vm.router { wps() }.optString("wlan2g_wps_switch") == "1" } }
    AppCard("WPS", Icons.Outlined.WifiProtectedSetup, Amber,
        trailing = { if (wps != null) StatusPill(if (wps == true) "On" else "Off", if (wps == true) Amber else Good) }) {
        SettingRow(Icons.Outlined.WifiProtectedSetup, Amber, "WPS on 2.4 GHz",
            "Lets devices join with the WPS button instead of the password. Turning it off is safer.",
            trailing = {
                Switch(wps == true, { on ->
                    val before = wps; wps = on
                    vm.action(if (on) "WPS turned on" else "WPS turned off") {
                        try { vm.router { setWps(on) } } catch (e: Exception) { wps = before; throw e }
                    }
                }, enabled = wps != null, colors = SwitchDefaults.colors(checkedTrackColor = Amber))
            })
    }
}

private fun strength(p: String): String {
    var score = 0
    if (p.length >= 12) score++
    if (p.any { it.isUpperCase() } && p.any { it.isLowerCase() }) score++
    if (p.any { it.isDigit() }) score++
    if (p.any { !it.isLetterOrDigit() }) score++
    return when (score) { 0, 1 -> "Weak"; 2 -> "Fair"; 3 -> "Good"; else -> "Strong" }
}

/** Copies a password and marks it sensitive, so Android doesn't show it in clipboard previews. */
private fun copySensitive(context: android.content.Context, text: String) {
    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    val clip = android.content.ClipData.newPlainText("Wi-Fi password", text)
    clip.description.extras = android.os.PersistableBundle().apply {
        putBoolean(if (android.os.Build.VERSION.SDK_INT >= 33) android.content.ClipDescription.EXTRA_IS_SENSITIVE
            else "android.content.extra.IS_SENSITIVE", true)
    }
    cm.setPrimaryClip(clip)
}
