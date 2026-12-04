package com.versesaver.app.ui.screens

import com.versesaver.app.ui.components.confirmTap

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.ui.NotesViewModel
import com.versesaver.app.ui.components.AppTopBar
import com.versesaver.app.ui.components.CardShape
import com.versesaver.app.ui.components.CategoryMultiPickerDialog
import com.versesaver.app.ui.components.ConfirmDialog
import com.versesaver.app.ui.components.DayPickerDialog
import com.versesaver.app.ui.components.FieldButton
import com.versesaver.app.ui.components.RichTextController
import com.versesaver.app.ui.components.RichTextEditor
import com.versesaver.app.ui.components.UnsavedChangesDialog
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.versesaver.app.ui.components.topBarTextButtonColors
import com.versesaver.app.ui.components.fieldColors
import com.versesaver.app.ui.components.formatDay
import java.time.LocalDate

/**
 * Create or edit a sermon note: title, editable date, category and a rich-text body.
 * Scans and PDFs open here as an editable preview (fix mistakes, fill or clear blanks,
 * pick date and category) before anything is saved.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SermonEditorScreen(
    notesVm: NotesViewModel,
    noteId: Long,            // 0 = new note
    presetCategoryId: Long,  // -1 = none chosen yet
    fromDraft: Boolean,      // true = open the scan/PDF preview
    findText: String = "",   // opened from search: show this text...
    findHit: Int = 0,        // ...at its match number findHit (0 = first)
    onBack: () -> Unit
) {
    var loaded by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf("") }
    var html by rememberSaveable { mutableStateOf("") }
    var epochDay by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) } // defaults to today
    // Chosen categories, saved as "1,4,7". Empty means the note is uncategorized.
    var categoryCsv by rememberSaveable { mutableStateOf(if (presetCategoryId > 0) presetCategoryId.toString() else "") }
    val selectedIds: Set<Long> = categoryCsv.split(",").mapNotNull { it.toLongOrNull() }.toSet()
    var source by rememberSaveable { mutableStateOf("typed") }
    var dirty by rememberSaveable { mutableStateOf(false) }
    // Saved notes open in Read mode (tapping shows verses, never the keyboard); Edit switches to typing.
    var reading by rememberSaveable { mutableStateOf(noteId > 0 && !fromDraft) }
    // The note's id once it has been saved (Save keeps the note open, so a new note gets one then).
    var savedId by rememberSaveable { mutableStateOf(noteId) }
    // Started from the start screen's Notes box: empty that box once this is saved.
    var fromLanding by rememberSaveable { mutableStateOf(false) }

    var showDay by remember { mutableStateOf(false) }
    var showCategory by remember { mutableStateOf(false) }
    var showDiscard by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    // Save was tapped without a title: the field says it needs one.
    var showMissing by remember { mutableStateOf(false) }
    val view = androidx.compose.ui.platform.LocalView.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var editorFocused by remember { mutableStateOf(false) }
    var headerHeight by remember { mutableStateOf(-1) }
    var maxHeaderHeight by remember { mutableStateOf(0) }
    val density = LocalDensity.current

    val categories by notesVm.sermonCategories.collectAsStateWithLifecycle()
    val controller = remember { RichTextController() }
    // Fill-in blanks: how many are filled, and review mode (answers covered, guess or reveal).
    val blankCount = remember(html) { com.versesaver.app.data.HtmlText.blankCounts(html) }
    var reviewing by rememberSaveable { mutableStateOf(false) }
    var answers by remember { mutableStateOf<List<String>>(emptyList()) }
    val results = remember { androidx.compose.runtime.mutableStateMapOf<Int, Boolean>() }
    var current by remember { mutableStateOf(0) }
    var guess by remember { mutableStateOf("") }
    // What happened to the last blank: right, a wrong guess, or shown (with the answer).
    var lastResult by remember { mutableStateOf<Pair<ReviewKind, String>?>(null) }
    fun focusNext(from: Int) {
        val n = answers.size
        val next = (1..n).map { (from + it) % n }.firstOrNull { it !in results } ?: return
        current = next; controller.reviewFocus(next)
    }
    fun startReview() {
        controller.startReview { list ->
            answers = list; results.clear(); guess = ""; lastResult = null
            if (list.isNotEmpty()) { reviewing = true; current = 0; controller.reviewFocus(0) }
        }
    }
    fun endReview() { controller.endReview(); reviewing = false; results.clear(); lastResult = null }
    val tap = com.versesaver.app.ui.components.rememberConfirmTap()
    fun mark(right: Boolean) {
        results[current] = right; controller.reviewMark(current, right); guess = ""
        focusNext(current)
    }
    fun check() {
        val answer = answers[current]
        val right = com.versesaver.app.data.BlankCheck.isRight(guess, answer)
        lastResult = (if (right) ReviewKind.RIGHT else ReviewKind.WRONG) to answer
        if (right) tap()
        mark(right)
    }
    fun reveal() { lastResult = ReviewKind.SHOWN to answers[current]; mark(false) }
    val imeVisible = WindowInsets.isImeVisible

    LaunchedEffect(noteId, fromDraft) {
        if (!loaded) {
            if (noteId > 0) {
                notesVm.sermonNoteOnce(noteId)?.let {
                    title = it.title; html = it.body; epochDay = it.dateEpochDay; source = it.source
                }
                categoryCsv = notesVm.sermonNoteCategoryIds(noteId).joinToString(",")
            } else if (fromDraft) {
                notesVm.takeDraft()?.let { title = it.title; html = it.html; source = it.source }
                dirty = true
            } else notesVm.takeLandingHandoff()?.let { html = it; dirty = true; fromLanding = true }
            loaded = true
        }
    }

    // Opened from a search result: scroll to that spot and mark it (once, not after rotating etc.).
    var findShown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(loaded) {
        if (loaded && findText.isNotEmpty() && !findShown) {
            findShown = true
            controller.showMatch(findText, findHit)
        }
    }

    fun leave() { if (dirty) showDiscard = true else onBack() }
    BackHandler { if (reviewing) endReview() else leave() }

    // Save keeps the note open, in Read mode; leaving with unsaved changes can also save on the way out.
    val context = androidx.compose.ui.platform.LocalContext.current
    fun save(leave: Boolean = false) {
        controller.getHtml { latest ->
            val body = latest ?: html
            notesVm.saveSermonNote(if (savedId > 0) savedId else 0L, selectedIds.toList(), title.trim(), body, epochDay, source) { id ->
                savedId = id; html = body; dirty = false
                if (fromLanding) { fromLanding = false; notesVm.clearLanding() }
                if (leave) onBack() else {
                    reading = true; showMissing = false
                    view.confirmTap()
                    android.widget.Toast.makeText(context, "Saved", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    fun trySave() { if (title.isBlank()) { showMissing = true; reading = false; keyboard?.hide(); controller.webView?.clearFocus() } else save() }

    val categoryLabel = categories.orEmpty().filter { it.id in selectedIds }.joinToString(", ") { it.name }
        .ifEmpty { "None" }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (reviewing) {
                AppTopBar(title = "Review blanks", onBack = { endReview() }, actions = {
                    // (The summary at the end has its own Done.)
                    if (results.size < answers.size) TextButton(colors = topBarTextButtonColors(), onClick = { endReview() }) { Text("Done") }
                })
            } else if (reading) AppTopBar(title = "", onBack = { leave() }, actions = {
                // The note's own title is just below, so the bar has none. Edit (and Save) stay in view;
                // the rest is in the More menu, with Delete apart from Edit.
                // Beside Edit whenever the note has filled-in blanks; a shorter label when the bar is tight.
                if (blankCount.first > 0) {
                    val tight = dirty || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
                    TextButton(colors = topBarTextButtonColors(), onClick = { startReview() }) {
                        Text(if (tight) "Review" else "Review blanks", maxLines = 1, softWrap = false)
                    }
                }
                TextButton(colors = topBarTextButtonColors(), onClick = { reading = false }) { Text("Edit") }
                if (dirty) {
                    TextButton(colors = topBarTextButtonColors(), onClick = { trySave() }) { Text("Save") }
                }
                com.versesaver.app.ui.components.MoreMenu(buildList {
                    if (savedId > 0 && !dirty) add(com.versesaver.app.ui.components.MoreItem("Delete note", destructive = true) { notesVm.deleteSermonNote(savedId); onBack() })
                })
            }) else AppTopBar(title = if (savedId > 0) "Editing" else "New note", onBack = { leave() }, actions = {
                TextButton(colors = topBarTextButtonColors(), onClick = { reading = true }) { Text("Read") }
                TextButton(
                    colors = topBarTextButtonColors(), // category is optional
                    onClick = { trySave() }
                ) { Text("Save") }
            })
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).consumeWindowInsets(padding).imePadding().padding(horizontal = 20.dp)
        ) {
            // Title / date / category hide while you type in the body, to leave room for the keyboard.
            // When they reappear (keyboard closed) they push the editor down; scroll its text by the
            // same amount so what you were reading stays where it is. (Not when they hide: then the
            // editor keeps the line you are typing on above the keyboard by itself.)
            AnimatedVisibility(
                visible = !(editorFocused && imeVisible) && !reviewing,
                modifier = Modifier.onSizeChanged { size ->
                    val previous = headerHeight
                    headerHeight = size.height
                    if (size.height > maxHeaderHeight) {
                        maxHeaderHeight = size.height
                        controller.setCollapsibleSpace(size.height / density.density)
                    }
                    if (previous >= 0 && size.height > previous) {
                        controller.scrollBy((size.height - previous) / density.density)
                    }
                }
            ) {
                Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                  if (reading) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleLarge)
                        Text(
                            formatDay(epochDay) + (if (selectedIds.isNotEmpty()) " · $categoryLabel" else ""),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        // On its own line, so the date line never breaks with one word left over.
                        if (blankCount.second > 0) {
                            Text(
                                "${blankCount.first} of ${blankCount.second} blanks filled",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                  } else {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; dirty = true },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Title") },
                        isError = showMissing && title.isBlank(),
                        supportingText = if (showMissing && title.isBlank()) { { Text("Needed to save") } } else null,
                        shape = CardShape,
                        colors = fieldColors()
                    )
                    if (blankCount.second > 0) {
                        Text(
                            "${blankCount.first} of ${blankCount.second} blanks filled",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FieldButton("Date", formatDay(epochDay), { showDay = true }, Modifier.weight(1f))
                        FieldButton("Categories", categoryLabel, { showCategory = true }, Modifier.weight(1f))
                    }
                  }
                }
            }
            Spacer(Modifier.height(12.dp))
            Card(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = 16.dp),
                shape = CardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                if (loaded) {
                    RichTextEditor(
                        initialHtml = html,
                        placeholder = "Start typing...",
                        controller = controller,
                        onHtmlChange = { if (it != html) { html = it; dirty = true } },
                        onFocusChange = { editorFocused = it },
                        modifier = Modifier.fillMaxSize(),
                        blanks = true,
                        readOnly = reading,
                        noteTitle = title,
                        onReviewTap = { i -> if (reviewing) { current = i; controller.reviewFocus(i) } }
                    )
                }
            }
            // Review: guess the covered answer, or reveal it, with what happened shown in words (not
            // only color) right away. Ends with how many were right.
            if (reviewing && answers.isNotEmpty()) {
                com.versesaver.app.ui.components.SoftCard(Modifier.padding(bottom = 16.dp)) {
                    val n = answers.size
                    if (results.size < n) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Blank ${current + 1} of $n", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text("${results.values.count { it }} right", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { results.size / n.toFloat() },
                            modifier = Modifier.fillMaxWidth(),
                            color = com.versesaver.app.ui.theme.accentText(),
                            trackColor = MaterialTheme.colorScheme.outline,
                            drawStopIndicator = {}
                        )
                        lastResult?.let { (kind, said) ->
                            Spacer(Modifier.height(10.dp))
                            ReviewOutcome(kind, said)
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = guess, onValueChange = { guess = it },
                            modifier = Modifier.fillMaxWidth(), singleLine = true,
                            placeholder = { Text("Type the missing words") },
                            // Autocorrect would "fix" sermon words into other words.
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                                autoCorrectEnabled = false
                            ),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (guess.isNotBlank()) check() }),
                            shape = CardShape, colors = fieldColors()
                        )
                        Spacer(Modifier.height(8.dp))
                        // One filled button for the likely action; giving up is the quieter one.
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            com.versesaver.app.ui.components.OutlinedAccentButton("Show answer", Modifier.weight(1f)) { reveal() }
                            com.versesaver.app.ui.components.AccentButton("Check", enabled = guess.isNotBlank(), modifier = Modifier.weight(1f), onClick = { check() })
                        }
                    } else {
                        LaunchedEffect(Unit) { keyboard?.hide() }
                        ReviewSummary(
                            total = n,
                            missed = results.filterValues { !it }.keys.sorted().map { it to answers[it] },
                            onShow = { i -> current = i; controller.reviewFocus(i) },
                            onPractice = {
                                val missed = results.filterValues { !it }.keys.sorted()
                                missed.forEach { results.remove(it); controller.reviewCover(it) }
                                lastResult = null
                                current = missed.first(); controller.reviewFocus(current)
                            },
                            onAgain = { startReview() },
                            onDone = { endReview() }
                        )
                    }
                }
            }
        }
    }

    if (showDay) {
        DayPickerDialog(epochDay, onPick = { epochDay = it; dirty = true }, onDismiss = { showDay = false })
    }
    if (showCategory) {
        CategoryMultiPickerDialog(
            categories = categories ?: emptyList(),
            selectedIds = selectedIds,
            onChange = { categoryCsv = it.joinToString(","); dirty = true },
            onCreate = { name, done -> notesVm.addSermonCategory(name, done) },
            onDismiss = { showCategory = false }
        )
    }
    if (showDiscard) {
        UnsavedChangesDialog(
            what = "note",
            saveBlockedReason = if (title.isBlank()) "Add a title to save it." else null,
            onSave = { showDiscard = false; save(leave = true) },
            onDiscard = { showDiscard = false; onBack() },
            onDismiss = { showDiscard = false }
        )
    }
    if (showDelete) {
        ConfirmDialog(
            title = "Delete note?",
            message = "This note will be permanently deleted.",
            confirmLabel = "Delete",
            onConfirm = { showDelete = false; notesVm.deleteSermonNote(savedId); onBack() },
            onDismiss = { showDelete = false }
        )
    }
}

private enum class ReviewKind { RIGHT, WRONG, SHOWN }

/** What happened to the last blank, in words with a mark, so it never rests on color alone. */
@Composable
private fun ReviewOutcome(kind: ReviewKind, answer: String) {
    val (icon, text) = when (kind) {
        ReviewKind.RIGHT -> androidx.compose.material.icons.Icons.Default.Check to "Right: “$answer”"
        ReviewKind.WRONG -> androidx.compose.material.icons.Icons.Default.Close to "Not quite. It's “$answer”"
        ReviewKind.SHOWN -> androidx.compose.material.icons.Icons.Default.Info to "It's “$answer”"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }
    ) {
        androidx.compose.material3.Icon(
            icon, contentDescription = null, modifier = Modifier.size(18.dp),
            tint = if (kind == ReviewKind.RIGHT) com.versesaver.app.ui.theme.accentText() else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text, style = MaterialTheme.typography.bodyMedium,
            color = if (kind == ReviewKind.RIGHT) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
