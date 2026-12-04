package com.versesaver.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.data.Backup
import com.versesaver.app.ui.MainViewModel
import com.versesaver.app.ui.components.AccentButton
import com.versesaver.app.ui.components.CardShape
import com.versesaver.app.ui.components.ConfirmDialog
import com.versesaver.app.ui.components.accentTextButtonColors
import com.versesaver.app.ui.components.formatDay
import com.versesaver.app.ui.theme.accentTint
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.launch

/** Settings > Backup & export: one-file backup, restore (replace or merge), and a readable zip. */
@Composable
fun BackupSection(vm: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lastBackup by vm.lastBackup.collectAsStateWithLifecycle()

    var busy by remember { mutableStateOf<String?>(null) }     // what's being done, while it runs
    var message by remember { mutableStateOf<String?>(null) }  // result or error, shown in a dialog
    var pending by remember { mutableStateOf<Backup.Contents?>(null) } // a read backup: replace or merge?
    var confirmReplace by remember { mutableStateOf(false) }

    fun run(label: String, work: suspend () -> String?) {
        busy = label
        scope.launch {
            message = try { work() } catch (e: Backup.BackupError) { e.message } catch (e: Exception) { "That didn't work: ${e.message ?: "unknown error"}." }
            busy = null
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) run("Backing up...") { Backup.writeBackup(context, uri); "Backup saved." }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) run("Reading backup...") { pending = Backup.read(context, uri); null }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) run("Exporting...") { Backup.writeReadableExport(context, uri); "Export saved." }
    }

    Text("Backup & export", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    Text(
        "Everything stays on this phone. Back up to a file you keep in Downloads or Google Drive.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(12.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AccentButton("Back up everything", enabled = busy == null, modifier = Modifier.fillMaxWidth(),
            onClick = { backupLauncher.launch(Backup.fileName()) })
        AccentButton("Restore from backup", enabled = busy == null, modifier = Modifier.fillMaxWidth(),
            onClick = { restoreLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) })
        AccentButton("Export as readable files", enabled = busy == null, modifier = Modifier.fillMaxWidth(),
            onClick = { exportLauncher.launch(Backup.exportFileName()) })
    }
    Spacer(Modifier.height(10.dp))
    val label = busy
    if (label != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.padding(start = 8.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        val last = lastBackup
        val lastDay = last?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay() }
        val stale = last == null || System.currentTimeMillis() - last > 30L * 24 * 60 * 60 * 1000
        Text(
            if (lastDay == null) "No backup yet" else "Last backup: ${formatDay(lastDay)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (stale) {
            Spacer(Modifier.height(6.dp))
            Text(
                if (last == null) "It's a good idea to make your first backup." else "It's been over a month. Time for a fresh backup.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().background(accentTint(0.14f), CardShape).padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }

    pending?.let { contents ->
        AlertDialog(
            onDismissRequest = { pending = null },
            shape = CardShape,
            title = { Text("Restore backup") },
            text = {
                Text(
                    "This backup has ${contents.verses.size} verses, ${contents.notes.size} notes and ${contents.prayers.size} prayers.\n\n" +
                        "Add to what I have: combines it with your current data and skips exact duplicates.\n\n" +
                        "Replace everything: your current data is swapped for the backup."
                )
            },
            confirmButton = {
                TextButton(colors = accentTextButtonColors(), onClick = {
                    pending = null
                    run("Adding...") { Backup.merge(context, contents) }
                }) { Text("Add to what I have") }
            },
            dismissButton = {
                Row {
                    TextButton(colors = accentTextButtonColors(), onClick = { confirmReplace = true }) { Text("Replace") }
                    TextButton(colors = accentTextButtonColors(), onClick = { pending = null }) { Text("Cancel") }
                }
            }
        )
    }
    if (confirmReplace) {
        val contents = pending
        ConfirmDialog(
            title = "Replace everything?",
            message = "All your current verses, notes and prayers will be replaced by the backup. A safety copy of what you have now is kept inside the app.",
            confirmLabel = "Replace",
            onConfirm = {
                confirmReplace = false
                pending = null
                if (contents != null) run("Restoring...") { Backup.replaceAll(context, contents) }
            },
            onDismiss = { confirmReplace = false }
        )
    }
    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            shape = CardShape,
            text = { Text(text) },
            confirmButton = { TextButton(colors = accentTextButtonColors(), onClick = { message = null }) { Text("OK") } }
        )
    }
}
