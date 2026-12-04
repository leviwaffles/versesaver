package com.versesaver.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.versesaver.app.data.CategoryWithCount
import com.versesaver.app.data.FolderWithCount
import com.versesaver.app.data.BibleApi
import com.versesaver.app.data.LocalBible
import com.versesaver.app.data.Verse
import kotlinx.coroutines.launch

/** Create / rename folder dialog. */
@Composable
fun NameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    label: String = "Folder name"
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CardShape,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(label) },
                shape = CardShape,
                colors = fieldColors()
            )
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), colors = accentTextButtonColors(), onClick = { onConfirm(name.trim()) }) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(colors = accentTextButtonColors(), onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/** Generic "are you sure?" dialog. */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    // Delete and Replace can't be undone, so their button is red.
    destructive: Boolean = confirmLabel.startsWith("Delete") || confirmLabel.startsWith("Replace")
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CardShape,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(
                colors = if (destructive) androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error) else accentTextButtonColors(),
                onClick = onConfirm
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(colors = accentTextButtonColors(), onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Shown when leaving an editor with unsaved changes: Save, Discard, or Cancel (stay).
 * [saveBlockedReason] non-null = saving isn't possible yet (e.g. no title); it's shown instead of Save.
 */
@Composable
fun UnsavedChangesDialog(
    what: String,
    saveBlockedReason: String?,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CardShape,
        // The title asks the question the buttons answer: with no Save possible, it asks about discarding.
        title = { Text(if (saveBlockedReason == null) "Save changes?" else "Discard this $what?") },
        text = {
            Text(
                if (saveBlockedReason == null) "You have unsaved changes to this $what."
                else "It can't be saved yet. $saveBlockedReason"
            )
        },
        confirmButton = {
            Row {
                val discard = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                TextButton(colors = discard, onClick = onDiscard) { Text("Discard") }
                TextButton(colors = accentTextButtonColors(), onClick = onDismiss) { Text(if (saveBlockedReason == null) "Cancel" else "Keep Editing") }
                if (saveBlockedReason == null) {
                    TextButton(colors = accentTextButtonColors(), onClick = onSave) { Text("Save") }
                }
            }
        }
    )
}

/** Add / edit verse dialog. Reference and verse text are required. */
@Composable
fun VerseEditorDialog(
    initial: Verse?,
    onSave: (reference: String, text: String, note: String, translation: String) -> Unit,
    onDismiss: () -> Unit
) {
    var reference by remember { mutableStateOf(initial?.reference ?: "") }
    var text by remember { mutableStateOf(initial?.text ?: "") }
    var translation by remember { mutableStateOf(initial?.translation ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var loading by remember { mutableStateOf(false) }
    var lookupFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CardShape,
        title = { Text(if (initial == null) "Add verse" else "Edit verse") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FormField(reference, { reference = it; lookupFailed = false }, "Reference", "Philippians 4:13")
                // Looks up the verse text from the reference above: in the translation typed below if
                // it's one the app knows (e.g. "KJV"), otherwise in the one chosen in Settings.
                val bible = LocalBible.current
                AccentButton(
                    label = if (loading) "Looking up..." else "Fill verse",
                    enabled = reference.isNotBlank() && !loading,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        loading = true
                        lookupFailed = false
                        val use = bible.all.firstOrNull { it.id.equals(translation.trim(), ignoreCase = true) }?.id
                            ?: bible.selected
                        scope.launch {
                            val result = BibleApi.fetchPassage(reference, use, bible)?.text
                            loading = false
                            if (result == null) {
                                lookupFailed = true
                            } else {
                                text = result
                                translation = use
                            }
                        }
                    }
                )
                if (lookupFailed) {
                    Text(
                        "Couldn't find that verse. Check the reference and your internet connection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FormField(text, { text = it }, "Verse text", minLines = 4)
                FormField(translation, { translation = it }, "Translation (optional)", "NIV")
                FormField(note, { note = it }, "Personal note (optional)", minLines = 2)
            }
        },
        confirmButton = {
            TextButton(
                enabled = reference.isNotBlank() && text.isNotBlank(),
                colors = accentTextButtonColors(),
                onClick = { onSave(reference.trim(), text.trim(), note.trim(), translation.trim()) }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(colors = accentTextButtonColors(), onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun FormField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    minLines: Int = 1
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = if (placeholder.isEmpty()) null else ({ Text(placeholder) }),
        minLines = minLines,
        singleLine = minLines == 1,
        shape = CardShape,
        colors = fieldColors()
    )
}

/** Pick another folder to move a verse into. */
@Composable
fun MoveDialog(
    folders: List<FolderWithCount>,
    currentFolderId: Long,
    onMove: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val options = folders.filter { it.id != currentFolderId }
    var selected by remember { mutableStateOf<Long?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CardShape,
        title = { Text("Move to folder") },
        text = {
            if (options.isEmpty()) {
                Text("No other folders yet. Create another folder first.")
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    options.forEach { folder ->
                        Row(
                            Modifier.fillMaxWidth().clickable { selected = folder.id }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected == folder.id,
                                onClick = { selected = folder.id },
                                colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.secondary)
                            )
                            Text(folder.name)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = selected != null, colors = accentTextButtonColors(), onClick = { selected?.let(onMove) }) {
                Text("Move")
            }
        },
        dismissButton = {
            TextButton(colors = accentTextButtonColors(), onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/** Choose a category, or create a new one on the spot. Used for sermon notes and prayers. */
@Composable
fun CategoryPickerDialog(
    categories: List<CategoryWithCount>,
    selectedId: Long,
    onSelect: (Long) -> Unit,
    onCreate: (name: String, onCreated: (Long) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var creating by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CardShape,
        title = { Text("Category") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (categories.isEmpty()) {
                    Text("No categories yet. Create your first one.")
                }
                categories.forEach { category ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(category.id); onDismiss() }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = category.id == selectedId,
                            onClick = { onSelect(category.id); onDismiss() },
                            colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.secondary)
                        )
                        Text(category.name)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(colors = accentTextButtonColors(), onClick = { creating = true }) { Text("New category") }
        },
        dismissButton = {
            TextButton(colors = accentTextButtonColors(), onClick = onDismiss) { Text("Cancel") }
        }
    )
    if (creating) {
        NameDialog(
            title = "New category",
            initial = "",
            confirmLabel = "Create",
            label = "Category name",
            onConfirm = { name ->
                creating = false
                onCreate(name) { id -> onSelect(id); onDismiss() }
            },
            onDismiss = { creating = false }
        )
    }
}

/** Edit a note's date. Days are stored as epoch days so time zones never shift them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPickerDialog(epochDay: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = epochDay * MILLIS_PER_DAY)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(colors = accentTextButtonColors(), onClick = {
                state.selectedDateMillis?.let { onPick(Math.floorDiv(it, MILLIS_PER_DAY)) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = {
            TextButton(colors = accentTextButtonColors(), onClick = onDismiss) { Text("Cancel") }
        }
    ) { DatePicker(state = state) }
}

private const val MILLIS_PER_DAY = 86_400_000L

/** The three ways to add a sermon note. */
@Composable
fun AddNoteDialog(
    onType: () -> Unit,
    onPdf: () -> Unit,
    onScan: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CardShape,
        title = { Text("Add a note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AccentButton("Type it out", onClick = { onDismiss(); onType() }, modifier = Modifier.fillMaxWidth())
                AccentButton("Upload a PDF", onClick = { onDismiss(); onPdf() }, modifier = Modifier.fillMaxWidth())
                AccentButton("Scan with camera", onClick = { onDismiss(); onScan() }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(colors = accentTextButtonColors(), onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Pick one or more categories with checkboxes. Tapping a row checks or unchecks it,
 * so a note can live in several categories. New categories are created already checked.
 */
@Composable
fun CategoryMultiPickerDialog(
    categories: List<CategoryWithCount>,
    selectedIds: Set<Long>,
    onChange: (Set<Long>) -> Unit,
    onCreate: (name: String, onCreated: (Long) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var creating by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CardShape,
        title = { Text("Categories") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (categories.isEmpty()) {
                    Text("No categories yet. Create your first one, or just save without one.")
                }
                categories.forEach { category ->
                    val checked = category.id in selectedIds
                    val toggle = { onChange(if (checked) selectedIds - category.id else selectedIds + category.id) }
                    Row(
                        Modifier.fillMaxWidth().clickable { toggle() }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { toggle() },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.secondary,
                                checkmarkColor = Color.White
                            )
                        )
                        Text(category.name)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(colors = accentTextButtonColors(), onClick = onDismiss) { Text("Done") }
        },
        dismissButton = {
            TextButton(colors = accentTextButtonColors(), onClick = { creating = true }) { Text("New category") }
        }
    )
    if (creating) {
        NameDialog(
            title = "New category",
            initial = "",
            confirmLabel = "Create",
            label = "Category name",
            onConfirm = { name ->
                creating = false
                onCreate(name) { id -> onChange(selectedIds + id) }
            },
            onDismiss = { creating = false }
        )
    }
}
