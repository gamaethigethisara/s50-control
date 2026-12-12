package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Message
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Reply
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.data.Sms
import lk.thisara.s50control.ui.AppCard
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.glassBorder
import lk.thisara.s50control.ui.glassCardColors
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.EmptyState
import lk.thisara.s50control.ui.ErrorBanner
import lk.thisara.s50control.ui.GradientHeader
import lk.thisara.s50control.ui.theme.Amber
import lk.thisara.s50control.ui.theme.Gradients
import lk.thisara.s50control.ui.theme.Orange
import lk.thisara.s50control.ui.theme.Rose

private val tabsList = listOf("Inbox" to Icons.Outlined.Inbox, "New message" to Icons.Outlined.Message, "USSD" to Icons.Outlined.Dialpad)

@Composable
fun MessagesScreen(vm: AppViewModel, onBack: (() -> Unit)? = null) {
    var tab by remember { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        GradientHeader(
            title = "Messages",
            subtitle = "SMS and USSD on the router's SIM",
            colors = Gradients.Messages,
            navigation = onBack?.let { back ->
                { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White) } }
            },
            actions = {
                if (tab == 0) IconButton(onClick = { reload++ }) { Icon(Icons.Outlined.Refresh, "Refresh", tint = Color.White) }
            },
        ) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tabsList.forEachIndexed { i, (label, icon) ->
                    FilterChip(
                        selected = tab == i,
                        onClick = { tab = i },
                        label = { Text(label, maxLines = 1, softWrap = false) },
                        leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.White.copy(alpha = 0.15f),
                            labelColor = Color.White,
                            iconColor = Color.White,
                            selectedContainerColor = Color.White,
                            selectedLabelColor = Orange,
                            selectedLeadingIconColor = Orange,
                        ),
                        border = null,
                    )
                }
            }
        }
        when (tab) {
            0 -> InboxTab(vm, reload)
            1 -> NewSmsTab(vm)
            else -> UssdTab(vm)
        }
    }
}

@Composable
private fun InboxTab(vm: AppViewModel, reloadKey: Int) {
    var list by remember { mutableStateOf<List<Sms>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<String?>(null) }
    var toDelete by remember { mutableStateOf<Sms?>(null) }

    LaunchedEffect(reload, reloadKey) {
        list = null
        try { list = vm.router { smsList(1) }; error = null }
        catch (e: Exception) { error = AppViewModel.friendly(e); list = emptyList() }
    }

    Column(Modifier.fillMaxSize()) {
        if (list == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
        error?.let { ErrorBanner(it) }
        if (list?.isEmpty() == true && error == null) EmptyState(Icons.Outlined.Inbox, "Your inbox is empty")
        LazyColumn(Modifier.fillMaxSize()) {
            items(list.orEmpty()) { m ->
                val expanded = open == m.index
                Card(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).clickable {
                        open = if (expanded) null else m.index
                        if (m.unread) {
                            // Show it as read straight away; the router is told in the background.
                            list = list?.map { if (it.index == m.index) it.copy(unread = false) else it }
                            vm.action { vm.router { smsMarkRead(m.index) } }
                        }
                    },
                    shape = MaterialTheme.shapes.large,
                    colors = if (m.unread) CardDefaults.cardColors(containerColor = Orange.copy(alpha = 0.14f)) else glassCardColors(),
                    border = glassBorder(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                        Avatar(m.phone)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(m.phone.ifBlank { "Unknown sender" }, Modifier.weight(1f),
                                    fontWeight = if (m.unread) FontWeight.Bold else FontWeight.SemiBold)
                                if (m.unread) Box(Modifier.size(8.dp).clip(CircleShape).background(Orange))
                            }
                            Text(m.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(4.dp))
                            Text(m.content, maxLines = if (expanded) Int.MAX_VALUE else 2, style = MaterialTheme.typography.bodyMedium)
                            if (expanded) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { toDelete = m }) {
                                        Icon(Icons.Outlined.Delete, null, tint = Rose, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Delete", color = Rose)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    toDelete?.let { m ->
        ConfirmDialog("Delete message?", "This message will be removed from the router.", "Delete",
            icon = Icons.Outlined.Delete, destructive = true,
            onConfirm = { vm.action("Message deleted") { vm.router { smsDelete(m.index) }; reload++ } },
            onDismiss = { toDelete = null })
    }
}

@Composable
private fun Avatar(phone: String) {
    val palette = listOf(Orange, Rose, Amber, Color(0xFF7C3AED), Color(0xFF0D9488), Color(0xFF0EA5E9))
    val color = palette[(phone.hashCode() and 0x7fffffff) % palette.size]
    val letter = phone.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"
    Box(Modifier.size(42.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Text(letter, color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun NewSmsTab(vm: AppViewModel) {
    var phone by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val parts = if (text.isEmpty()) 0 else (text.length + 159) / 160

    Column(Modifier.fillMaxSize()) {
        AppCard("New message", Icons.Outlined.Message, Orange) {
            OutlinedTextField(phone, { phone = it }, label = { Text("To") }, singleLine = true,
                placeholder = { Text("07X XXX XXXX") },
                leadingIcon = { Icon(Icons.Outlined.Phone, null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(text, { text = it }, label = { Text("Message") }, minLines = 5,
                supportingText = { Text("${text.length} characters • $parts SMS") },
                shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    sending = true
                    vm.action("Message sent") {
                        try {
                            val r = vm.router { smsSend(phone.trim(), text) }
                            if (!r.optBoolean("success", false) && r.optString("message") != "0") error("The message could not be sent")
                            text = ""
                        } finally { sending = false }
                    }
                },
                enabled = !sending && phone.isNotBlank() && text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Orange),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, null); Spacer(Modifier.width(8.dp))
                Text(if (sending) "Sending…" else "Send", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun UssdTab(vm: AppViewModel) {
    var code by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val quick = listOf("#456#", "*456#", "#100#", "*100#")

    fun send(c: String) {
        busy = true; reply = null
        vm.action {
            try { reply = vm.router { ussd(c) } } finally { busy = false }
        }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            AppCard("USSD codes", Icons.Outlined.Dialpad, Amber) {
                Text("Check your balance or data package by dialling a code through the router's SIM.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(code, { code = it }, label = { Text("Code") }, singleLine = true,
                    placeholder = { Text("e.g. #456#") },
                    leadingIcon = { Icon(Icons.Outlined.Dialpad, null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    quick.forEach { q -> SuggestionChip(onClick = { code = q }, label = { Text(q) }) }
                }
                Text("Codes differ between operators.", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { send(code.trim()) }, enabled = !busy && code.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Amber),
                    shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Text(if (busy) "Waiting for reply…" else "Dial", fontWeight = FontWeight.SemiBold)
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp), color = Amber)
            }
        }
        reply?.let { r ->
            item {
                AppCard("Reply", Icons.Outlined.Reply, Orange) {
                    Text(r, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(10.dp))
                    Text("To choose a menu option, enter its number in the code field and tap Dial.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
