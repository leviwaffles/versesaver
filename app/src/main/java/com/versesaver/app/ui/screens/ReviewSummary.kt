package com.versesaver.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.versesaver.app.ui.components.AccentButton
import com.versesaver.app.ui.components.CardShape
import com.versesaver.app.ui.components.accentTextButtonColors
import com.versesaver.app.ui.theme.accentText

/**
 * The end of Review blanks: a ring and a plain sentence for the score, the missed answers as a list
 * (tap one to see it in the note), and one prominent button for what comes next.
 */
@Composable
fun ReviewSummary(total: Int, missed: List<Pair<Int, String>>, onShow: (Int) -> Unit, onPractice: () -> Unit, onAgain: () -> Unit, onDone: () -> Unit) {
    val right = total - missed.size
    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite; heading() }
        ) {
            ScoreRing(right, total)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(if (missed.isEmpty()) "All $total right" else "$right of $total right", style = MaterialTheme.typography.titleLarge)
                Text(
                    when (missed.size) {
                        0 -> "You knew every blank in this note."
                        1 -> "One to practice."
                        else -> "${missed.size} to practice."
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (missed.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("Missed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.heightIn(max = 156.dp).verticalScroll(rememberScrollState())) {
                missed.forEachIndexed { row, (i, answer) ->
                    if (row > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(CardShape)
                            .clickable(role = Role.Button, onClickLabel = "Show it in the note") { onShow(i) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(32.dp))
                        Text(answer, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        // The likely next step is the filled button; the other is plain text under it, the same width.
        if (missed.isNotEmpty()) {
            AccentButton(
                if (missed.size == 1) "Practice the one you missed" else "Practice the ${missed.size} missed",
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), onClick = onPractice
            )
            TextButton(onClick = onDone, colors = accentTextButtonColors(), shape = CardShape, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Done") }
        } else {
            AccentButton("Done", modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), onClick = onDone)
            TextButton(onClick = onAgain, colors = accentTextButtonColors(), shape = CardShape, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Review again") }
        }
    }
}

/** The score as a ring that fills once (at once with Remove animations on); a check inside when it is full. */
@Composable
private fun ScoreRing(right: Int, total: Int) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val share = if (total == 0) 0f else right / total.toFloat()
    val sweep by animateFloatAsState(if (shown) share else 0f, tween(500), label = "score")
    val color = accentText()
    val track = MaterialTheme.colorScheme.outline
    Box(Modifier.size(64.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 6.dp.toPx()
            val at = Offset(w / 2, w / 2)
            val arc = Size(size.width - w, size.height - w)
            drawArc(track, 0f, 360f, false, at, arc, style = Stroke(w))
            if (sweep > 0f) drawArc(color, -90f, 360f * sweep, false, at, arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        if (right == total) Icon(Icons.Default.Check, contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
        else Text("${Math.round(share * 100)}%", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
    }
}
