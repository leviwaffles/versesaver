package com.versesaver.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.ui.MainViewModel
import com.versesaver.app.ui.NotesViewModel
import com.versesaver.app.ui.components.AppTopBar
import com.versesaver.app.ui.components.CardShape
import com.versesaver.app.ui.components.FormatToolbar
import com.versesaver.app.ui.components.RichTextController
import com.versesaver.app.ui.components.RichTextEditor
import com.versesaver.app.ui.theme.accentTint
import kotlinx.coroutines.delay

/** Start screen: a verse for today, the sections as a quiet list, plus an auto-saving rich-text box that grows with your text. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LandingScreen(
    vm: MainViewModel,
    notesVm: NotesViewModel,
    onSermons: () -> Unit,
    onVerses: () -> Unit,
    onPrayers: () -> Unit,
    onSettings: () -> Unit
,
    onOpenNoteAt: (noteId: Long, find: String, hit: Int) -> Unit = { _, _, _ -> },
    onOpenVerse: (Long) -> Unit = {},
    onNewPrayer: () -> Unit = {},
    onNewSermonNote: () -> Unit = {},
    onBible: () -> Unit = {},
    onSearch: () -> Unit = {}
) {
    val verseCount by vm.verseCount.collectAsStateWithLifecycle()
    val sermonCount by notesVm.sermonCount.collectAsStateWithLifecycle()
    val prayerCount by notesVm.prayerCount.collectAsStateWithLifecycle()
    val saved by vm.landingHtml.collectAsStateWithLifecycle()
    val today by notesVm.today.collectAsStateWithLifecycle()
    val answeredCount by notesVm.answeredCount.collectAsStateWithLifecycle()
    val recentNote by notesVm.recentNote.collectAsStateWithLifecycle()
    val lastSunday by notesVm.lastSundaySettings.collectAsStateWithLifecycle()
    val verseOfDay by vm.verseOfDay.collectAsStateWithLifecycle()
    var sharing by remember { mutableStateOf<com.versesaver.app.data.Verse?>(null) }
    // Picks today's prayers and rolls the day over after midnight.
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { notesVm.refreshToday() }

    val context = androidx.compose.ui.platform.LocalContext.current
    val controller = remember { RichTextController() }
    var editorFocused by remember { mutableStateOf(false) }
    var toolbarVisible by remember { mutableStateOf(false) }
    // Show the toolbar only while typing: the box has focus and the keyboard is up.
    // A short delay on hiding keeps it from flickering when you tap its buttons.
    val typing = editorFocused && WindowInsets.isImeVisible
    LaunchedEffect(typing) {
        if (typing) toolbarVisible = true else { delay(if (editorFocused) 0 else 600); toolbarVisible = false }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            // Today's date, not the app's name: it says something, and goes with the verse for today below.
            val dayTitle = java.time.LocalDate.ofEpochDay(today?.day ?: java.time.LocalDate.now().toEpochDay())
                .format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMM d"))
            AppTopBar(title = dayTitle, actions = {
                IconButton(onClick = onSearch) { Icon(Icons.Default.Search, contentDescription = "Search everything") }
                // A small dot while an update is waiting (it's installed from Settings too).
                val update by com.versesaver.app.update.AppUpdater.state.collectAsStateWithLifecycle()
                val waiting = update != com.versesaver.app.update.UpdateState.None
                IconButton(onClick = onSettings) {
                    androidx.compose.material3.BadgedBox(badge = { if (waiting) androidx.compose.material3.Badge(containerColor = MaterialTheme.colorScheme.secondary) }) {
                        Icon(Icons.Default.Settings, contentDescription = if (waiting) "Settings, update available" else "Settings")
                    }
                }
            })
        }
    ) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                VerseOfDayHero(verseOfDay, onOpen = { onOpenVerse(it) }, onShare = { sharing = it }, onSave = onVerses)
                val prayerExtras = buildList {
                    today?.let { t -> if (t.prayers.isNotEmpty()) add("Today ${t.prayers.count { it.id in t.prayed }} of ${t.prayers.size} prayed") }
                    if (answeredCount > 0) add("$answeredCount answered")
                }.joinToString(" · ")
                val biblePlace = if (!BiblePlace.started(context)) "Read any chapter" else "Continue in " + com.versesaver.app.data.OfflineBible.title(BiblePlace.book(context), BiblePlace.chapter(context))
                val prayerCountLine = countLabel(prayerCount, "prayer")
                SectionList(
                    listOf(
                        Triple("Sermon Notes", countLabel(sermonCount, "note"), onSermons),
                        Triple("Saved Verses", countLabel(verseCount, "verse"), onVerses),
                        Triple("Prayer Topics", if (prayerExtras.isEmpty()) prayerCountLine else "$prayerCountLine · $prayerExtras", onPrayers),
                        Triple("Bible", biblePlace, onBible)
                    )
                )

                com.versesaver.app.ui.components.UpdateLine()

                LastSundayCard(
                    note = recentNote,
                    hiddenNoteId = lastSunday?.hiddenNoteId ?: 0,
                    today = today?.day ?: java.time.LocalDate.now().toEpochDay(),
                    onOpen = onOpenNoteAt,
                    onHide = { notesVm.hideLastSunday(it) }
                )

                // Notes: a scratch pad that saves as you type. Plain card, so the verse above stays the bold thing.
                val html = saved
                if (html != null) NotesCard(
                    html = html,
                    controller = controller,
                    focused = editorFocused,
                    onFocusChange = { editorFocused = it },
                    onChange = { vm.setLandingHtml(it) },
                    onSendToPrayer = { body -> notesVm.handOffLanding(body); onNewPrayer() },
                    onSendToNote = { body -> notesVm.handOffLanding(body); onNewSermonNote() }
                )
            }
            // Sits below the scrolling content and above the keyboard, so it never covers the text.
            if (toolbarVisible) FormatToolbar(controller)
        }
    }
    sharing?.let { v ->
        com.versesaver.app.ui.components.ShareVerseSheet(com.versesaver.app.share.ShareVerse(v.reference, v.text, v.translation), onDismiss = { sharing = null })
    }
}

/**
 * The start screen's Notes box. Starts two lines tall when empty and grows as you type.
 * With text in it, it opens in Read mode (Edit switches to typing) and a ⋮ menu can turn it into
 * a prayer or a sermon note (the box is emptied once that is saved) or copy it.
 */
@Composable
private fun NotesCard(
    html: String,
    controller: RichTextController,
    focused: Boolean,
    onFocusChange: (Boolean) -> Unit,
    onChange: (String) -> Unit,
    onSendToPrayer: (String) -> Unit,
    onSendToNote: (String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val hasText = remember(html) {
        com.versesaver.app.data.HtmlText.textOf(com.versesaver.app.data.HtmlText.parse(html)).isNotBlank()
    }
    // Decided once: a box with text opens in Read mode, an empty one ready to type.
    var readChoice by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) { if (readChoice == null) readChoice = hasText }
    val reading = (readChoice ?: hasText) && hasText

    // "Saved" shows briefly after you stop typing.
    var changes by remember { mutableStateOf(0) }
    var showSaved by remember { mutableStateOf(false) }
    LaunchedEffect(changes) {
        if (changes > 0) { showSaved = false; delay(900); showSaved = true; delay(1600); showSaved = false }
    }
    val savedAlpha by androidx.compose.animation.core.animateFloatAsState(if (showSaved) 1f else 0f, label = "saved")

    fun withLatest(use: (String) -> Unit) = controller.getHtml { use(it ?: html) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 16.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Notes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "  ·  Saved",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.graphicsLayer { alpha = savedAlpha }
            )
            Spacer(Modifier.weight(1f))
            if (hasText) {
                TextButton(
                    colors = com.versesaver.app.ui.components.topBarTextButtonColors(),
                    onClick = { readChoice = !reading }
                ) { Text(if (reading) "Edit" else "Read") }
                com.versesaver.app.ui.components.MoreMenu(listOf(
                    com.versesaver.app.ui.components.MoreItem("Make a prayer") { withLatest(onSendToPrayer) },
                    com.versesaver.app.ui.components.MoreItem("Start a sermon note") { withLatest(onSendToNote) },
                    com.versesaver.app.ui.components.MoreItem("Copy") {
                        withLatest { latest ->
                            val text = com.versesaver.app.data.HtmlText.toMarkdown(latest)
                                .replace("**", "").replace(Regex("(?m)^#+ "), "").trim()
                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("Notes", text))
                            // Android 13 and later show their own "Copied" message.
                            if (android.os.Build.VERSION.SDK_INT < 33) {
                                android.widget.Toast.makeText(context, "Copied", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                ))
            }
        }
        RichTextEditor(
            initialHtml = html,
            placeholder = "A thought, a verse to look up, something to pray about…",
            controller = controller,
            onHtmlChange = { onChange(it); if (focused) changes++ },
            onFocusChange = onFocusChange,
            // The editor page has its own 16px top padding; pull it up under the "Notes" row so the
            // text sits close to its label instead of a line below it.
            modifier = Modifier.fillMaxWidth().layout { m, c ->
                val pull = 12.dp.roundToPx()
                val p = m.measure(c)
                layout(p.width, (p.height - pull).coerceAtLeast(0)) { p.place(0, -pull) }
            },
            autoHeight = true,
            minHeight = if (reading || (!hasText && !focused)) 56.dp else 140.dp,
            showToolbar = false,
            readOnly = reading
        )
    }
}

private fun countLabel(count: Int, noun: String) ="$count $noun${if (count == 1) "" else "s"}"

/** Shown before any verse is saved. King James wording (public domain). */
private val WelcomeVerse = com.versesaver.app.data.Verse(
    id = 0, folderId = 0, reference = "Psalm 119:105",
    text = "Thy word is a lamp unto my feet, and a light unto my path.", translation = "KJV"
)

/**
 * The one bold thing on the start screen: a verse for today from your saved verses, in Plex Serif,
 * on the accent rule used for verses everywhere else. Tap it to open the verse.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerseOfDayHero(
    verse: com.versesaver.app.data.Verse?,
    onOpen: (Long) -> Unit,
    onShare: (com.versesaver.app.data.Verse) -> Unit,
    onSave: () -> Unit
) {
    val v = verse ?: WelcomeVerse
    val rule = com.versesaver.app.ui.theme.accentText()
    Card(
        onClick = { if (verse != null) onOpen(verse.id) else onSave() },
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = accentTint(0.07f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(rule))
            Column(Modifier.weight(1f).padding(start = 17.dp, end = 8.dp, top = 16.dp, bottom = 6.dp)) {
                Text(
                    if (verse != null) "Verse for today" else "Welcome",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    v.text, style = com.versesaver.app.ui.theme.ScriptureLargeStyle,
                    maxLines = 8, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 8.dp)
                )
                Spacer(Modifier.height(8.dp))
                // Reference on the left, Share on the right; with large text Share moves to its own line.
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        v.reference + if (v.translation.isNotBlank()) "  " + v.translation else "",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = rule,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    val colors = com.versesaver.app.ui.components.accentTextButtonColors()
                    if (verse != null) {
                        TextButton(onClick = { onShare(verse) }, colors = colors) { Text("Share") }
                    } else {
                        TextButton(onClick = onSave, colors = colors) { Text("Save a verse") }
                    }
                }
            }
        }
    }
}

/** The sections as one calm grouped list: name, a short count, and a chevron. */
@Composable
private fun SectionList(rows: List<Triple<String, String, () -> Unit>>) {
    Card(
        modifier = Modifier.fillMaxWidth(), shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        rows.forEachIndexed { i, (title, sub, onClick) ->
            if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick, role = Role.Button)
                    .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
