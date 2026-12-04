package com.versesaver.app.ui.components

import androidx.compose.foundation.layout.offset
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.Icons
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.activity.result.PickVisualMediaRequest
import com.versesaver.app.share.CardLook
import com.versesaver.app.share.GradientDir
import com.versesaver.app.share.TextTone
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.versesaver.app.data.SettingsRepository
import com.versesaver.app.share.CardSize
import com.versesaver.app.share.CardStyle
import com.versesaver.app.share.ShareVerse
import com.versesaver.app.share.VerseImage
import com.versesaver.app.ui.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.versesaver.app.share.FaithScenes

/** Everything the preview is drawn from. */
private data class PreviewInputs(
    val verse: ShareVerse, val style: CardStyle, val size: CardSize, val showTranslation: Boolean,
    val showMark: Boolean, val accent: Int, val look: CardLook, val photo: Bitmap?, val art: Bitmap?,
    val marks: Set<Int>, val parts: Int, val part: Int
)

/** Formats a verse for sharing as text (same format as saved verses). */
fun shareText(v: ShareVerse): String {
    val label = if (v.translation.isBlank()) "" else " (${v.translation})"
    return "\"${v.text.trim()}\"\n— ${v.reference}$label"
}

/**
 * Bottom sheet for sharing a verse: as text (share or copy) or as an image card with a live preview.
 * The last style and size are remembered.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ShareVerseSheet(first: ShareVerse, onDismiss: () -> Unit) {
    val context = LocalContext.current
    // The verse on the card: the one the menu was opened with, until a card sent before is reopened.
    var verse by remember(first) { mutableStateOf(first) }
    // Marked words (by number), how many cards the passage is split into, and the one in view.
    var marks by remember(first) { mutableStateOf(emptySet<Int>()) }
    var parts by remember(first) { mutableStateOf(1) }
    var part by remember(first) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val settings = remember { SettingsRepository(context.applicationContext) }
    val prefs by settings.sharePrefs.collectAsState(initial = null)
    val vm: MainViewModel = viewModel()
    val accentColor by vm.accentColor.collectAsState()
    val accent = (accentColor ?: MaterialTheme.colorScheme.primary).toArgb()
    // A light tap when a copy or a save has worked.
    val confirm = rememberConfirmTap()
    // Swiping down closes the sheet, except for a gesture that began among the settings: a slider
    // dragged a little off level must never throw the sheet away. Those are refused while the finger
    // is down and just after it lifts (the end of a drag).
    val touch = remember { longArrayOf(0L, 0L, 0L, 0L) } // [fingers down, time the last finger lifted, 1 = closing by the Close button, 1 = gesture began in the settings]
    // Made once: the sheet's state is keyed on this rule, so a new rule on every redraw (each slider
    // step) made a new sheet that slid in again from the bottom.
    val mayClose = remember {
        { target: androidx.compose.material3.SheetValue ->
            target != androidx.compose.material3.SheetValue.Hidden || touch[2] == 1L || touch[3] == 0L ||
                (touch[0] == 0L && android.os.SystemClock.uptimeMillis() - touch[1] > 400)
        }
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = mayClose)
    val markSettingsTouch = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                if (e.changes.any { it.pressed && !it.previousPressed }) touch[3] = 1L
            }
        }
    }
    val watchTouches = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                val down = e.changes.count { it.pressed }.toLong()
                if (touch[0] > 0 && down == 0L) touch[1] = android.os.SystemClock.uptimeMillis()
                if (touch[0] == 0L && down > 0) touch[3] = 0L // a new gesture; the settings mark it if it starts there
                touch[0] = down
            }
        }
    }

    val p = prefs ?: SettingsRepository.SharePrefs()
    val savedStyle = runCatching { CardStyle.valueOf(p.style) }.getOrDefault(CardStyle.PAPER)
    val style = if (savedStyle == CardStyle.MINIMAL) CardStyle.PAPER else savedStyle
    val size = runCatching { CardSize.valueOf(p.size) }.getOrDefault(CardSize.SQUARE)
    val (cardW, cardH) = remember(size) { VerseImage.pixels(context, size) }
    var look by remember { mutableStateOf<CardLook?>(null) }
    // (Always with the current look, which may not be saved yet.)
    fun update(change: SettingsRepository.SharePrefs) = scope.launch {
        settings.setSharePrefs(change.copy(look = look?.toJson() ?: change.look))
    }

    // The background and text settings change live while sliders move, and are saved a moment later.
    LaunchedEffect(prefs != null) {
        if (prefs != null && look == null) {
            look = if (p.look.isBlank()) CardLook(line = savedStyle != CardStyle.MINIMAL) else CardLook.fromJson(p.look)
        }
    }
    val l = look ?: CardLook()
    // Reads the settings as they are when it saves, not as they were when the change began: a style
    // picked in between (choosing Art, say) must not be written back over.
    val pNow by rememberUpdatedState(p)
    LaunchedEffect(look) {
        val now = look ?: return@LaunchedEffect
        delay(400)
        val latest = pNow
        val keepStyle = if (latest.style == CardStyle.MINIMAL.name) CardStyle.PAPER.name else latest.style
        if (now.toJson() != latest.look) settings.setSharePrefs(latest.copy(look = now.toJson(), style = keepStyle))
    }
    fun change(next: CardLook) { look = next }

    // The photo for Photo backgrounds (picked once, kept in the app's files).
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var photoVersion by remember { mutableStateOf(0) }
    LaunchedEffect(photoVersion) { photo = withContext(Dispatchers.IO) { VerseImage.loadPhoto(context) } }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { VerseImage.importPhoto(context, uri) }
            if (ok) { photoVersion++; change(l.copy(picX = 0.5f, picY = 0.5f, picZoom = 1f)); update(p.copy(style = CardStyle.PHOTO.name)) }
            else Toast.makeText(context, "Couldn't open that photo", Toast.LENGTH_SHORT).show()
        }
    }
    fun choosePhoto() = pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    // The artwork for Art backgrounds: found in a museum's collection, kept in the app's files.
    var art by remember { mutableStateOf<Bitmap?>(null) }
    var artVersion by remember { mutableStateOf(0) }
    var findingArt by remember { mutableStateOf(false) }
    LaunchedEffect(artVersion) { art = withContext(Dispatchers.IO) { VerseImage.loadArt(context) } }
    if (findingArt) {
        ArtSearchDialog(
            verse = verse,
            onPick = { work, bmp ->
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { VerseImage.saveArt(context, bmp) }
                    if (ok) {
                        change(l.copy(artCredit = work.credit, picX = 0.5f, picY = 0.5f, picZoom = 1f))
                        artVersion++
                        update(p.copy(style = CardStyle.ART.name))
                        findingArt = false
                    } else Toast.makeText(context, "Couldn't keep that picture. Check that your phone has free space.", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { findingArt = false }
        )
    }

    // Live preview: the same drawing, at a smaller scale. While a slider moves, every finished
    // drawing is shown and the next one starts from the newest settings. A change never throws away
    // a drawing in progress, which used to leave the preview stuck and then jumping.
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    // Where the words landed in the last drawing (shares of the card), to start placing them from.
    var shownBox by remember { mutableStateOf<FloatArray?>(null) }
    // Placing the words by hand (press and hold the preview).
    var placing by remember { mutableStateOf(false) }
    var asText by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(0) } // 0 background, 1 text, 2 layout, 3 effects, 4 shape
    // The Spiral Dial (in Layout, or long-press the top bar): out or not, and what it shows this instant.
    var dial by remember { mutableStateOf(false) }
    var pose by remember { mutableStateOf<SpiralPose?>(null) }
    fun closeDial() { dial = false; pose = null }
    // The overlay follows a dial while one shows: in its sheet, or in Layout.
    val turning = dial || (!asText && tab == 2 && l.spiral != com.versesaver.app.share.GoldenSpiral.Mode.OFF)
    LaunchedEffect(turning) { if (!turning) pose = null }
    fun openDial() {
        placing = false
        val now = look ?: return
        if (now.spiral == com.versesaver.app.share.GoldenSpiral.Mode.OFF) change(now.copy(spiral = com.versesaver.app.share.GoldenSpiral.Mode.UPRIGHT))
        dial = true
    }
    val previewInputs = rememberUpdatedState(PreviewInputs(verse, style, size, p.showTranslation, p.showMark, accent, if (turning) l.copy(spiralOnCard = false) else l, photo, art, marks, parts, part))
    LaunchedEffect(Unit) {
        snapshotFlow { previewInputs.value }.distinctUntilChanged().conflate().collect { i ->
            val out = FloatArray(6) // the words' box, the text darkness the drawing used, and its contrast
            preview = withContext(Dispatchers.Default) {
                drawCard(context, i, i.part, 0.4f, out)
            }
            shownBox = out
        }
    }

    suspend fun fullImage(): Bitmap = withContext(Dispatchers.Default) { drawCard(context, previewInputs.value.copy(look = l), part, 1f) }
    /** Every card: one, or all of a split passage in order. */
    suspend fun fullImages(): List<Bitmap> = withContext(Dispatchers.Default) { (0 until parts).map { drawCard(context, previewInputs.value.copy(look = l), it, 1f) } }
    /** Keeps the card in Sent, so it can be opened again. */
    fun rememberSent() {
        val now = p.copy(style = style.name, look = l.toJson())
        val v = verse
        val m = marks
        val n = parts
        scope.launch(kotlinx.coroutines.NonCancellable) {
            withContext(Dispatchers.IO) {
                val small = drawCard(context, PreviewInputs(v, style, size, now.showTranslation, now.showMark, accent, l, photo, art, m, n, 0), 0, 0.3f)
                com.versesaver.app.share.ShareHistory.add(context, v, now, accent, m, n, small)
            }
        }
    }

    fun save() = scope.launch {
        val ok = withContext(Dispatchers.IO) { fullImages().all { VerseImage.saveToPhotos(context, it) } }
        if (ok) { confirm(); rememberSent() }
        Toast.makeText(context, if (!ok) "Couldn't save the image. Check that your phone has free space." else if (parts > 1) "Saved $parts images to your photos" else "Saved to your photos", Toast.LENGTH_SHORT).show()
    }
    var pickingWallpaper by remember { mutableStateOf(false) }
    fun setWallpaper(which: Int) = scope.launch {
        val ok = withContext(Dispatchers.IO) {
            try {
                android.app.WallpaperManager.getInstance(context).setBitmap(fullImage(), null, true, which); true
            } catch (e: Exception) { false }
        }
        if (ok) { confirm(); rememberSent() }
        Toast.makeText(context, if (ok) "Wallpaper set" else "Couldn't set the wallpaper", Toast.LENGTH_SHORT).show()
    }
    /** Moves and zooms the picture behind the words, as the finger does. */
    fun movePicture(dx: Float, dy: Float, zoom: Float) {
        val src = (if (style == CardStyle.ART) art else photo) ?: return
        val now = look ?: return
        val cover = maxOf(cardW.toFloat() / src.width, cardH.toFloat() / src.height)
        fun shown(z: Float) = (cardW / (cover * z)).coerceAtMost(src.width.toFloat()) to (cardH / (cover * z)).coerceAtMost(src.height.toFloat())
        val (w0, h0) = shown(now.picZoom)
        val z = (now.picZoom * zoom).coerceIn(1f, 5f)
        val (w1, h1) = shown(z)
        // The middle of what shows follows the drag; zooming keeps it where it is.
        val cx = (src.width - w0) * now.picX + w0 / 2 - dx * w0
        val cy = (src.height - h0) * now.picY + h0 / 2 - dy * h0
        fun share(left: Float, room: Float, was: Float) = if (room < 1f) was else (left / room).coerceIn(0f, 1f)
        change(now.copy(picZoom = z, picX = share(cx - w1 / 2, src.width - w1, now.picX), picY = share(cy - h1 / 2, src.height - h1, now.picY)))
    }
    // The spiral over the preview is the accent, moved toward white or black only if the card hides it.
    val spiralAccent = MaterialTheme.colorScheme.primary
    val spiralColor = remember(preview, spiralAccent) {
        val b = preview
        if (b == null) spiralAccent else {
            var sum = 0.0
            for (i in 0 until 8) for (j in 0 until 8) sum += VerseImage.luminance(b.getPixel((i * 2 + 1) * b.width / 16, (j * 2 + 1) * b.height / 16))
            val back = (sum / 64).toFloat()
            var c = spiralAccent
            var step = 0
            fun contrast(x: Color) = (maxOf(x.luminance(), back) + 0.05f) / (minOf(x.luminance(), back) + 0.05f)
            while (contrast(c) < 3f && step++ < 10) c = lerp(c, if (back > 0.18f) Color.Black else Color.White, 0.15f)
            c
        }
    }
    // Colors found in the picture, offered for the words and details.
    var pictureColors by remember { mutableStateOf<List<Int>>(emptyList()) }
    val shownPicture = if (style == CardStyle.ART) art else if (style == CardStyle.PHOTO) photo else null
    LaunchedEffect(shownPicture) { pictureColors = shownPicture?.let { pic -> withContext(Dispatchers.Default) { VerseImage.paletteOf(pic) } }.orEmpty() }
    // Android 8-9 need storage permission to save into Pictures; 10+ don't.
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) save() else Toast.makeText(context, "Saving needs storage permission", Toast.LENGTH_SHORT).show()
    }

    // Image or plain text. For an image: the card fills the screen, one tool's settings show at a
    // time in a roomy panel, and the tools sit in a strip at the bottom, in thumb reach.
    // The background kind being looked at (Picture can be open before a picture is chosen).
    var bgGroup by remember { mutableStateOf<Int?>(null) }
    fun shareAsText() {
        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, shareText(verse)) }
        context.startActivity(Intent.createChooser(send, null))
    }
    fun saveImage() {
        val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else save()
    }
    fun shareImage() { rememberSent(); scope.launch { val all = fullImages(); VerseImage.share(context, all) } }

    // Saved setups, and the finished image full screen.
    var showSetups by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    if (showSetups) {
        ShareSetupsDialog(
            current = p.copy(style = style.name, look = l.toJson()), accent = accent, card = preview,
            onUse = { s ->
                showSetups = false
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { com.versesaver.app.share.ShareSetups.restorePicture(context, s) }
                    if (!ok) { Toast.makeText(context, "That setup's picture couldn't be opened", Toast.LENGTH_SHORT).show(); return@launch }
                    placing = false; bgGroup = null
                    settings.setSharePrefs(s.prefs)
                    look = CardLook.fromJson(s.prefs.look)
                    artVersion++; photoVersion++
                    confirm()
                }
            },
            onReopen = { s ->
                showSetups = false
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { com.versesaver.app.share.ShareHistory.restorePicture(context, s) }
                    if (!ok) { Toast.makeText(context, "That card's picture couldn't be opened", Toast.LENGTH_SHORT).show(); return@launch }
                    placing = false; bgGroup = null
                    verse = s.verse; marks = s.marks; parts = s.parts; part = 0
                    settings.setSharePrefs(s.prefs)
                    look = CardLook.fromJson(s.prefs.look)
                    artVersion++; photoVersion++
                    confirm()
                }
            },
            onDismiss = { showSetups = false }
        )
    }
    if (showPreview) SharePreviewDialog(draw = { fullImage() }, onDismiss = { showPreview = false })

    if (pickingWallpaper) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pickingWallpaper = false }, shape = CardShape, containerColor = MaterialTheme.colorScheme.background,
            title = { Text("Set as wallpaper") },
            text = {
                Column {
                    listOf(
                        "Lock screen" to android.app.WallpaperManager.FLAG_LOCK, "Home screen" to android.app.WallpaperManager.FLAG_SYSTEM,
                        "Both" to (android.app.WallpaperManager.FLAG_LOCK or android.app.WallpaperManager.FLAG_SYSTEM)
                    ).forEach { (name, which) ->
                        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().clickable { pickingWallpaper = false; setWallpaper(which) }.padding(vertical = 12.dp))
                    }
                }
            },
            confirmButton = { TextButton(colors = accentTextButtonColors(), onClick = { pickingWallpaper = false }) { Text("Cancel") } }
        )
    }
    var marking by remember { mutableStateOf(false) }
    if (marking) MarkWordsDialog(verse.text, marks, l.markStyle, onStyle = { change(l.copy(markStyle = it)) }, onChange = { marks = it }, onDismiss = { marking = false })

    // With the phone on its side: the card on the left, the tools on the right.
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, modifier = watchTouches, dragHandle = null, sheetMaxWidth = if (wide) androidx.compose.ui.unit.Dp.Unspecified else 640.dp,
 containerColor = MaterialTheme.colorScheme.background) {
        // The sheet reaches up under the clock, so the clock and icons take the color that shows on it.
        val sheetView = androidx.compose.ui.platform.LocalView.current
        val paleSheet = MaterialTheme.colorScheme.background.luminance() > 0.5f
        androidx.compose.runtime.SideEffect {
            (sheetView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let {
                androidx.core.view.WindowCompat.getInsetsController(it, sheetView).isAppearanceLightStatusBars = paleSheet
            }
        }
        Box(Modifier.fillMaxWidth().fillMaxHeight()) {
        Column(Modifier.fillMaxWidth().fillMaxHeight().statusBarsPadding().navigationBarsPadding()) {
            // The bar: Close on the leading edge, Image or Text in the middle, and the one
            // prominent action, Share, on the trailing edge (Save beside it as an icon).
            Row(
                Modifier.fillMaxWidth().height(60.dp)
                    .longPressAnywhere(enabled = !asText) { confirm(); openDial() }
                    .semantics { customActions = if (asText) emptyList() else listOf(androidx.compose.ui.semantics.CustomAccessibilityAction("Open the spiral dial") { openDial(); true }) }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {

                IconButton(onClick = { touch[2] = 1L; scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
                Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.widthIn(max = 220.dp)) { Segmented(listOf("Image", "Text"), if (asText) 1 else 0) { asText = it == 1 } }
                }
                if (!asText) {
                    IconButton(onClick = { saveImage() }) {
                        Icon(LineIcons.save, contentDescription = "Save image to Photos", tint = com.versesaver.app.ui.theme.accentText())
                    }
                }
                androidx.compose.material3.Button(
                    onClick = { if (asText) shareAsText() else shareImage() },
                    shape = CardShape,
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) { Text("Share", style = MaterialTheme.typography.labelLarge) }
            }

            if (asText) {
                // The words exactly as they'll be sent.
                Column(Modifier.weight(1f).padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(8.dp))
                    SoftCard { Text(shareText(verse), style = MaterialTheme.typography.bodyLarge) }
                    Spacer(Modifier.height(12.dp))
                    OutlinedAccentButton("Copy text", Modifier.fillMaxWidth()) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Verse", shareText(verse)))
                        confirm()
                        // Android 13 and later show their own "Copied" note.
                        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    }
                }
                return@Column
            }

            // The card, as large as the space allows.
            val cardArea: @Composable (Modifier) -> Unit = { area -> androidx.compose.foundation.layout.BoxWithConstraints(
                area.padding(horizontal = 20.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = preview
                val ratio = bmp?.let { it.width.toFloat() / it.height } ?: (cardW.toFloat() / cardH)
                val fitW = if (maxWidth / ratio <= maxHeight) maxWidth else maxHeight * ratio
                Box(
                    Modifier.width(fitW).aspectRatio(ratio)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CardShape)
                ) {
                    if (bmp != null) {
                        Image(bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(1.dp).clip(CardShape))
                    }
                    // Press and hold to place the words; guides and the spiral draw over the card.
                    TextBoxEditor(
                        look = l, shownBox = shownBox, editing = placing,
                        onEditing = { placing = it }, onChange = { change(it) },
                        modifier = Modifier.matchParentSize().then(markSettingsTouch),
                        spiralColor = spiralColor, pose = if (turning) (pose ?: SpiralPose(l.spiralTurn.toFloat(), if (l.spiral == com.versesaver.app.share.GoldenSpiral.Mode.UPSIDE_DOWN) -1f else 1f)) else null,
                        onPicture = if (dial) null else if (shownPicture != null) { dx, dy, z -> movePicture(dx, dy, z) } else null
                    )
                }
            } }
            // Under the card, always in the same places: saved setups and the full-screen preview, and
            // between them a hint, or the cards of a split passage to step through.
            val underCard: @Composable () -> Unit = {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(colors = accentTextButtonColors(), onClick = { showSetups = true }) { Text("Setups", maxLines = 1, softWrap = false) }
                    if (parts > 1 && !placing) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { part-- }, enabled = part > 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous card") }
                            Text("${part + 1} of $parts", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                            IconButton(onClick = { part++ }, enabled = part < parts - 1) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next card") }
                        }
                    } else Text(
                        if (placing) "Drag the words, a side or a corner · tap outside to finish"
                        else if (shownPicture != null) "Drag or pinch the picture · hold to move text" else "Hold to move text",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f)
                    )
                    TextButton(colors = accentTextButtonColors(), onClick = { showPreview = true }) { Text("Preview", maxLines = 1, softWrap = false) }
                }
            }

            // One tool's settings at a time, in a panel with room to breathe.
            val settingsScroll = rememberScrollState()
            val fadeColor = MaterialTheme.colorScheme.surfaceContainerLow
            val panel: @Composable (Modifier) -> Unit = { area -> Column(
                area
                    .background(fadeColor)
                    .then(markSettingsTouch)
                    // While more settings sit below, the bottom edge fades out, so they don't look missing.
                    .drawWithContent {
                        drawContent()
                        if (settingsScroll.canScrollForward) {
                            val fade = 28.dp.toPx()
                            drawRect(
                                Brush.verticalGradient(listOf(fadeColor.copy(alpha = 0f), fadeColor), startY = this.size.height - fade, endY = this.size.height),
                                topLeft = androidx.compose.ui.geometry.Offset(0f, this.size.height - fade)
                            )
                        }
                    }
                    .verticalScroll(settingsScroll)
                    .padding(horizontal = 20.dp)
            ) {
                when (tab) {
                    0 -> {
                        // Four kinds of background in one row: Color (Paper, Night and Accent are colors
                        // too, first in its row), Gradient, Faith, and Picture (museum art or your photo).
                        val group = when (style) {
                            CardStyle.GRADIENT -> 1
                            CardStyle.FAITH -> 2
                            CardStyle.ART, CardStyle.PHOTO -> 3
                            else -> 0
                        }
                        val shownGroup = bgGroup ?: group
                        Spacer(Modifier.height(12.dp))
                        Segmented(listOf("Color", "Gradient", "Scenes", "Picture"), shownGroup) { g ->
                            bgGroup = g
                            when (g) {
                                0 -> if (group != 0) update(p.copy(style = CardStyle.PAPER.name))
                                1 -> update(p.copy(style = CardStyle.GRADIENT.name))
                                2 -> update(p.copy(style = CardStyle.FAITH.name))
                                else -> when {
                                    group == 3 -> {}
                                    art != null -> update(p.copy(style = CardStyle.ART.name))
                                    photo != null -> update(p.copy(style = CardStyle.PHOTO.name))
                                }
                            }
                        }
                        when (shownGroup) {
                            0 -> {
                                Label("Color")
                                // Paper, Night and your accent first, then the rest, then any color.
                                var custom by remember { mutableStateOf(false) }
                                val paper = 0xFFFCFBF4.toInt()
                                val night = 0xFF121212.toInt()
                                val others = CardColors.filter { it != paper && it != accent }
                                val isCustom = style == CardStyle.COLOR && l.color1 !in others
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Dot(Color(paper), style == CardStyle.PAPER, "Paper") { update(p.copy(style = CardStyle.PAPER.name)) }
                                    Dot(Color(night), style == CardStyle.NIGHT, "Night") { update(p.copy(style = CardStyle.NIGHT.name)) }
                                    Dot(Color(accent), style == CardStyle.ACCENT, "Your accent color") { update(p.copy(style = CardStyle.ACCENT.name)) }
                                    others.forEach { c ->
                                        Dot(Color(c), style == CardStyle.COLOR && l.color1 == c, "Color") {
                                            change(l.copy(color1 = c)); update(p.copy(style = CardStyle.COLOR.name))
                                        }
                                    }
                                    Box(
                                        Modifier.size(40.dp).clip(CircleShape)
                                            .background(if (isCustom) Color(l.color1) else MaterialTheme.colorScheme.surfaceContainerLow)
                                            .border(if (isCustom) 3.dp else 1.dp, if (isCustom) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline, CircleShape)
                                            .clickable(onClickLabel = "Pick any color") { custom = true },
                                        contentAlignment = Alignment.Center
                                    ) { if (!isCustom) Text("+", style = MaterialTheme.typography.titleMedium) }
                                }
                                if (custom) ColorPickerDialog(if (style == CardStyle.COLOR) l.color1 else accent,
                                    onPick = { c -> change(l.copy(color1 = c)); update(p.copy(style = CardStyle.COLOR.name)); custom = false },
                                    onDismiss = { custom = false })
                            }
                            1 -> {
                                Label("From")
                                Swatches(l.color1, accent) { change(l.copy(color1 = it)) }
                                Label("To")
                                Swatches(l.color2, accent) { change(l.copy(color2 = it)) }
                                Label("Direction")
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GradientDir.entries.forEach { d -> OptionChip(d.label, d == l.direction) { change(l.copy(direction = d)) } }
                                }
                            }
                            2 -> {
                                Label("Scene")
                                SceneTiles(l.scene, if (l.sceneColor == 0) accent else l.sceneColor) { change(l.copy(scene = it)) }
                                Label("Color")
                                Swatches(if (l.sceneColor == 0) accent else l.sceneColor, accent) { change(l.copy(sceneColor = if (it == accent) 0 else it)) }
                                if (FaithScenes.shuffles(l.scene)) {
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedAccentButton("Shuffle", Modifier.fillMaxWidth()) { change(l.copy(seed = l.seed + 1)) }
                                }
                                LookSlider("Darken", l.sceneDarken, 0f..0.85f, if (l.sceneDarken < 0.01f) "Off" else "${(l.sceneDarken * 100).roundToInt()}%") { change(l.copy(sceneDarken = it)) }
                            }
                            else -> {
                                // Museum art or your own photo; each is kept, so switching back is one tap.
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OptionChip("Museum art", style == CardStyle.ART) {
                                        if (art == null) findingArt = true else update(p.copy(style = CardStyle.ART.name))
                                    }
                                    OptionChip("Your photo", style == CardStyle.PHOTO) {
                                        if (photo == null) choosePhoto() else update(p.copy(style = CardStyle.PHOTO.name))
                                    }
                                }
                                if (style == CardStyle.ART) {
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedAccentButton("Find other art", Modifier.fillMaxWidth()) { findingArt = true }
                                    if (l.artCredit.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(l.artCredit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (style == CardStyle.PHOTO) {
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedAccentButton("Choose another photo", Modifier.fillMaxWidth()) { choosePhoto() }
                                }
                                if (style == CardStyle.ART || style == CardStyle.PHOTO) {
                                    LookSlider("Darken", l.darken, 0f..0.85f, "${(l.darken * 100).roundToInt()}%") { change(l.copy(darken = it)) }
                                    if (l.picZoom > 1.01f || kotlin.math.abs(l.picX - 0.5f) > 0.01f || kotlin.math.abs(l.picY - 0.5f) > 0.01f) {
                                        Spacer(Modifier.height(6.dp))
                                        OutlinedAccentButton("Put the picture back in the middle", Modifier.fillMaxWidth()) { change(l.copy(picX = 0.5f, picY = 0.5f, picZoom = 1f)) }
                                    }
                                    Label("Look")
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        com.versesaver.app.share.PhotoLook.entries.forEach { k -> OptionChip(k.label, k == l.photoLook) { change(l.copy(photoLook = k)) } }
                                    }
                                    if (l.photoLook != com.versesaver.app.share.PhotoLook.NONE) {
                                        LookSlider("Strength", l.photoLookAmount, 0.1f..1f, "${(l.photoLookAmount * 100).roundToInt()}%") { change(l.copy(photoLookAmount = it)) }
                                    }
                                    LookSlider("Blur", l.blur, 0f..1f, if (l.blur < 0.01f) "Off" else "${(l.blur * 100).roundToInt()}%") { change(l.copy(blur = it)) }
                                } else {
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        "Pick a painting, sculpture or stained glass from three museums, or one of your own photos.",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    1 -> {
                        // Text darkness: five stops from the app's warm white to black, or Auto (picked
                        // from the background). Older Light / Dark choices read as White / Black.
                        val inkNames = listOf("White", "Light gray", "Gray", "Dark gray", "Black")
                        val inkSet = when {
                            l.inkLevel in 0..4 -> l.inkLevel
                            l.tone == TextTone.LIGHT -> 0
                            l.tone == TextTone.DARK -> 4
                            else -> -1
                        }
                        val inkShown = if (inkSet >= 0) inkSet else (shownBox?.getOrNull(4)?.roundToInt() ?: 4)
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Darkness", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text(if (inkSet < 0) "Auto · " + inkNames[inkShown] else inkNames[inkSet], style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OptionChip("Auto", inkSet < 0) { change(l.copy(inkLevel = -1, tone = TextTone.AUTO)) }
                            Spacer(Modifier.width(12.dp))
                            StepSlider(inkShown, 5, "Text darkness " + inkNames[inkShown], Modifier.weight(1f)) { i ->
                                if (i != inkSet) { confirm(); change(l.copy(inkLevel = i, tone = TextTone.AUTO)) }
                            }
                        }
                        if (l.free) {
                            // Placed by hand: the slider sizes the words' box as a golden rectangle
                            // (φ wide to 1 tall on the card), growing from its center; the text fills it.
                            val phi = com.versesaver.app.share.GoldenSpiral.PHI
                            val cardAspect = cardW.toFloat() / cardH
                            LookSlider("Size", l.boxW, 0.25f..1f, "${(l.boxW * 100).roundToInt()}% wide", steps = 14) { raw ->
                                val bw = fivePercent(raw).coerceIn(0.25f, 1f)
                                if (bw == l.boxW) return@LookSlider
                                confirm()
                                val bh = (bw * cardAspect / phi).coerceIn(0.08f, 1f)
                                change(l.copy(
                                    boxW = bw, boxH = bh, textScale = 1f,
                                    boxX = l.boxX.coerceIn(bw / 2, 1 - bw / 2), boxY = l.boxY.coerceIn(bh / 2, 1 - bh / 2)
                                ))
                            }
                        } else {
                            LookSlider("Size", l.textScale, 0.4f..1f, if (l.textScale > 0.99f) "Fills the card" else "${(l.textScale * 100).roundToInt()}%", steps = 11) { raw ->
                                val s = fivePercent(raw).coerceIn(0.4f, 1f)
                                if (s != l.textScale) { confirm(); change(l.copy(textScale = s)) }
                            }
                        }
                        Label("Typeface")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            com.versesaver.app.share.CardFont.entries.forEach { f -> FontChip(f, f == l.font) { change(l.copy(font = f)) } }
                        }
                        Label(if (pictureColors.isEmpty()) "Text color" else "Text color, with the picture's own colors first")
                        AutoSwatches(l.textColor, pictureColors, accent) { change(l.copy(textColor = it)) }
                        if ((shownBox?.getOrNull(5) ?: 9f) < 2.6f) {
                            Spacer(Modifier.height(6.dp))
                            Text("The words are hard to read on this background.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Label("Line, first letter and marked words")
                        AutoSwatches(l.detailColor, pictureColors, accent) { change(l.copy(detailColor = it)) }
                        Spacer(Modifier.height(6.dp))
                        SwitchRow("Large first letter", l.initial) { change(l.copy(initial = it)) }
                        Spacer(Modifier.height(4.dp))
                        OutlinedAccentButton(if (marks.isEmpty()) "Mark words" else "Marked words (${marks.size})", Modifier.fillMaxWidth()) { marking = true }
                        Label("Alignment")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            com.versesaver.app.share.TextAlign.entries.forEach { a -> OptionChip(a.label, a == l.align) { change(l.copy(align = a)) } }
                        }
                        Spacer(Modifier.height(6.dp))
                        SwitchRow("Show translation", p.showTranslation) { update(p.copy(showTranslation = it)) }
                        SwitchRow("Line under the reference", l.line) { change(l.copy(line = it)) }
                        SwitchRow("\"Verse Saver\" mark", p.showMark) { update(p.copy(showMark = it)) }
                    }
                    2 -> {
                        Label("Position")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Golden and Middle place the words for you; Custom is wherever you put them.
                            com.versesaver.app.share.TextPosition.entries.forEach { pos ->
                                OptionChip(pos.label, !l.free && pos == l.position) { placing = false; change(l.copy(position = pos, free = false)) }
                            }
                            OptionChip("Custom", l.free) { change(l.placedFrom(shownBox)); placing = true }
                        }
                        // Space around the words in Fibonacci steps: 5, 8, 13 and 21% of the width.
                        val fib = listOf(0.05f, 0.08f, 0.13f, 0.21f)
                        val step = fib.indices.minByOrNull { kotlin.math.abs(fib[it] - l.margin) } ?: 1
                        val spaceNames = listOf("Tight", "Snug", "Roomy", "Airy")
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Space around text", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text(spaceNames[step], style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StepSlider(step, 4, "Space around text " + spaceNames[step]) { i -> if (fib[i] != l.margin) { confirm(); change(l.copy(margin = fib[i])) } }
                        SwitchRow("Golden guidelines", l.guides) { change(l.copy(guides = it)) }
                        SwitchRow("Snap to golden lines", l.snap) { change(l.copy(snap = it)) }
                        // The spiral: a switch to show it, and the dial that turns and mirrors it.
                        val spiralOn = l.spiral != com.versesaver.app.share.GoldenSpiral.Mode.OFF
                        val showDial = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                        var justOn by remember { mutableStateOf(false) }
                        SwitchRow("Fibonacci spiral", spiralOn) { on ->
                            justOn = on
                            change(l.copy(spiral = if (on) com.versesaver.app.share.GoldenSpiral.Mode.UPRIGHT else com.versesaver.app.share.GoldenSpiral.Mode.OFF))
                        }
                        if (spiralOn) {
                            LaunchedEffect(Unit) { if (justOn) { justOn = false; delay(89); showDial.bringIntoView() } }
                            Column(
                                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 13.dp).bringIntoViewRequester(showDial),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // (Not while the dial is out in its own sheet: only one is ever live.)
                                if (!dial) SpiralDial(
                                    turn = l.spiralTurn, mode = l.spiral, onPose = { pose = it },
                                    onTurn = { t -> look?.let { change(it.copy(spiralTurn = t)) } },
                                    onMode = { m -> look?.let { if (it.spiral != com.versesaver.app.share.GoldenSpiral.Mode.OFF) change(it.copy(spiral = m)) } }
                                )
                            }
                            SwitchRow("Draw the spiral on the card", l.spiralOnCard) { change(l.copy(spiralOnCard = it)) }
                        }
                    }
                    3 -> {
                        Label("Glow")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            com.versesaver.app.share.TextGlow.entries.forEach { g -> OptionChip(g.label, g == l.glow) { change(l.copy(glow = g)) } }
                        }
                        // The shadow under the words. Until it's set, pictures (Photo, Art, Faith)
                        // show Light and plain colors Off, as before.
                        val shadowNames = listOf("Off", "Light", "Medium", "Deep", "Heavy", "Strongest")
                        val shadowNow = if (l.shadow >= 0) l.shadow.coerceIn(0, 5)
                            else if (style == CardStyle.PHOTO || style == CardStyle.ART || style == CardStyle.FAITH) 1 else 0
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Shadow", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text(shadowNames[shadowNow], style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StepSlider(shadowNow, 6, "Shadow " + shadowNames[shadowNow]) { i ->
                            if (i != shadowNow || l.shadow < 0) { if (i != shadowNow) confirm(); change(l.copy(shadow = i)) }
                        }
                        if (shadowNow > 0) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                com.versesaver.app.share.ShadowColor.entries.forEach { s -> OptionChip(s.label, s == l.shadowColor) { change(l.copy(shadowColor = s)) } }
                            }
                        }
                        // Darker edges, on any background.
                        LookSlider("Vignette", l.vignette, 0f..1f, if (l.vignette < 0.01f) "Off" else "${(l.vignette * 100).roundToInt()}%", steps = 19) { raw ->
                            val v = fivePercent(raw).coerceIn(0f, 1f)
                            if (v != l.vignette) { confirm(); change(l.copy(vignette = v)) }
                        }
                        LookSlider("Film grain", l.grain, 0f..1f, if (l.grain < 0.01f) "Off" else "${(l.grain * 100).roundToInt()}%", steps = 19) { raw ->
                            val v = fivePercent(raw).coerceIn(0f, 1f)
                            if (v != l.grain) { confirm(); change(l.copy(grain = v)) }
                        }
                    }
                    else -> {
                        Label("Shape")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CardSize.entries.forEach { s -> OptionChip(s.label, s == size) { update(p.copy(size = s.name)) } }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (size == CardSize.WALLPAPER) "Wallpaper is your phone's own screen, with the words clear of the clock."
                            else "Square fits most chats, Portrait fits feeds, and Story fills a phone screen.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (size == CardSize.WALLPAPER) {
                            Spacer(Modifier.height(10.dp))
                            AccentButton("Set as wallpaper", modifier = Modifier.fillMaxWidth(), onClick = { pickingWallpaper = true })
                        }
                        val most = remember(verse) { com.versesaver.app.share.SplitVerse.most(verse.text) }
                        if (most > 1) {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Split into cards", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                Text(if (parts == 1) "One card" else "$parts cards", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StepSlider(parts - 1, most, "$parts cards") { i -> if (i + 1 != parts) { confirm(); parts = i + 1; part = part.coerceAtMost(i) } }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            } }


            // The tools, in a strip at the bottom: an icon over a short name, the chosen one tinted.
            val strip: @Composable () -> Unit = { Row(
                Modifier.fillMaxWidth().background(fadeColor).padding(horizontal = 2.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                listOf(
                    "Background" to LineIcons.background, "Text" to LineIcons.text, "Layout" to LineIcons.layout,
                    "Effects" to LineIcons.effects, "Shape" to LineIcons.shape
                ).forEachIndexed { i, (name, icon) ->
                    val on = tab == i
                    Column(
                        Modifier.weight(1f).clip(CardShape)
                            .selectable(selected = on, role = Role.Tab, onClick = { tab = i })
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(width = 52.dp, height = 32.dp).clip(CircleShape)
                                .background(if (on) lerp(fadeColor, MaterialTheme.colorScheme.primary, 0.18f) else Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp),
                                tint = if (on) com.versesaver.app.ui.theme.accentText() else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            name, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), maxLines = 1, softWrap = false,
                            color = if (on) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } }

            if (wide) Row(Modifier.weight(1f)) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    cardArea(Modifier.weight(1f).fillMaxWidth())
                    underCard()
                }
                Column(Modifier.weight(1.1f).fillMaxHeight()) {
                    panel(Modifier.fillMaxWidth().weight(1f))
                    strip()
                }
            } else {
                cardArea(Modifier.weight(1f).fillMaxWidth())
                underCard()
                panel(Modifier.fillMaxWidth().height(250.dp))
                strip()
            }
        }
        // The Spiral Dial slides up over the tools; the card above stays in view and turns with it.
        androidx.compose.animation.AnimatedVisibility(
            visible = dial,
            enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(233)) { it },
            exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(144)) { it },
            modifier = Modifier.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter)
        ) {
            SpiralDialSheet(
                turn = l.spiralTurn, mode = l.spiral,
                onPose = { pose = it },
                onTurn = { t -> look?.let { change(it.copy(spiralTurn = t)) } },
                onMode = { m -> look?.let { change(it.copy(spiral = m)) } },
                onDismiss = { closeDial() },
                modifier = Modifier.then(if (wide) Modifier.width(377.dp) else Modifier.fillMaxWidth()).then(markSettingsTouch).navigationBarsPadding()
            )
        }
        }
    }
}

/** Draws card number [index] of what's in [i] (the whole passage, or that part of a split one). */
private fun drawCard(context: Context, i: PreviewInputs, index: Int, scale: Float, box: FloatArray? = null): Bitmap {
    val texts = if (i.parts > 1) com.versesaver.app.share.SplitVerse.split(i.verse.text, i.parts) else listOf(i.verse.text)
    val at = index.coerceIn(0, texts.size - 1)
    return VerseImage.render(
        context, i.verse.copy(text = texts[at]), i.style, i.size, i.showTranslation, i.showMark, i.accent, scale = scale, look = i.look, photo = i.photo, art = i.art, boxOut = box,
        marks = i.marks, markOffset = texts.take(at).sumOf { VerseImage.wordRanges(it).size },
        fitWith = if (texts.size > 1) texts else emptyList(), page = if (texts.size > 1) "${at + 1}/${texts.size}" else ""
    )
}

@Composable
private fun Label(text: String) {
    Spacer(Modifier.height(12.dp))
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
}

/** A row of equal choices, one selected (a segmented control). Each is at least 44 dp tall. */
@Composable
internal fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().clip(CardShape).border(1.dp, MaterialTheme.colorScheme.outline, CardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).heightIn(min = 40.dp).clip(CardShape)
                    .background(if (on) accent else Color.Transparent)
                    .clickable(role = androidx.compose.ui.semantics.Role.Tab) { onSelect(i) }
                    .semantics { this.selected = on },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label, style = MaterialTheme.typography.labelLarge,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}

/** A secondary action: outlined, with the accent as its text. */
@Composable
internal fun OutlinedAccentButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    androidx.compose.material3.OutlinedButton(
        onClick = onClick, modifier = modifier, shape = CardShape,
        border = androidx.compose.foundation.BorderStroke(1.dp, com.versesaver.app.ui.theme.accentText()),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = com.versesaver.app.ui.theme.accentText())
    ) { Text(label) }
}

/** A labelled slider with its value shown on the right. */
@Composable
private fun LookSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, steps: Int = 0, onChange: (Float) -> Unit) {
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(shown, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Slider(
        value = value.coerceIn(range), onValueChange = onChange, valueRange = range, steps = steps,
        colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), // visible even at 0%
            activeTickColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f),
            inactiveTickColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        )
    )
}

/** [v] rounded to the nearest 5%. */
private fun fivePercent(v: Float) = (v * 20f).roundToInt() / 20f

/** The Faith pictures as small tiles with their names; the chosen one has a thick border. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SceneTiles(selected: Int, color: Int, onPick: (Int) -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val px = with(density) { 72.dp.roundToPx() }
    var thumbs by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    LaunchedEffect(color) {
        thumbs = withContext(Dispatchers.Default) { FaithScenes.names.indices.map { FaithScenes.thumbnail(it, color, px, px) } }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FaithScenes.order.forEach { i ->
            val name = FaithScenes.names[i]
            val on = i == selected
            Column(
                Modifier.width(72.dp).clip(CardShape)
                    .selectable(selected = on, onClick = { onPick(i) }, role = Role.RadioButton),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.size(72.dp).clip(CardShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .border(if (on) 3.dp else 1.dp, if (on) com.versesaver.app.ui.theme.accentText() else MaterialTheme.colorScheme.outline, CardShape)
                ) {
                    thumbs.getOrNull(i)?.let {
                        Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.padding(if (on) 3.dp else 1.dp).clip(CardShape))
                    }
                }
                Text(
                    name, style = MaterialTheme.typography.labelSmall, maxLines = 2,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    color = if (on) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

/** A typeface choice, its name written in it. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
@Composable
private fun FontChip(font: com.versesaver.app.share.CardFont, selected: Boolean, onClick: () -> Unit) {
    val family = remember(font) { androidx.compose.ui.text.font.FontFamily(
        if (font.variable) androidx.compose.ui.text.font.Font(font.res, variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(400)))
        else androidx.compose.ui.text.font.Font(font.res)
    ) }
    val accent = MaterialTheme.colorScheme.primary
    val bg = if (selected) lerp(MaterialTheme.colorScheme.surfaceContainerLow, accent, 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow
    Row(
        Modifier.heightIn(min = 44.dp).clip(CardShape).background(bg)
            .border(if (selected) 2.dp else 1.dp, if (selected) com.versesaver.app.ui.theme.accentText() else MaterialTheme.colorScheme.outline, CardShape)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = com.versesaver.app.ui.theme.accentText(), modifier = Modifier.padding(end = 6.dp).size(16.dp))
        Text(font.label, style = MaterialTheme.typography.titleMedium.copy(fontFamily = family, fontWeight = androidx.compose.ui.text.font.FontWeight.Normal, fontSize = 18.sp), color = MaterialTheme.colorScheme.onBackground)
    }
}

/** Auto, then the picture's colors, then a few ready ones and any color. 0 = Auto. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutoSwatches(selected: Int, picture: List<Int>, accent: Int, onPick: (Int) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    val colors = (picture + listOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), accent) + (if (picture.isEmpty()) CardColors.drop(1).take(8) else emptyList())).distinct()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionChip("Auto", selected == 0) { onPick(0) }
        colors.forEach { c -> Dot(Color(c), c == selected) { onPick(c) } }
        val isCustom = selected != 0 && selected !in colors
        Box(
            Modifier.size(40.dp).clip(CircleShape)
                .background(if (isCustom) Color(selected) else MaterialTheme.colorScheme.surfaceContainerLow)
                .border(if (isCustom) 3.dp else 1.dp, if (isCustom) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline, CircleShape)
                .clickable(onClickLabel = "Pick any color") { custom = true },
            contentAlignment = Alignment.Center
        ) { if (!isCustom) Text("+", style = MaterialTheme.typography.titleMedium) }
    }
    if (custom) ColorPickerDialog(if (selected != 0) selected else accent, onPick = { onPick(it); custom = false }, onDismiss = { custom = false })
}

/** Tap words to mark them on the card, and choose how marked words stand out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarkWordsDialog(
    text: String, marks: Set<Int>, style: com.versesaver.app.share.MarkStyle,
    onStyle: (com.versesaver.app.share.MarkStyle) -> Unit, onChange: (Set<Int>) -> Unit, onDismiss: () -> Unit
) {
    val words = remember(text) { VerseImage.tidy(text).split(' ').filter { it.isNotEmpty() } }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss, shape = CardShape, containerColor = MaterialTheme.colorScheme.background,
        title = { Text("Mark words") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.versesaver.app.share.MarkStyle.entries.forEach { s -> OptionChip(s.label, s == style) { onStyle(s) } }
                }
                Spacer(Modifier.height(12.dp))
                Text("Tap the words to mark.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    words.forEachIndexed { i, w ->
                        val on = i in marks
                        Box(
                            Modifier.heightIn(min = 44.dp).clip(CardShape)
                                .clickable(role = Role.Checkbox) { onChange(if (on) marks - i else marks + i) }
                                .semantics { this.selected = on }.padding(horizontal = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                w, style = com.versesaver.app.ui.theme.ScriptureStyle,
                                color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(colors = accentTextButtonColors(), onClick = onDismiss) { Text("Done") } },
        dismissButton = { if (marks.isNotEmpty()) TextButton(colors = accentTextButtonColors(), onClick = { onChange(emptySet()) }) { Text("Clear") } }
    )
}

/** Ready-made colors for card backgrounds. The app's accent comes first. */
private val CardColors = listOf(
    0xFFFCFBF4, 0xFFE9DFC9, 0xFFD8A7A7, 0xFFD4A84B, 0xFFC0612B, 0xFF9CAF88, 0xFF2F4F3A,
    0xFFA7C7E7, 0xFF3A6EA5, 0xFF1F2A44, 0xFF5B3256, 0xFF2B2B2B, 0xFF111111
).map { it.toInt() }

/** A row of color dots; the last one opens a picker for any color. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Swatches(selected: Int, accent: Int, onPick: (Int) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    val colors = (listOf(accent) + CardColors).distinct()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        colors.forEach { c -> Dot(Color(c), c == selected) { onPick(c) } }
        val isCustom = selected !in colors
        Box(
            Modifier.size(34.dp).clip(CircleShape)
                .background(if (isCustom) Color(selected) else MaterialTheme.colorScheme.surfaceContainerLow)
                .border(if (isCustom) 3.dp else 1.dp, if (isCustom) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline, CircleShape)
                .clickable { custom = true },
            contentAlignment = Alignment.Center
        ) { if (!isCustom) Text("+", style = MaterialTheme.typography.titleMedium) }
    }
    if (custom) ColorPickerDialog(selected, onPick = { onPick(it); custom = false }, onDismiss = { custom = false })
}

@Composable
private fun Dot(color: Color, selected: Boolean, label: String = "Color", onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).semantics { contentDescription = label; this.selected = selected }.clip(CircleShape).background(color)
            .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline, CircleShape)
            .clickable(onClick = onClick)
    )
}

/** Any color: hue, how strong and how light, with a preview. */
@Composable
private fun ColorPickerDialog(start: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start, it) } }
    var hue by remember { mutableStateOf(hsv[0]) }
    var sat by remember { mutableStateOf(hsv[1]) }
    var bright by remember { mutableStateOf(hsv[2]) }
    val color = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, bright))
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        shape = CardShape,
        containerColor = MaterialTheme.colorScheme.background,
        title = { Text("Pick a color") },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().height(56.dp).clip(CardShape).background(Color(color)).border(1.dp, MaterialTheme.colorScheme.outline, CardShape))
                LookSlider("Hue", hue, 0f..359f, "${hue.roundToInt()}°") { hue = it }
                LookSlider("Strength", sat, 0f..1f, "${(sat * 100).roundToInt()}%") { sat = it }
                LookSlider("Lightness", bright, 0f..1f, "${(bright * 100).roundToInt()}%") { bright = it }
            }
        },
        confirmButton = { TextButton(colors = accentTextButtonColors(), onClick = { onPick(color) }) { Text("Use") } },
        dismissButton = { TextButton(colors = accentTextButtonColors(), onClick = onDismiss) { Text("Cancel") } }
    )
}

/** A small choice chip: the chosen one is outlined and tinted with the main accent. */
@Composable
fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val bg = if (selected) lerp(MaterialTheme.colorScheme.surfaceContainerLow, accent, 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow
    // 44 dp tall; the chosen one has a check and a 2 dp border (not just a color change), and TalkBack hears "selected".
    Row(
        Modifier
            .heightIn(min = 44.dp)
            .clip(CardShape)
            .background(bg)
            .border(if (selected) 2.dp else 1.dp, if (selected) com.versesaver.app.ui.theme.accentText() else MaterialTheme.colorScheme.outline, CardShape)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Icon(Icons.Default.Check, contentDescription = null, tint = com.versesaver.app.ui.theme.accentText(), modifier = Modifier.padding(end = 6.dp).size(16.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** A row with a label and a switch in the secondary accent. */
@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.secondary, checkedThumbColor = MaterialTheme.colorScheme.onSecondary)
        )
    }
}

/** A slider that stops only at [count] marks (0 to count − 1), with ticks; reads its stop aloud. */
@Composable
private fun StepSlider(value: Int, count: Int, spoken: String, modifier: Modifier = Modifier, onStep: (Int) -> Unit) {
    Slider(
        value = value.toFloat(), valueRange = 0f..(count - 1).toFloat(), steps = count - 2,
        onValueChange = { v -> onStep(v.roundToInt().coerceIn(0, count - 1)) },
        modifier = modifier.semantics { stateDescription = spoken },
        colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            activeTickColor = MaterialTheme.colorScheme.onPrimary, inactiveTickColor = MaterialTheme.colorScheme.primary
        )
    )
}
