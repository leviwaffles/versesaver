package com.versesaver.app.ui.components

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.versesaver.app.share.ShareVerse
import com.versesaver.app.ui.MainViewModel

/**
 * "Save" on a verse opened in a note: pick one of the Saved verses folders (or make a new one) and
 * the verse goes in with its text and translation. [from] (the note's title) becomes the verse's note.
 */
@Composable
fun SaveVerseDialog(verse: ShareVerse, from: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val vm: MainViewModel = viewModel()
    val folders by vm.folders.collectAsState()
    var creating by remember { mutableStateOf(false) }

    fun saveTo(folderId: Long, name: String) {
        vm.addVerse(folderId, verse.reference, verse.text, if (from.isBlank()) "" else "From \"$from\"", verse.translation)
        Toast.makeText(context, "Saved to $name", Toast.LENGTH_SHORT).show()
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CardShape,
        containerColor = MaterialTheme.colorScheme.background,
        title = { Text("Save ${verse.reference} to") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val list = folders.orEmpty()
                if (list.isEmpty()) Text("No folders yet. Make one to save this verse in.")
                list.forEach { f ->
                    Text(
                        f.name + "  ·  ${f.verseCount}",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().clickable { saveTo(f.id, f.name) }.padding(vertical = 12.dp)
                    )
                }
            }
        },
        confirmButton = { TextButton(colors = accentTextButtonColors(), onClick = { creating = true }) { Text("New folder") } },
        dismissButton = { TextButton(colors = accentTextButtonColors(), onClick = onDismiss) { Text("Cancel") } }
    )
    if (creating) {
        NameDialog(
            title = "New folder",
            initial = "",
            confirmLabel = "Create and save",
            label = "Folder name",
            onConfirm = { name ->
                creating = false
                vm.addFolder(name) { id -> saveTo(id, name) }
            },
            onDismiss = { creating = false }
        )
    }
}
