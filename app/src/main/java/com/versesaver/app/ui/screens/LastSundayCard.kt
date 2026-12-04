package com.versesaver.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.versesaver.app.data.LastSunday
import com.versesaver.app.data.SermonNote
import com.versesaver.app.ui.components.SoftCard
import com.versesaver.app.ui.components.VerseRefLine
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Start screen card, Monday to Saturday: last Sunday's note (any note from the past week) and one
 * line from it, a different one each day. Tapping it opens the note at that line; x hides it until
 * the next note.
 */
@Composable
fun LastSundayCard(
    note: SermonNote?,
    hiddenNoteId: Long,
    today: Long,
    onOpen: (noteId: Long, find: String, hit: Int) -> Unit,
    onHide: (noteId: Long) -> Unit
) {
    if (note == null || note.id == hiddenNoteId) return
    if (LocalDate.ofEpochDay(today).dayOfWeek == DayOfWeek.SUNDAY) return
    val h = remember(note, today) { LastSunday.highlight(note, today) } ?: return
    val accent = com.versesaver.app.ui.theme.accentText()
    val day = LocalDate.ofEpochDay(h.noteDay).format(DateTimeFormatter.ofPattern("MMM d"))

    SoftCard(onClick = { onOpen(h.noteId, h.find, h.hit) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (h.isSunday) "Last Sunday · $day" else "From $day",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { onHide(h.noteId) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Hide until the next note", modifier = Modifier.size(18.dp))
            }
        }
        Text(h.noteTitle, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        // The line, with filled-in answers marked in the accent color.
        val line = remember(h, accent) {
            buildAnnotatedString {
                var rest = h.text
                h.answers.forEach { a ->
                    val i = rest.indexOf(a)
                    if (i >= 0) {
                        append(rest.substring(0, i))
                        withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) { append(a) }
                        rest = rest.substring(i + a.length)
                    }
                }
                append(rest)
            }
        }
        Column {
            // A line that is only the reference shows just once, as the openable verse.
            if (h.verseRef == null || h.text.trim().trimEnd('.') != h.verseRef) Text(line, style = MaterialTheme.typography.bodyLarge)
            h.verseRef?.let { Spacer(Modifier.height(6.dp)); VerseRefLine(it) }
        }
    }
}
