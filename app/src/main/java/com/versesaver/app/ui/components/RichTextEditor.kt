package com.versesaver.app.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.versesaver.app.R
import com.versesaver.app.data.BibleApi
import com.versesaver.app.data.LocalBible
import org.json.JSONArray
import org.json.JSONObject

/** Lets a screen ask the editor for its latest HTML (used by Save buttons). */
class RichTextController {
    internal var webView: WebView? = null

    /** Runs a formatting command (bold, italic, underline, insertUnorderedList, ...) from a native toolbar. */
    fun command(name: String) = run("cmd('$name')")

    /** Toggles a heading on the current line. */
    fun heading() = run("heading()")

    /** Moves the current line(s) one step right ([steps] = 1) or left (-1). Lists nest instead. */
    fun indent(steps: Int) = run("shiftIndent($steps)")

    /** Steps back / forward through the editor's own history (typing, formatting, indents). */
    fun undo() = run("undo()")
    fun redo() = run("redo()")

    /**
     * Scrolls the page by [dp] without touching focus. Screens use it to cancel out their own
     * layout changes (e.g. fields above the editor appearing), so the text doesn't jump.
     */
    fun scrollBy(dp: Float) {
        webView?.evaluateJavascript("shiftBy($dp)", null)
    }

    /** Height of fields above the editor that hide while typing (the editor can grow by this much). */
    internal var collapsibleDp = 0f
        private set

    fun setCollapsibleSpace(dp: Float) {
        if (dp == collapsibleDp) return
        collapsibleDp = dp
        webView?.evaluateJavascript("setCollapsible($dp)", null)
    }

    /**
     * Scrolls to match number [hit] (0 = first) of [text] and highlights it, without opening the
     * keyboard. Waits for the page if it hasn't loaded yet. Used when opening a search result.
     */
    fun showMatch(text: String, hit: Int) {
        val script = "findMatch(${JSONObject.quote(text)}, $hit)"
        val view = webView
        if (pageReady && view != null) view.evaluateJavascript(script, null) else pendingScript = script
    }

    private var pageReady = false
    private var pendingScript: String? = null

    internal fun onPageReady(view: WebView) {
        pageReady = true
        pendingScript?.let { view.evaluateJavascript(it, null) }
        pendingScript = null
    }

    internal fun onReleased() {
        webView = null
        pageReady = false
    }

    private fun run(script: String) {
        webView?.let {
            it.requestFocus()
            it.evaluateJavascript(script, null)
        }
    }

    /** Inserts a fill-in blank (the selected text becomes its answer). */
    fun insertBlank() = run("insertBlank()")

    /** Review mode: covers every filled-in answer and hands back the answers in order. */
    fun startReview(onAnswers: (List<String>) -> Unit) {
        val view = webView ?: return onAnswers(emptyList())
        view.evaluateJavascript("setReview(true)") { raw ->
            onAnswers(
                try {
                    val json = JSONArray("[$raw]").getString(0)
                    JSONArray(json).let { a -> (0 until a.length()).map { a.getString(it) } }
                } catch (e: Exception) { emptyList() }
            )
        }
    }
    fun endReview() { webView?.evaluateJavascript("setReview(false)", null) }
    fun reviewFocus(i: Int) { webView?.evaluateJavascript("reviewFocus($i)", null) }
    fun reviewMark(i: Int, right: Boolean) { webView?.evaluateJavascript("reviewMark($i, $right)", null) }
    fun reviewCover(i: Int) { webView?.evaluateJavascript("reviewCover($i)", null) }

    /** Calls [onResult] with the current HTML, or null if it couldn't be read. */
    fun getHtml(onResult: (String?) -> Unit) {
        val view = webView
        if (view == null) {
            onResult(null)
            return
        }
        view.evaluateJavascript("getHtml()") { raw ->
            onResult(
                try {
                    if (raw == null || raw == "null") null else JSONArray("[$raw]").getString(0)
                } catch (e: Exception) {
                    null
                }
            )
        }
    }
}

/**
 * Rich-text editor (bold, italic, underline, headings, bullets, numbering, indent).
 * It is a small offline web page inside a WebView. The formatting toolbar lives inside the
 * page and is only visible while the editor has focus (i.e. while you are typing in it).
 */
@OptIn(ExperimentalFoundationApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RichTextEditor(
    initialHtml: String,
    placeholder: String,
    controller: RichTextController,
    onHtmlChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** Grow with the text instead of scrolling inside a fixed box (the parent screen scrolls). */
    autoHeight: Boolean = false,
    minHeight: Dp = 0.dp,
    /** false = no toolbar inside the page (a native toolbar is shown by the screen instead). */
    showToolbar: Boolean = true,
    /** Sermon notes: fill-in blanks (old ____ runs become blanks; the toolbar gets a Blank button). */
    blanks: Boolean = false,
    /** Review mode: a covered answer was tapped (its index). */
    onReviewTap: (Int) -> Unit = {},
    /** Read mode: the text can be read, selected and its verses opened, but not typed in. */
    readOnly: Boolean = false,
    /** The note's title, written on verses saved from it. */
    noteTitle: String = ""
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    // Opened verses' titles, numbers and actions are text in the accent, so use its readable version.
    val mainText = com.versesaver.app.ui.theme.accentText()
    val changeState by rememberUpdatedState(onHtmlChange)
    val focusState by rememberUpdatedState(onFocusChange)
    val reviewTapState by rememberUpdatedState(onReviewTap)
    // The bar above the keyboard: all tools (default) or only the ones for where the cursor is.
    val smartBar by remember { com.versesaver.app.data.SettingsRepository(context.applicationContext).toolbarStyle }
        .collectAsState(initial = "all")
    val smartBarNow by rememberUpdatedState(smartBar == "smart")
    LaunchedEffect(smartBar) { controller.webView?.evaluateJavascript("setBarStyle(${smartBar == "smart"})", null) }
    var contentHeight by remember { mutableStateOf(0) } // CSS px == dp in the WebView
    val bringIntoView = remember { BringIntoViewRequester() }
    var isFocused by remember { mutableStateOf(false) }
    var lastCaret by remember { mutableStateOf<Rect?>(null) }
    // "Share" tapped on an opened verse: show the share sheet for it.
    var shareRequest by remember { mutableStateOf<com.versesaver.app.share.ShareVerse?>(null) }
    shareRequest?.let { ShareVerseSheet(it, onDismiss = { shareRequest = null }) }
    // "Read chapter" tapped on an opened verse: the Bible opens over the note, which stays as it is.
    var readRequest by remember { mutableStateOf<String?>(null) }
    readRequest?.let { com.versesaver.app.ui.screens.BibleDialog(it) { readRequest = null } }
    // "Save" tapped on an opened verse: pick a Saved verses folder for it.
    var saveRequest by remember { mutableStateOf<com.versesaver.app.share.ShareVerse?>(null) }
    saveRequest?.let { SaveVerseDialog(it, from = noteTitle, onDismiss = { saveRequest = null }) }

    // Auto-height mode: the screen scrolls, not the page. While the keyboard is opening the
    // visible area shrinks after the caret was reported, so scroll to it again. Only while it
    // grows: when the keyboard closes nothing should move.
    val imeBottom = WindowInsets.ime.getBottom(density)
    var lastImeBottom by remember { mutableStateOf(0) }
    LaunchedEffect(imeBottom) {
        val opening = imeBottom > lastImeBottom
        lastImeBottom = imeBottom
        if (autoHeight && isFocused && opening) {
            delay(32) // let the screen lay out at the new size first
            lastCaret?.let { bringIntoView.bringIntoView(it) }
        }
    }

    // Opened verses use the translation chosen in Settings (each can be switched on its own).
    val bible = LocalBible.current
    val bibleNow by rememberUpdatedState(bible)
    val translation = bible.selected
    val translationIds = bible.all.map { it.id }
    LaunchedEffect(translation, translationIds) {
        controller.webView?.evaluateJavascript(
            "setTranslation(${JSONObject.quote(translation)}, ${jsArray(translationIds)})", null
        )
    }

    // Read / Edit switch. Going to Read closes the keyboard.
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(readOnly) {
        controller.webView?.let { v ->
            v.evaluateJavascript("setReadOnly($readOnly)", null)
            if (readOnly) { keyboard?.hide(); v.clearFocus() }
        }
    }

    // The page keeps spare room under the text only while the keyboard is up (see setKeyboard).
    val keyboardUp = imeBottom > 0
    LaunchedEffect(keyboardUp) {
        controller.webView?.evaluateJavascript("setKeyboard($keyboardUp)", null)
    }

    // The page is built once, so send accent / theme changes (e.g. from the launcher) to it live.
    // The caret, selection and active toolbar buttons use the secondary accent.
    val colors = listOf(
        hex(scheme.secondary), hex(scheme.secondary) + "55", hex(scheme.onBackground),
        hex(scheme.surfaceContainerLow), hex(scheme.outline), hex(scheme.onSurfaceVariant),
        hex(mainText) // main accent: verse stars and opened verses (readable as text)
    )
    LaunchedEffect(colors) {
        controller.webView?.evaluateJavascript(
            "setColors(" + colors.joinToString(",") { JSONObject.quote(it) } + ")", null
        )
    }

    // Built once: later edits flow out through the bridge, not back in.
    val page = remember {
        buildPage(
            context,
            initialHtml, placeholder, fontCss(context), hex(scheme.secondary),
            text = hex(scheme.onBackground), bar = hex(scheme.surfaceContainerLow),
            border = hex(scheme.outline), muted = hex(scheme.onSurfaceVariant), main = hex(mainText),
            translation = translation, translations = translationIds, auto = autoHeight, toolbar = showToolbar, blanks = blanks, readOnly = readOnly
        )
    }

    val sized = if (autoHeight) modifier.height(maxOf(minHeight, contentHeight.dp)) else modifier

    AndroidView(
        modifier = sized.bringIntoViewRequester(bringIntoView),
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.setSupportZoom(false)
                // Follow the phone's font size setting (a WebView ignores it unless told).
                settings.textZoom = (ctx.resources.configuration.fontScale * 100).toInt()
                overScrollMode = View.OVER_SCROLL_NEVER
                addJavascriptInterface(
                    Bridge(
                        changed = { changeState(it) },
                        focused = { isFocused = it; focusState(it) },
                        height = { contentHeight = it },
                        caret = { top, bottom ->
                            // keep the line you are typing on visible while the box grows
                            val rect = Rect(0f, (top * density.density).toFloat(), 10f, (bottom * density.density).toFloat())
                            lastCaret = rect
                            scope.launch { bringIntoView.bringIntoView(rect) }
                        },
                        lookup = { id, ref, tr ->
                            // A star was tapped: fetch the verse (once per run of the app) and hand it back.
                            scope.launch {
                                val key = "$ref|$tr"
                                val passage = verseCache[key] ?: BibleApi.fetchPassage(ref, tr, bibleNow)?.also { verseCache[key] = it }
                                controller.webView?.evaluateJavascript(
                                    "verseResult($id, ${JSONObject.quote(passage?.text ?: "")}, ${JSONObject.quote(passage?.copyright ?: "")}, ${versesJson(passage)})",
                                    null
                                )
                            }
                        },
                        share = { ref, text, tr -> shareRequest = com.versesaver.app.share.ShareVerse(ref, text, tr) },
                        save = { ref, text, tr -> saveRequest = com.versesaver.app.share.ShareVerse(ref, text, tr) },
                        read = { readRequest = it },
                        reviewTap = { reviewTapState(it) },
                        hideKeyboard = {
                            controller.webView?.let { v ->
                                v.clearFocus()
                                (v.context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                                    .hideSoftInputFromWindow(v.windowToken, 0)
                            }
                        }
                    ),
                    "Android"
                )
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        // The screen may have measured its fields before the page was ready.
                        view.evaluateJavascript("setCollapsible(${controller.collapsibleDp})", null)
                        view.evaluateJavascript("setBarStyle(${smartBarNow})", null)
                        controller.onPageReady(view)
                    }
                }
                loadDataWithBaseURL("https://localhost/", page, "text/html", "UTF-8", null)
                controller.webView = this
            }
        },
        onRelease = { view ->
            controller.onReleased()
            view.removeJavascriptInterface("Android")
            view.destroy()
        }
    )
}

/** Receives events from the page. Calls arrive on a background thread, so hop to the main one. */
private class Bridge(
    val changed: (String) -> Unit,
    val focused: (Boolean) -> Unit,
    val height: (Int) -> Unit,
    val caret: (Double, Double) -> Unit,
    val lookup: (Int, String, String) -> Unit
,
    val share: (String, String, String) -> Unit = { _, _, _ -> },
    val save: (String, String, String) -> Unit = { _, _, _ -> },
    val read: (String) -> Unit = {},
    val reviewTap: (Int) -> Unit = {},
    val hideKeyboard: () -> Unit = {}
) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun hideKeyboard() {
        main.post { hideKeyboard.invoke() }
    }

    @JavascriptInterface
    fun lookupVerse(id: Int, ref: String, translation: String) {
        main.post { lookup(id, ref, translation) }
    }

    @JavascriptInterface
    fun onReviewTap(index: Int) {
        main.post { reviewTap(index) }
    }

    @JavascriptInterface
    fun shareVerse(ref: String, text: String, translation: String) {
        main.post { share(ref, text, translation) }
    }

    @JavascriptInterface
    fun saveVerse(ref: String, text: String, translation: String) {
        main.post { save(ref, text, translation) }
    }

    @JavascriptInterface
    fun readChapter(ref: String) {
        main.post { read(ref) }
    }

    @JavascriptInterface
    fun onChange(html: String) {
        main.post { changed(html) }
    }

    @JavascriptInterface
    fun onFocus(isFocused: Boolean) {
        main.post { focused(isFocused) }
    }

    @JavascriptInterface
    fun onHeight(px: Int) {
        main.post { height(px) }
    }

    @JavascriptInterface
    fun onCaret(top: Double, bottom: Double) {
        main.post { caret(top, bottom) }
    }
}

// ---------------------------------------------------------------------------
// Page + font embedding
// ---------------------------------------------------------------------------

@Volatile private var cachedFontCss: String? = null

/** Verse text already fetched for a reference ("John 3:16"), shared by every editor while the app runs. */
private val verseCache = java.util.concurrent.ConcurrentHashMap<String, com.versesaver.app.data.Passage>()

private fun jsArray(items: List<String>) = items.joinToString(",", "[", "]") { JSONObject.quote(it) }

/** A passage's verses for the page: [["16", "For God so loved..."], ...]. */
private fun versesJson(p: com.versesaver.app.data.Passage?): String {
    val verses = p?.verses.orEmpty()
    val labels = com.versesaver.app.data.verseLabels(verses)
    return verses.indices.joinToString(",", "[", "]") { i -> "[" + JSONObject.quote(labels[i]) + "," + JSONObject.quote(verses[i].text) + "]" }
}

/** Embeds the app's IBM Plex Mono and Plex Serif files (from res/font) into the page so the editor uses them too. */
private fun fontCss(context: Context): String {
    cachedFontCss?.let { return it }
    fun face(res: Int, weight: Int, style: String, family: String = "Plex"): String {
        val bytes = context.resources.openRawResource(res).use { it.readBytes() }
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return "@font-face{font-family:'$family';font-weight:$weight;font-style:$style;" +
            "src:url(data:font/ttf;base64,$b64) format('truetype');}"
    }
    val css = face(R.font.ibm_plex_mono_regular, 400, "normal") +
        face(R.font.ibm_plex_mono_italic, 400, "italic") +
        face(R.font.ibm_plex_mono_semibold, 600, "normal") +
        face(R.font.ibm_plex_mono_bold, 700, "normal") +
        face(R.font.ibm_plex_serif_regular, 400, "normal", "PlexSerif") +
        face(R.font.ibm_plex_serif_italic, 400, "italic", "PlexSerif") +
        face(R.font.ibm_plex_serif_semibold, 600, "normal", "PlexSerif")
    cachedFontCss = css
    return css
}

private fun hex(c: androidx.compose.ui.graphics.Color): String = String.format("#%06X", 0xFFFFFF and c.toArgb())

private fun buildPage(
    context: Context,
    initialHtml: String, placeholder: String, fonts: String, accentHex: String,
    text: String, bar: String, border: String, muted: String, main: String, translation: String, translations: List<String>, auto: Boolean, toolbar: Boolean, blanks: Boolean, readOnly: Boolean
): String =
    pageTemplate(context)
        .replace("@@HTMLCLASS@@", listOfNotNull(if (auto) "auto" else null, if (toolbar) null else "notoolbar", if (blanks) "blanks" else null).joinToString(" "))
        .replace("@@AUTO@@", if (auto) "true" else "false")
        .replace("@@BLANKS@@", if (blanks) "true" else "false")
        .replace("@@READONLY@@", if (readOnly) "true" else "false")
        .replace("@@FONTS@@", fonts)
        .replace("@@ACCENT@@", accentHex)
        .replace("@@TEXT@@", text)
        .replace("@@BAR@@", bar)
        .replace("@@BORDER@@", border)
        .replace("@@MUTED@@", muted)
        .replace("@@MAIN@@", main)
        .replace("@@TR@@", JSONObject.quote(translation))
        .replace("@@TRLIST@@", jsArray(translations))
        .replace("@@PLACEHOLDER@@", placeholder.replace("\"", "&quot;"))
        .replace("@@INITIAL@@", JSONObject.quote(initialHtml)) // safe JS string literal

/**
 * The editor page (HTML, CSS and script) lives in assets/editor/page.html: it outgrew the 64 KB a
 * single string constant can hold. Read once per run of the app.
 */
private var cachedTemplate: String? = null
private fun pageTemplate(context: Context): String =
    cachedTemplate ?: context.assets.open("editor/page.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
        .also { cachedTemplate = it }
