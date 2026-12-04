package com.versesaver.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.versesaver.app.data.ApiBible
import java.time.LocalDate

/**
 * "Mark answered": when (defaults to today), how it was answered, and an optional verse that goes
 * with it (shown with its star so it can be opened). Closing with changes asks Save / Discard / Cancel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnsweredSheet(
    initialDay: Long?,
    initialNote: String,
    initialVerse: String,
    onSave: (day: Long, note: String, verseRef: String) -> Unit,
    onDismiss: () -> Unit
) {
    var day by rememberSaveable { mutableStateOf(initialDay ?: LocalDate.now().toEpochDay()) }
    var note by rememberSaveable { mutableStateOf(initialNote) }
    var verse by rememberSaveable { mutableStateOf(initialVerse) }
    var pickDay by remember { mutableStateOf(false) }
    var askUnsaved by remember { mutableStateOf(false) }
    val dirty = initialDay == null || day != initialDay || note != initialNote || verse != initialVerse
    val dirtyNow by androidx.compose.runtime.rememberUpdatedState(dirty)
    // Swiping it away, tapping outside or Back with changes asks first instead of closing.
    // Made once, since the sheet's state is keyed on this rule.
    val mayClose = remember {
        { it: androidx.compose.material3.SheetValue ->
            if (it == androidx.compose.material3.SheetValue.Hidden && dirtyNow) { askUnsaved = true; false } else true
        }
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = mayClose)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).imePadding().navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Mark answered", style = MaterialTheme.typography.titleMedium)
            FieldButton("Answered on", formatDay(day), { pickDay = true }, Modifier.fillMaxWidth())
            OutlinedTextField(
                value = note, onValueChange = { note = it }, modifier = Modifier.fillMaxWidth(), minLines = 3,
                label = { Text("How was it answered?") }, shape = CardShape, colors = fieldColors()
            )
            OutlinedTextField(
                value = verse, onValueChange = { verse = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Verse (optional)") }, placeholder = { Text("e.g. Psalm 40:1") }, shape = CardShape, colors = fieldColors()
            )
            val ref = verse.trim()
            if (ref.isNotEmpty() && ApiBible.parseRef(ref) != null) VerseRefLine(ref)
            Spacer(Modifier.height(4.dp))
            AccentButton("Save", modifier = Modifier.fillMaxWidth(), onClick = { onSave(day, note, verse) })
        }
    }
    if (pickDay) DayPickerDialog(day, onPick = { day = it }, onDismiss = { pickDay = false })
    if (askUnsaved) {
        UnsavedChangesDialog(
            what = "answer",
            saveBlockedReason = null,
            onSave = { askUnsaved = false; onSave(day, note, verse) },
            onDiscard = { askUnsaved = false; onDismiss() },
            onDismiss = { askUnsaved = false }
        )
    }
}

/** True when the phone's "Remove animations" setting is on (animator duration scale 0). */
@Composable
fun reduceMotion(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/**
 * A small check beside "Answered". Right after a prayer is marked answered ([celebrate]) it settles in
 * once: a quick fade and scale, about a quarter second. With animations removed it simply appears.
 */
@Composable
fun AnsweredCheck(celebrate: Boolean) {
    val still = reduceMotion()
    val progress = remember { androidx.compose.animation.core.Animatable(if (celebrate && !still) 0f else 1f) }
    androidx.compose.runtime.LaunchedEffect(celebrate) {
        if (celebrate && !still) {
            progress.snapTo(0f)
            progress.animateTo(1f, androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        } else progress.snapTo(1f)
    }
    androidx.compose.material3.Icon(
        androidx.compose.material.icons.Icons.Default.Check, contentDescription = null,
        tint = com.versesaver.app.ui.theme.accentText(),
        modifier = Modifier.padding(end = 4.dp).size(16.dp).graphicsLayer {
            val p = progress.value
            alpha = p; scaleX = 0.6f + 0.4f * p; scaleY = 0.6f + 0.4f * p
        }
    )
}
