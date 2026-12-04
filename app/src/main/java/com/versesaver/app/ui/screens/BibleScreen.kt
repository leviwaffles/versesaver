package com.versesaver.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.versesaver.app.data.ApiBible
import com.versesaver.app.data.BibleApi
import com.versesaver.app.data.LocalBible
import com.versesaver.app.data.OfflineBible
import com.versesaver.app.data.VerseNum
import com.versesaver.app.share.ShareVerse
import com.versesaver.app.ui.components.AccentButton
import com.versesaver.app.ui.components.ActionTile
import com.versesaver.app.ui.components.AppTopBar
import com.versesaver.app.ui.components.CardShape
import com.versesaver.app.ui.components.LineIcons
import com.versesaver.app.ui.components.SaveVerseDialog
import com.versesaver.app.ui.components.ShareVerseSheet
import com.versesaver.app.ui.components.shareText
import com.versesaver.app.ui.theme.ScriptureLargeStyle
import com.versesaver.app.ui.theme.accentText
import com.versesaver.app.ui.theme.accentTint

/** Where the reader was left: book, chapter and translation ("" = the one chosen in Settings). */
object BiblePlace {
    private fun prefs(c: Context) = c.getSharedPreferences("bible_place", Context.MODE_PRIVATE)
    fun book(c: Context) = prefs(c).getInt("book", OfflineBible.indexOf("JHN")).coerceIn(0, 65)
    fun chapter(c: Context) = prefs(c).getInt("chapter", 1).coerceIn(1, OfflineBible.BOOKS[book(c)].chapters)
    fun translation(c: Context): String = prefs(c).getString("translation", "") ?: ""
    fun started(c: Context) = prefs(c).contains("book")
    fun set(c: Context, book: Int, chapter: Int, translation: String) =
        prefs(c).edit().putInt("book", book).putInt("chapter", chapter).putString("translation", translation).apply()
}

/** The Bible over whatever is open (a note being written, a prayer), closing back to it as it was. */
@Composable
fun BibleDialog(reference: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { BibleScreen(reference, onBack = onDismiss) }
    }
}

/**
 * A chapter at a time. KJV, WEB and ASV are inside the app; other translations load each chapter
 * from the internet. Opens at [reference] (its verses tinted), or where it was left. Tap verses to
 * select them, then share, save or copy.
 */
@Composable
fun BibleScreen(reference: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val bible = LocalBible.current
    val confirm = com.versesaver.app.ui.components.rememberConfirmTap()
    val asked = remember(reference) { ApiBible.parseRef(reference.trim()) }
    val askedBook = remember(reference) { asked?.let { OfflineBible.indexOf(it.book) }?.takeIf { it >= 0 } }
    var book by rememberSaveable(reference) { mutableStateOf(askedBook ?: BiblePlace.book(context)) }
    var chapter by rememberSaveable(reference) {
        mutableStateOf(if (askedBook != null) asked!!.chapter.coerceIn(1, OfflineBible.BOOKS[askedBook].chapters) else BiblePlace.chapter(context))
    }
    var picked by rememberSaveable { mutableStateOf(BiblePlace.translation(context)) }
    val translation = bible.all.firstOrNull { it.id.equals(picked, ignoreCase = true) }?.id ?: bible.selected
    var verses by remember { mutableStateOf<List<VerseNum>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf(emptySet<Int>()) }
    var choosing by remember { mutableStateOf(false) }
    var translations by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf<ShareVerse?>(null) }
    var saving by remember { mutableStateOf<ShareVerse?>(null) }
    val list = rememberLazyListState()
    // The verses asked for, tinted until another chapter is opened.
    val marked: IntRange? = if (asked?.verse != null && book == askedBook && chapter == asked.chapter) {
        asked.verse..(if (asked.endChapter != null && asked.endChapter != asked.chapter) 999 else asked.endVerse ?: asked.verse)
    } else null

    LaunchedEffect(book, chapter, translation, attempt) {
        verses = null; failed = false; selected = emptySet()
        BiblePlace.set(context, book, chapter, picked)
        val found = if (OfflineBible.has(translation)) OfflineBible.chapter(translation, book, chapter) else {
            val b = OfflineBible.BOOKS[book]
            // A one-chapter book is asked for by its verses, since "Jude 1" can be read as its first verse.
            val ref = if (b.chapters == 1) "${b.name} 1:1-${OfflineBible.verseCount(book, 1)}" else OfflineBible.title(book, chapter)
            BibleApi.fetchPassage(ref, translation, bible)?.let { p -> p.verses.ifEmpty { listOf(VerseNum(chapter, 1, p.text)) } }
        }
        verses = found
        failed = found == null
        if (found != null) {
            val at = marked?.let { r -> found.indexOfFirst { it.verse == r.first } } ?: -1
            list.scrollToItem(if (at > 0) at + 1 else 0)
        }
    }

    fun move(by: Int) {
        val b = OfflineBible.BOOKS
        val c = chapter + by
        when {
            c in 1..b[book].chapters -> chapter = c
            c < 1 && book > 0 -> { book--; chapter = b[book].chapters }
            c > b[book].chapters && book < b.size - 1 -> { book++; chapter = 1 }
        }
    }
    fun chosen(): ShareVerse {
        val all = verses.orEmpty().filter { it.verse in selected }
        return ShareVerse("${OfflineBible.title(book, chapter)}:${OfflineBible.spans(selected)}", all.joinToString(" ") { it.text }, translation)
    }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(title = "Bible", onBack = onBack, actions = {
                Box {
                    TextButton(colors = com.versesaver.app.ui.components.topBarTextButtonColors(), onClick = { translations = true }) { Text("$translation ▾") }
                    DropdownMenu(expanded = translations, onDismissRequest = { translations = false }) {
                        bible.all.sortedByDescending { OfflineBible.has(it.id) }.forEach { t ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(t.id + if (t.id == translation) "  ✓" else "")
                                        Text(if (OfflineBible.has(t.id)) "${t.name} · offline" else t.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                                onClick = { translations = false; picked = t.id }
                            )
                        }
                    }
                }
            })
        },
        bottomBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.background).navigationBarsPadding()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                if (selected.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${OfflineBible.title(book, chapter)}:${OfflineBible.spans(selected)}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Default.Close, contentDescription = "Clear selection") }
                    }
                    Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionTile("Copy", LineIcons.copy, Modifier.weight(1f)) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Verse", shareText(chosen())))
                            confirm()
                            if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(context, "Copied", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        ActionTile("Share", LineIcons.share, Modifier.weight(1f)) { sharing = chosen() }
                        ActionTile("Save", LineIcons.save, Modifier.weight(1f)) { saving = chosen() }
                    }
                } else {
                    // Chapters, within thumb reach: back, where you are (tap to go elsewhere), on.
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { move(-1) }, enabled = book > 0 || chapter > 1) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous chapter") }
                        TextButton(onClick = { choosing = true }, modifier = Modifier.weight(1f), colors = com.versesaver.app.ui.components.accentTextButtonColors()) {
                            Text(OfflineBible.title(book, chapter), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        }
                        IconButton(onClick = { move(1) }, enabled = book < 65 || chapter < OfflineBible.BOOKS[book].chapters) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next chapter") }
                    }
                }
            }
        }
    ) { padding ->
        val shown = verses
        when {
            failed -> Column(Modifier.padding(padding).fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(
                    "Couldn't load ${OfflineBible.title(book, chapter)} in $translation. It needs internet; KJV, WEB and ASV don't.",
                    style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(20.dp))
                AccentButton("Read it in KJV", onClick = { picked = "KJV" })
                TextButton(colors = com.versesaver.app.ui.components.accentTextButtonColors(), onClick = { attempt++ }) { Text("Try again") }
            }
            shown == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = accentText()) }
            else -> LazyColumn(state = list, modifier = Modifier.padding(padding), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp)) {
                item(key = "head") {
                    Text(
                        OfflineBible.title(book, chapter), style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp).semantics { heading() }
                    )
                }
                items(shown, key = { "${it.chapter}:${it.verse}" }) { v ->
                    if (v.verse == 0) {
                        Text(
                            v.text, style = com.versesaver.app.ui.theme.ScriptureStyle, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                        )
                    } else {
                        val on = v.verse in selected
                        val tint = when {
                            on -> accentTint(0.22f)
                            marked != null && v.verse in marked -> accentTint(0.09f)
                            else -> Color.Transparent
                        }
                        val number = accentText()
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = number, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, baselineShift = BaselineShift(0.3f))) { append("${v.verse}") }
                                append("  ")
                                append(v.text)
                            },
                            style = ScriptureLargeStyle,
                            modifier = Modifier.fillMaxWidth().clip(CardShape).background(tint)
                                .toggleable(value = on, role = Role.Checkbox) { selected = if (on) selected - v.verse else selected + v.verse }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }

    if (choosing) ChapterPicker(book, chapter, onPick = { b, c -> book = b; chapter = c; choosing = false }, onDismiss = { choosing = false })
    sharing?.let { ShareVerseSheet(it, onDismiss = { sharing = null }) }
    saving?.let { SaveVerseDialog(it, from = "", onDismiss = { saving = null }) }
}

/** Every book, Old Testament then New; then the chapters of the one tapped. */
@Composable
private fun ChapterPicker(book: Int, chapter: Int, onPick: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    var open by remember { mutableStateOf<Int?>(null) }
    Dialog(onDismissRequest = { if (open != null) open = null else onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(start = if (open == null) 20.dp else 8.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (open != null) IconButton(onClick = { open = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to the books") }
                    Text(open?.let { OfflineBible.BOOKS[it].name } ?: "Go to", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close") }
                }
                val b = open
                if (b == null) LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    fun section(title: String, range: IntRange) {
                        item(span = { GridItemSpan(maxLineSpan) }) { Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp)) }
                        items(range.toList(), key = { it }) { i ->
                            PickCell(OfflineBible.BOOKS[i].name, i == book) { if (OfflineBible.BOOKS[i].chapters == 1) onPick(i, 1) else open = i }
                        }
                    }
                    section("Old Testament", 0..38)
                    section("New Testament", 39..65)
                } else LazyVerticalGrid(
                    columns = GridCells.Adaptive(56.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items((1..OfflineBible.BOOKS[b].chapters).toList()) { c -> PickCell("$c", b == book && c == chapter, center = true) { onPick(b, c) } }
                }
            }
        }
    }
}

@Composable
private fun PickCell(label: String, current: Boolean, center: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(CardShape)
            .background(if (current) accentTint(0.22f) else MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = if (center) Alignment.Center else Alignment.CenterStart
    ) { Text(label, style = MaterialTheme.typography.labelLarge) }
}
