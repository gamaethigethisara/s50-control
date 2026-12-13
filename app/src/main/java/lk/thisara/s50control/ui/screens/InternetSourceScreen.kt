package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Cable
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.data.WiredWan
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.ErrorBanner
import lk.thisara.s50control.ui.GradientHeader
import lk.thisara.s50control.ui.IconBubble
import lk.thisara.s50control.ui.InfoRow
import lk.thisara.s50control.ui.StatusPill
import lk.thisara.s50control.ui.theme.Amber
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.theme.Gradients
import lk.thisara.s50control.ui.theme.Indigo
import lk.thisara.s50control.ui.theme.Teal

private val IPV4 = Regex("^((25[0-5]|2[0-4]\\d|1?\\d?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1?\\d?\\d)$")

/** Choose 4G SIM or a cable from another router, and set up the wired connection. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InternetSourceScreen(vm: AppViewModel, onBack: () -> Unit) {
    var current by remember { mutableStateOf<String?>(null) }
    var chosen by remember { mutableStateOf("1") }
    var settings by remember { mutableStateOf<WiredWan.Settings?>(null) }
    var status by remember { mutableStateOf<WiredWan.Status?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmSwitch by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }

    LaunchedEffect(tick) {
        try {
            val src = vm.router { vm.wiredWan.source() }
            current = src; chosen = if (src == "2") "2" else "1"
            settings = vm.router { vm.wiredWan.read() }
            status = runCatching { vm.router { vm.wiredWan.status() } }.getOrNull()
            error = null
        } catch (e: Exception) { error = AppViewModel.friendly(e) }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        GradientHeader(
            title = "Internet source",
            subtitle = when (current) {
                null -> "Loading…"
                "1" -> "Using the 4G SIM"
                "2" -> "Using a cable from another router"
                else -> "Router mode $current"
            },
            colors = Gradients.More,
            navigation = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White) } },
        )
        error?.let { ErrorBanner(it) }

        AppCard("Where the internet comes from", Icons.Outlined.Language, Indigo) {
            SourceOption(Icons.Outlined.SimCard, Teal, "4G SIM", "The SIM card in this router", chosen == "1", current == "1") { chosen = "1" }
            Spacer(Modifier.height(8.dp))
            SourceOption(Icons.Outlined.Cable, Indigo, "Wired (LAN4/WAN port)",
                "A cable from another router's LAN port. The SIM isn't used.", chosen == "2", current == "2") { chosen = "2" }
            if (current != null && chosen != current && !(current !in listOf("1", "2") && chosen == "1")) {
                Spacer(Modifier.height(12.dp))
                Button(onClick = { confirmSwitch = true }, modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium, colors = ButtonDefaults.buttonColors(containerColor = Indigo)) {
                    Text(if (chosen == "2") "Switch to wired" else "Switch to 4G SIM", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        settings?.let { s -> WiredSettingsCard(vm, s, status) { tick++ } }

        AppCard("Before you switch", Icons.Outlined.Info, Amber) {
            Note("Plug the other router's LAN port into this router's LAN4/WAN port.")
            Note("The other router must not use 192.168.8.x for its own network, or the two will clash. Change it to something like 192.168.1.x.")
            Note("Choose DHCP if the other router hands out addresses (most do).")
            Note("Xray on this router should then go out through the cable; check that it connects after switching.")
            Note("To go back, choose 4G SIM here, or open 192.168.8.1 in a browser.")
        }
        Spacer(Modifier.height(16.dp))
    }

    if (confirmSwitch) {
        ConfirmDialog(
            title = if (chosen == "2") "Use the wired connection?" else "Use the 4G SIM?",
            text = if (chosen == "2")
                "The router stops using the SIM and gets internet from the cable in its LAN4/WAN port. " +
                    "Internet drops for about a minute while it switches."
            else "The router goes back to the SIM's mobile internet. Internet drops for about a minute while it switches.",
            confirm = "Switch",
            onConfirm = {
                confirmSwitch = false
                val target = chosen
                vm.action("Switching… the connection will be back in about a minute") {
                    vm.router { vm.wiredWan.setSource(target) }
                    current = target
                }
            },
            onDismiss = { confirmSwitch = false },
        )
    }
}

@Composable
private fun SourceOption(icon: ImageVector, color: Color, title: String, subtitle: String,
                         selected: Boolean, active: Boolean, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) color else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBubble(icon, color, 40)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, fontWeight = FontWeight.SemiBold)
                    if (active) { Spacer(Modifier.width(6.dp)); StatusPill("In use", Good) }
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WiredSettingsCard(vm: AppViewModel, initial: WiredWan.Settings, status: WiredWan.Status?, onSaved: () -> Unit) {
    var s by remember(initial) { mutableStateOf(initial) }
    var showPass by remember { mutableStateOf(false) }

    val problems = buildList {
        when (s.type) {
            WiredWan.Type.PPPOE -> {
                if (s.user.isBlank()) add("Enter the PPPoE username")
                if (s.pass.isBlank()) add("Enter the PPPoE password")
                if ((s.mru.toIntOrNull() ?: 0) !in 128..1492) add("MRU must be 128–1492")
            }
            else -> {
                if ((s.mtu.toIntOrNull() ?: 0) !in 576..1500) add("MTU must be 576–1500")
                if (s.type == WiredWan.Type.STATIC) {
                    if (!IPV4.matches(s.ip)) add("Enter a valid IP address")
                    if (!IPV4.matches(s.mask)) add("Enter a valid subnet mask")
                    if (!IPV4.matches(s.gateway)) add("Enter a valid gateway")
                    if (!IPV4.matches(s.dns1)) add("Enter a valid DNS server")
                    if (s.dns2.isNotBlank() && !IPV4.matches(s.dns2)) add("Second DNS isn't a valid address")
                }
            }
        }
        if (s.macClone.isNotBlank() && s.macClone.filter { it.isLetterOrDigit() }.length != 12) add("MAC address must have 12 hex digits")
    }

    AppCard("Wired connection", Icons.Outlined.Cable, Indigo) {
        status?.let {
            InfoRow("Wired IP", it.ip)
            if (it.gateway.isNotBlank()) InfoRow("Gateway", it.gateway)
            if (it.dns.isNotBlank()) InfoRow("DNS", it.dns)
            Spacer(Modifier.height(10.dp))
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            WiredWan.Type.entries.forEachIndexed { i, t ->
                SegmentedButton(selected = s.type == t, onClick = { s = s.copy(type = t) },
                    shape = SegmentedButtonDefaults.itemShape(i, WiredWan.Type.entries.size)) { Text(t.label) }
            }
        }
        Spacer(Modifier.height(10.dp))
        when (s.type) {
            WiredWan.Type.DHCP -> Text("The other router gives this router its address automatically.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            WiredWan.Type.STATIC -> {
                Field("IP address", s.ip, KeyboardType.Decimal) { s = s.copy(ip = it) }
                Field("Subnet mask", s.mask, KeyboardType.Decimal) { s = s.copy(mask = it) }
                Field("Gateway", s.gateway, KeyboardType.Decimal) { s = s.copy(gateway = it) }
                Field("DNS server", s.dns1, KeyboardType.Decimal) { s = s.copy(dns1 = it) }
                Field("Second DNS (optional)", s.dns2, KeyboardType.Decimal) { s = s.copy(dns2 = it) }
            }
            WiredWan.Type.PPPOE -> {
                Field("Username", s.user) { s = s.copy(user = it) }
                OutlinedTextField(
                    value = s.pass, onValueChange = { s = s.copy(pass = it.take(30)) },
                    label = { Text("Password") }, singleLine = true,
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPass = !showPass }) {
                            Icon(if (showPass) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                if (showPass) "Hide password" else "Show password")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                )
            }
        }
        if (s.type == WiredWan.Type.PPPOE) Field("MRU (128–1492)", s.mru, KeyboardType.Number) { s = s.copy(mru = it.filter(Char::isDigit).take(4)) }
        else Field("MTU (576–1500)", s.mtu, KeyboardType.Number) { s = s.copy(mtu = it.filter(Char::isDigit).take(4)) }
        Field("MAC clone (optional)", s.macClone) { s = s.copy(macClone = it.take(17)) }

        problems.firstOrNull()?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { vm.action("Wired settings saved") { vm.router { vm.wiredWan.save(s) }; onSaved() } },
            enabled = problems.isEmpty() && s != initial,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(containerColor = Indigo),
        ) { Text("Save wired settings", fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun Field(label: String, value: String, type: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = { onChange(it.trim().take(40)) },
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
}

@Composable
private fun Note(text: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text("•", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
