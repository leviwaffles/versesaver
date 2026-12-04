package com.versesaver.app.ui.screens

import com.versesaver.app.ui.components.confirmTap

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import com.versesaver.app.ui.components.CategoryPickerDialog
import com.versesaver.app.ui.components.ConfirmDialog
import com.versesaver.app.ui.components.FieldButton
import com.versesaver.app.ui.components.RichTextController
import com.versesaver.app.ui.components.RichTextEditor
import com.versesaver.app.ui.components.UnsavedChangesDialog
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.versesaver.app.ui.components.topBarTextButtonColors
import com.versesaver.app.ui.components.fieldColors

/** Create or edit a prayer: title, category, rich-text body, and a Pin / Unpin button. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrayerEditorScreen(
    notesVm: NotesViewModel,
    prayerId: Long,           // 0 = new prayer
    presetCategoryId: Long,   // -1 = none chosen yet
    onBack: () -> Unit
) {
    var loaded by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf("") }
    var html by rememberSaveable { mutableStateOf("") }
    var categoryId by rememberSaveable { mutableStateOf(presetCategoryId) }
    var pinned by rememberSaveable { mutableStateOf(false) }
    var answeredDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var answerNote by rememberSaveable { mutableStateOf("") }
    var answerVerse by rememberSaveable { mutableStateOf("") }
    var showAnswered by remember { mutableStateOf(false) }
    // True right after marking it answered, so the check plays its one short animation.
    var justAnswered by remember { mutableStateOf(false) }
    val stats by notesVm.prayerStats.collectAsStateWithLifecycle()
    var dirty by rememberSaveable { mutableStateOf(false) }
    // Saved prayers open in Read mode (tapping shows verses, never the keyboard); Edit switches to typing.
    var reading by rememberSaveable { mutableStateOf(prayerId > 0) }
    // The prayer's id once it has been saved (Save keeps the prayer open, so a new one gets one then).
    var savedId by rememberSaveable { mutableStateOf(prayerId) }
    // Started from the start screen's Notes box: empty that box once this is saved.
    var fromLanding by rememberSaveable { mutableStateOf(false) }

    var showCategory by remember { mutableStateOf(false) }
    var showDiscard by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    // Save was tapped without a title or category: those fields say what they need.
    var showMissing by remember { mutableStateOf(false) }
    val view = androidx.compose.ui.platform.LocalView.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var editorFocused by remember { mutableStateOf(false) }
    var headerHeight by remember { mutableStateOf(-1) }
    var maxHeaderHeight by remember { mutableStateOf(0) }
    val density = LocalDensity.current

    val categories by notesVm.prayerCategories.collectAsStateWithLifecycle()
    val controller = remember { RichTextController() }
    val imeVisible = WindowInsets.isImeVisible

    LaunchedEffect(prayerId) {
        if (!loaded) {
            if (prayerId > 0) {
                notesVm.prayerOnce(prayerId)?.let {
                    title = it.title; html = it.body; categoryId = it.categoryId; pinned = it.pinned
                    answeredDay = it.answeredEpochDay; answerNote = it.answerNote; answerVerse = it.verseRef
                }
            } else notesVm.takeLandingHandoff()?.let { html = it; dirty = true; fromLanding = true }
            loaded = true
        }
    }

    fun leave() { if (dirty) showDiscard = true else onBack() }
    BackHandler { leave() }

    // Save keeps the prayer open, in Read mode; leaving with unsaved changes can also save on the way out.
    val context = androidx.compose.ui.platform.LocalContext.current
    fun save(leave: Boolean = false) {
        controller.getHtml { latest ->
            val body = latest ?: html
            notesVm.savePrayer(if (savedId > 0) savedId else 0L, categoryId, title.trim(), body, pinned) { id ->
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

    val categoryName = categories?.firstOrNull { it.id == categoryId }?.name ?: "Choose"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(title = if (reading) "" else if (savedId > 0) "Editing" else "New prayer", onBack = { leave() }, actions = {
                TextButton(colors = topBarTextButtonColors(), onClick = { reading = !reading }) { Text(if (reading) "Edit" else "Read") }
                if (!reading || dirty) TextButton(
                    colors = topBarTextButtonColors(),
                    onClick = {
                        if (title.isBlank() || categoryId <= 0) {
                            showMissing = true; reading = false; keyboard?.hide(); controller.webView?.clearFocus()
                        } else save()
                    }
                ) { Text("Save") }
                // Pin and Delete are in the More menu, so the bar stays uncrowded and Delete sits apart from Edit.
                com.versesaver.app.ui.components.MoreMenu(buildList {
                    add(com.versesaver.app.ui.components.MoreItem(if (pinned) "Unpin" else "Pin") { pinned = !pinned; dirty = true })
                    if (reading && savedId > 0 && !dirty) add(com.versesaver.app.ui.components.MoreItem("Delete prayer", destructive = true) { notesVm.deletePrayer(savedId); onBack() })
                })
            })
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).consumeWindowInsets(padding).imePadding().padding(horizontal = 20.dp)
        ) {
            // When they reappear (keyboard closed) they push the editor down; scroll its text by the
            // same amount so what you were reading stays where it is. (Not when they hide: then the
            // editor keeps the line you are typing on above the keyboard by itself.)
            AnimatedVisibility(
                visible = !(editorFocused && imeVisible),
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
                            Text(categoryName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    FieldButton("Category", categoryName, { showCategory = true }, Modifier.fillMaxWidth())
                    if (showMissing && categoryId <= 0) Text("Choose a category to save", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 16.dp))
                    }
                    if (savedId > 0) {
                        val s = stats[savedId]
                        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (s == null || s.times == 0) "Not prayed yet"
                                    else "Prayed ${s.times} ${if (s.times == 1) "time" else "times"}" + (s.lastDay?.let { " · last " + shortDay(it) } ?: ""),
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                answeredDay?.let { d ->
                                    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                        com.versesaver.app.ui.components.AnsweredCheck(celebrate = justAnswered)
                                        Text("Answered " + com.versesaver.app.ui.components.formatDay(d), style = MaterialTheme.typography.labelMedium, color = com.versesaver.app.ui.theme.accentText())
                                    }
                                }
                            }
                            if (answeredDay == null) {
                                TextButton(colors = com.versesaver.app.ui.components.accentTextButtonColors(), onClick = { showAnswered = true }) { Text("Mark answered") }
                            } else {
                                TextButton(colors = com.versesaver.app.ui.components.accentTextButtonColors(), onClick = { showAnswered = true }) { Text("Edit") }
                                TextButton(colors = com.versesaver.app.ui.components.accentTextButtonColors(), onClick = {
                                    answeredDay = null
                                    notesVm.setAnswered(savedId, null, answerNote, answerVerse)
                                }) { Text("Mark unanswered") }
                            }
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
                        placeholder = "Write your prayer...",
                        controller = controller,
                        onHtmlChange = { if (it != html) { html = it; dirty = true } },
                        onFocusChange = { editorFocused = it },
                        modifier = Modifier.fillMaxSize(),
                        readOnly = reading,
                        noteTitle = title
                    )
                }
            }
        }
    }

    if (showCategory) {
        CategoryPickerDialog(
            categories = categories ?: emptyList(),
            selectedId = categoryId,
            onSelect = { categoryId = it; dirty = true },
            onCreate = { name, done -> notesVm.addPrayerCategory(name, done) },
            onDismiss = { showCategory = false }
        )
    }
    if (showAnswered) {
        com.versesaver.app.ui.components.AnsweredSheet(
            initialDay = answeredDay, initialNote = answerNote, initialVerse = answerVerse,
            onSave = { d, note, verse ->
                justAnswered = answeredDay == null && d != null
                if (justAnswered) view.confirmTap()
                answeredDay = d; answerNote = note.trim(); answerVerse = verse.trim()
                notesVm.setAnswered(savedId, d, note, verse)
                showAnswered = false
            },
            onDismiss = { showAnswered = false }
        )
    }
    if (showDiscard) {
        UnsavedChangesDialog(
            what = "prayer",
            saveBlockedReason = when {
                title.isBlank() -> "Add a title to save it."
                categoryId <= 0 -> "Choose a category to save it."
                else -> null
            },
            onSave = { showDiscard = false; save(leave = true) },
            onDiscard = { showDiscard = false; onBack() },
            onDismiss = { showDiscard = false }
        )
    }
    if (showDelete) {
        ConfirmDialog(
            title = "Delete prayer?",
            message = "This prayer will be permanently deleted.",
            confirmLabel = "Delete",
            onConfirm = { showDelete = false; notesVm.deletePrayer(savedId); onBack() },
            onDismiss = { showDelete = false }
        )
    }
}

/** "Nov 9" style day. */
private fun shortDay(epochDay: Long): String =
    java.time.LocalDate.ofEpochDay(epochDay).format(java.time.format.DateTimeFormatter.ofPattern("MMM d"))
