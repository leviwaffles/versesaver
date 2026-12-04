package com.versesaver.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.data.ApiBible
import com.versesaver.app.data.AppDatabase
import com.versesaver.app.data.OfflineBible
import com.versesaver.app.data.PrayerItem
import com.versesaver.app.data.SermonNoteItem
import com.versesaver.app.data.Verse
import com.versesaver.app.data.VerseLinks
import com.versesaver.app.ui.components.AppTopBar
import com.versesaver.app.ui.components.CardShape
import com.versesaver.app.ui.components.SoftCard
import com.versesaver.app.ui.components.fieldColors
import com.versesaver.app.ui.components.formatDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A place something was found: what to show, and where tapping it goes. */
private class Found<T>(val item: T, val text: String, val hits: List<Int>, val inTitle: Boolean)

/**
 * One search across saved verses, sermon notes and prayers. A typed reference ("John 3:16") also
 * offers its chapter, and finds notes and prayers that mention that verse any way it's written.
 */
@Composable
fun SearchScreen(onBack: () -> Unit, onOpenVerse: (Long) -> Unit, onOpenNoteAt: (Long, String, Int) -> Unit, onOpenPrayer: (Long) -> Unit, onOpenBible: (String) -> Unit) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val verses by remember { db.dao().observeAllVerses() }.collectAsStateWithLifecycle(initialValue = null)
    val folders by remember { db.dao().observeFolders() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val notes by remember { db.notesDao().observeSermonNotes() }.collectAsStateWithLifecycle(initialValue = null)
    val prayers by remember { db.extrasDao().observeAllPrayers() }.collectAsStateWithLifecycle(initialValue = null)
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }

    // Plain text of each note and prayer, worked out once per list (not on every keystroke).
    var noteText by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var prayerText by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    LaunchedEffect(notes) { noteText = withContext(Dispatchers.Default) { notes.orEmpty().associate { it.id to plainText(it.body) } } }
    LaunchedEffect(prayers) { prayerText = withContext(Dispatchers.Default) { prayers.orEmpty().associate { it.id to plainText(it.body) + if (it.answerNote.isNotBlank()) "\n" + it.answerNote else "" } } }

    val q = query.trim()
    val reference = remember(q) { ApiBible.parseRef(q)?.takeIf { r -> OfflineBible.indexOf(r.book).let { it >= 0 && r.chapter in 1..OfflineBible.BOOKS[it].chapters } } }
    val foundVerses = remember(q, verses) {
        if (q.isEmpty()) emptyList() else verses.orEmpty().filter {
            it.reference.contains(q, true) || it.text.contains(q, true) || it.note.contains(q, true) || (reference != null && VerseLinks.overlap(it.reference, q))
        }.sortedBy { if (it.reference.contains(q, true)) 0 else 1 }
    }
    fun places(text: String): List<Int> {
        val plain = occurrences(text, q)
        return if (reference == null) plain else (plain + VerseLinks.mentions(q, text).map { it.at }).distinct().sorted()
    }
    val foundNotes = remember(q, notes, noteText) {
        if (q.isEmpty()) emptyList() else notes.orEmpty().mapNotNull { n ->
            val text = noteText[n.id].orEmpty()
            val hits = places(text)
            val title = n.title.contains(q, true)
            if (hits.isEmpty() && !title) null else Found(n, text, hits, title)
        }.sortedBy { if (it.inTitle) 0 else 1 }
    }
    val foundPrayers = remember(q, prayers, prayerText) {
        if (q.isEmpty()) emptyList() else prayers.orEmpty().mapNotNull { p ->
            val text = prayerText[p.id].orEmpty()
            val hits = places(text)
            val title = p.title.contains(q, true) || (reference != null && p.verseRef.isNotBlank() && VerseLinks.overlap(p.verseRef, q))
            if (hits.isEmpty() && !title) null else Found(p, text, hits, title)
        }.sortedBy { if (it.inTitle) 0 else 1 }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { AppTopBar(title = "Search", onBack = onBack) }) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                placeholder = { Text("Verses, notes and prayers") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear search") } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                shape = CardShape, colors = fieldColors()
            )
            Spacer(Modifier.height(8.dp))
            if (q.isEmpty()) {
                Text(
                    "Type a word, a name or a reference like John 3:16.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp)
                )
                return@Column
            }
            val nothing = foundVerses.isEmpty() && foundNotes.isEmpty() && foundPrayers.isEmpty()
            // Back to the top as the search changes (the list would otherwise stay with the row it was on).
            val list = androidx.compose.foundation.lazy.rememberLazyListState()
            LaunchedEffect(q) { list.scrollToItem(0) }
            LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp), modifier = Modifier.fillMaxSize()) {
                if (reference != null) item(key = "bible") {
                    SoftCard(onClick = { onOpenBible(q) }) {
                        Text("Read ${OfflineBible.title(OfflineBible.indexOf(reference.book), reference.chapter)}", style = MaterialTheme.typography.titleMedium)
                        Text("Open the chapter in the Bible", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (nothing && verses != null && notes != null && prayers != null) item(key = "none") {
                    Box(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text("Nothing saved mentions “$q”.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (foundVerses.isNotEmpty()) {
                    item(key = "hv") { SectionHeader("Saved verses", foundVerses.size) }
                    val names = folders.associate { it.id to it.name }
                    items(foundVerses, key = { "v${it.id}" }) { v: Verse -> VerseResult(v, q, names[v.folderId], showNote = v.note.contains(q, true)) { onOpenVerse(v.id) } }
                }
                if (foundNotes.isNotEmpty()) {
                    item(key = "hn") { SectionHeader("Sermon notes", foundNotes.size) }
                    items(foundNotes, key = { "n${it.item.id}" }) { f: Found<SermonNoteItem> ->
                        val n = f.item
                        fun open(hit: Int) {
                            // Opens at the words as they stand in the note, and the number of that match in it.
                            val at = f.hits.getOrNull(hit) ?: return onOpenNoteAt(n.id, "", 0)
                            val words = wordsAt(f.text, at, q)
                            onOpenNoteAt(n.id, words, occurrences(f.text.substring(0, at), words).size)
                        }
                        SoftCard(onClick = { open(0) }) {
                            Text(highlight(n.title, q), style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (n.categoryNames.isBlank()) formatDay(n.dateEpochDay) else "${formatDay(n.dateEpochDay)}  ·  ${n.categoryNames}",
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            f.hits.take(2).forEachIndexed { i, at ->
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    snippet(f.text, at, wordsAt(f.text, at, q).length), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth().clickable { open(i) }
                                )
                            }
                            if (f.hits.size > 2) More(f.hits.size - 2, "note")
                        }
                    }
                }
                if (foundPrayers.isNotEmpty()) {
                    item(key = "hp") { SectionHeader("Prayers", foundPrayers.size) }
                    items(foundPrayers, key = { "p${it.item.id}" }) { f: Found<PrayerItem> ->
                        SoftCard(onClick = { onOpenPrayer(f.item.id) }) {
                            Text(highlight(f.item.title, q), style = MaterialTheme.typography.titleMedium)
                            Text(
                                f.item.categoryName + (f.item.answeredEpochDay?.let { "  ·  Answered " + formatDay(it) } ?: ""),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            f.hits.firstOrNull()?.let { at ->
                                Spacer(Modifier.height(8.dp))
                                Text(snippet(f.text, at, wordsAt(f.text, at, q).length), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            if (f.hits.size > 1) More(f.hits.size - 1, "prayer")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun More(count: Int, where: String) {
    Spacer(Modifier.height(8.dp))
    Text("$count more in this $where", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The words found at [at]: what was typed, or a reference written another way ("Jn 3:16" for "John 3:16"). */
private fun wordsAt(text: String, at: Int, q: String): String =
    if (text.startsWith(q, at, ignoreCase = true)) text.substring(at, at + q.length)
    else VerseLinks.mentions(q, text).firstOrNull { it.at == at }?.written ?: q
