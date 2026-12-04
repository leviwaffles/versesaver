package com.versesaver.app.ui.components

import android.text.Html
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.versesaver.app.ui.theme.accentTint
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** "Oct 4, 2026" style date for an epoch day. */
fun formatDay(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/** Plain-text preview of a rich-text (HTML) body. */
fun htmlSnippet(html: String, maxChars: Int = 140): String {
    val plain = Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()
        .replace(Regex("\\s+"), " ").trim()
    return if (plain.length <= maxChars) plain else plain.take(maxChars).trimEnd() + "…"
}

/** Big tappable card on the landing page. */
@Composable
fun SectionCard(title: String, subtitle: String, onClick: () -> Unit) {
    SoftCard(onClick = onClick) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Category card (name, item count, pin/rename/delete menu). Pinned ones are tinted and marked. */
@Composable
fun CategoryCard(
    name: String,
    countLabel: String,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    pinned: Boolean = false,
    onTogglePin: () -> Unit = {}
) {
    SoftCard(onClick = onClick, containerColor = pinnedCardColor(pinned)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (pinned) PinMark()
                    Text(name, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(countLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            CardMenu("Category options", pinned, onTogglePin, listOf("Rename" to onRename, "Delete" to onDelete))
        }
    }
}

/** Sermon note card: title, date and category, short preview, and (with [onTogglePin]) a pin menu. */
@Composable
fun NoteCard(
    title: String,
    subtitle: String,
    bodyHtml: String,
    pinned: Boolean = false,
    onTogglePin: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val snippet = remember(bodyHtml) { htmlSnippet(bodyHtml) }
    SoftCard(onClick = onClick, containerColor = pinnedCardColor(pinned)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (pinned) PinMark()
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (onTogglePin != null) CardMenu("Note options", pinned, onTogglePin)
        }
        Spacer(Modifier.height(if (onTogglePin != null) 0.dp else 4.dp))
        Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (snippet.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(snippet, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Prayer card with a Pin / Unpin button. [subtitle] is shown when set (e.g. category in the Pinned list). */
@Composable
fun PrayerCard(
    title: String,
    subtitle: String?,
    bodyHtml: String,
    pinned: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit
,
    answeredEpochDay: Long? = null
) {
    val snippet = remember(bodyHtml) { htmlSnippet(bodyHtml) }
    SoftCard(onClick = onClick, containerColor = if (pinned) accentTint(0.12f) else Color.Unspecified) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (answeredEpochDay != null) {
                Icon(androidx.compose.material.icons.Icons.Default.Check, contentDescription = "Answered", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 6.dp).size(18.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onTogglePin, colors = accentTextButtonColors()) {
                Text(if (pinned) "Unpin" else "Pin")
            }
        }
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (answeredEpochDay != null) {
            Text("Answered " + formatDay(answeredEpochDay), style = MaterialTheme.typography.labelMedium, color = com.versesaver.app.ui.theme.accentText())
        }
        if (snippet.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(snippet, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Small bordered button that shows a label and its current value (date, category). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldButton(label: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
