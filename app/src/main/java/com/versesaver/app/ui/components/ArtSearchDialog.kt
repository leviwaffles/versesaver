package com.versesaver.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.versesaver.app.data.ArtFavorites
import com.versesaver.app.data.ArtSearch
import com.versesaver.app.data.ArtSubject
import com.versesaver.app.data.ArtSuggest
import com.versesaver.app.data.Artwork
import com.versesaver.app.share.ShareVerse
import kotlinx.coroutines.launch

/** A list of artworks that fetches its next page as the end comes near, until there are no more. */
private class ArtFeed(val title: String, private val load: suspend (Int) -> ArtSearch.Page) {
    val items = mutableStateListOf<Artwork>()
    var loading by mutableStateOf(false)
    var more by mutableStateOf(true)
    private var page = 0
    private var blanks = 0

    suspend fun next() {
        if (loading || !more) return
        loading = true
        try {
            // The filters can thin a page out, so keep going until there is a row or two to add.
            var added = 0
            while (more && added < 8) {
                val got = load(page++)
                val fresh = got.items.filter { f -> items.none { it.id == f.id } }
                items.addAll(fresh)
                added += fresh.size
                blanks = if (fresh.isEmpty()) blanks + 1 else 0
                more = got.more && blanks < 6
            }
        } finally { loading = false }
    }
}

/** A gallery to open over Find art: a subject, a search, or the favorites. */
private class Gallery(val title: String, val feed: ArtFeed?)

/**
 * Full-screen art from three museums' public-domain collections. Subjects open as galleries in a
 * pop-up; below them is art for the verse (or a recommended mix) that goes on as you scroll. Picking a
 * work downloads it at card size and hands it back with its credit.
 */
@Composable
fun ArtSearchDialog(onPick: (Artwork, Bitmap) -> Unit, onDismiss: () -> Unit, verse: ShareVerse? = null) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val view = LocalView.current
    var query by rememberSaveable { mutableStateOf("") }
    // On by default: only works about Christian subjects. (Other religions' art never shows, on or off.)
    var faithOnly by rememberSaveable { mutableStateOf(true) }
    var fetching by remember { mutableStateOf<String?>(null) }
    var gallery by remember { mutableStateOf<Gallery?>(null) }

    val favorites = remember { mutableStateListOf<Artwork>().apply { addAll(ArtFavorites.all(context)) } }
    fun toggleFavorite(a: Artwork) {
        val kept = ArtFavorites.toggle(context, a)
        if (kept) favorites.add(0, a) else favorites.removeAll { it.id == a.id }
        view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
    }
    fun pick(a: Artwork) {
        if (fetching != null) return
        fetching = a.id
        scope.launch {
            val bmp = ArtSearch.download(a.fullUrl, 2160)
            fetching = null
            if (bmp != null) onPick(a, bmp)
            else android.widget.Toast.makeText(context, "Couldn't download that picture. Try another, or check that you're online.", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    // What the page opens on: art for the verse when something in it suggests a subject.
    val subjects = remember(verse, faithOnly) { verse?.let { ArtSuggest.subjects(it.reference, it.text, faithOnly) }.orEmpty() }
    var forVerse by remember { mutableStateOf(subjects.isNotEmpty()) }
    val feed = remember(subjects, forVerse, faithOnly) {
        if (forVerse && subjects.isNotEmpty()) ArtFeed("For ${verse?.reference}") { ArtSearch.suggested(subjects, it, faithOnly) }
        else ArtFeed("Recommended") { ArtSearch.recommended(it) }
    }
    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        focus.clearFocus()
        gallery = Gallery("“$q”", ArtFeed(q) { ArtSearch.search(q, it, faithOnly) })
    }
    fun openSubject(s: ArtSubject) {
        focus.clearFocus()
        gallery = Gallery(s.name, ArtFeed(s.name) { ArtSearch.subject(s, it, faithOnly) })
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Find art", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close") }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), singleLine = true,
                    placeholder = { Text("Search the museums") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear") } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    shape = CardShape, colors = fieldColors()
                )
                ArtGrid(
                    feed = feed, fetching = fetching, favorites = favorites, onFavorite = { toggleFavorite(it) }, onPick = { pick(it) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    empty = "Couldn't reach the museums. Check that you're online."
                ) {
                    Column {
                        // Subjects, each with a picture: tap one to browse it.
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            item(key = "favorites") {
                                SubjectTile("Favorites" + if (favorites.isNotEmpty()) " (${favorites.size})" else "", favorites.firstOrNull()?.thumbUrl, heart = true) { gallery = Gallery("Favorites", null) }
                            }
                            items(ArtSearch.SUBJECTS, key = { it.name }) { s ->
                                val cover by produceState<String?>(null, s.name) { value = ArtSearch.cover(context, s) }
                                SubjectTile(s.name, cover) { openSubject(s) }
                            }
                        }
                        SwitchRow("Christian art only", faithOnly) { faithOnly = it }
                        if (subjects.isNotEmpty()) {
                            Row(Modifier.padding(top = 4.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OptionChip("For this verse", forVerse) { forVerse = true }
                                OptionChip("Recommended", !forVerse) { forVerse = false }
                            }
                        } else Text(feed.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }

    gallery?.let { g ->
        GalleryPopup(g, favorites, fetching, onFavorite = { toggleFavorite(it) }, onPick = { pick(it) }, onDismiss = { gallery = null })
    }
}

/** One subject's pictures in a tall pop-up that scrolls on and on; swipe it down or tap ✕ to go back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GalleryPopup(g: Gallery, favorites: List<Artwork>, fetching: String?, onFavorite: (Artwork) -> Unit, onPick: (Artwork) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.background, sheetMaxWidth = androidx.compose.ui.unit.Dp.Unspecified) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(g.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }) { Icon(Icons.Default.Close, contentDescription = "Close") }
            }
            // Favorites are all here already; a feed goes on to the museums for more.
            val feed = g.feed ?: remember { ArtFeed("Favorites") { ArtSearch.Page(emptyList(), false) } }
            ArtGrid(
                feed = feed, fixed = if (g.feed == null) favorites else null, fetching = fetching, favorites = favorites, onFavorite = onFavorite, onPick = onPick,
                modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding(),
                empty = if (g.feed == null) "No favorites yet. Tap the heart on any artwork to keep it here."
                else "Nothing found. Try another word, or check that you're online."
            )
        }
    }
}

/** Artworks in two columns (more when the screen is wide). Near the end, the next ones are fetched. */
@Composable
private fun ArtGrid(
    feed: ArtFeed, fetching: String?, favorites: List<Artwork>, onFavorite: (Artwork) -> Unit, onPick: (Artwork) -> Unit,
    modifier: Modifier, empty: String, fixed: List<Artwork>? = null, header: (@Composable () -> Unit)? = null
) {
    val grid = rememberLazyGridState()
    LaunchedEffect(feed, fixed == null) {
        if (fixed != null) return@LaunchedEffect
        // Looks again whenever a page arrives as well as when the list moves, so it never stops short of the end.
        snapshotFlow {
            val info = grid.layoutInfo
            Triple((info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 9, feed.items.size, feed.more)
        }.collect { (near, _, more) -> if (near && more) feed.next() }
    }
    val shown = fixed ?: feed.items
    LazyVerticalGrid(
        state = grid, columns = GridCells.Adaptive(150.dp), modifier = modifier,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Always a first row, so the list stays at its top while pictures arrive (it would hold on to the
        // last row instead, and jump to the end).
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) { if (header != null) header() else Spacer(Modifier.height(1.dp)) }
        items(shown, key = { it.id }) { a ->
            ArtTile(a, busy = fetching == a.id, favorite = favorites.any { it.id == a.id }, onFavorite = { onFavorite(a) }) { onPick(a) }
        }
        item(key = "end", span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth().padding(vertical = if (shown.isEmpty()) 48.dp else 12.dp), contentAlignment = Alignment.Center) {
                when {
                    fixed == null && feed.more -> CircularProgressIndicator(color = com.versesaver.app.ui.theme.accentText())
                    shown.isEmpty() -> Text(empty, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                    fixed == null -> Text("That's everything", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** A subject as a small picture with its name under it. */
@Composable
private fun SubjectTile(name: String, coverUrl: String?, heart: Boolean = false, onClick: () -> Unit) {
    val cover by produceState<Bitmap?>(null, coverUrl) { value = coverUrl?.let { ArtSearch.thumbnail(it) } }
    Column(Modifier.width(96.dp).clip(CardShape).clickable(role = Role.Button, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(width = 96.dp, height = 112.dp).clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow), contentAlignment = Alignment.Center) {
            cover?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            if (heart) Box(Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Favorite, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 2, minLines = 2, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
    }
}

@Composable
private fun ArtTile(a: Artwork, busy: Boolean, favorite: Boolean, onFavorite: () -> Unit, onClick: () -> Unit) {
    val thumb by produceState<Bitmap?>(null, a.thumbUrl) { value = ArtSearch.thumbnail(a.thumbUrl) }
    Column(
        Modifier.clip(CardShape).clickable(role = Role.Button, onClickLabel = "Use as background", onClick = onClick)
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.8f).clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center
        ) {
            thumb?.let {
                Image(it.asImageBitmap(), contentDescription = "${a.title}${if (a.artist.isNotBlank()) ", " + a.artist else ""}", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            if (busy) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = com.versesaver.app.ui.theme.accentText())
                }
            }
            // The heart: keep this work in Favorites. A soft dark disc so it shows on any picture.
            IconButton(onClick = onFavorite, modifier = Modifier.align(Alignment.TopEnd).padding(2.dp)) {
                Box(Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                    Icon(
                        if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (favorite) "Remove from favorites" else "Add to favorites",
                        tint = Color.White, modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(a.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            listOf(a.artist, a.date).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { a.source },
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Text(a.source, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
