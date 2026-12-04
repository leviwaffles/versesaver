package com.versesaver.app.share

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.versesaver.app.R
import java.io.File
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.json.JSONObject

/** A verse to share: its reference, text and translation label. */
data class ShareVerse(val reference: String, val text: String, val translation: String = "")

/** The card's background. PAPER, NIGHT and ACCENT are ready-made; the others are set up in the sheet. */
enum class CardStyle(val label: String) {
    PAPER("Paper"), NIGHT("Night"), ACCENT("Accent"), COLOR("Color"), GRADIENT("Gradient"), FAITH("Faith"), ART("Art"), PHOTO("Photo"),
    MINIMAL("Minimal") // before 2.17: Paper without the line (still read from saved settings)
}

enum class CardSize(val label: String, val width: Int, val height: Int) {
    SQUARE("Square", 1080, 1080), PORTRAIT("Portrait", 1080, 1350), STORY("Story", 1080, 1920),
    /** This phone's own screen (see VerseImage.pixels); the numbers here are only a stand-in. */
    WALLPAPER("Wallpaper", 1080, 2340)
}

/** The typeface of the verse on a card. The reference and small print stay in Plex Mono. */
enum class CardFont(val label: String, val res: Int, val variable: Boolean = false) {
    PLEX("Plex Serif", R.font.ibm_plex_serif_regular), ITALIC("Plex Italic", R.font.ibm_plex_serif_italic),
    GARAMOND("Garamond", R.font.eb_garamond, true), DISPLAY("DM Serif", R.font.dm_serif_display),
    CAPITALS("Cinzel", R.font.cinzel, true), SANS("Josefin", R.font.josefin_sans, true), SCRIPT("Great Vibes", R.font.great_vibes),
    BLACKLETTER("Blackletter", R.font.unifraktur_cook), MONO("Plex Mono", R.font.ibm_plex_mono_regular)
}

/** How a picture is toned. */
enum class PhotoLook(val label: String) { NONE("Original"), WARM("Warm"), COOL("Cool"), FADED("Faded film"), MONO("Black & white") }

/** The color of the shadow under the words; Auto is dark under light letters and light under dark ones. */
enum class ShadowColor(val label: String) { AUTO("Auto"), BLACK("Black"), WHITE("White") }

/** How chosen words stand out. */
enum class MarkStyle(val label: String) { COLOR("Color"), UNDERLINE("Underline"), MARKER("Marker") }


enum class GradientDir(val label: String) { DOWN("Down"), DIAGONAL("Diagonal"), ACROSS("Across"), GLOW("Glow") }
enum class TextTone(val label: String) { AUTO("Auto"), LIGHT("Light"), DARK("Dark") }
enum class TextAlign(val label: String) { CENTER("Center"), LEFT("Left") }
enum class TextPosition(val label: String) { GOLDEN("Golden"), MIDDLE("Middle") }
/** A halo behind the letters: how wide (in text sizes) and how strong. */
enum class TextGlow(val label: String, val reach: Float, val strength: Float) {
    OFF("Off", 0f, 0f), SOFT("Soft", 0.35f, 0.75f), STRONG("Strong", 0.6f, 1f)
}

/**
 * Everything about how a card looks besides its size: the background's settings and the text's.
 * [margin] is the space around the text as a share of the width (the text grows to fill the rest).
 */
data class CardLook(
    val color1: Int = 0xFF1F2A44.toInt(),
    val color2: Int = 0xFF5B3256.toInt(),
    val direction: GradientDir = GradientDir.DIAGONAL,
    val darken: Float = 0.35f,
    val blur: Float = 0f,
    val tone: TextTone = TextTone.AUTO,
    val align: TextAlign = TextAlign.CENTER,
    val margin: Float = 0.1f,
    val line: Boolean = true,
    /** 1 = fill the space; lower = smaller text. */
    val textScale: Float = 1f,
    /** Where the words sit up and down: on the golden line (the default) or in the middle. */
    val position: TextPosition = TextPosition.GOLDEN,
    /** Faith backgrounds: which picture, its colour (0 = the app's accent), its Shuffle number and how much it is darkened. */
    val scene: Int = 0,
    val sceneColor: Int = 0,
    val seed: Int = 0,
    val sceneDarken: Float = 0f,
    /** Art backgrounds: the museum credit written small on the card ("" = none). */
    val artCredit: String = "",
    /**
     * Words placed by hand (press and hold the preview): their box's center and size as shares of
     * the card. The text grows to fill the box, then the text size setting scales it.
     */
    val free: Boolean = false,
    val boxX: Float = 0.5f,
    val boxY: Float = 0.45f,
    val boxW: Float = 0.8f,
    val boxH: Float = 0.5f,
    /** The Fibonacci spiral: a guide over the preview, and also drawn faintly on the card if [spiralOnCard]. */
    val spiral: GoldenSpiral.Mode = GoldenSpiral.Mode.OFF,
    val spiralOnCard: Boolean = false,
    /** While placing the words: show the golden lines, and hold the box to them when it comes close. */
    val guides: Boolean = true,
    val snap: Boolean = true,
    /** A soft halo behind the letters. */
    val glow: TextGlow = TextGlow.OFF,
    /** The shadow under the words: 0 off to 5 strongest; -1 = as before (a light one on pictures). */
    val shadow: Int = -1,
    /** Text darkness by hand: 0 the app's white to 4 black; -1 = Auto (from the background). */
    val inkLevel: Int = -1,
    /** How far the card's edges darken, 0 to 1. */
    val vignette: Float = 0f,
    /** Film grain over the background, 0 to 1. */
    val grain: Float = 0f,
    /** The picture's place behind the words: its center (0 to 1 each way) and how far it is zoomed in. */
    val picX: Float = 0.5f,
    val picY: Float = 0.5f,
    val picZoom: Float = 1f,
    /** The picture's toning and how strong it is. */
    val photoLook: PhotoLook = PhotoLook.NONE,
    val photoLookAmount: Float = 1f,
    /** The verse's typeface, and whether its first letter is large. */
    val font: CardFont = CardFont.PLEX,
    val initial: Boolean = false,
    /** Colors picked for the words, and for the line, the first letter and marked words (0 = Auto). */
    val textColor: Int = 0,
    val detailColor: Int = 0,
    val markStyle: MarkStyle = MarkStyle.COLOR,
    val shadowColor: ShadowColor = ShadowColor.AUTO,
    /** The spiral's turn, set with the Spiral Dial: 0, 90, 180 or 270. */
    val spiralTurn: Int = 0
) {

    fun toJson(): String = JSONObject()
        .put("c1", color1).put("c2", color2).put("dir", direction.name).put("darken", darken.toDouble())
        .put("blur", blur.toDouble()).put("tone", tone.name).put("align", align.name).put("margin", margin.toDouble())
        .put("line", line).put("scale", textScale.toDouble()).put("pos", position.name)
        .put("scene", scene).put("sceneColor", sceneColor).put("seed", seed).put("sceneDarken", sceneDarken.toDouble())
        .put("artCredit", artCredit)
        .put("free", free).put("bx", boxX.toDouble()).put("by", boxY.toDouble()).put("bw", boxW.toDouble()).put("bh", boxH.toDouble())
        .put("spiral", spiral.name).put("spiralOnCard", spiralOnCard)
        .put("guides", guides).put("snap", snap).put("glow", glow.name).put("shadow", shadow).put("ink", inkLevel).put("vignette", vignette.toDouble())
        .put("grain", grain.toDouble()).put("px", picX.toDouble()).put("py", picY.toDouble()).put("zoom", picZoom.toDouble())
        .put("photoLook", photoLook.name).put("photoLookAmount", photoLookAmount.toDouble())
        .put("font", font.name).put("initial", initial).put("textColor", textColor).put("detailColor", detailColor).put("markStyle", markStyle.name).put("shadowColor", shadowColor.name).put("spiralTurn", spiralTurn).toString()


    companion object {
        fun fromJson(s: String): CardLook = try {
            val o = JSONObject(s)
            val d = CardLook()
            CardLook(
                o.optInt("c1", d.color1), o.optInt("c2", d.color2),
                runCatching { GradientDir.valueOf(o.optString("dir")) }.getOrDefault(d.direction),
                o.optDouble("darken", d.darken.toDouble()).toFloat(), o.optDouble("blur", 0.0).toFloat(),
                runCatching { TextTone.valueOf(o.optString("tone")) }.getOrDefault(d.tone),
                runCatching { TextAlign.valueOf(o.optString("align")) }.getOrDefault(d.align),
                o.optDouble("margin", d.margin.toDouble()).toFloat(), o.optBoolean("line", true),
                o.optDouble("scale", 1.0).toFloat(),
                runCatching { TextPosition.valueOf(o.optString("pos")) }.getOrDefault(TextPosition.GOLDEN),
                o.optInt("scene", 0), o.optInt("sceneColor", 0), o.optInt("seed", 0),
                o.optDouble("sceneDarken", 0.0).toFloat(),
                o.optString("artCredit", ""),
                o.optBoolean("free", false),
                o.optDouble("bx", 0.5).toFloat(), o.optDouble("by", 0.45).toFloat(),
                o.optDouble("bw", 0.8).toFloat(), o.optDouble("bh", 0.5).toFloat(),
                runCatching { GoldenSpiral.Mode.valueOf(o.optString("spiral")) }.getOrDefault(GoldenSpiral.Mode.OFF),
                o.optBoolean("spiralOnCard", false),
                o.optBoolean("guides", true), o.optBoolean("snap", true),
                runCatching { TextGlow.valueOf(o.optString("glow")) }.getOrDefault(TextGlow.OFF),
                o.optInt("shadow", -1),
                o.optInt("ink", -1),
                o.optDouble("vignette", 0.0).toFloat(),
                o.optDouble("grain", 0.0).toFloat(),
                o.optDouble("px", 0.5).toFloat(), o.optDouble("py", 0.5).toFloat(), o.optDouble("zoom", 1.0).toFloat(),
                runCatching { PhotoLook.valueOf(o.optString("photoLook")) }.getOrDefault(PhotoLook.NONE),
                o.optDouble("photoLookAmount", 1.0).toFloat(),
                runCatching { CardFont.valueOf(o.optString("font")) }.getOrDefault(CardFont.PLEX),
                o.optBoolean("initial", false), o.optInt("textColor", 0), o.optInt("detailColor", 0),
                runCatching { MarkStyle.valueOf(o.optString("markStyle")) }.getOrDefault(MarkStyle.COLOR),
                runCatching { ShadowColor.valueOf(o.optString("shadowColor")) }.getOrDefault(ShadowColor.AUTO),
                SpiralMagnet.stop(Math.round(o.optInt("spiralTurn", 0) / 90f) * 90)
            )

        } catch (e: Exception) { CardLook() }
    }
}

/**
 * Draws a verse as an image card at an exact pixel size with android.graphics (not a screenshot):
 * IBM Plex Mono, the verse as large as fits inside the margin, then the reference and a short
 * line. A passage too long to fit at a readable size makes the card taller instead.
 */
object VerseImage {
    private const val PAPER = 0xFFFCFBF4.toInt()
    private const val INK = 0xFF000000.toInt()
    private const val NIGHT = 0xFF121212.toInt()
    private const val OFF_WHITE = 0xFFEDEBE3.toInt()
    private const val NEAR_BLACK = 0xFF111111.toInt()
    private const val PHI = 1.618034f

    /** The five text darkness stops: the app's warm white, three grays between, and black (mixed in Oklab). */
    fun inkAt(level: Int): Int = Oklab.blend(OFF_WHITE, 0xFF000000.toInt(), level.coerceIn(0, 4) / 4f)
    private const val PHI2 = PHI * PHI // 2.618
    /** The largest text that fits, by words and space (see render). */
    private val fitCache = object : LinkedHashMap<String, Float>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Float>?) = size > 32
    }

    /** A card shape's size in pixels. A wallpaper is this phone's screen, upright. */
    fun pixels(context: Context, size: CardSize): Pair<Int, Int> {
        if (size != CardSize.WALLPAPER) return size.width to size.height
        val m = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        (context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.getRealMetrics(m)
        val a = min(m.widthPixels, m.heightPixels)
        val b = max(m.widthPixels, m.heightPixels)
        if (a < 300) return size.width to size.height
        val k = min(1f, 1440f / a)
        return (a * k).roundToInt() to (b * k).roundToInt()
    }

    /** The photo picked for Photo backgrounds, kept in the app's own files. */
    fun photoFile(context: Context) = File(context.filesDir, "share_background.jpg")

    /** Copies a picked photo in, scaled down to at most 2160 px on its long side. */
    fun importPhoto(context: Context, uri: Uri): Boolean = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2160) sample *= 2
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
        if (bmp == null) false else {
            val rotated = rotateByExif(context, uri, bmp)
            photoFile(context).outputStream().use { rotated.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            true
        }
    } catch (e: Exception) { false }

    private fun rotateByExif(context: Context, uri: Uri, bmp: Bitmap): Bitmap {
        val degrees = try {
            context.contentResolver.openInputStream(uri)?.use {
                when (androidx.exifinterface.media.ExifInterface(it).getAttributeInt(
                    androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, 1
                )) { 6 -> 90; 3 -> 180; 8 -> 270; else -> 0 }
            } ?: 0
        } catch (e: Exception) { 0 }
        if (degrees == 0) return bmp
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
    }

    fun loadPhoto(context: Context): Bitmap? = photoFile(context).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }

    /** The artwork picked for Art backgrounds, kept apart from the photo so each stays chosen. */
    fun artFile(context: Context) = File(context.filesDir, "share_art.jpg")
    fun loadArt(context: Context): Bitmap? = artFile(context).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }
    fun saveArt(context: Context, bmp: Bitmap): Boolean = try {
        artFile(context).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }; true
    } catch (e: Exception) { false }

    fun render(
        context: Context, verse: ShareVerse, style: CardStyle, size: CardSize,
        showTranslation: Boolean, showMark: Boolean, accent: Int, scale: Float = 1f,
        look: CardLook = CardLook(), photo: Bitmap? = null, art: Bitmap? = null,
        /** Filled with the words' box as shares of the card: left, top, right, bottom. */
        boxOut: FloatArray? = null,
        /** The marked words, by their number in the verse ([markOffset] = words on the cards before this one). */
        marks: Set<Int> = emptySet(), markOffset: Int = 0,
        /** The other cards of a split passage: all take the size that fits the fullest one. */
        fitWith: List<String> = emptyList(),
        /** "1/3" on a card of a split passage ("" = none). */
        page: String = "",
        /** An exact size instead of [size]'s (the home screen widget): never taller, long verses end in "…". */
        exact: Pair<Int, Int>? = null
    ): Bitmap {

        val regular = ResourcesCompat.getFont(context, R.font.ibm_plex_mono_regular) ?: Typeface.MONOSPACE
        val semibold = ResourcesCompat.getFont(context, R.font.ibm_plex_mono_semibold) ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        // The verse itself is set in Plex Serif, like everywhere else in the app; the reference and mark stay in Plex Mono.
        val scripture = ResourcesCompat.getFont(context, look.font.res) ?: Typeface.SERIF

        // Art is drawn exactly like a photo, from its own picture.
        val picture = if (style == CardStyle.ART) art else photo
        val kind = when {
            style == CardStyle.ART && art != null -> CardStyle.PHOTO
            (style == CardStyle.PHOTO || style == CardStyle.ART) && picture == null -> CardStyle.NIGHT
            else -> style
        }
        val credit = if (style == CardStyle.ART && art != null) look.artCredit.trim() else ""
        val showLine = look.line && style != CardStyle.MINIMAL
        val (fullW, fullH) = exact ?: pixels(context, size)
        val w = (fullW * scale).roundToInt()
        val baseH = (fullH * scale).roundToInt()
        // A wallpaper keeps its words clear of the clock at the top and the buttons at the foot.
        val wallpaper = size == CardSize.WALLPAPER && exact == null
        val inset = if (wallpaper) baseH * 0.26f else 0f
        val margin = w * look.margin.coerceIn(0.04f, 0.22f)
        // Scenes keep the words clear of their drawing, and a wallpaper clear of the clock.
        val area = if (style == CardStyle.FAITH) FaithScenes.textArea(look.scene, w, baseH, inset) else floatArrayOf(0f, inset / baseH, 1f, 1f)
        if (wallpaper) area[3] = min(area[3], 0.9f)
        val areaLeft = max(margin, area[0] * w)
        val areaRight = min(w - margin, area[2] * w)
        // Words placed by hand sit in their own box; otherwise they fill the width inside the margin.
        val textWidth = if (look.free) (w * look.boxW.coerceIn(0.2f, 1f)).roundToInt() else (areaRight - areaLeft).roundToInt()
        val alignment = if (look.align == TextAlign.LEFT) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_CENTER

        var body = tidy(verse.text)
        val refText = buildString {
            append(verse.reference.trim())
            if (showTranslation && verse.translation.isNotBlank()) append("  ·  ").append(verse.translation.trim())
            if (page.isNotEmpty()) append("  ·  ").append(page)
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = scripture
            if (look.font.variable) fontVariationSettings = "'wght' 400" // (Josefin would otherwise load at its thinnest)
        }
        val refPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = semibold; letterSpacing = 0.08f }
        val ruleW = if (showLine) w * 0.08f else 0f
        val ruleH = if (showLine) max(2f, w * 0.004f) else 0f
        val markSpace = (if (showMark) w * 0.06f else 0f) + (if (credit.isNotEmpty()) w * 0.035f else 0f)

        // The largest text that fits the space inside the margin (no word may be cut in two),
        // found by halving the range; then made smaller by the text size setting.
        val zoneTop = area[1]
        val zoneBottom = area[3]
        val whole = zoneTop == 0f && zoneBottom == 1f
        val padTop = if (zoneTop == 0f) margin * 0.75f else 0f
        val padBottom = if (zoneBottom >= 1f) markSpace + margin * 0.75f else margin * 0.25f
        val available = when {
            look.free -> baseH * look.boxH.coerceIn(0.08f, 1f)
            whole -> baseH - 2 * margin - markSpace
            else -> (zoneBottom - zoneTop) * baseH - padTop - padBottom
        }
        // Proportions by the golden ratio: the reference is the verse's size over φ² (0.382), the
        // gap under the verse is its size over φ, the rule sits φ reference-sizes below, and lines
        // are spaced 1 + 1/φ² (1.382).
        fun refSize(t: Float) = (t / PHI2).coerceIn(w * 0.024f, w * 0.042f)
        /** The large first letter: how many characters it takes (an opening quote goes with it). */
        fun initialOf(text: String): Int {
            if (!look.initial) return 0
            val i = text.indexOfFirst { it.isLetter() }
            return if (i in 0..2) i + 1 else 0
        }
        /** A first letter two lines tall, set into the text: only for left-aligned verses long enough to run past it. */
        fun drops(text: String) = look.initial && look.align == TextAlign.LEFT && text.length > 70
        fun dropSize(t: Float): Float {
            textPaint.textSize = t
            val fm = textPaint.fontMetrics
            val r = Rect().also { textPaint.getTextBounds("H", 0, 1, it) }
            val cap = max(1f, r.height().toFloat())
            return t * ((fm.descent - fm.ascent) * (1f + 1f / PHI2) + cap) / cap
        }
        fun dropMargin(text: String, t: Float): Int {
            textPaint.textSize = dropSize(t)
            return (textPaint.measureText(text.substring(0, initialOf(text))) + t * 0.14f).roundToInt().also { textPaint.textSize = t }
        }
        /** The verse as it is laid out: plain, or with its first letter large (or taken out to be drawn on its own). */
        fun words(text: String, t: Float): CharSequence {
            val n = initialOf(text)
            if (n == 0) return text
            if (drops(text)) return android.text.SpannableString(text.substring(n)).apply {
                val m = dropMargin(text, t)
                setSpan(TwoLineMargin(m), 0, length, 0)
            }
            return android.text.SpannableString(text).apply { setSpan(android.text.style.RelativeSizeSpan(2f), 0, n, 0) }
        }
        fun measure(text: String, t: Float): Pair<StaticLayout, StaticLayout> {
            refPaint.textSize = refSize(t)
            val ref = staticLayout(refText, refPaint, textWidth, 1.2f, alignment)
            textPaint.textSize = t
            val shown = words(text, t)
            textPaint.textSize = t
            return staticLayout(shown, textPaint, textWidth, 1f + 1f / PHI2, alignment) to ref
        }
        fun height(l: Pair<StaticLayout, StaticLayout>, t: Float) =
            l.first.height + t / PHI + l.second.height + if (showLine) (refSize(t) * PHI + ruleH) else 0f
        fun fits(text: String, t: Float): Boolean {
            textPaint.textSize = t
            val longest = text.split(' ').maxByOrNull { it.length } ?: ""
            if (textPaint.measureText(longest) > textWidth) return false
            if (look.initial) {
                val first = text.substringBefore(' ')
                val n = initialOf(text)
                if (n > 0 && !drops(text) && textPaint.measureText(first) + textPaint.measureText(first, 0, min(n, first.length)) > textWidth) return false
                if (drops(text) && dropMargin(text, t) + textPaint.measureText(longest) > textWidth) return false
            }
            return height(measure(text, t), t) <= available
        }
        val minSize = w * if (exact != null) 0.045f else 0.034f
        // The largest size that fits depends only on the words and the space, not on the text size
        // setting, so it's worked out once and kept: dragging the slider then only redraws.
        fun largest(text: String): Float {
            val fitKey = listOf(text, refText, textWidth, available.roundToInt(), showLine, w, look.font, look.initial, look.align, minSize).joinToString("|")
            return synchronized(fitCache) { fitCache[fitKey] } ?: run {
                var a = minSize
                var b = w * if (exact != null) 0.11f else 0.2f
                if (!fits(text, a)) b = a
                repeat(18) { val mid = (a + b) / 2; if (fits(text, mid)) a = mid else b = mid }
                synchronized(fitCache) { fitCache[fitKey] = a }
                a
            }
        }
        // The widget can't grow: a verse too long for it is cut at a word and ends in "…".
        if (exact != null && !fits(body, minSize)) {
            val all = body.split(' ')
            var keep = all.size
            while (keep > 1 && !fits(all.take(keep).joinToString(" ").trimEnd(',', ';', ':', '.') + "…", minSize)) keep -= max(1, keep / 12)
            body = all.take(keep).joinToString(" ").trimEnd(',', ';', ':', '.') + "…"
        }
        val lo = (listOf(body) + fitWith).minOf { largest(tidy(it)) }
        val textSize = max(minSize, lo * look.textScale.coerceIn(0.4f, 1f))
        val layouts = measure(body, textSize)
        val layout = layouts.first
        val refLayout = layouts.second
        val blockH = height(layouts, textSize)
        // A very long passage: the card grows taller instead of the text getting tiny.
        val h = if (look.free || exact != null || wallpaper) baseH else max(baseH, (blockH + 2 * margin + markSpace).roundToInt())

        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // On the golden line: the space above the words is to the space below as 1 is to φ, the
        // way a picture is hung a little above center. "Middle" centers them instead.
        val spare = h - markSpace - blockH
        val textTop = if (look.free) (look.boxY * h - blockH / 2f).coerceIn(0f, max(0f, h - blockH))
            else if (whole) {
            if (look.position == TextPosition.GOLDEN) max(min(margin, spare / 2f), spare / (1f + PHI)) else spare / 2f
        }
            else zoneTop * h + padTop + max(0f, ((zoneBottom - zoneTop) * h - padTop - padBottom - blockH) / 2f)
        // Where the words' box starts across the card.
        val left = if (look.free) (look.boxX * w - textWidth / 2f).coerceIn(0f, max(0f, w - textWidth.toFloat())) else areaLeft
        boxOut?.let { it[0] = left / w; it[1] = textTop / h; it[2] = (left + textWidth) / w; it[3] = (textTop + blockH) / h }
        var bgLuminance = drawBackground(canvas, w, h, kind, look, accent, picture, inset)
        if (look.vignette > 0.01f) drawVignette(canvas, w, h, look.vignette)
        if (look.grain > 0.01f) drawGrain(canvas, w, h, look.grain)
        // On pictures and scenes: how light it is right behind the words.
        if (kind == CardStyle.PHOTO || kind == CardStyle.FAITH) bgLuminance = lightBehind(bitmap, left, textTop, textWidth.toFloat(), blockH)
        if (kind == CardStyle.FAITH && FaithScenes.needsPanel(look.scene)) {
            // A soft cream panel behind the words, so the glass doesn't fight them.
            val pad = w * 0.035f
            val panel = android.graphics.RectF(left - pad, textTop - pad, left + textWidth + pad, textTop + blockH + pad)
            canvas.drawRoundRect(panel, w * 0.03f, w * 0.03f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(PAPER, 0.86f) })
            bgLuminance = luminance(PAPER)
        }

        val ink = when {
            look.textColor != 0 -> look.textColor or 0xFF000000.toInt()
            // Text darkness set by hand: five stops from the app's warm white to black.
            look.inkLevel in 0..4 -> inkAt(look.inkLevel)
            look.tone == TextTone.LIGHT -> OFF_WHITE
            look.tone == TextTone.DARK -> NEAR_BLACK
            kind == CardStyle.PAPER || kind == CardStyle.MINIMAL -> INK
            kind == CardStyle.NIGHT -> OFF_WHITE
            else -> if (bgLuminance > 0.18) NEAR_BLACK else OFF_WHITE
        }
        // Light letters get dark shadows and light halos, and the other way round.
        val inkLight = luminance(ink) > 0.35
        boxOut?.let { if (it.size > 5) it[5] = contrastOf(luminance(ink), bgLuminance).toFloat() }
        boxOut?.let { if (it.size > 4) it[4] = (0..4).minByOrNull { lv -> kotlin.math.abs(luminance(inkAt(lv)) - luminance(ink)) }!!.toFloat() }
        val detail = if (look.detailColor != 0) look.detailColor or 0xFF000000.toInt() else 0
        val rule = if (detail != 0) detail else when (kind) {
            CardStyle.PAPER -> visibleOn(accent, PAPER)
            CardStyle.NIGHT -> visibleOn(accent, NIGHT)
            CardStyle.MINIMAL -> INK
            else -> withAlpha(ink, 0.75f)
        }
        textPaint.color = ink
        refPaint.color = ink
        // Over a photo, a soft shadow keeps the words readable on busy spots.
        // The shadow under the words, in six strengths (Off, Light, Medium, Deep, Heavy, Strongest): dark
        // under light letters and light under dark ones, unless a color is chosen. Unset, pictures get Light and plain colors none.
        val shadowLevel = if (look.shadow >= 0) look.shadow.coerceIn(0, 5) else if (kind == CardStyle.PHOTO || kind == CardStyle.FAITH) 1 else 0
        fun applyShadow() {
            if (shadowLevel == 0) { textPaint.clearShadowLayer(); refPaint.clearShadowLayer(); return }
            val blur = floatArrayOf(0f, 0.008f, 0.014f, 0.022f, 0.02f, 0.024f)[shadowLevel]
            val drop = floatArrayOf(0f, 0.002f, 0.005f, 0.009f, 0.008f, 0.008f)[shadowLevel]
            val alpha = floatArrayOf(0f, 0.45f, 0.6f, 0.78f, 1f, 1f)[shadowLevel]
            val darkShadow = when (look.shadowColor) { ShadowColor.BLACK -> true; ShadowColor.WHITE -> false; ShadowColor.AUTO -> inkLight }
            val color = withAlpha(if (darkShadow) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), alpha)
            textPaint.setShadowLayer(w * blur, 0f, w * drop, color)
            refPaint.setShadowLayer(w * blur * 0.75f, 0f, w * drop * 0.75f, color)
        }
        applyShadow()

        if (look.spiralOnCard && look.spiral != GoldenSpiral.Mode.OFF) {
            // The spiral in the accent (moved until it shows here), as it looks over the preview.
            val c = withAlpha(visibleOn(accent, if (bgLuminance > 0.18) 0xFFFFFFFF.toInt() else 0xFF111111.toInt()), 0.4f)
            val dp = w / 360f
            fun pen(width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { setStyle(Paint.Style.STROKE); color = c; strokeWidth = max(1f, width * dp) }
            GoldenSpiral.draw(canvas, w.toFloat(), h.toFloat(), look.spiral, look.spiralTurn.toFloat(), pen(1.5f), pen(0.5f))
        }

        // The glow: the same words drawn first, blurred wide in a light halo (cream behind dark
        // letters, a soft white tinted by the accent behind light ones), then sharp on top.
        if (look.glow != TextGlow.OFF) {
            val halo = if (inkLight) mix(0xFFFFFFFF.toInt(), accent, 0.25f) else PAPER
            val keepText = textPaint.color
            val keepRef = refPaint.color
            fun haloPass(paint: TextPaint, size: Float, l: StaticLayout, at: Float) {
                paint.clearShadowLayer()
                paint.color = withAlpha(halo, look.glow.strength)
                paint.maskFilter = android.graphics.BlurMaskFilter(max(1f, size * look.glow.reach), android.graphics.BlurMaskFilter.Blur.NORMAL)
                repeat(if (look.glow == TextGlow.STRONG) 2 else 1) { canvas.save(); canvas.translate(left, at); l.draw(canvas); canvas.restore() }
                paint.maskFilter = null
            }
            haloPass(textPaint, textSize, layout, textTop)
            haloPass(refPaint, refPaint.textSize, refLayout, textTop + layout.height + textSize / PHI)
            textPaint.color = keepText
            refPaint.color = keepRef
            applyShadow()
        }

        var y = textTop
        // The color of the first letter and marked words: the one picked, or the accent moved until it shows here.
        val standOut = if (detail != 0) detail else visibleOn(accent, if (bgLuminance > 0.18) 0xFFFFFFFF.toInt() else 0xFF111111.toInt()).let {
            // An accent too close to the words' own color would not stand out, so a warm one takes its place.
            if (contrast(it, ink) >= 1.9) it else if (inkLight) 0xFFF0B65A.toInt() else 0xFFB3471D.toInt()
        }
        val dropped = drops(body)
        val lead = if (dropped) initialOf(body) else 0
        val placed = wordRanges(body).mapIndexedNotNull { i, r -> if (i + markOffset in marks) max(0, r.first - lead) to (r.last + 1 - lead) else null }.filter { it.second > it.first }
        if (placed.isNotEmpty() && look.markStyle != MarkStyle.COLOR) {
            val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (look.markStyle == MarkStyle.UNDERLINE) standOut
                else if (detail != 0) withAlpha(detail, 0.42f) else if (inkLight) withAlpha(standOut, 0.45f) else withAlpha(0xFFFFE27A.toInt(), 0.75f)
            }
            for (run in joined(placed, layout)) {
                val ln = layout.getLineForOffset(run.first)
                val x0 = left + layout.getPrimaryHorizontal(run.first)
                val x1 = left + layout.getPrimaryHorizontal(run.second)
                val base = y + layout.getLineBaseline(ln)
                val pad = textSize * 0.09f
                if (look.markStyle == MarkStyle.UNDERLINE) canvas.drawRoundRect(x0, base + textSize * 0.14f, x1, base + textSize * 0.2f, textSize * 0.03f, textSize * 0.03f, bar)
                else canvas.drawRoundRect(x0 - pad, base - textSize * 0.8f, x1 + pad, base + textSize * 0.26f, textSize * 0.1f, textSize * 0.1f, bar)
            }
        }
        // Colored words (and a colored first letter) go on a copy of the same text, so the line breaks stay put.
        val colorInitial = !dropped && detail != 0 && initialOf(body) > 0
        val finalLayout = if ((placed.isNotEmpty() && look.markStyle == MarkStyle.COLOR) || colorInitial) {
            val s = android.text.SpannableString(layout.text)
            if (colorInitial) s.setSpan(android.text.style.ForegroundColorSpan(detail), 0, initialOf(body), 0)
            if (look.markStyle == MarkStyle.COLOR) placed.forEach { s.setSpan(android.text.style.ForegroundColorSpan(standOut), it.first, it.second, 0) }
            staticLayout(s, textPaint, textWidth, 1f + 1f / PHI2, alignment)
        } else layout
        // The two strongest shadows are laid down more than once, so they stay solid at the edges.
        val passes = when (shadowLevel) { 5 -> 4; 4 -> 2; else -> 1 }
        repeat(passes) { canvas.save(); canvas.translate(left, y); finalLayout.draw(canvas); canvas.restore() }
        if (dropped) {
            val keep = textPaint.color
            textPaint.textSize = dropSize(textSize)
            if (detail != 0) textPaint.color = detail
            repeat(passes) { canvas.drawText(body, 0, lead, left, y + layout.getLineBaseline(min(1, layout.lineCount - 1)), textPaint) }
            textPaint.textSize = textSize; textPaint.color = keep
        }
        y += layout.height + textSize / PHI
        repeat(passes) { canvas.save(); canvas.translate(left, y); refLayout.draw(canvas); canvas.restore() }
        y += refLayout.height
        if (showLine) {
            y += refPaint.textSize * PHI
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = rule }
            val x0 = if (look.align == TextAlign.LEFT) left else left + textWidth / 2f - ruleW / 2f
            canvas.drawRect(x0, y, x0 + ruleW, y + ruleH, p)
        }
        // The small print sits at the bottom, where the picture can be much lighter or darker than
        // behind the words, so it takes its own color from what is under it.
        fun smallInk(y: Float): Int {
            if (kind != CardStyle.PHOTO && kind != CardStyle.FAITH && kind != CardStyle.GRADIENT && look.vignette <= 0.01f) return ink
            val yy = y.roundToInt().coerceIn(0, h - 1)
            var sum = 0.0
            for (i in 0 until 24) for (d in 0..2) sum += luminance(bitmap.getPixel((w * (0.12f + 0.76f * i / 23f)).toInt().coerceIn(0, w - 1), (yy - (d * w * 0.007f).toInt()).coerceAtLeast(0)))
            return if (sum / 72 > 0.18) NEAR_BLACK else OFF_WHITE
        }
        if (showMark) {
            val markPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = regular; color = withAlpha(smallInk(h - margin * 0.55f), 0.7f); this.textSize = w * 0.022f; letterSpacing = 0.06f; textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Verse Saver", w / 2f, h - margin * 0.55f, markPaint)
        }
        if (credit.isNotEmpty()) {
            // The artwork's title, artist and museum, small and quiet, above the mark.
            val y0 = h - margin * 0.55f - (if (showMark) w * 0.035f else 0f)
            val small = smallInk(y0)
            val creditPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = regular; color = withAlpha(small, 0.85f); this.textSize = w * 0.018f; textAlign = Paint.Align.CENTER
                setShadowLayer(w * 0.004f, 0f, 0f, withAlpha(if (luminance(small) > 0.35) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), 0.6f))
            }
            val fitted = android.text.TextUtils.ellipsize(credit, creditPaint, w - 2 * margin, android.text.TextUtils.TruncateAt.MIDDLE).toString()
            canvas.drawText(fitted, w / 2f, y0, creditPaint)
        }
        return bitmap
    }

    /** Darkens the card toward its corners, following its shape; the middle, where words usually sit, stays clear. */
    private fun drawVignette(canvas: Canvas, w: Int, h: Int, amount: Float) {
        val a = amount.coerceIn(0f, 1f)
        fun black(x: Float) = (x * a * 255).roundToInt().coerceIn(0, 255) shl 24
        val shader = RadialGradient(
            0f, 0f, 1f, intArrayOf(0, 0, black(0.2f), black(0.5f), black(0.85f)),
            floatArrayOf(0f, 0.45f, 0.65f, 0.82f, 1f), Shader.TileMode.CLAMP
        )
        // An oval through the corners (half of each side times root 2).
        shader.setLocalMatrix(Matrix().apply { setScale(w * 0.7072f, h * 0.7072f); postTranslate(w / 2f, h / 2f) })
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { this.shader = shader; isDither = true })
    }

    /** The verse on one line with single spaces. */
    fun tidy(text: String) = text.trim().replace(Regex("\\s+"), " ")

    /** Where each word of [text] is (words are what single spaces separate). */
    fun wordRanges(text: String): List<IntRange> = Regex("\\S+").findAll(text).map { it.range }.toList()

    /** Marked words next to each other on a line, joined so a marker or underline runs across the space between. */
    private fun joined(words: List<Pair<Int, Int>>, layout: StaticLayout): List<Pair<Int, Int>> {
        val out = mutableListOf<Pair<Int, Int>>()
        for (w in words) {
            val last = out.lastOrNull()
            if (last != null && w.first == last.second + 1 && layout.getLineForOffset(last.first) == layout.getLineForOffset(w.first)) out[out.size - 1] = last.first to w.second
            else out += w
        }
        return out
    }

    /** Keeps the first two lines clear of a large first letter. */
    private class TwoLineMargin(private val margin: Int) : android.text.style.LeadingMarginSpan.LeadingMarginSpan2 {
        override fun getLeadingMarginLineCount() = 2
        override fun getLeadingMargin(first: Boolean) = if (first) margin else 0
        override fun drawLeadingMargin(c: Canvas, p: Paint, x: Int, dir: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, first: Boolean, layout: Layout) {}
    }

    /** How light (0 to 1) the card is behind the words, from a grid of its pixels. */
    private fun lightBehind(b: Bitmap, left: Float, top: Float, width: Float, height: Float): Double {
        var sum = 0.0
        for (i in 0 until 16) for (j in 0 until 16) {
            val x = (left + width * (i + 0.5f) / 16).toInt().coerceIn(0, b.width - 1)
            val y = (top + height * (j + 0.5f) / 16).toInt().coerceIn(0, b.height - 1)
            sum += luminance(b.getPixel(x, y))
        }
        return sum / 256
    }

    private var grainTile: Bitmap? = null
    @Synchronized private fun grainTile(): Bitmap = grainTile ?: run {
        val n = 256
        val r = java.util.Random(11)
        val px = IntArray(n * n) { val v = (128 + r.nextGaussian() * 52).roundToInt().coerceIn(0, 255); (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
        Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).also { grainTile = it }
    }

    /** Film grain: gray noise laid over the card so it shows on light and dark alike, the same size whatever the card's size. */
    internal fun drawGrain(canvas: Canvas, w: Int, h: Int, amount: Float) {
        val shader = android.graphics.BitmapShader(grainTile(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        val k = max(0.6f, min(w, h) / 1080f * 1.5f)
        shader.setLocalMatrix(Matrix().apply { setScale(k, k) })
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG).apply {
            this.shader = shader
            alpha = (amount.coerceIn(0f, 1f) * 150).roundToInt()
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.OVERLAY)
        })
    }

    /** The color change for a picture's toning, part of the way ([amount]) from no change. */
    private fun toning(look: PhotoLook, amount: Float): android.graphics.ColorMatrix? {
        val target = when (look) {
            PhotoLook.NONE -> return null
            PhotoLook.WARM -> floatArrayOf(1.1f, 0.06f, 0f, 0f, 6f, 0.02f, 1.02f, 0f, 0f, 2f, 0f, 0f, 0.82f, 0f, -4f, 0f, 0f, 0f, 1f, 0f)
            PhotoLook.COOL -> floatArrayOf(0.88f, 0f, 0f, 0f, -4f, 0f, 1f, 0.03f, 0f, 0f, 0f, 0.05f, 1.12f, 0f, 8f, 0f, 0f, 0f, 1f, 0f)
            // Softer contrast, lifted blacks, some color taken out, and a little warmth.
            PhotoLook.FADED -> floatArrayOf(0.66f, 0.15f, 0.04f, 0f, 38f, 0.1f, 0.69f, 0.05f, 0f, 33f, 0.09f, 0.14f, 0.55f, 0f, 36f, 0f, 0f, 0f, 1f, 0f)
            PhotoLook.MONO -> floatArrayOf(0.3f, 0.59f, 0.11f, 0f, 0f, 0.3f, 0.59f, 0.11f, 0f, 0f, 0.3f, 0.59f, 0.11f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        }
        val same = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        val a = amount.coerceIn(0f, 1f)
        return android.graphics.ColorMatrix(FloatArray(20) { same[it] + (target[it] - same[it]) * a })
    }

    /** The part of a [srcW] by [srcH] picture that shows on a [w] by [h] card: left, top, width, height. */
    fun crop(srcW: Int, srcH: Int, w: Int, h: Int, look: CardLook): IntArray {
        val cover = max(w.toFloat() / srcW, h.toFloat() / srcH) * look.picZoom.coerceIn(1f, 5f)
        val cw = (w / cover).roundToInt().coerceIn(1, srcW)
        val ch = (h / cover).roundToInt().coerceIn(1, srcH)
        return intArrayOf(((srcW - cw) * look.picX.coerceIn(0f, 1f)).roundToInt(), ((srcH - ch) * look.picY.coerceIn(0f, 1f)).roundToInt(), cw, ch)
    }

    /**
     * Up to five colors that stand for a picture, most of it first, then a pale and a deep version
     * of its main color to use for words.
     */
    fun paletteOf(b: Bitmap): List<Int> {
        val n = 40
        val small = Bitmap.createScaledBitmap(b, n, n, true)
        val px = IntArray(n * n).also { small.getPixels(it, 0, n, 0, 0, n, n) }
        // Pixels gathered into 4 levels each of red, green and blue; each group gives its average.
        val groups = px.groupBy { ((it shr 22) and 3 shl 4) or (((it shr 14) and 3) shl 2) or ((it shr 6) and 3) }
        fun average(list: List<Int>): Int {
            fun ch(s: Int) = list.sumOf { (it shr s) and 0xFF } / list.size
            return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
        fun strength(c: Int): Float { val hsv = FloatArray(3); android.graphics.Color.colorToHSV(c, hsv); return hsv[1] * hsv[2] }
        fun far(a: Int, b: Int): Boolean {
            fun d(s: Int) = kotlin.math.abs(((a shr s) and 0xFF) - ((b shr s) and 0xFF))
            return d(16) + d(8) + d(0) > 84
        }
        // Common colors first, with lively ones counting for more than grays.
        val ranked = groups.values.filter { it.size >= 6 }.map { average(it) to it.size }
            .sortedByDescending { (c, size) -> size * (0.35f + strength(c)) }.map { it.first }
        val picked = mutableListOf<Int>()
        for (c in ranked) { if (picked.size >= 5) break; if (picked.all { far(it, c) }) picked += c }
        val main = picked.maxByOrNull { strength(it) } ?: return emptyList()
        return (picked + listOf(Oklab.blend(main, 0xFFFFFFFF.toInt(), 0.84f), Oklab.blend(main, 0xFF000000.toInt(), 0.72f))).distinct()
    }

    private fun contrastOf(a: Double, b: Double) = (max(a, b) + 0.05) / (min(a, b) + 0.05)

    /**
     * Cards are sent and saved as JPEG at this quality: hard to tell apart at card size, and a
     * picture background comes out several times smaller than the PNG used before 2.26.
     */
    private const val JPEG_QUALITY = 88
    fun encode(bitmap: Bitmap, out: java.io.OutputStream): Boolean = bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)

    /** Paints the background and returns how light it is (0 = black, 1 = white), for picking the text color. */
    private fun drawBackground(canvas: Canvas, w: Int, h: Int, kind: CardStyle, look: CardLook, accent: Int, photo: Bitmap?, inset: Float): Double {
        when (kind) {
            CardStyle.PAPER, CardStyle.MINIMAL -> { canvas.drawColor(PAPER); return luminance(PAPER) }
            CardStyle.NIGHT, CardStyle.ART -> { canvas.drawColor(NIGHT); return luminance(NIGHT) } // Art with its picture is drawn as PHOTO
            CardStyle.ACCENT -> { canvas.drawColor(accent); return luminance(accent) }
            CardStyle.COLOR -> { canvas.drawColor(look.color1); return luminance(look.color1) }
            CardStyle.GRADIENT -> {
                val (a, b) = look.color1 to look.color2
                val shader = when (look.direction) {
                    GradientDir.DOWN -> LinearGradient(0f, 0f, 0f, h.toFloat(), a, b, Shader.TileMode.CLAMP)
                    GradientDir.ACROSS -> LinearGradient(0f, 0f, w.toFloat(), 0f, a, b, Shader.TileMode.CLAMP)
                    GradientDir.DIAGONAL -> LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), a, b, Shader.TileMode.CLAMP)
                    GradientDir.GLOW -> RadialGradient(w / 2f, h / 2f, hypot(w / 2f, h / 2f), a, b, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { this.shader = shader; isDither = true })
                return (luminance(a) + luminance(b)) / 2
            }
            // (For scenes and pictures the caller measures the light behind the words itself.)
            CardStyle.FAITH -> {
                FaithScenes.draw(canvas, w, h, look.scene, if (look.sceneColor == 0) accent else look.sceneColor, look.seed, inset)
                canvas.drawColor((look.sceneDarken.coerceIn(0f, 0.85f) * 255).roundToInt() shl 24)
                return 0.5
            }
            CardStyle.PHOTO -> {
                val src = photo!!
                // Fill the card (cropping the picture's edges), placed, zoomed, toned and blurred as set.
                val (cx, cy, cw, ch) = crop(src.width, src.height, w, h, look).toList()
                var img = Bitmap.createBitmap(src, cx, cy, cw, ch)
                img = Bitmap.createScaledBitmap(img, w, h, true)
                if (look.blur > 0.01f) img = blur(img, look.blur)
                canvas.drawBitmap(img, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply {
                    toning(look.photoLook, look.photoLookAmount)?.let { colorFilter = android.graphics.ColorMatrixColorFilter(it) }
                })
                canvas.drawColor((look.darken.coerceIn(0f, 0.85f) * 255).roundToInt() shl 24)
                return 0.5
            }
        }
    }

    /**
     * A smooth blur, close to a Gaussian. The picture is shrunk only as far as keeps the blur several
     * pixels wide, blurred there with three box passes, then stretched back. Shrinking it further
     * (as before 2.22) left the stretched pixels showing as blocks.
     */
    private fun blur(img: Bitmap, amount: Float): Bitmap {
        val radius = amount.coerceIn(0f, 1f) * img.width * 0.07f // in full-size pixels; 76 at 1080 wide
        if (radius < 0.5f) return img
        val shrink = max(1f, radius / 5f)
        val sw = max(2, (img.width / shrink).roundToInt())
        val sh = max(2, (img.height / shrink).roundToInt())
        val small = Bitmap.createScaledBitmap(img, sw, sh, true)
        val px = IntArray(sw * sh)
        small.getPixels(px, 0, sw, 0, 0, sw, sh)
        val r = max(1, (radius / shrink / 1.7f).roundToInt())
        val tmp = IntArray(px.size)
        repeat(3) {
            boxPass(px, tmp, sw, sh, r, horizontal = true)
            boxPass(tmp, px, sw, sh, r, horizontal = false)
        }
        val out = Bitmap.createBitmap(px, sw, sh, Bitmap.Config.ARGB_8888)
        return Bitmap.createScaledBitmap(out, img.width, img.height, true)
    }

    /** One running-average pass of half-width [r] along rows or columns, edges held at the end pixel. */
    private fun boxPass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        val div = 2 * r + 1
        for (line in 0 until lines) {
            fun at(i: Int): Int { val k = i.coerceIn(0, len - 1); return if (horizontal) src[line * w + k] else src[k * w + line] }
            var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) { val c = at(i); sr += (c shr 16) and 0xFF; sg += (c shr 8) and 0xFF; sb += c and 0xFF }
            for (i in 0 until len) {
                val o = if (horizontal) line * w + i else i * w + line
                dst[o] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val add = at(i + r + 1); val sub = at(i - r)
                sr += ((add shr 16) and 0xFF) - ((sub shr 16) and 0xFF)
                sg += ((add shr 8) and 0xFF) - ((sub shr 8) and 0xFF)
                sb += (add and 0xFF) - (sub and 0xFF)
            }
        }
    }

    private fun staticLayout(text: CharSequence, paint: TextPaint, width: Int, spacing: Float, align: Layout.Alignment): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(align)
            .setLineSpacing(0f, spacing)
            .setIncludePad(false)
            .build()

    /** The accent, moved toward black or white just enough to show on [bg] (pale or very dark accents). */
    private fun visibleOn(accent: Int, bg: Int): Int {
        var c = accent
        val toward = if (luminance(bg) > 0.5) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        var step = 0
        while (contrast(c, bg) < 2.2 && step < 10) { c = mix(c, toward, 0.15f); step++ }
        return c
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int) = (((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t).roundToInt()
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun withAlpha(c: Int, a: Float) = ((a * 255).roundToInt() shl 24) or (c and 0xFFFFFF)

    fun luminance(c: Int): Double {
        fun lin(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }
        return 0.2126 * lin((c shr 16) and 0xFF) + 0.7152 * lin((c shr 8) and 0xFF) + 0.0722 * lin(c and 0xFF)
    }

    private fun contrast(a: Int, b: Int): Double {
        val l1 = luminance(a); val l2 = luminance(b)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    // ------------------------------------------------------------------
    // Sharing and saving
    // ------------------------------------------------------------------

    /** Writes the cards to cache/shared/ and opens the share sheet (several cards of a split passage go together, in order). */
    fun share(context: Context, bitmaps: List<Bitmap>) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // only the latest card is kept
        val uris = ArrayList<Uri>()
        val stamp = System.currentTimeMillis()
        bitmaps.forEachIndexed { i, bitmap ->
            val file = File(dir, if (bitmaps.size == 1) "verse-$stamp.jpg" else "verse-$stamp-${i + 1}.jpg")
            file.outputStream().use { encode(bitmap, it) }
            uris += FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
        val send = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/jpeg"
            if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris[0]) else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    /**
     * Saves the card to Pictures/Verse Saver. Android 10+ needs no permission; on 8-9 the caller must
     * hold WRITE_EXTERNAL_STORAGE. Returns true when saved.
     */
    private var saved = 0
    fun saveToPhotos(context: Context, bitmap: Bitmap): Boolean {
        val name = "Verse-${System.currentTimeMillis()}-${saved++ % 100}.jpg"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Verse Saver")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri: Uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
                resolver.openOutputStream(uri)?.use { encode(bitmap, it) } ?: return false
                values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Verse Saver").apply { mkdirs() }
                val file = File(dir, name)
                file.outputStream().use { encode(bitmap, it) }
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/jpeg"), null)
                true
            }
        } catch (e: Exception) {
            false
        }
    }
}
