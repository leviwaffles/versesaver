package com.versesaver.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.versesaver.app.BuildConfig
import com.versesaver.app.update.AppUpdater
import com.versesaver.app.update.CheckResult
import com.versesaver.app.update.Release
import com.versesaver.app.update.UpdateState
import kotlinx.coroutines.launch

/**
 * One quiet line on the start screen when a newer Verse Saver is out: its number, Update, and ✕ to
 * hide it until the next version. Tapping the words shows what's new.
 */
@Composable
fun UpdateLine() {
    val s by AppUpdater.state.collectAsState()
    val hidden by AppUpdater.hidden.collectAsState()
    val release = with(AppUpdater) { s.release() } ?: return
    if (release.versionCode == hidden) return
    var open by remember(release.versionCode) { mutableStateOf(false) }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodySmall
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (val now = s) {
                    is UpdateState.Downloading -> "Downloading ${release.versionName}… ${(now.progress * 100).toInt()}%"
                    is UpdateState.Installing -> "Installing ${release.versionName}…"
                    is UpdateState.NeedsPermission -> "Allow \"Install unknown apps\", then come back."
                    is UpdateState.Failed -> now.message
                    else -> "${release.versionName} is ready"
                },
                style = small, color = quiet,
                modifier = Modifier.weight(1f).clip(CardShape)
                    .clickable(onClickLabel = if (open) "Hide what's new" else "What's new", role = Role.Button) { open = !open }
                    .padding(horizontal = 4.dp, vertical = 12.dp)
            )
            if (s !is UpdateState.Downloading && s !is UpdateState.Installing) {
                TextButton(colors = accentTextButtonColors(), onClick = { AppUpdater.update() }) {
                    Text(if (s is UpdateState.Failed) "Try again" else "Update", style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = { AppUpdater.hide() }) {
                    Icon(Icons.Default.Close, contentDescription = "Hide until the next version", tint = quiet, modifier = Modifier.size(18.dp))
                }
            }
        }
        if (open && release.notes.isNotBlank()) {
            Text(release.notes, style = small, color = quiet, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp))
        }
    }
}

@Composable
private fun UpdateBody(s: UpdateState) {
    val release: Release = when (s) {
        is UpdateState.Available -> s.release
        is UpdateState.Downloading -> s.release
        is UpdateState.NeedsPermission -> s.release
        is UpdateState.Installing -> s.release
        is UpdateState.Failed -> s.release
        UpdateState.None -> return
    }
    Text("Update available · ${release.versionName}", style = MaterialTheme.typography.titleMedium)
    if (release.notes.isNotBlank()) {
        Spacer(Modifier.height(4.dp))
        Text(release.notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(4.dp))
    Text(
        "Your verses, notes and prayers stay as they are.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))
    when (s) {
        is UpdateState.Downloading -> {
            Text("Downloading… ${(s.progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { s.progress }, modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.outline
            )
        }
        is UpdateState.Installing -> Text("Installing…", style = MaterialTheme.typography.labelMedium)
        is UpdateState.NeedsPermission -> Text(
            "Allow \"Install unknown apps\" for Verse Saver, then come back here.",
            style = MaterialTheme.typography.bodySmall
        )
        is UpdateState.Failed -> Text(s.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        else -> {}
    }
    if (s is UpdateState.Available || s is UpdateState.Failed || s is UpdateState.NeedsPermission) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(colors = accentTextButtonColors(), onClick = { AppUpdater.update() }) {
                Text(if (s is UpdateState.Failed) "Try again" else "Update")
            }
        }
    }
}

/** Settings > App updates: the version you have, and a button to look for a newer one now. */
@Composable
fun UpdateSettings() {
    val scope = rememberCoroutineScope()
    val state by AppUpdater.state.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }

    Text("App updates", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    Text(
        "You have Verse Saver ${BuildConfig.VERSION_NAME}. A new version shows as a line on the start screen.",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))
    if (state != UpdateState.None) {
        SoftCard { UpdateBody(state) }
    } else {
        AccentButton(if (checking) "Checking…" else "Check for updates", enabled = !checking, modifier = Modifier.fillMaxWidth(), onClick = {
            checking = true
            scope.launch {
                message = when (AppUpdater.check(force = true)) {
                    CheckResult.UpToDate -> "You have the latest version."
                    CheckResult.Available -> null
                    CheckResult.Offline -> "Couldn't check. Are you online?"
                }
                checking = false
            }
        })
        message?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
