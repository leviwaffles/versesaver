package com.versesaver.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.versesaver.app.data.SettingsRepository
import com.versesaver.app.share.ShareHistory
import com.versesaver.app.share.ShareSetup
import com.versesaver.app.share.SharedCard
import com.versesaver.app.share.ShareSetups
import com.versesaver.app.share.VerseImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The saved setups: keep the card's current design under a name, or tap one to put this verse in it.
 * [current] is the design as it is now and [card] its drawing. The Sent tab lists cards sent before,
 * to open again with their verse.
 */
@Composable
fun ShareSetupsDialog(current: SettingsRepository.SharePrefs, accent: Int, card: Bitmap?, onUse: (ShareSetup) -> Unit, onReopen: (SharedCard) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val confirm = rememberConfirmTap()
    var setups by remember { mutableStateOf<List<ShareSetup>?>(null) }
    var version by remember { mutableStateOf(0) }
    var naming by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ShareSetup?>(null) }
    var replacing by remember { mutableStateOf<ShareSetup?>(null) }
    var deleting by remember { mutableStateOf<ShareSetup?>(null) }
    var tab by remember { mutableStateOf(0) }
    var sent by remember { mutableStateOf<List<SharedCard>?>(null) }
    var clearing by remember { mutableStateOf(false) }
    LaunchedEffect(version) { sent = withContext(Dispatchers.IO) { ShareHistory.all(context) } }
    LaunchedEffect(version) { setups = withContext(Dispatchers.IO) { ShareSetups.all(context) } }

    fun run(work: () -> Boolean, failed: String) = scope.launch {
        val ok = withContext(Dispatchers.IO) { work() }
        if (ok) confirm() else Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
        version++
    }
    val full = "Couldn't save the setup. Check that your phone has free space."

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).padding(end = 12.dp)) { Segmented(listOf("Setups", "Sent"), tab) { tab = it } }
                    if (tab == 1 && !sent.isNullOrEmpty()) MoreMenu(listOf(MoreItem("Clear all sent cards", destructive = true) { clearing = true }))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close") }
                }
                if (tab == 1) {
                    SentCards(sent, onReopen) { s -> run({ ShareHistory.delete(context, s.id) }, "Couldn't delete it") }
                    return@Column
                }
                Text(
                    "A setup keeps the picture, layout and effects. Tap one to put this verse in it.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
                AccentButton("Save current setup", modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), onClick = { naming = true })
                val list = setups
                when {
                    list == null -> {}
                    list.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            "No setups yet.", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
                        )
                    }
                    else -> LazyVerticalGrid(
                        columns = GridCells.Adaptive(150.dp), modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(list, key = { it.id }) { s ->
                            Column(
                                Modifier.clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .clickable(role = Role.Button, onClickLabel = "Use this setup") { onUse(s) }
                            ) {
                                val small by produceState<Bitmap?>(null, s.id, version) { value = withContext(Dispatchers.IO) { ShareSetups.thumbnail(context, s.id) } }
                                Box(Modifier.fillMaxWidth().height(200.dp).padding(8.dp), contentAlignment = Alignment.Center) {
                                    small?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                                }
                                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(s.name, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    MoreMenu(listOf(
                                        MoreItem("Replace with current") { replacing = s },
                                        MoreItem("Rename") { renaming = s },
                                        MoreItem("Delete", destructive = true) { deleting = s }
                                    ))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (clearing) ConfirmDialog("Clear all sent cards?", "The list of cards you've sent will be emptied. Images already sent or saved aren't touched. This can't be undone.", "Clear",
        onConfirm = { clearing = false; run({ ShareHistory.clear(context) }, "Couldn't clear them") }, onDismiss = { clearing = false })
    if (naming) NameDialog("Save setup", "Setup ${(setups?.size ?: 0) + 1}", "Save", label = "Name",
        onConfirm = { n -> naming = false; run({ ShareSetups.save(context, n, current, accent, card) != null }, full) },
        onDismiss = { naming = false })
    renaming?.let { s ->
        NameDialog("Rename setup", s.name, "Save", label = "Name",
            onConfirm = { n -> renaming = null; run({ ShareSetups.rename(context, s.id, n) }, "Couldn't rename it") },
            onDismiss = { renaming = null })
    }
    replacing?.let { s ->
        ConfirmDialog("Replace “${s.name}”?", "It will have the card's current design instead. This can't be undone.", "Replace",
            onConfirm = { replacing = null; run({ ShareSetups.save(context, s.name, current, accent, card, replaceId = s.id) != null }, full) },
            onDismiss = { replacing = null })
    }
    deleting?.let { s ->
        ConfirmDialog("Delete “${s.name}”?", "The setup and its copy of the picture will be deleted. This can't be undone.", "Delete",
            onConfirm = { deleting = null; run({ ShareSetups.delete(context, s.id) }, "Couldn't delete it") },
            onDismiss = { deleting = null })
    }
}

/** Cards sent before: tap one to open it again, with its verse. */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SentCards(sent: List<SharedCard>?, onReopen: (SharedCard) -> Unit, onDelete: (SharedCard) -> Unit) {
    val context = LocalContext.current
    if (sent == null) return
    if (sent.isEmpty()) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                "Cards you share, save or set as wallpaper are kept here, to open and send again.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
            )
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp), modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(sent, key = { it.id }) { s ->
            Column(
                Modifier.clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .clickable(role = Role.Button, onClickLabel = "Open this card") { onReopen(s) }
            ) {
                val small by produceState<Bitmap?>(null, s.id, s.time) { value = withContext(Dispatchers.IO) { ShareHistory.thumbnail(context, s.id) } }
                Box(Modifier.fillMaxWidth().height(200.dp).padding(8.dp), contentAlignment = Alignment.Center) {
                    small?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                }
                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.verse.reference, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            formatDay(java.time.Instant.ofEpochMilli(s.time).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                        )
                    }
                    MoreMenu(listOf(MoreItem("Delete", destructive = true) { onDelete(s) }))
                }
            }
        }
    }
}

/** The finished image filling the screen, exactly as it will be sent, with its size. Tap to close. */
@Composable
fun SharePreviewDialog(draw: suspend () -> Bitmap, onDismiss: () -> Unit) {
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var size by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            val bytes = withContext(Dispatchers.Default) {
                val b = draw()
                java.io.ByteArrayOutputStream().also { VerseImage.encode(b, it) }.toByteArray()
            }
            val b = withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
            size = "${b.width} × ${b.height} · " + if (bytes.size < 1_000_000) "${bytes.size / 1000} KB" else String.format(java.util.Locale.US, "%.1f MB", bytes.size / 1_000_000f)
            image = b
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { failed = true }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier.fillMaxSize().background(Color.Black).clickable(onClickLabel = "Close preview", onClick = onDismiss)
                .statusBarsPadding().navigationBarsPadding()
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(size, style = MaterialTheme.typography.labelMedium, color = Color.White, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close preview", tint = Color.White) }
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val b = image
                when {
                    b != null -> Image(b.asImageBitmap(), contentDescription = "The finished image", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    failed -> Text("Couldn't draw the image", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    else -> CircularProgressIndicator(color = Color.White)
                }
            }
        }
    }
}
