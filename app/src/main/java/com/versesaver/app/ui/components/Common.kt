package com.versesaver.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.versesaver.app.data.Verse

val CardShape = RoundedCornerShape(8.dp)

/** Quiet top bar: the page background, a title in the text color, and actions in the accent (as text, 4.5:1). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onBackground,
            navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
            actionIconContentColor = com.versesaver.app.ui.theme.accentText()
        )
    )
}

/** White card, 8dp corners, very soft shadow, 16dp inner padding. Clickable when onClick is given. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = Color.Unspecified,
    content: @Composable ColumnScope.() -> Unit
) {
    val card = if (containerColor == Color.Unspecified) MaterialTheme.colorScheme.surfaceContainerLow else containerColor
    val colors = CardDefaults.cardColors(containerColor = card)
    val elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = CardShape, colors = colors, elevation = elevation) {
            Column(Modifier.padding(16.dp), content = content)
        }
    } else {
        Card(modifier = modifier.fillMaxWidth(), shape = CardShape, colors = colors, elevation = elevation) {
            Column(Modifier.padding(16.dp), content = content)
        }
    }
}

/** Sage accent filled button. */
@Composable
fun AccentButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = CardShape,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
    ) { Text(label) }
}

/** Text buttons in the top bar (Save, Delete, Pin) use the accent as text. */
@Composable
fun topBarTextButtonColors(): ButtonColors = ButtonDefaults.textButtonColors(
    contentColor = com.versesaver.app.ui.theme.accentText(),
    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
)

@Composable
fun accentTextButtonColors(): ButtonColors = ButtonDefaults.textButtonColors(contentColor = com.versesaver.app.ui.theme.accentText())

/** Text fields show the sage accent when focused. */
@Composable
fun fieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    cursorColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
)

@Composable
fun SearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text("Search verses and notes") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                }
            }
        },
        shape = CardShape,
        colors = fieldColors()
    )
}

/** A short verse to sit on an empty screen, as (text, reference). King James wording, which is public domain. */
object EmptyVerses {
    val saved = "Thy word have I hid in mine heart, that I might not sin against thee." to "Psalm 119:11 KJV"
    val prayers = "Call unto me, and I will answer thee, and shew thee great and mighty things, which thou knowest not." to "Jeremiah 33:3 KJV"
    val sermons = "But be ye doers of the word, and not hearers only, deceiving your own selves." to "James 1:22 KJV"
}

/** An empty screen: an optional short verse, then what to do next and one clear button. */
@Composable
fun EmptyState(message: String, buttonLabel: String, onClick: () -> Unit, verse: Pair<String, String>? = null) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (verse != null) {
            Text(
                verse.first, style = com.versesaver.app.ui.theme.ScriptureStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(verse.second, style = MaterialTheme.typography.labelMedium, color = com.versesaver.app.ui.theme.accentText())
            Spacer(Modifier.height(28.dp))
        }
        Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        AccentButton(buttonLabel, onClick)
    }
}

/** Short centered message with no button (used for "no search results"). */
@Composable
fun InfoMessage(message: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/**
 * Card preview of a verse, styled like a verse opened in a note: a thin accent rule on the left,
 * a light accent tint, a small bold reference, and the words in Plex Serif.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerseCard(
    verse: Verse,
    onTogglePin: (() -> Unit)? = null,
    menuItems: List<Pair<String, () -> Unit>> = emptyList(),
    memorized: Boolean = false,
    onClick: () -> Unit
) {
    val rule = com.versesaver.app.ui.theme.accentText()
    Card(
        onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = com.versesaver.app.ui.theme.accentTint(if (verse.pinned) 0.12f else 0.05f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        androidx.compose.foundation.layout.Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            androidx.compose.foundation.layout.Box(
                Modifier.width(3.dp).fillMaxHeight().background(rule)
            )
            Column(Modifier.weight(1f).padding(start = 13.dp, end = 4.dp, top = if (onTogglePin != null) 4.dp else 12.dp, bottom = 14.dp)) {
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    if (verse.pinned) PinMark()
                    androidx.compose.foundation.layout.Row(Modifier.weight(1f).padding(end = 8.dp), verticalAlignment = Alignment.Bottom) {
                        Text(
                            verse.reference, color = rule, modifier = Modifier.weight(1f, fill = false),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        )
                        if (verse.translation.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Text(verse.translation, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (memorized) {
                        Icon(Icons.Default.Check, contentDescription = "Memorized", tint = rule, modifier = Modifier.padding(horizontal = 6.dp).size(18.dp))
                    }
                    if (onTogglePin != null) CardMenu("Verse options", verse.pinned, onTogglePin, menuItems)
                }
                Spacer(Modifier.height(if (onTogglePin != null) 0.dp else 6.dp))
                Text(verse.text, style = com.versesaver.app.ui.theme.ScriptureStyle, modifier = Modifier.padding(end = 8.dp))
            }
        }
    }
}

/** Plain-text version of a verse used for copy and share. */
fun formatVerse(verse: Verse): String {
    val label = if (verse.translation.isBlank()) "" else " (${verse.translation})"
    return "\"${verse.text}\"\n— ${verse.reference}$label"
}

/** One item in a [MoreMenu]. A [destructive] item (Delete) is shown in red. */
data class MoreItem(val label: String, val destructive: Boolean = false, val onClick: () -> Unit)

/** The ⋮ button in a top bar, holding the less frequent actions so the bar never crowds the title. */
@Composable
fun MoreMenu(items: List<MoreItem>) {
    if (items.isEmpty()) return
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        IconButton(onClick = { open = true }) {
            Icon(androidx.compose.material.icons.Icons.Default.MoreVert, contentDescription = "More options")
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach { item ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(item.label, color = if (item.destructive) MaterialTheme.colorScheme.error else Color.Unspecified) },
                    onClick = { open = false; item.onClick() }
                )
            }
        }
    }
}
