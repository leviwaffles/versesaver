package com.versesaver.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.versesaver.app.data.BibleApi
import com.versesaver.app.data.LocalBible

/**
 * A verse reference with its four-pointed star, like in notes: tap it to open the verse right
 * underneath (in the translation chosen in Settings), tap again to close it.
 */
@Composable
fun VerseRefLine(reference: String, modifier: Modifier = Modifier) {
    val bible = LocalBible.current
    var open by remember(reference) { mutableStateOf(false) }
    var text by remember(reference, bible.selected) { mutableStateOf<String?>(null) }
    var failed by remember(reference, bible.selected) { mutableStateOf(false) }
    var reading by remember(reference) { mutableStateOf(false) }
    if (reading) com.versesaver.app.ui.screens.BibleDialog(reference) { reading = false }
    LaunchedEffect(open, reference, bible.selected) {
        if (open && text == null) {
            val p = BibleApi.fetchPassage(reference, bible.selected, bible)
            if (p == null) failed = true else text = p.text
        }
    }
    Column(modifier.animateContentSize()) {
        Text(
            "$reference ${if (open) "✧" else "✦"}",
            style = MaterialTheme.typography.labelLarge,
            color = com.versesaver.app.ui.theme.accentText(),
            modifier = Modifier.clip(CardShape).clickable { open = !open; failed = false }.padding(vertical = 4.dp)
        )
        if (open) {
            Spacer(Modifier.height(4.dp))
            Text(
                when {
                    text != null -> "$text (${bible.selected})"
                    failed -> "Couldn't load this verse. Check your internet and tap the star again."
                    else -> "Loading…"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Read chapter", style = MaterialTheme.typography.labelLarge, color = com.versesaver.app.ui.theme.accentText(),
                modifier = Modifier.clip(CardShape).clickable { reading = true }.padding(vertical = 12.dp)
            )
        }
    }
}
