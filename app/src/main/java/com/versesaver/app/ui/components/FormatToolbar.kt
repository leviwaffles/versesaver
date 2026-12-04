package com.versesaver.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

/**
 * Formatting toolbar shown by the screen (below the scrolling content, above the keyboard),
 * so it can never cover the text. Used by the landing page box.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatToolbar(controller: RichTextController, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline))
        // Every button fits across the bar (they share the width), so none is hidden off to the side.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            @Composable
            fun RowScope.tool(label: String, weight: FontWeight? = null, style: FontStyle? = null, deco: TextDecoration? = null, action: () -> Unit) {
                Surface(
                    onClick = action,
                    modifier = Modifier.weight(1f).height(42.dp),
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            label,
                            maxLines = 1,
                            fontWeight = weight,
                            fontStyle = style,
                            textDecoration = deco
                        )
                    }
                }
            }
            tool("↶") { controller.undo() }
            tool("↷") { controller.redo() }
            tool("B", weight = FontWeight.Bold) { controller.command("bold") }
            tool("I", style = FontStyle.Italic) { controller.command("italic") }
            tool("U", deco = TextDecoration.Underline) { controller.command("underline") }
            tool("H") { controller.heading() }
            tool("•") { controller.command("insertUnorderedList") }
            tool("1.") { controller.command("insertOrderedList") }
            tool("←") { controller.indent(-1) }
            tool("→") { controller.indent(1) }
            tool("Tx") { controller.command("removeFormat") }
        }
    }
}
