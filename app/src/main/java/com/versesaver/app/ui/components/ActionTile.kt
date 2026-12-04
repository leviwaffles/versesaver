package com.versesaver.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * One of a row of equal actions: a line icon over a short label on a soft tile, at least 64 dp tall
 * (comfortably over the 44 dp minimum). Used where several actions are peers, so none is a loud
 * filled button.
 */
@Composable
fun ActionTile(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .heightIn(min = 64.dp)
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        Icon(icon, contentDescription = null, tint = com.versesaver.app.ui.theme.accentText(), modifier = Modifier.size(24.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center, maxLines = 1)
    }
}

/** Thin line icons the basic icon set lacks, drawn on a 24-unit grid with round ends. */
object LineIcons {
    private fun line(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { d ->
                addPath(
                    pathData = PathParser().parsePathString(d).toNodes(),
                    fill = null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.75f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round
                )
            }
        }.build()

    val copy = line(
        "copy",
        "M9 9h10a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H10a1 1 0 0 1-1-1z",
        "M5 15H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v1"
    )
    val share = line(
        "share",
        "M12 3v12",
        "M8 7l4-4 4 4",
        "M7 10H6a1 1 0 0 0-1 1v9a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-9a1 1 0 0 0-1-1h-1"
    )
    val move = line(
        "move",
        "M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z",
        "M9 13h6",
        "M13 10.5l2.5 2.5-2.5 2.5"
    )
    // The share menu's tools and its Save button.
    val background = line(
        "background",
        "M4 5h16a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z",
        "M3.5 16.5l5-5 4 4 2.5-2.5 5.5 5.5",
        "M15.5 9.5a1.5 1.5 0 1 0 0.01 0"
    )
    val text = line(
        "text",
        "M4 19l5-14h1l5 14",
        "M6 14h7",
        "M16 12.5a2.5 2.5 0 1 1 0 5a2.5 2.5 0 0 1 0-5zM18.5 11v8"
    )
    val layout = line(
        "layout",
        "M4 4h16v16H4z",
        "M10.2 4v16",
        "M10.2 13.9H20",
        "M7 9h0.01"
    )
    val effects = line(
        "effects",
        "M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M5.6 18.4l2.1-2.1M16.3 7.7l2.1-2.1",
        "M12 9a3 3 0 1 0 0.01 0"
    )
    val shape = line(
        "shape",
        "M3 8h10v10H3z",
        "M15 4h6v16h-6"
    )
    val save = line(
        "save",
        "M12 4v11",
        "M8 11l4 4 4-4",
        "M5 17v2a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-2"
    )

    val memorize = line(
        "memorize",
        "M4.5 11a7.5 7.5 0 0 1 13.2-4.6",
        "M18.5 3.5v3.5H15",
        "M19.5 13a7.5 7.5 0 0 1-13.2 4.6",
        "M5.5 20.5V17H9"
    )
}
