package com.versesaver.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.data.CategoryWithCount
import com.versesaver.app.ui.NotesViewModel
import com.versesaver.app.ui.components.AccentFab
import com.versesaver.app.ui.components.AddNoteDialog
import com.versesaver.app.ui.components.AppTopBar
import com.versesaver.app.ui.components.CardShape
import com.versesaver.app.ui.components.fieldColors
import com.versesaver.app.ui.components.CategoryCard
import com.versesaver.app.ui.components.ConfirmDialog
import com.versesaver.app.ui.components.EmptyState
import com.versesaver.app.ui.components.NameDialog
import com.versesaver.app.ui.components.NoteCard
import com.versesaver.app.ui.components.accentTextButtonColors
import com.versesaver.app.ui.components.formatDay
import com.versesaver.app.ui.components.rememberNoteImporter
import com.versesaver.app.ui.theme.accentTint

/** Sermon Notes: toggle between finding notes by date or by category. */
@Composable
fun SermonNotesScreen(
    notesVm: NotesViewModel,
    onBack: () -> Unit,
    onOpenCategory: (Long) -> Unit,
    onOpenNote: (Long) -> Unit,
    /** Opens a note scrolled to match number [hit] (0 = first) of [find] in its text. */
    onOpenNoteAt: (noteId: Long, find: String, hit: Int) -> Unit,
    onNewNote: () -> Unit,       // "Type it out"
    onDraftReady: () -> Unit     // a scan/PDF finished -> open the editable preview
) {
    val notes by notesVm.sermonNotes.collectAsStateWithLifecycle()
    val categories by notesVm.sermonCategories.collectAsStateWithLifecycle()
    val loose by notesVm.uncategorizedSermonNotes.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var showNewCategory by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<CategoryWithCount?>(null) }
    var deleting by remember { mutableStateOf<CategoryWithCount?>(null) }

    val importer = rememberNoteImporter { draft ->
        notesVm.setDraft(draft)
        onDraftReady()
    }

    // Search: the field replaces the tabs, and results replace the lists. Kept when you open a
    // result and come back.
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val searchFocus = remember { FocusRequester() }
    BackHandler(enabled = searching) { searching = false; query = "" }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(title = "Sermon Notes", onBack = onBack, actions = {
                IconButton(onClick = {
                    if (searching) { searching = false; query = "" } else searching = true
                }) {
                    Icon(
                        if (searching) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = if (searching) "Close search" else "Search notes"
                    )
                }
            })
        },
        floatingActionButton = { if (!searching) AccentFab("Add note") { showAdd = true } }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (searching) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp)
                        .focusRequester(searchFocus),
                    singleLine = true,
                    placeholder = { Text("Search titles and notes") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear") }
                        }
                    },
                    shape = CardShape,
                    colors = fieldColors()
                )
                LaunchedEffect(Unit) { if (query.isEmpty()) searchFocus.requestFocus() }
            } else {
                TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, modifier = Modifier.background(if (tab == 0) accentTint(0.12f) else Color.Transparent), text = { Text("By date", softWrap = false) })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, modifier = Modifier.background(if (tab == 1) accentTint(0.12f) else Color.Transparent), text = { Text("By category", softWrap = false) })
                }
            }
            Box(Modifier.weight(1f).padding(horizontal = 20.dp)) {
                if (searching) {
                    if (query.isBlank()) {
                        Text(
                            "Type a word or phrase. Notes with it in the title come first, then notes with it in the text.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 16.dp, start = 4.dp, end = 4.dp)
                        )
                    } else {
                        SermonSearchResults(
                            notes = notes.orEmpty(),
                            query = query,
                            onOpen = onOpenNote,
                            onOpenAt = { id, hit -> onOpenNoteAt(id, query.trim(), hit) }
                        )
                    }
                } else if (tab == 0) {
                    val list = notes
                    when {
                        list == null -> Box(Modifier.fillMaxSize())
                        list.isEmpty() -> EmptyState(
                            message = "No sermon notes yet. Add your first one.",
                            buttonLabel = "Add a note",
                            onClick = { showAdd = true },
                            verse = com.versesaver.app.ui.components.EmptyVerses.sermons
                        )
                        else -> LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp)
                        ) {
                            items(list) { note -> // no keys: the list holds its place by position, so pinning keeps the top in view
                                androidx.compose.runtime.key(note.id) {
                                com.versesaver.app.ui.components.SwipeRow(
                                    pinned = note.pinned,
                                    onTogglePin = { notesVm.setSermonNotePinned(note.id, !note.pinned) },
                                    onDelete = { notesVm.deleteSermonNote(note.id) }
                                ) {
                                NoteCard(
                                    title = note.title,
                                    subtitle = if (note.categoryNames.isBlank()) formatDay(note.dateEpochDay)
                                        else "${formatDay(note.dateEpochDay)}  ·  ${note.categoryNames}",
                                    bodyHtml = note.body,
                                    pinned = note.pinned,
                                    onTogglePin = { notesVm.setSermonNotePinned(note.id, !note.pinned) },
                                    onClick = { onOpenNote(note.id) }
                                )
                                }
                                }
                            }
                        }
                    }
                } else {
                    val list = categories
                    when {
                        list == null -> Box(Modifier.fillMaxSize())
                        list.isEmpty() && loose.isEmpty() -> EmptyState(
                            message = "No categories yet. Create your first one.",
                            buttonLabel = "New category",
                            onClick = { showNewCategory = true },
                            verse = com.versesaver.app.ui.components.EmptyVerses.sermons
                        )
                        else -> LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)
                        ) {
                            item {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(colors = accentTextButtonColors(), onClick = { showNewCategory = true }) {
                                        Text("New category")
                                    }
                                }
                            }
                            items(list) { category ->
                                CategoryCard(
                                    name = category.name,
                                    countLabel = "${category.itemCount} ${if (category.itemCount == 1) "note" else "notes"}",
                                    onClick = { onOpenCategory(category.id) },
                                    onRename = { renaming = category },
                                    onDelete = { deleting = category },
                                    pinned = category.pinned,
                                    onTogglePin = { notesVm.setSermonCategoryPinned(category.id, !category.pinned) }
                                )
                            }
                            // Notes with no category: loose at the bottom, under a plain header.
                            if (loose.isNotEmpty()) {
                                item(key = "uncategorized-header") {
                                    Text(
                                        "Uncategorized",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 12.dp, start = 4.dp)
                                    )
                                }
                                items(loose) { note ->
                                    androidx.compose.runtime.key(note.id) {
                                    com.versesaver.app.ui.components.SwipeRow(
                                        pinned = note.pinned,
                                        onTogglePin = { notesVm.setSermonNotePinned(note.id, !note.pinned) },
                                        onDelete = { notesVm.deleteSermonNote(note.id) }
                                    ) {
                                    NoteCard(
                                        note.title, formatDay(note.dateEpochDay), note.body,
                                        pinned = note.pinned,
                                        onTogglePin = { notesVm.setSermonNotePinned(note.id, !note.pinned) }
                                    ) { onOpenNote(note.id) }
                                    }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddNoteDialog(
            onType = onNewNote,
            onPdf = importer.pickPdf,
            onScan = importer.scan,
            onDismiss = { showAdd = false }
        )
    }
    if (showNewCategory) {
        NameDialog("New category", "", "Create", label = "Category name",
            onConfirm = { notesVm.addSermonCategory(it); showNewCategory = false },
            onDismiss = { showNewCategory = false })
    }
    renaming?.let { category ->
        NameDialog("Rename category", category.name, "Save", label = "Category name",
            onConfirm = { notesVm.renameSermonCategory(category.id, it); renaming = null },
            onDismiss = { renaming = null })
    }
    deleting?.let { category ->
        ConfirmDialog(
            title = "Delete category?",
            message = "\"${category.name}\" will be deleted. Its ${category.itemCount} note(s) are kept: they stay in their other categories, or become uncategorized.",
            confirmLabel = "Delete",
            onConfirm = { notesVm.deleteSermonCategory(category.id); deleting = null },
            onDismiss = { deleting = null }
        )
    }
}
