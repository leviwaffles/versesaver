package com.versesaver.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.versesaver.app.ui.theme.accentTint

/** A push pin (the shape of Material's "push_pin" icon). */
val PinIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Pin", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = addPathNodes(
                "M16,9V4h1c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1H7C6.45,2 6,2.45 6,3s0.45,1 1,1h1v5" +
                    "c0,1.66 -1.34,3 -3,3v2h5.97v7l1,1 1,-1v-7H19v-2c-1.66,0 -3,-1.34 -3,-3z"
            ),
            fill = SolidColor(Color.Black)
        )
        .build()
}

/** Small pin shown before the name of something pinned. */
@Composable
fun PinMark() {
    Icon(
        PinIcon,
        contentDescription = "Pinned",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(end = 6.dp).size(16.dp)
    )
}

/** Card background for pinned items (a light accent tint), or the normal one. */
@Composable
fun pinnedCardColor(pinned: Boolean): Color = if (pinned) accentTint(0.12f) else Color.Unspecified

/**
 * The ⋮ button on a card, with Pin / Unpin first and then [items] (label to action).
 */
@Composable
fun CardMenu(
    contentDescription: String,
    pinned: Boolean,
    onTogglePin: () -> Unit,
    items: List<Pair<String, () -> Unit>> = emptyList()
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = contentDescription)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(if (pinned) "Unpin" else "Pin") },
                leadingIcon = { Icon(PinIcon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = { open = false; onTogglePin() }
            )
            items.forEach { (label, action) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() })
            }
        }
    }
}

