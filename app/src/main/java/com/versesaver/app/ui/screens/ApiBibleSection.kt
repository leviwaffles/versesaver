package com.versesaver.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.data.ApiBible
import com.versesaver.app.data.ApiBibleInfo
import com.versesaver.app.data.BuiltInTranslations
import com.versesaver.app.data.Translation
import com.versesaver.app.ui.MainViewModel
import com.versesaver.app.ui.components.AccentButton
import com.versesaver.app.ui.components.CardShape
import com.versesaver.app.ui.components.accentTextButtonColors
import com.versesaver.app.ui.components.fieldColors
import kotlinx.coroutines.launch

/**
 * Settings: your API.Bible key, and which of the English Bibles it allows (NIV, NLT, ...) to add
 * to the translation list. The key stays in this app's private settings.
 */
@Composable
fun ApiBibleSection(vm: MainViewModel) {
    val savedKey by vm.apiBibleKey.collectAsStateWithLifecycle()
    val added by vm.apiBibles.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var key by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ApiBible.KeyCheck?>(null) }
    LaunchedEffect(savedKey) { if (key.isEmpty()) key = savedKey }

    fun check() {
        val k = key.trim()
        if (k.isEmpty()) return
        vm.setApiBibleKey(k)
        checking = true
        scope.launch {
            result = ApiBible.bibles(k)
            checking = false
        }
    }

    Text("More translations (API.Bible)", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    Text(
        "NIV, NLT, NKJV and others need a free key from api.bible (non-commercial use). " +
            "Paste it here, tap Check key, then tick the translations you want.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
        value = key,
        onValueChange = { key = it; result = null },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("API.Bible key") },
        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            TextButton(onClick = { showKey = !showKey }, colors = accentTextButtonColors()) {
                Text(if (showKey) "Hide" else "Show")
            }
        },
        shape = CardShape,
        colors = fieldColors()
    )
    Spacer(Modifier.height(12.dp))
    AccentButton(
        label = if (checking) "Checking..." else "Check key",
        enabled = key.isNotBlank() && !checking,
        modifier = Modifier.fillMaxWidth(),
        onClick = { check() }
    )

    when (val r = result) {
        is ApiBible.KeyCheck.BadKey -> Note("That key wasn’t accepted. Copy it again from your api.bible account.")
        is ApiBible.KeyCheck.Offline -> Note("Couldn’t reach api.bible. Check your internet and try again.")
        is ApiBible.KeyCheck.Ok -> {
            // Built-in ones (KJV, ASV, ...) are already in the list, so they aren't offered again.
            val offered = r.bibles.filter { b -> BuiltInTranslations.none { it.id.equals(b.abbreviation, ignoreCase = true) } }
            if (offered.isEmpty()) {
                Note("Your key works, but it doesn’t give access to any other English translations yet.")
            } else {
                Note("Your key works. Tick the translations to add (they appear in the list above):")
                offered.forEach { b -> BibleRow(b, added.any { it.apiBibleId == b.id }) { on -> toggle(vm, added, b, on) } }
            }
        }
        null -> if (added.isNotEmpty()) {
            Note("Added: " + added.joinToString(", ") { it.id } + ". Tap Check key to change.")
        }
    }
}

private fun toggle(vm: MainViewModel, added: List<Translation>, b: ApiBibleInfo, on: Boolean) {
    val rest = added.filter { it.apiBibleId != b.id }
    vm.setApiBibles(if (on) rest + Translation(b.abbreviation, b.name, b.id) else rest)
}

@Composable
private fun BibleRow(b: ApiBibleInfo, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onChange,
            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
        )
        Text(b.abbreviation, style = MaterialTheme.typography.titleSmall, modifier = Modifier.widthIn(min = 56.dp).padding(end = 8.dp))
        Text(b.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Note(text: String) {
    Column {
        Spacer(Modifier.height(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
