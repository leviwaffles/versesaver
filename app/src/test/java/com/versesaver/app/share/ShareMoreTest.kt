package com.versesaver.app.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.versesaver.app.data.ArtSuggest
import com.versesaver.app.data.SettingsRepository.SharePrefs
import java.io.File
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Scenes, lettering, picture placing and toning, split passages, history and backups of setups. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ShareMoreTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val verse = ShareVerse("Psalm 46:10", "Be still, and know that I am God: I will be exalted among the heathen, I will be exalted in the earth.", "KJV")
    private val accent = 0xFF2F3048.toInt()
    private val long = "The LORD is my shepherd; I shall not want. He maketh me to lie down in green pastures: he leadeth me beside the still waters. " +
        "He restoreth my soul: he leadeth me in the paths of righteousness for his name’s sake. Yea, though I walk through the valley of the shadow of death, " +
        "I will fear no evil: for thou art with me; thy rod and thy staff they comfort me."

    /** A sky over a dark field, with a red post at the far right. */
    private fun picture(): Bitmap = Bitmap.createBitmap(1800, 1200, Bitmap.Config.ARGB_8888).also { b ->
        val k = Canvas(b)
        k.drawRect(0f, 0f, 1800f, 700f, Paint().apply { shader = LinearGradient(0f, 0f, 0f, 700f, 0xFF8FB4D9.toInt(), 0xFFF2E3C2.toInt(), Shader.TileMode.CLAMP) })
        k.drawRect(0f, 700f, 1800f, 1200f, Paint().apply { color = 0xFF2E4A2B.toInt() })
        k.drawRect(1640f, 300f, 1720f, 1100f, Paint().apply { color = 0xFFC0302A.toInt() })
    }

    private fun card(style: CardStyle, size: CardSize, look: CardLook, pic: Bitmap? = null, v: ShareVerse = verse, marks: Set<Int> = emptySet(), box: FloatArray? = null) =
        VerseImage.render(c, v, style, size, true, false, accent, look = look, photo = pic, art = pic, marks = marks, boxOut = box)

    private fun keep(name: String, b: Bitmap): Bitmap {
        System.getProperty("cards.out")?.let { d ->
            File(d).mkdirs()
            val small = Bitmap.createScaledBitmap(b, 360, 360 * b.height / b.width, true)
            File(d, "$name.png").outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return b
    }

    @Test fun drawScenes() {
        for (i in FaithScenes.names.indices) for (s in CardSize.entries) keep("s%02d_%s".format(i, s.name), card(CardStyle.FAITH, s, CardLook(scene = i)))
        keep("t_aura_blue", card(CardStyle.FAITH, CardSize.PORTRAIT, CardLook(scene = 8, sceneColor = 0xFF4F9A94.toInt())))
        keep("t_grain_light", card(CardStyle.FAITH, CardSize.PORTRAIT, CardLook(scene = 9, sceneColor = 0xFFE9DFC9.toInt())))
    }

    @Test fun drawLettering() {
        for (f in CardFont.entries) keep("f_${f.name}", card(CardStyle.PAPER, CardSize.PORTRAIT, CardLook(font = f)))
        keep("g_drop", card(CardStyle.PAPER, CardSize.PORTRAIT, CardLook(initial = true, align = TextAlign.LEFT, detailColor = 0xFFC0612B.toInt())))
        keep("g_raised", card(CardStyle.PAPER, CardSize.PORTRAIT, CardLook(initial = true, font = CardFont.GARAMOND)))
        keep("g_drop_black", card(CardStyle.COLOR, CardSize.PORTRAIT, CardLook(initial = true, align = TextAlign.LEFT, font = CardFont.BLACKLETTER, color1 = 0xFF1F2A44.toInt())))
        for (m in MarkStyle.entries) keep("h_${m.name}", card(CardStyle.PAPER, CardSize.PORTRAIT, CardLook(markStyle = m), marks = setOf(0, 1, 7, 8)))
        keep("h_night", card(CardStyle.NIGHT, CardSize.PORTRAIT, CardLook(markStyle = MarkStyle.MARKER), marks = setOf(0, 1, 3)))
        keep("h_drop", card(CardStyle.PAPER, CardSize.PORTRAIT, CardLook(markStyle = MarkStyle.UNDERLINE, initial = true, align = TextAlign.LEFT, glow = TextGlow.SOFT), marks = setOf(0, 1, 3, 4)))
        for (l in PhotoLook.entries) keep("p_${l.name}", card(CardStyle.PHOTO, CardSize.SQUARE, CardLook(darken = 0f, photoLook = l), picture()))
        keep("p_zoom", card(CardStyle.PHOTO, CardSize.SQUARE, CardLook(darken = 0f, picX = 1f, picZoom = 1.6f), picture()))
        keep("p_grain", card(CardStyle.PHOTO, CardSize.SQUARE, CardLook(darken = 0f, grain = 0.6f), picture()))
        val parts = SplitVerse.split(long, 3)
        parts.forEachIndexed { i, t ->
            keep("k_$i", VerseImage.render(c, ShareVerse("Psalm 23:1-4", t, "KJV"), CardStyle.PAPER, CardSize.SQUARE, true, false, accent, fitWith = parts, page = "${i + 1}/3"))
        }
        for ((i, wh) in listOf(720 to 360, 400 to 400, 900 to 500, 300 to 700).withIndex()) keep("w_$i", VerseImage.render(c, ShareVerse("Psalm 23:1-4", long, "KJV"), CardStyle.PAPER, CardSize.SQUARE, true, false, accent, exact = wh))
    }

    @Test fun picturesCanBeMovedAndZoomed() {
        val p = picture()
        fun red(look: CardLook): Int { val b = card(CardStyle.PHOTO, CardSize.SQUARE, look, p); return (0 until b.width step 4).count { x -> val q = b.getPixel(x, 900); Color.red(q) > 150 && Color.green(q) < 90 } }
        assertEquals(0, red(CardLook(darken = 0f)))                  // centered: the post at the far right is cut off
        assertTrue(red(CardLook(darken = 0f, picX = 1f)) > 5)        // moved all the way: it shows
        assertTrue(red(CardLook(darken = 0f, picX = 1f, picZoom = 2f)) > red(CardLook(darken = 0f, picX = 1f)))
        for (z in listOf(1f, 2f, 5f)) for (x in listOf(0f, 0.5f, 1f)) {
            val k = VerseImage.crop(1800, 1200, 1080, 1920, CardLook(picX = x, picY = x, picZoom = z))
            assertTrue(k[0] >= 0 && k[1] >= 0 && k[0] + k[2] <= 1800 && k[1] + k[3] <= 1200)
        }
    }

    @Test fun autoInkReadsTheLightBehindTheWords() {
        // Pale sky above, dark field below: dark words on top, light words at the bottom.
        val top = FloatArray(6); val bottom = FloatArray(6)
        card(CardStyle.PHOTO, CardSize.SQUARE, CardLook(darken = 0f, free = true, boxY = 0.25f, boxH = 0.35f), picture(), box = top)
        card(CardStyle.PHOTO, CardSize.SQUARE, CardLook(darken = 0f, free = true, boxY = 0.82f, boxH = 0.3f), picture(), box = bottom)
        assertEquals(4f, top[4]); assertEquals(0f, bottom[4])
        assertTrue(top[5] > 4.5f && bottom[5] > 4.5f)
    }

    @Test fun paletteFindsTheColors() {
        val colors = VerseImage.paletteOf(picture())
        assertTrue(colors.size in 3..7)
        assertTrue(colors.any { Color.green(it) > Color.red(it) && Color.green(it) < 100 }) // the field
    }

    @Test fun splittingKeepsEveryWordInOrder() {
        for (n in 1..10) {
            val parts = SplitVerse.split(long, n)
            assertEquals(n, parts.size); assertTrue(parts.all { it.isNotBlank() })
            assertEquals(VerseImage.tidy(long), parts.joinToString(" "))
        }
        assertTrue(SplitVerse.split(long, 2)[0].endsWith("."))
        assertEquals(listOf("one", "two"), SplitVerse.split("one two", 5))
        assertEquals(1, SplitVerse.most("Jesus wept."))
    }

    @Test fun widgetNeverGrows() {
        for (wh in listOf(720 to 360, 300 to 300, 300 to 900)) {
            val b = VerseImage.render(c, ShareVerse("Psalm 23:1-4", long, "KJV"), CardStyle.PAPER, CardSize.SQUARE, true, false, accent, exact = wh)
            assertEquals(wh, b.width to b.height)
        }
    }

    @Test fun setupsSurviveABackup() {
        ShareSetups.all(c).forEach { ShareSetups.delete(c, it.id) }
        VerseImage.saveArt(c, Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) })
        val prefs = SharePrefs("ART", "STORY", false, true, CardLook(grain = 0.4f, font = CardFont.SCRIPT).toJson())
        val s = ShareSetups.save(c, "Easter", prefs, accent, picture())!!
        val text = ShareSetups.export(c).toString()
        ShareSetups.delete(c, s.id)
        ShareSetups.restore(c, JSONArray(text), replace = false)
        ShareSetups.restore(c, JSONArray(text), replace = false) // merging twice adds nothing
        val back = ShareSetups.all(c).single()
        assertEquals("Easter", back.name); assertEquals(prefs, back.prefs)
        assertNotNull(ShareSetups.loadPicture(c, back.id)); assertNotNull(ShareSetups.thumbnail(c, back.id))
        ShareSetups.restore(c, JSONArray(), replace = true)
        assertTrue(ShareSetups.all(c).isEmpty())
    }

    @Test fun historyKeepsOneOfEachAndSharesPictures() {
        ShareHistory.clear(c)
        VerseImage.saveArt(c, picture())
        val prefs = SharePrefs("ART", "SQUARE", look = CardLook().toJson())
        repeat(2) { ShareHistory.add(c, verse, prefs, accent, setOf(1, 2), 1, picture()) }
        ShareHistory.add(c, verse, prefs.copy(size = "STORY"), accent, emptySet(), 3, picture())
        val all = ShareHistory.all(c)
        assertEquals(2, all.size); assertEquals("STORY", all[0].prefs.size); assertEquals(setOf(1, 2), all[1].marks); assertEquals(3, all[0].parts)
        assertEquals(all[0].picture, all[1].picture) // one copy for both
        VerseImage.saveArt(c, Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888))
        assertTrue(ShareHistory.restorePicture(c, all[0]))
        assertEquals(1800, VerseImage.loadArt(c)!!.width)
        assertTrue(ShareHistory.delete(c, all[0].id))
        assertEquals(setOf("history.json", all[1].picture, all[1].id + "_small.jpg"), File(c.filesDir, "share_history").list()!!.toSet())
        repeat(ShareHistory.KEEP + 5) { ShareHistory.add(c, verse.copy(reference = "Psalm $it"), SharePrefs("PAPER"), accent, emptySet(), 1, null) }
        assertEquals(ShareHistory.KEEP, ShareHistory.all(c).size)
    }

    @Test fun lookSurvivesSaving() {
        val l = CardLook(grain = 0.3f, picX = 0.2f, picY = 0.9f, picZoom = 2.5f, photoLook = PhotoLook.FADED, photoLookAmount = 0.6f, font = CardFont.CAPITALS,
            initial = true, textColor = 0xFF123456.toInt(), detailColor = 0xFF654321.toInt(), markStyle = MarkStyle.MARKER, vignette = 0.2f)
        assertEquals(l, CardLook.fromJson(l.toJson()))
        assertEquals(CardFont.PLEX, CardLook.fromJson("{\"font\":\"GONE\"}").font)
    }

    @Test fun suggestionsFitTheVerse() {
        assertEquals("Good Shepherd", ArtSuggest.subjects("Psalm 23:1", "The LORD is my shepherd; I shall not want.", true).first())
        assertEquals("Annunciation", ArtSuggest.subjects("Luke 1:30", "And the angel said unto her, Fear not, Mary", true).first())
        assertTrue("Good Samaritan" in ArtSuggest.subjects("Luke 10:33", "But a certain Samaritan, as he journeyed, came where he was", true))
        assertTrue(ArtSuggest.subjects("Psalm 121:1", "I will lift up mine eyes unto the hills", true).none { it.contains("landscape") })
        assertTrue("mountain landscape" in ArtSuggest.subjects("Psalm 121:1", "I will lift up mine eyes unto the hills", false))
        assertEquals("Christ storm Sea of Galilee", ArtSuggest.subjects("Mark 4:39", "And he arose, and rebuked the wind", true).first())
        assertTrue(ArtSuggest.subjects("not a verse", "nothing here", true).isEmpty())
    }
}
