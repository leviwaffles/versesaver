package com.versesaver.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.versesaver.app.data.Memory
import com.versesaver.app.data.Rating
import com.versesaver.app.data.Verse
import com.versesaver.app.ui.MainViewModel
import com.versesaver.app.ui.components.AccentButton
import com.versesaver.app.ui.components.AppTopBar
import com.versesaver.app.ui.components.CardShape
import com.versesaver.app.ui.components.OptionChip
import com.versesaver.app.ui.components.SoftCard
import com.versesaver.app.ui.components.accentTextButtonColors
import com.versesaver.app.ui.components.fieldColors
import com.versesaver.app.ui.theme.accentTint

private val STAGES = listOf("Read", "First letters", "Fade", "Recall")

/**
 * Practice session for one verse, a folder, or everything due. Each verse goes Read -> First
 * letters -> Fade -> Recall (any stage can be jumped to), then you rate how it went and it is
 * scheduled for its next review.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemorizeScreen(vm: MainViewModel, verseId: Long, folderId: Long, onBack: () -> Unit) {
    var verses by remember { mutableStateOf<List<Verse>?>(null) }
    LaunchedEffect(verseId, folderId) { verses = vm.sessionVerses(verseId, folderId) }

    var index by rememberSaveable { mutableIntStateOf(0) }
    var stage by rememberSaveable { mutableIntStateOf(0) }
    var done by rememberSaveable { mutableIntStateOf(0) }

    val list = verses
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(title = if (verseId > 0) "Memorize" else if (folderId > 0) "Memorize folder" else "Review", onBack = onBack) }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            when {
                list == null -> {}
                list.isEmpty() -> Finished("Nothing is due right now.", onBack)
                index >= list.size -> Finished("Done · ${done} ${if (done == 1) "verse" else "verses"} practiced.", onBack)
                else -> {
                    val verse = list[index]
                    if (list.size > 1) {
                        Text("${index + 1} of ${list.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (index + 1f) / list.size },
                            modifier = Modifier.fillMaxWidth().clip(CardShape),
                            color = com.versesaver.app.ui.theme.accentText(),
                            trackColor = accentTint(0.2f)
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        STAGES.forEachIndexed { i, s -> OptionChip(s, i == stage) { stage = i } }
                    }
                    Spacer(Modifier.height(16.dp))
                    // Each verse starts fresh at Read.
                    androidx.compose.runtime.key(verse.id) {
                        Practice(
                            verse = verse,
                            stage = stage,
                            onNextStage = { stage = (stage + 1).coerceAtMost(3) },
                            onRated = { rating ->
                                vm.rate(verse.id, rating)
                                done++
                                stage = 0
                                index++
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Finished(message: String, onBack: () -> Unit) {
    SoftCard {
        Text(message, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        AccentButton("Done", onClick = onBack, modifier = Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Practice(verse: Verse, stage: Int, onNextStage: () -> Unit, onRated: (Rating) -> Unit) {
    val words = remember(verse.text) { Memory.words(verse.text) }
    val peeked = remember { mutableStateListOf<Int>() }
    val revealed = remember { mutableStateListOf<Int>() }
    var round by remember { mutableIntStateOf(1) }
    var typed by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf<Pair<List<Memory.Checked>, Int>?>(null) }
    var shown by remember { mutableStateOf(false) }

    SoftCard(Modifier.animateContentSize()) {
        Text(verse.reference, style = MaterialTheme.typography.titleMedium)
        if (verse.translation.isNotBlank()) {
            Text(verse.translation, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        when (stage) {
            0 -> Text(verse.text, style = com.versesaver.app.ui.theme.ScriptureStyle)

            1 -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    words.forEachIndexed { i, w ->
                        val open = i in peeked
                        Text(
                            if (open) w else Memory.firstLetter(w),
                            style = com.versesaver.app.ui.theme.ScriptureStyle,
                            color = if (open) com.versesaver.app.ui.theme.accentText() else MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.clip(CardShape).clickable { if (open) peeked.remove(i) else peeked.add(i) }.padding(horizontal = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Hint("Tap a letter to peek at its word.")
            }

            2 -> {
                val hidden = remember(round, verse.id) { Memory.hidden(words.size, round, verse.id) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    words.forEachIndexed { i, w ->
                        val gone = i in hidden && i !in revealed
                        Text(
                            w,
                            style = com.versesaver.app.ui.theme.ScriptureStyle,
                            // A hidden word keeps its exact width: same text, drawn invisible on a tinted box.
                            color = if (gone) Color.Transparent else MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.clip(CardShape)
                                .background(if (gone) accentTint(0.35f) else Color.Transparent)
                                .clickable(enabled = gone) { revealed.add(i) }
                                .padding(horizontal = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (round >= 4) "All words hidden" else "Round $round of 4",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (round > 1) TextButton(colors = accentTextButtonColors(), onClick = { round--; revealed.clear() }) { Text("Fewer") }
                    if (round < 4) TextButton(colors = accentTextButtonColors(), onClick = { round++; revealed.clear() }) { Text("Hide more") }
                }
                Hint("Tap a blank to reveal it.")
            }

            else -> {
                val result = checked
                when {
                    result != null -> {
                        Text("${result.second}% right", style = MaterialTheme.typography.titleMedium, color = com.versesaver.app.ui.theme.accentText())
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            result.first.forEach { c ->
                                Text(
                                    c.word,
                                    style = com.versesaver.app.ui.theme.ScriptureStyle,
                                    color = when (c.kind) {
                                        Memory.Checked.Kind.MISSED -> com.versesaver.app.ui.theme.accentText()
                                        Memory.Checked.Kind.EXTRA -> MaterialTheme.colorScheme.onSurfaceVariant
                                        else -> MaterialTheme.colorScheme.onBackground
                                    },
                                    fontWeight = if (c.kind == Memory.Checked.Kind.MISSED) FontWeight.SemiBold else null,
                                    textDecoration = if (c.kind == Memory.Checked.Kind.EXTRA) TextDecoration.Underline else null
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Hint("Missed words are in the accent color; extra words are underlined.")
                    }
                    shown -> Text(verse.text, style = com.versesaver.app.ui.theme.ScriptureStyle)
                    else -> {
                        Hint("Say or type the verse from memory.")
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = typed, onValueChange = { typed = it },
                            modifier = Modifier.fillMaxWidth(), minLines = 3,
                            placeholder = { Text("Type the verse (optional)") },
                            shape = CardShape, colors = fieldColors()
                        )
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(16.dp))
    if (stage < 3) {
        AccentButton(if (stage == 2) "On to recall" else "Next: ${STAGES[stage + 1]}", onClick = onNextStage, modifier = Modifier.fillMaxWidth())
    } else if (checked == null && !shown) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccentButton("Check", enabled = typed.isNotBlank(), modifier = Modifier.weight(1f), onClick = { checked = Memory.check(verse.text, typed) })
            AccentButton("Show", modifier = Modifier.weight(1f), onClick = { shown = true })
        }
    } else {
        Text("How did it go?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Rating.entries.forEach { r ->
                OutlinedButton(
                    onClick = { onRated(r) },
                    modifier = Modifier.weight(1f),
                    shape = CardShape,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = com.versesaver.app.ui.theme.accentText())
                ) { Text(r.label, maxLines = 1) }
            }
        }
    }
    Box(Modifier.height(24.dp))
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
