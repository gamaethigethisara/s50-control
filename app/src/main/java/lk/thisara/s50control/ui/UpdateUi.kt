package lk.thisara.s50control.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import lk.thisara.s50control.ui.theme.Emerald
import lk.thisara.s50control.ui.theme.Good
import lk.thisara.s50control.ui.theme.Indigo

/** Prompt shown when a newer build is available. */
@Composable
fun UpdateDialog(vm: AppViewModel) {
    val release = vm.update ?: return
    if (vm.updatePromptDismissed) return
    val progress = vm.downloadProgress

    AlertDialog(
        onDismissRequest = { if (progress == null) vm.updatePromptDismissed = true },
        icon = { Icon(Icons.Outlined.NewReleases, null, tint = Indigo) },
        title = { Text("Update available") },
        text = {
            Column {
                Text("Version 1.2.${release.build} is ready. You have ${vm.updater.currentVersion}.")
                if (release.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Column(Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
                        Text(release.notes, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (progress != null) {
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Emerald)
                    Text("Downloading… ${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }
        },
        confirmButton = {
            Button(onClick = { vm.downloadAndInstall() }, enabled = progress == null,
                colors = ButtonDefaults.buttonColors(containerColor = Emerald)) {
                Text(if (progress == null) "Update now" else "Downloading…")
            }
        },
        dismissButton = {
            TextButton(onClick = { vm.updatePromptDismissed = true }, enabled = progress == null) { Text("Later") }
        },
    )
}

/** Settings card for checking and installing updates. */
@Composable
fun UpdateCard(vm: AppViewModel) {
    val release = vm.update
    val progress = vm.downloadProgress
    AppCard("App updates", Icons.Outlined.SystemUpdate, Emerald,
        trailing = {
            if (release != null) StatusPill("New version", Emerald) else StatusPill("Up to date", Good)
        }) {
        InfoRow("Installed version", vm.updater.currentVersion)
        if (release != null) InfoRow("Latest version", "1.2.${release.build}")
        Spacer(Modifier.height(10.dp))
        when {
            progress != null -> {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Emerald)
                Text("Downloading… ${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 4.dp))
            }
            release != null -> Button(
                onClick = { vm.downloadAndInstall() },
                colors = ButtonDefaults.buttonColors(containerColor = Emerald),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Outlined.CloudDownload, null); Spacer(Modifier.width(8.dp))
                Text("Download and install", fontWeight = FontWeight.SemiBold)
            }
            else -> OutlinedButton(
                onClick = { vm.checkForUpdates(manual = true) },
                enabled = !vm.checkingUpdate,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (vm.checkingUpdate) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Outlined.Verified, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (vm.checkingUpdate) "Checking…" else "Check for updates")
                }
            }
        }
        Text("Updates come from the app's GitHub releases. Android asks you to confirm each install.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp))
    }
}
