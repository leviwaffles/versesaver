package com.versesaver.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.versesaver.app.data.Verse
import com.versesaver.app.ui.components.SoftCard

/**
 * Search results for saved verses, in three sections: matches in the reference, then in the
 * verse text, then in your own note on the verse. Each verse shows once, in the first section
 * it fits. Matches are marked in yellow, and each card says which folder the verse is in.
 */
@Composable
fun VerseSearchResults(
    verses: List<Verse>,
    query: String,
    folderNames: Map<Long, String>,
    onOpen: (Long) -> Unit
) {
    val q = query.trim()
    val inReference = verses.filter { it.reference.contains(q, ignoreCase = true) }
    val inText = verses.filter { it !in inReference && it.text.contains(q, ignoreCase = true) }
    val inNote = verses.filter { it !in inReference && it !in inText && it.note.contains(q, ignoreCase = true) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 96.dp)
    ) {
        fun section(title: String, list: List<Verse>, key: String, showNote: Boolean) {
            if (list.isEmpty()) return
            item(key = "h-$key") { SectionHeader(title, list.size) }
            items(list, key = { "$key-${it.id}" }) { verse ->
                VerseResult(verse, q, folderNames[verse.folderId], showNote) { onOpen(verse.id) }
            }
        }
        section("In references", inReference, "r", showNote = false)
        section("In verse text", inText, "t", showNote = false)
        section("In your notes", inNote, "n", showNote = true)
    }
}

@Composable
internal fun VerseResult(verse: Verse, q: String, folder: String?, showNote: Boolean, onClick: () -> Unit) {
    SoftCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                highlight(verse.reference, q),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (verse.translation.isNotBlank()) {
                Text(
                    verse.translation,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
        if (folder != null) {
            Spacer(Modifier.height(2.dp))
            Text(folder, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        // Long passages: show the part around the first match rather than the start.
        val at = verse.text.indexOf(q, ignoreCase = true)
        Text(
            if (at > 80) snippet(verse.text, at, q.length) else highlight(verse.text, q),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )
        if (showNote) {
            val n = verse.note.indexOf(q, ignoreCase = true)
            Spacer(Modifier.height(8.dp))
            Text(
                "Your note",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                if (n >= 0) snippet(verse.note, n, q.length) else highlight(verse.note, q),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
