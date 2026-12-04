package com.versesaver.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.data.SermonCategory
import com.versesaver.app.data.SermonNoteItem
import com.versesaver.app.ui.NotesViewModel
import com.versesaver.app.ui.components.AccentFab
import com.versesaver.app.ui.components.AddNoteDialog
import com.versesaver.app.ui.components.AppTopBar
import com.versesaver.app.ui.components.EmptyState
import com.versesaver.app.ui.components.NoteCard
import com.versesaver.app.ui.components.formatDay
import com.versesaver.app.ui.components.rememberNoteImporter

/** Notes inside one sermon category. */
@Composable
fun SermonCategoryScreen(
    notesVm: NotesViewModel,
    categoryId: Long,
    onBack: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onNewNote: () -> Unit,
    onDraftReady: () -> Unit
) {
    val categoryFlow = remember(categoryId) { notesVm.sermonCategory(categoryId) }
    val notesFlow = remember(categoryId) { notesVm.sermonNotesIn(categoryId) }
    val category: SermonCategory? by categoryFlow.collectAsStateWithLifecycle(initialValue = null)
    val notes: List<SermonNoteItem>? by notesFlow.collectAsStateWithLifecycle(initialValue = null)
    var showAdd by remember { mutableStateOf(false) }

    val importer = rememberNoteImporter { draft ->
        notesVm.setDraft(draft)
        onDraftReady()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(title = category?.name ?: "", onBack = onBack) },
        floatingActionButton = { AccentFab("Add note") { showAdd = true } }
    ) { padding ->
        val list = notes
        Box(Modifier.padding(padding).padding(horizontal = 20.dp)) {
            when {
                list == null -> Box(Modifier.fillMaxSize())
                list.isEmpty() -> EmptyState(
                    message = "No notes in this category yet.",
                    buttonLabel = "Add a note",
                    onClick = { showAdd = true },
                    verse = com.versesaver.app.ui.components.EmptyVerses.sermons
                )
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp)
                ) {
                    items(list) { note ->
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

    if (showAdd) {
        AddNoteDialog(
            onType = onNewNote,
            onPdf = importer.pickPdf,
            onScan = importer.scan,
            onDismiss = { showAdd = false }
        )
    }
}
