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
import com.versesaver.app.data.YouVersion
import com.versesaver.app.ui.MainViewModel
import com.versesaver.app.ui.components.AccentButton
import com.versesaver.app.ui.components.CardShape
import com.versesaver.app.ui.components.accentTextButtonColors
import com.versesaver.app.ui.components.fieldColors
import kotlinx.coroutines.launch

/**
 * Settings: your YouVersion Platform app key. When it can read the NIV, the NIV is added to the
 * translation list (and to the buttons on opened verses). The key stays in this app's settings.
 */
@Composable
fun YouVersionSection(vm: MainViewModel) {
    val saved by vm.youVersion.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var key by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<YouVersion.KeyCheck?>(null) }
    LaunchedEffect(saved?.key) { if (key.isEmpty()) key = saved?.key.orEmpty() }

    fun check() {
        val k = key.trim()
        if (k.isEmpty()) return
        checking = true
        scope.launch {
            val r = YouVersion.check(k, vm.installId())
            // Save the key either way; NIV is switched on only when the key can actually read it.
            vm.setYouVersion(k, niv = r is YouVersion.KeyCheck.Ok)
            result = r
            checking = false
        }
    }

    Text("NIV (YouVersion)", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    Text(
        "Get a free app key at platform.youversion.com and accept the NIV license there. " +
            "Paste the key here and tap Check key. The NIV then shows up with the other translations.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
        value = key,
        onValueChange = { key = it; result = null },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("YouVersion app key") },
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

    when (result) {
        is YouVersion.KeyCheck.BadKey -> YvNote("That key wasn’t accepted. Copy it again from platform.youversion.com.")
        is YouVersion.KeyCheck.NoLicense -> YvNote(
            "Your key works, but it can’t read the NIV yet. Accept the NIV license for your app " +
                "on platform.youversion.com, then tap Check key again."
        )
        is YouVersion.KeyCheck.Offline -> YvNote("Couldn’t reach YouVersion. Check your internet and try again.")
        else -> {}
    }
    // Once a key has been saved, NIV can be switched off and on here.
    val s = saved
    if (s != null && s.key.isNotBlank() && (result == null || result is YouVersion.KeyCheck.Ok)) {
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clickable { vm.setYouVersion(s.key, !s.niv) }.padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = s.niv,
                onCheckedChange = { vm.setYouVersion(s.key, it) },
                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
            )
            Text("NIV", style = MaterialTheme.typography.titleSmall, modifier = Modifier.widthIn(min = 56.dp).padding(end = 8.dp))
            Text("New International Version", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun YvNote(text: String) {
    Column {
        Spacer(Modifier.height(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
