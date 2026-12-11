package com.versesaver.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Text
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.versesaver.app.ui.components.reorderable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.data.Folder
import com.versesaver.app.data.Verse
import com.versesaver.app.ui.MainViewModel
import com.versesaver.app.ui.components.AppTopBar
import com.versesaver.app.ui.components.EmptyState
import com.versesaver.app.ui.components.VerseCard
import com.versesaver.app.ui.components.ShareVerseSheet
import com.versesaver.app.share.ShareVerse
import com.versesaver.app.data.MEMORIZED_DAYS
import com.versesaver.app.ui.components.VerseEditorDialog

/** Folder screen: list of verse cards + "+" button to add a verse. Press and hold a verse to move it. */
@Composable
fun FolderScreen(
    vm: MainViewModel,
    folderId: Long,
    onBack: () -> Unit,
    onOpenVerse: (Long) -> Unit
,
    onMemorizeFolder: () -> Unit = {}
) {
    val folderFlow = remember(folderId) { vm.folder(folderId) }
    val versesFlow = remember(folderId) { vm.verses(folderId) }
    val folder: Folder? by folderFlow.collectAsStateWithLifecycle(initialValue = null)
    val verses: List<Verse>? by versesFlow.collectAsStateWithLifecycle(initialValue = null)
    var showAdd by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf<Verse?>(null) }
    val memoryList by vm.memory.collectAsStateWithLifecycle()
    val memory = memoryList.associateBy { it.verseId }
    // Moving verses: pinned ones stay together above the rest.
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val pinnedNow by androidx.compose.runtime.rememberUpdatedState(verses.orEmpty().associate { it.id to it.pinned })
    val reorder = com.versesaver.app.ui.components.rememberReorder<Long>(listState) { a, b -> pinnedNow[a] == pinnedNow[b] }
    // The dragged order shows until the saved order comes back the same.
    val saved = verses?.map { it.id }
    androidx.compose.runtime.LaunchedEffect(saved) { if (reorder.dragging == null && reorder.working == saved) reorder.working = null }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(title = folder?.name ?: "", onBack = onBack, actions = {
                var menu by remember { mutableStateOf(false) }
                androidx.compose.foundation.layout.Box {
                    androidx.compose.material3.IconButton(onClick = { menu = true }) {
                        Icon(androidx.compose.material.icons.Icons.Default.MoreVert, contentDescription = "Folder options")
                    }
                    androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        androidx.compose.material3.DropdownMenuItem(text = { Text("Memorize folder") }, onClick = { menu = false; onMemorizeFolder() })
                    }
                }
            })
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAdd = true },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                elevation = FloatingActionButtonDefaults.elevation(2.dp, 2.dp, 2.dp, 2.dp)
            ) { Icon(Icons.Default.Add, contentDescription = "Add verse") }
        }
    ) { padding ->
        val list = verses?.let { all -> reorder.working?.let { order -> val byId = all.associateBy { it.id }; order.mapNotNull { byId[it] } + all.filter { it.id !in order } } ?: all }
        Box(Modifier.padding(padding).padding(horizontal = 20.dp)) {
            when {
                list == null -> Box(Modifier.fillMaxSize())
                list.isEmpty() -> EmptyState(
                    message = "No verses here yet. Add your first one.",
                    buttonLabel = "Add a verse",
                    onClick = { showAdd = true },
                    verse = com.versesaver.app.ui.components.EmptyVerses.saved
                )
                else -> LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp)
                ) {
                    items(list, key = { it.id }) { verse ->
                        val moving = reorder.dragging == verse.id
                        androidx.compose.foundation.layout.Box(
                            (if (moving) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
                                .then(
                                    Modifier.reorderable(reorder, verse.id, order = { list.map { it.id } }) { order -> vm.reorderVerses(order) }
                                )
                                .semantics {
                                    val i = list.indexOfFirst { it.id == verse.id }
                                    fun moveTo(j: Int): Boolean {
                                        if (j !in list.indices || list[j].pinned != verse.pinned) return false
                                        val order = list.map { it.id }.toMutableList().apply { add(j, removeAt(i)) }
                                        reorder.working = order; vm.reorderVerses(order); return true
                                    }
                                    customActions = listOf(
                                        androidx.compose.ui.semantics.CustomAccessibilityAction("Move up") { moveTo(i - 1) },
                                        androidx.compose.ui.semantics.CustomAccessibilityAction("Move down") { moveTo(i + 1) }
                                    )
                                }
                        ) {
                        com.versesaver.app.ui.components.SwipeRow(

                            pinned = verse.pinned,
                            onTogglePin = { vm.setVersePinned(verse.id, !verse.pinned) },
                            onDelete = { vm.deleteVerse(verse.id) }
                        ) {
                        VerseCard(
                            verse,
                            onTogglePin = { vm.setVersePinned(verse.id, !verse.pinned) },
                            menuItems = listOf("Share" to { sharing = verse }),
                            memorized = (memory[verse.id]?.intervalDays ?: 0) >= MEMORIZED_DAYS
                        ) { onOpenVerse(verse.id) }
                        }
                        }
                    }
                }
            }
        }
    }

    sharing?.let { v ->
        ShareVerseSheet(ShareVerse(v.reference, v.text, v.translation), onDismiss = { sharing = null })
    }
    if (showAdd) {
        VerseEditorDialog(
            initial = null,
            onSave = { reference, text, note, translation ->
                vm.addVerse(folderId, reference, text, note, translation)
                showAdd = false
            },
            onDismiss = { showAdd = false }
        )
    }
}
