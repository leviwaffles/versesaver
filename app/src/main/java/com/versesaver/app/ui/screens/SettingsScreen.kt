package com.versesaver.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.data.NltApi
import com.versesaver.app.ui.MainViewModel
import com.versesaver.app.ui.components.AccentButton
import com.versesaver.app.ui.components.AppTopBar
import com.versesaver.app.ui.theme.AccentOptions

/** Settings: pick the accent color (saved and applied app-wide immediately) or reset it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val accent by vm.pickedAccent.collectAsStateWithLifecycle()
    val matchLauncher by vm.matchLauncher.collectAsStateWithLifecycle()
    val launcherAccent by vm.launcherAccent.collectAsStateWithLifecycle()

    val secondary by vm.pickedSecondary.collectAsStateWithLifecycle()
    val bible by vm.bibleChoice.collectAsStateWithLifecycle()
    val translation = bible.selected
    // The picker only matters when the launcher's accent isn't being used.
    val usingLauncher = matchLauncher == true && launcherAccent != null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(title = "Settings", onBack = onBack) }
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(20.dp)) {
            // Light or dark: Automatic (follow the phone) is the default.
            val appearance by vm.appearance.collectAsStateWithLifecycle()
            val modes = listOf("system", "light", "dark")
            Text("Appearance", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Automatic matches your phone's light or dark setting.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            com.versesaver.app.ui.components.Segmented(
                listOf("Automatic", "Light", "Dark"), modes.indexOf(appearance ?: "system").coerceAtLeast(0)
            ) { vm.setAppearance(modes[it]) }
            Spacer(Modifier.height(28.dp))
            // The bar above the keyboard while typing in a note.
            val toolbar by vm.toolbarStyle.collectAsStateWithLifecycle()
            val bars = listOf("all", "smart")
            Text("Typing toolbar", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                if (toolbar == "smart") "Shows only the tools for where you're typing: list tools in a list, Next in a blank. Aa opens bold, italic and headings."
                else "Every tool is in the bar above the keyboard, in groups. Slide it sideways for more.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            com.versesaver.app.ui.components.Segmented(
                listOf("All tools", "Smart"), bars.indexOf(toolbar ?: "all").coerceAtLeast(0)
            ) { vm.setToolbarStyle(bars[it]) }
            Spacer(Modifier.height(28.dp))
            // Match Themed Launcher's accent (on by default)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Match launcher color", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (launcherAccent != null) "Use Themed Launcher's accent colors. Updates when you change them there."
                        else "Themed Launcher isn't installed, so the color below is used.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = matchLauncher == true,
                    onCheckedChange = { vm.setMatchLauncher(it) },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = MaterialTheme.colorScheme.secondary,
                        checkedThumbColor = Color.White,
                        checkedBorderColor = MaterialTheme.colorScheme.secondary
                    )
                )
            }
            if (!usingLauncher) {
                Spacer(Modifier.height(28.dp))
                Text("Accent color", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Used for buttons, active states and highlights.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(20.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AccentOptions.forEach { color ->
                        Swatch(color = color, selected = color == accent) { vm.setAccentColor(color) }
                    }
                }
                Spacer(Modifier.height(28.dp))
                AccentButton("Reset to default", onClick = { vm.resetAccentColor() })
            }

            Spacer(Modifier.height(28.dp))
            Text("Secondary accent", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                if (usingLauncher) "Used for the + button, tabs, tinted cards, checkboxes and the text cursor. " +
                    "Follows Themed Launcher's second accent (or its main one when it has none)."
                else "Used for the + button, tabs, tinted cards, checkboxes and the text cursor. " +
                    "The first circle keeps it the same as the main color.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!usingLauncher) {
                Spacer(Modifier.height(20.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Swatch(color = MaterialTheme.colorScheme.primary, selected = secondary == null, label = "=") {
                        vm.setSecondaryAccent(null)
                    }
                    AccentOptions.forEach { color ->
                        Swatch(color = color, selected = color == secondary) { vm.setSecondaryAccent(color) }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
            Text("Bible translation", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                "Used when you tap a verse star in your notes and for “Fill verse”.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            bible.all.forEach { t ->
                Row(
                    Modifier.fillMaxWidth().clip(CircleShape).clickable { vm.setTranslation(t.id) }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = t.id == translation,
                        onClick = { vm.setTranslation(t.id) },
                        colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary)
                    )
                    Text(t.id, style = MaterialTheme.typography.titleSmall, modifier = Modifier.widthIn(min = 48.dp).padding(end = 8.dp))
                    Text(t.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(28.dp))
            DailyPrayerSettings()

            Spacer(Modifier.height(28.dp))
            LastSundaySettings()

            Spacer(Modifier.height(28.dp))
            BackupSection(vm)

            Spacer(Modifier.height(28.dp))
            com.versesaver.app.ui.components.UpdateSettings()

            Spacer(Modifier.height(28.dp))
            TranslationCredits()
        }
    }
}

/**
 * Round color swatch. The selected one gets a black ring (with a gap) and a check mark.
 * [label] is drawn in the middle when not selected (e.g. "=" for "same as main").
 */
@Composable
private fun Swatch(color: Color, selected: Boolean, label: String? = null, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .border(if (selected) 2.dp else 0.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
            .clickable(onClick = onClick)
            .padding(5.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.size(42.dp).clip(CircleShape).background(color),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Icon(Icons.Default.Check, contentDescription = "Selected", tint = Color.White)
            else if (label != null) Text(label, color = Color.White, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Copyright and source lines for the translations verses are looked up in. */
@Composable
private fun TranslationCredits() {
    Text("Translation credits", style = MaterialTheme.typography.titleMedium)
    val credits = listOf(
        "NET" to "Scripture quoted by permission. Quotations designated (NET) are from the NET Bible® " +
            "copyright ©1996, 2019 by Biblical Studies Press, L.L.C. http://netbible.com All rights reserved. " +
            "Text from labs.bible.org.",
        "NLT" to NltApi.COPYRIGHT + " Text from the NLT API (api.nlt.to).",
        "BSB" to "Berean Standard Bible. Public domain. Text from bible-api.com.",
        "KJV" to "King James Version. Public domain. Text from ebible.org, kept in the app.",
        "WEB" to "World English Bible. Public domain. Text from ebible.org, kept in the app.",
        "ASV" to "American Standard Version. Public domain. Text from ebible.org, kept in the app."
    )
    credits.forEach { (id, line) ->
        Spacer(Modifier.height(12.dp))
        Text(id, style = MaterialTheme.typography.titleSmall)
        Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(24.dp))
}
