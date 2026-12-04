package com.versesaver.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.versesaver.app.data.LauncherAccent
import com.versesaver.app.data.SettingsRepository
import com.versesaver.app.share.ShareSetup
import com.versesaver.app.share.ShareSetups
import com.versesaver.app.ui.components.AppTopBar
import com.versesaver.app.ui.components.CardShape
import com.versesaver.app.ui.theme.DefaultAccent
import com.versesaver.app.ui.theme.VerseSaverTheme
import com.versesaver.app.ui.theme.accentText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Picks a widget's look: Automatic, Paper, Night, or a setup saved in the share menu. */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Backing out leaves the widget with the Automatic look rather than cancelling it.
        setResult(if (id == AppWidgetManager.INVALID_APPWIDGET_ID) RESULT_CANCELED else RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        setContent {
            val settings = remember { SettingsRepository(applicationContext) }
            val accent by produceState(DefaultAccent) {
                value = (if (settings.matchLauncher.first()) LauncherAccent.refresh(applicationContext) else null) ?: settings.accentColor.first()
            }
            VerseSaverTheme(accent = accent, secondary = null, dark = isSystemInDarkTheme()) {
                Picker(VerseWidgets.choice(this, id), onBack = { finish() }) { choice ->
                    VerseWidgets.choose(this, id, choice)
                    lifecycleScope.launch {
                        withContext(Dispatchers.Default) { try { VerseWidgets.update(applicationContext, id) } catch (e: Exception) { } }
                        VerseWidgets.scheduleMidnight(applicationContext)
                        finish()
                    }
                }
            }
        }
    }
}

@Composable
private fun Picker(current: String, onBack: () -> Unit, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val setups by produceState<List<ShareSetup>>(emptyList()) { value = withContext(Dispatchers.IO) { ShareSetups.all(context) } }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = { AppTopBar(title = "Widget look", onBack = onBack) }) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp), modifier = Modifier.padding(padding), contentPadding = PaddingValues(20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "The widget shows your verse for today. Setups you save in the share menu can be its background.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item { PlainTile("Automatic", Color(0xFFFCFBF4), Color(0xFF121212), current == VerseWidgets.AUTO) { onPick(VerseWidgets.AUTO) } }
            item { PlainTile("Paper", Color(0xFFFCFBF4), null, current == VerseWidgets.PAPER) { onPick(VerseWidgets.PAPER) } }
            item { PlainTile("Night", Color(0xFF121212), null, current == VerseWidgets.NIGHT) { onPick(VerseWidgets.NIGHT) } }
            items(setups, key = { it.id }) { s ->
                val small by produceState<Bitmap?>(null, s.id) { value = withContext(Dispatchers.IO) { ShareSetups.thumbnail(context, s.id) } }
                Tile(s.name, current == s.id, { onPick(s.id) }) {
                    small?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                }
            }
        }
    }
}

@Composable
private fun PlainTile(name: String, color: Color, second: Color?, on: Boolean, onClick: () -> Unit) = Tile(name, on, onClick) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxSize().clip(CardShape).border(1.dp, MaterialTheme.colorScheme.outline, CardShape)) {
        Box(Modifier.weight(1f).fillMaxSize().background(color))
        if (second != null) Box(Modifier.weight(1f).fillMaxSize().background(second))
    }
}

@Composable
private fun Tile(name: String, on: Boolean, onClick: () -> Unit, picture: @Composable () -> Unit) {
    Column(
        Modifier.clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(if (on) 2.dp else 0.dp, if (on) accentText() else Color.Transparent, CardShape)
            .selectable(selected = on, role = Role.RadioButton, onClick = onClick)
    ) {
        Box(Modifier.fillMaxWidth().height(130.dp).padding(10.dp), contentAlignment = Alignment.Center) { picture() }
        Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp))
    }
}
