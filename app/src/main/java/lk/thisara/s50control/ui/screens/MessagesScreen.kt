package lk.thisara.s50control.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.data.Sms
import lk.thisara.s50control.ui.AppViewModel
import lk.thisara.s50control.ui.ConfirmDialog
import lk.thisara.s50control.ui.SectionCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(vm: AppViewModel) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("SMS & USSD") })
        TabRow(selectedTabIndex = tab) {
            listOf("Inbox", "New SMS", "USSD").forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
            }
        }
        when (tab) {
            0 -> InboxTab(vm)
            1 -> NewSmsTab(vm)
            else -> UssdTab(vm)
        }
    }
}

@Composable
private fun InboxTab(vm: AppViewModel) {
    var list by remember { mutableStateOf<List<Sms>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<String?>(null) }
    var toDelete by remember { mutableStateOf<Sms?>(null) }

    LaunchedEffect(reload) {
        try { list = vm.router { smsList(1) }; error = null }
        catch (e: Exception) { error = AppViewModel.friendly(e) }
    }

    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = { list = null; reload++ }) { Icon(Icons.Default.Refresh, "Refresh") }
        }
        if (list == null && error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
        if (list?.isEmpty() == true) Text("Messages naha", Modifier.padding(16.dp))
        LazyColumn {
            items(list.orEmpty()) { m ->
                val expanded = open == m.index
                Card(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clickable {
                        open = if (expanded) null else m.index
                        if (m.unread) vm.action { vm.router { smsMarkRead(m.index) } }
                    },
                    colors = if (m.unread) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    else CardDefaults.cardColors(),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m.phone.ifBlank { "Unknown" }, Modifier.weight(1f),
                                fontWeight = if (m.unread) FontWeight.Bold else FontWeight.Medium)
                            Text(m.date, style = MaterialTheme.typography.labelSmall)
                        }
                        Text(m.content, maxLines = if (expanded) Int.MAX_VALUE else 2,
                            style = MaterialTheme.typography.bodyMedium)
                        if (expanded) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                IconButton(onClick = { toDelete = m }) { Icon(Icons.Default.Delete, "Delete") }
                            }
                        }
                    }
                }
            }
        }
    }

    toDelete?.let { m ->
        ConfirmDialog("SMS eka delete karannada?", "Me message eka router eken ain wenawa.", "Delete",
            onConfirm = { vm.action("Delete kala") { vm.router { smsDelete(m.index) }; reload++ } },
            onDismiss = { toDelete = null })
    }
}

@Composable
private fun NewSmsTab(vm: AppViewModel) {
    var phone by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
        OutlinedTextField(phone, { phone = it }, label = { Text("Phone number") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(text, { text = it }, label = { Text("Message") }, minLines = 4,
            supportingText = { Text("${text.length} characters") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                sending = true
                vm.action("SMS eka yawwa") {
                    try {
                        val r = vm.router { smsSend(phone.trim(), text) }
                        if (!r.optBoolean("success", false) && r.optString("message") != "0") error("SMS send failed")
                        text = ""
                    } finally { sending = false }
                }
            },
            enabled = !sending && phone.isNotBlank() && text.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Send, null); Spacer(Modifier.width(6.dp)); Text(if (sending) "Sending…" else "Send")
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

    Column(Modifier.padding(vertical = 8.dp).verticalScroll(rememberScrollState())) {
        SectionCard("USSD code ekak yawanna", Icons.Default.Dialpad) {
            OutlinedTextField(code, { code = it }, label = { Text("Code (e.g. #456#)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                quick.forEach { q -> SuggestionChip(onClick = { code = q }, label = { Text(q) }) }
            }
            Text("Quick codes operator anuwa wenas. Hutch balance / package codes balala danna.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Button(onClick = { send(code.trim()) }, enabled = !busy && code.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Text(if (busy) "Waiting for reply…" else "Send")
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        reply?.let { r ->
            SectionCard("Reply") {
                Text(r)
                Spacer(Modifier.height(8.dp))
                Text("Menu eke option ekak thoranna number eka code box ekata dala ayeth Send karanna.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.size(16.dp))
    }
}
