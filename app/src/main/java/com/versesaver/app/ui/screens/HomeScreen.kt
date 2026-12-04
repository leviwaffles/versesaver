package com.versesaver.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.data.FolderWithCount
import com.versesaver.app.ui.MainViewModel
import com.versesaver.app.ui.components.AppTopBar
import com.versesaver.app.ui.components.ConfirmDialog
import com.versesaver.app.ui.components.EmptyState
import com.versesaver.app.ui.components.InfoMessage
import com.versesaver.app.ui.components.CardMenu
import com.versesaver.app.ui.components.PinMark
import com.versesaver.app.ui.components.pinnedCardColor
import com.versesaver.app.ui.components.NameDialog
import com.versesaver.app.ui.components.SearchField
import com.versesaver.app.ui.components.SoftCard

/** Saved Verses: search bar + folder cards + "+" button. */
@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpenFolder: (Long) -> Unit,
    onOpenVerse: (Long) -> Unit,
    onBack: () -> Unit,
    onReview: () -> Unit = {}
) {
    val folders by vm.folders.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val due by vm.dueCount.collectAsStateWithLifecycle()
    val memorized by vm.memorizedByFolder.collectAsStateWithLifecycle()

    var showCreate by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<FolderWithCount?>(null) }
    var deleting by remember { mutableStateOf<FolderWithCount?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(title = "Saved Verses", onBack = onBack)
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreate = true },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                elevation = FloatingActionButtonDefaults.elevation(2.dp, 2.dp, 2.dp, 2.dp)
            ) { Icon(Icons.Default.Add, contentDescription = "New folder") }
        }
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(16.dp))
            SearchField(query = query, onChange = vm::setQuery)
            if (due > 0 && query.isBlank()) {
                Spacer(Modifier.height(12.dp))
                com.versesaver.app.ui.components.OptionChip("Review · $due due", selected = true, onClick = onReview)
            }
            Spacer(Modifier.height(16.dp))

            val folderList = folders
            when {
                // Searching: show matching verses from every folder
                query.isNotBlank() -> {
                    if (results.isEmpty()) {
                        InfoMessage("No verses match your search.")
                    } else {
                        VerseSearchResults(
                            verses = results,
                            query = query,
                            folderNames = folderList.orEmpty().associate { it.id to it.name },
                            onOpen = onOpenVerse
                        )
                    }
                }
                folderList == null -> Box(Modifier.fillMaxSize())
                folderList.isEmpty() -> EmptyState(
                    message = "No folders yet. Create your first one.",
                    buttonLabel = "New folder",
                    onClick = { showCreate = true },
                    verse = com.versesaver.app.ui.components.EmptyVerses.saved
                )
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(folderList) { folder ->
                        FolderCard(
                            folder = folder,
                            onClick = { onOpenFolder(folder.id) },
                            onRename = { renaming = folder },
                            onDelete = { deleting = folder },
                            memorized = memorized[folder.id] ?: 0,
                            onTogglePin = { vm.setFolderPinned(folder.id, !folder.pinned) }
                        )
                    }
                }
            }
        }
    }

    if (showCreate) {
        NameDialog("New folder", "", "Create",
            onConfirm = { vm.addFolder(it); showCreate = false },
            onDismiss = { showCreate = false })
    }
    renaming?.let { folder ->
        NameDialog("Rename folder", folder.name, "Save",
            onConfirm = { vm.renameFolder(folder.id, it); renaming = null },
            onDismiss = { renaming = null })
    }
    deleting?.let { folder ->
        ConfirmDialog(
            title = "Delete folder?",
            message = "\"${folder.name}\" and the ${folder.verseCount} verse(s) inside it will be permanently deleted.",
            confirmLabel = "Delete",
            onConfirm = { vm.deleteFolder(folder.id); deleting = null },
            onDismiss = { deleting = null }
        )
    }
}

/** Folder card: name, verse count, and a rename/delete menu. */
@Composable
private fun FolderCard(
    folder: FolderWithCount,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onTogglePin: () -> Unit,
    memorized: Int = 0
) {
    SoftCard(onClick = onClick, containerColor = pinnedCardColor(folder.pinned)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (folder.pinned) PinMark()
                    Text(folder.name, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "${folder.verseCount} ${if (folder.verseCount == 1) "verse" else "verses"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (memorized > 0) {
                    Text(
                        "Memorized $memorized of ${folder.verseCount}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = com.versesaver.app.ui.theme.accentText()
                    )
                }
            }
            CardMenu("Folder options", folder.pinned, onTogglePin, listOf("Rename" to onRename, "Delete" to onDelete))
        }
    }
}
