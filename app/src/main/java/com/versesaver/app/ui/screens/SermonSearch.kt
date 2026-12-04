package com.versesaver.app.ui.screens

import android.text.Html
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.versesaver.app.data.SermonNoteItem
import com.versesaver.app.ui.components.SoftCard
import com.versesaver.app.ui.components.formatDay

/** How many places inside one note are listed before "N more". */
private const val SNIPPETS_PER_NOTE = 3

/**
 * Search results for sermon notes: notes whose title matches, then (under their own header)
 * notes whose text matches, with a line for each place it appears. Tapping a line opens the
 * note at that spot ([onOpenAt] gets the match's number inside the note, 0 = first).
 */
@Composable
fun SermonSearchResults(
    notes: List<SermonNoteItem>,
    query: String,
    onOpen: (Long) -> Unit,
    onOpenAt: (noteId: Long, hit: Int) -> Unit
) {
    // Plain text of every note, worked out once per list (not on every keystroke).
    val plain = remember(notes) { notes.associate { it.id to plainText(it.body) } }
    val q = query.trim()
    val inTitles = remember(notes, q) { notes.filter { it.title.contains(q, ignoreCase = true) } }
    val inText = remember(notes, plain, q) {
        notes.mapNotNull { note ->
            val text = plain[note.id].orEmpty()
            val hits = occurrences(text, q)
            if (hits.isEmpty()) null else Triple(note, text, hits)
        }
    }

    if (inTitles.isEmpty() && inText.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                "No sermon notes mention “$q”.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp)
    ) {
        if (inTitles.isNotEmpty()) {
            item(key = "h-titles") { SectionHeader("In titles", inTitles.size) }
            items(inTitles, key = { "t-${it.id}" }) { note ->
                SoftCard(onClick = { onOpen(note.id) }) {
                    Text(highlight(note.title, q), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        subtitleOf(note),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (inText.isNotEmpty()) {
            item(key = "h-text") { SectionHeader("In notes", inText.sumOf { it.third.size }) }
            items(inText, key = { "x-${it.first.id}" }) { (note, text, hits) ->
                SoftCard(onClick = { onOpenAt(note.id, 0) }) {
                    Text(note.title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        subtitleOf(note),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    hits.take(SNIPPETS_PER_NOTE).forEachIndexed { i, at ->
                        Spacer(Modifier.height(8.dp))
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        Text(
                            snippet(text, at, q.length),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenAt(note.id, i) }
                                .padding(top = if (i > 0) 8.dp else 0.dp)
                        )
                    }
                    if (hits.size > SNIPPETS_PER_NOTE) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${hits.size - SNIPPETS_PER_NOTE} more in this note",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SectionHeader(title: String, count: Int) {
    Column(Modifier.padding(start = 4.dp, top = 4.dp)) {
        Text(
            "$title ($count)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun subtitleOf(note: SermonNoteItem) =
    if (note.categoryNames.isBlank()) formatDay(note.dateEpochDay)
    else "${formatDay(note.dateEpochDay)}  ·  ${note.categoryNames}"

/**
 * A note's text without formatting: one line per block, like the editor shows it. The editor's
 * "find" builds its text the same way, so match number N here is match number N there.
 */
fun plainText(html: String): String =
    Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT).toString().replace(' ', ' ')

/** Start of every match of [q] in [text], ignoring case. */
internal fun occurrences(text: String, q: String): List<Int> {
    if (q.isEmpty()) return emptyList()
    val out = mutableListOf<Int>()
    var from = 0
    while (true) {
        val i = text.indexOf(q, from, ignoreCase = true)
        if (i < 0) break
        out += i
        from = i + q.length
    }
    return out
}

/** A short bit of text around a match, with the match in bold on marker yellow. */
internal fun snippet(text: String, at: Int, length: Int): AnnotatedString {
    var start = (at - 32).coerceAtLeast(0)
    if (start > 0) text.indexOf(' ', start).let { if (it in start until at) start = it + 1 }
    val end = (at + length + 60).coerceAtMost(text.length)
    val before = text.substring(start, at).replace('\n', ' ')
    val match = text.substring(at, at + length)
    val after = text.substring(at + length, end).replace('\n', ' ')

    return buildAnnotatedString {
        if (start > 0) append("…")
        append(before)
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, background = Marker, color = MarkerText)) { append(match) }
        append(after)
        if (end < text.length) append("…")
    }
}

/** [text] with every match of [q] on marker yellow. */
internal fun highlight(text: String, q: String): AnnotatedString {
    return buildAnnotatedString {
        var from = 0
        while (q.isNotEmpty()) {
            val i = text.indexOf(q, from, ignoreCase = true)
            if (i < 0) break
            append(text.substring(from, i))
            withStyle(SpanStyle(background = Marker, color = MarkerText)) { append(text.substring(i, i + q.length)) }
            from = i + q.length
        }
        append(text.substring(from))
    }
}

/** Marker yellow for search matches, the same as in the note itself (with dark text on it). */
private val Marker = Color(0xFFFFE27A)
private val MarkerText = Color(0xFF111111)
