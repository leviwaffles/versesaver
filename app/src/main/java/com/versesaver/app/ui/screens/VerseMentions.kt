package com.versesaver.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.data.AppDatabase
import com.versesaver.app.data.VerseLinks
import com.versesaver.app.ui.components.CardShape
import com.versesaver.app.ui.components.formatDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class MentionRow(val key: String, val title: String, val sub: String, val open: () -> Unit)

/** The sermon notes and prayers that mention a verse, newest note first; nothing at all when none do. */
@Composable
fun VerseMentions(reference: String, onOpenNoteAt: (Long, String, Int) -> Unit, onOpenPrayer: (Long) -> Unit) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val notes by remember { db.notesDao().observeSermonNotes() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val prayers by remember { db.extrasDao().observeAllPrayers() }.collectAsStateWithLifecycle(initialValue = emptyList())
    var rows by remember { mutableStateOf<List<MentionRow>>(emptyList()) }
    LaunchedEffect(reference, notes, prayers) {
        rows = withContext(Dispatchers.Default) {
            val n = notes.sortedByDescending { it.dateEpochDay }.mapNotNull { note ->
                val text = plainText(note.body)
                val m = VerseLinks.mentions(reference, text).firstOrNull()
                val inTitle = m == null && VerseLinks.mentions(reference, note.title).isNotEmpty()
                if (m == null && !inTitle) null else MentionRow("n${note.id}", note.title, "Sermon note  ·  " + formatDay(note.dateEpochDay)) {
                    if (m == null) onOpenNoteAt(note.id, "", 0) else onOpenNoteAt(note.id, m.written, occurrences(text.substring(0, m.at), m.written).size)
                }
            }
            val p = prayers.filter { pr ->
                (pr.verseRef.isNotBlank() && VerseLinks.overlap(reference, pr.verseRef)) ||
                    VerseLinks.mentions(reference, pr.title + "\n" + plainText(pr.body) + "\n" + pr.answerNote).isNotEmpty()
            }.map { pr -> MentionRow("p${pr.id}", pr.title, if (pr.answeredEpochDay != null) "Answered prayer" else "Prayer  ·  " + pr.categoryName) { onOpenPrayer(pr.id) } }
            n + p
        }
    }
    if (rows.isEmpty()) return
    Column {
        Spacer(Modifier.height(20.dp))
        Text("Mentioned in", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        Card(
            modifier = Modifier.fillMaxWidth(), shape = CardShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            rows.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = r.open).padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(r.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(r.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
