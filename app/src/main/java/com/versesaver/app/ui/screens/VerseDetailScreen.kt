package com.versesaver.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.versesaver.app.ui.components.ActionTile
import com.versesaver.app.ui.components.LineIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.data.Verse
import com.versesaver.app.ui.MainViewModel
import com.versesaver.app.ui.components.AccentButton
import com.versesaver.app.ui.components.AppTopBar
import com.versesaver.app.ui.components.ConfirmDialog
import com.versesaver.app.ui.components.MoveDialog
import com.versesaver.app.ui.components.SoftCard
import com.versesaver.app.ui.components.formatDay
import com.versesaver.app.data.Memory
import androidx.compose.foundation.layout.fillMaxWidth
import com.versesaver.app.ui.components.ShareVerseSheet
import com.versesaver.app.share.ShareVerse
import com.versesaver.app.ui.components.VerseEditorDialog
import com.versesaver.app.ui.components.formatVerse
import kotlinx.coroutines.launch

/** Full verse (never truncated) with Copy / Share / Move, plus edit and delete in the top bar. */
@Composable
fun VerseDetailScreen(vm: MainViewModel, verseId: Long, onBack: () -> Unit, onMemorize: () -> Unit = {}, onReadChapter: (String) -> Unit = {}, onOpenNoteAt: (Long, String, Int) -> Unit = { _, _, _ -> }, onOpenPrayer: (Long) -> Unit = {}) {
    val context = LocalContext.current
    val verseFlow = remember(verseId) { vm.verse(verseId) }
    val verse: Verse? by verseFlow.collectAsStateWithLifecycle(initialValue = null)
    val folders by vm.folders.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val confirm = com.versesaver.app.ui.components.rememberConfirmTap()

    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    // An edit that changes the text, waiting for "reset memory progress?"
    var pendingEdit by remember { mutableStateOf<Verse?>(null) }
    val memoryList by vm.memory.collectAsStateWithLifecycle()
    val progress = memoryList.firstOrNull { it.verseId == verseId }

    val v = verse
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            AppTopBar(title = "Verse", onBack = onBack, actions = {
                if (v != null) {
                    // "Edit" in words, as in sermon notes and prayers.
                    TextButton(colors = com.versesaver.app.ui.components.topBarTextButtonColors(), onClick = { editing = true }) { Text("Edit") }
                    IconButton(onClick = { v?.let { vm.deleteVerse(it.id); onBack() } }) /* Undo bar brings it back */ { Icon(Icons.Default.Delete, contentDescription = "Delete verse") }
                }
            })
        }
    ) { padding ->
        if (v != null) {
            Column(
                Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(20.dp)
            ) {
                SoftCard {
                    Text(v.reference, style = MaterialTheme.typography.titleLarge)
                    if (v.translation.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(v.translation, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(v.text, style = com.versesaver.app.ui.theme.ScriptureLargeStyle) // full text, no truncation
                    if (v.note.isNotBlank()) {
                        Spacer(Modifier.height(20.dp))
                        Text("Note", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text(v.note, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
                    }
                }
                Spacer(Modifier.height(16.dp))
                // Four equal actions as tiles (icon over label), none louder than the others: they're
                // peers, and the verse above is what the screen is for.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionTile("Copy", LineIcons.copy, Modifier.weight(1f)) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Verse", formatVerse(v)))
                        confirm()
                        // Android 13 and later show their own "Copied" note.
                        if (android.os.Build.VERSION.SDK_INT < 33) scope.launch { snackbar.showSnackbar("Copied") }
                    }
                    ActionTile("Share", LineIcons.share, Modifier.weight(1f)) { sharing = true }
                    ActionTile("Move", LineIcons.move, Modifier.weight(1f)) { moving = true }
                    ActionTile("Memorize", LineIcons.memorize, Modifier.weight(1f), onClick = onMemorize)
                }
                // The whole chapter, when the reference is one the Bible knows.
                val ref = remember(v.reference) { com.versesaver.app.data.ApiBible.parseRef(v.reference) }
                val book = ref?.let { com.versesaver.app.data.OfflineBible.indexOf(it.book) } ?: -1
                if (ref != null && book >= 0) {
                    Spacer(Modifier.height(8.dp))
                    com.versesaver.app.ui.components.OutlinedAccentButton("Read " + com.versesaver.app.data.OfflineBible.title(book, ref.chapter), Modifier.fillMaxWidth()) { onReadChapter(v.reference) }
                }
                if (progress != null) {
                    Spacer(Modifier.height(8.dp))
                    val today = java.time.LocalDate.now().toEpochDay()
                    Text(
                        when {
                            Memory.isMemorized(progress) -> "Memorized · next review " + formatDay(progress.dueEpochDay)
                            progress.dueEpochDay <= today -> "Due for review today"
                            else -> "Next review " + formatDay(progress.dueEpochDay)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                VerseMentions(v.reference, onOpenNoteAt, onOpenPrayer)
            }
        }
    }

    if (editing && v != null) {
        VerseEditorDialog(
            initial = v,
            onSave = { reference, text, note, translation ->
                val edited = v.copy(reference = reference, text = text, note = note, translation = translation)
                if (progress != null && text.trim() != v.text.trim()) pendingEdit = edited else vm.updateVerse(edited)
                editing = false
            },
            onDismiss = { editing = false }
        )
    }
    if (deleting && v != null) {
        ConfirmDialog(
            title = "Delete verse?",
            message = "\"${v.reference}\" will be permanently deleted.",
            confirmLabel = "Delete",
            onConfirm = { vm.deleteVerse(v.id); deleting = false; onBack() },
            onDismiss = { deleting = false }
        )
    }
    pendingEdit?.let { edited ->
        ConfirmDialog(
            title = "Reset memory progress?",
            message = "You changed the verse text, so your memory progress for it starts over.",
            confirmLabel = "Save and reset",
            onConfirm = { vm.updateVerse(edited); vm.resetMemory(edited.id); pendingEdit = null },
            onDismiss = { pendingEdit = null }
        )
    }
    if (sharing && v != null) {
        ShareVerseSheet(ShareVerse(v.reference, v.text, v.translation), onDismiss = { sharing = false })
    }
    if (moving && v != null) {
        MoveDialog(
            folders = folders ?: emptyList(),
            currentFolderId = v.folderId,
            onMove = { target ->
                vm.moveVerse(v.id, target)
                moving = false
                scope.launch { snackbar.showSnackbar("Verse moved") }
            },
            onDismiss = { moving = false }
        )
    }
}
