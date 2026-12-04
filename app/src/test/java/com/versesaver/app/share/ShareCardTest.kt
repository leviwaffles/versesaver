package com.versesaver.app.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.versesaver.app.data.SettingsRepository.SharePrefs
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws real cards off-screen. With -Dcards.out=<folder> the drawings are written there to look at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ShareCardTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val verse = ShareVerse("Psalm 46:10", "Be still, and know that I am God: I will be exalted among the heathen, I will be exalted in the earth.", "KJV")
    private val accent = 0xFF6B7A8F.toInt()

    /** A busy stand-in picture: a gradient with scattered marks. */
    private fun picture(): Bitmap = Bitmap.createBitmap(1400, 1800, Bitmap.Config.ARGB_8888).also { b ->
        val k = Canvas(b)
        k.drawRect(0f, 0f, 1400f, 1800f, Paint().apply { shader = LinearGradient(0f, 0f, 1400f, 1800f, 0xFFD9B27C.toInt(), 0xFF3B4A5F.toInt(), Shader.TileMode.CLAMP) })
        val r = java.util.Random(4)
        repeat(900) {
            k.drawCircle(r.nextFloat() * 1400, r.nextFloat() * 1800, 4 + r.nextFloat() * 40, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(120, r.nextInt(255), r.nextInt(255), r.nextInt(255))
            })
        }
    }

    private fun card(style: CardStyle, size: CardSize, look: CardLook, pic: Bitmap? = null, box: FloatArray? = null) =
        VerseImage.render(c, verse, style, size, true, false, accent, look = look, photo = pic, art = pic, boxOut = box)

    private fun keep(name: String, b: Bitmap): Bitmap {
        System.getProperty("cards.out")?.let { d ->
            File(d).mkdirs()
            val small = Bitmap.createScaledBitmap(b, 360, 360 * b.height / b.width, true)
            File(d, "$name.png").outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return b
    }

    private fun light(b: Bitmap, x: Int, y: Int) = VerseImage.luminance(b.getPixel(x, y))

    @Test fun vignetteDarkensCornersNotMiddle() {
        val plain = card(CardStyle.COLOR, CardSize.SQUARE, CardLook(color1 = 0xFFE9DFC9.toInt()))
        val v = keep("vignette_color", card(CardStyle.COLOR, CardSize.SQUARE, CardLook(color1 = 0xFFE9DFC9.toInt(), vignette = 1f)))
        assertTrue(light(v, 3, 3) < light(plain, 3, 3) * 0.2)
        assertEquals(light(plain, 540, 100), light(v, 540, 100), 0.5)
        assertEquals(plain.getPixel(540, 420) ushr 24, v.getPixel(540, 420) ushr 24)
        for (s in CardSize.entries) {
            val k = card(CardStyle.PAPER, s, CardLook(vignette = 1f))
            val corners = listOf(light(k, 2, 2), light(k, k.width - 3, 2), light(k, 2, k.height - 3), light(k, k.width - 3, k.height - 3))
            assertTrue("$s $corners", corners.all { it < 0.1 } && corners.max() - corners.min() < 0.02)
        }
    }

    @Test fun jpegIsMuchSmallerAndLooksTheSame() {
        val b = card(CardStyle.PHOTO, CardSize.STORY, CardLook(darken = 0.2f), picture())
        val jpg = ByteArrayOutputStream().also { VerseImage.encode(b, it) }.toByteArray()
        val png = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        println("CARD SIZES photo story: png ${png.size / 1000} KB, jpeg ${jpg.size / 1000} KB")
        for ((n, st) in listOf("paper" to CardStyle.PAPER, "faith" to CardStyle.FAITH)) {
            val k = card(st, CardSize.STORY, CardLook())
            println("CARD SIZES $n story: png ${ByteArrayOutputStream().also { k.compress(Bitmap.CompressFormat.PNG, 100, it) }.size() / 1000} KB, jpeg ${ByteArrayOutputStream().also { VerseImage.encode(k, it) }.size() / 1000} KB")
        }
        val back = BitmapFactory.decodeByteArray(jpg, 0, jpg.size)
        assertEquals(b.width, back.width); assertEquals(b.height, back.height)
        assertTrue(jpg.size < png.size)
        var diff = 0L
        var n = 0
        for (x in 0 until b.width step 9) for (y in 0 until b.height step 9) {
            val p = b.getPixel(x, y); val q = back.getPixel(x, y)
            diff += kotlin.math.abs(Color.red(p) - Color.red(q)) + kotlin.math.abs(Color.green(p) - Color.green(q)) + kotlin.math.abs(Color.blue(p) - Color.blue(q))
            n += 3
        }
        assertTrue("mean difference ${diff.toDouble() / n}", diff.toDouble() / n < 4)
    }

    @Test fun lookSurvivesSaving() {
        val l = CardLook(vignette = 0.35f, glow = TextGlow.STRONG, shadow = 2, inkLevel = 3, free = true, boxX = 0.4f, boxW = 0.5f,
            spiral = GoldenSpiral.Mode.BOTH, spiralOnCard = true, snap = false, artCredit = "A “quoted” title")
        assertEquals(l, CardLook.fromJson(l.toJson()))
    }

    @Test fun drawEverything() {
        val pic = picture()
        for (s in CardSize.entries) {
            keep("photo_${s.name}", card(CardStyle.PHOTO, s, CardLook(darken = 0.1f, vignette = 0.6f), pic))
            keep("paper_${s.name}", card(CardStyle.PAPER, s, CardLook()))
            for (i in FaithScenes.names.indices) keep("faith${i}_${s.name}", card(CardStyle.FAITH, s, CardLook(scene = i)))
        }
        for (g in TextGlow.entries) keep("glow_${g.name}", card(CardStyle.PHOTO, CardSize.PORTRAIT, CardLook(darken = 0f, glow = g), pic))
        for (i in 0..3) keep("shadow_$i", card(CardStyle.PHOTO, CardSize.PORTRAIT, CardLook(darken = 0f, shadow = i), pic))
        for (i in 0..4) keep("ink_$i", card(CardStyle.COLOR, CardSize.PORTRAIT, CardLook(color1 = 0xFF9CAF88.toInt(), inkLevel = i)))
        for (m in GoldenSpiral.Mode.entries) for (s in CardSize.entries) keep("spiral_${m.name}_${s.name}", card(CardStyle.PAPER, s, CardLook(spiral = m, spiralOnCard = true)))
        keep("custom", card(CardStyle.PAPER, CardSize.STORY, CardLook(free = true, boxX = 0.618f, boxY = 0.3f, boxW = 0.5f, boxH = 0.3f)))
        keep("custom_tiny", card(CardStyle.PAPER, CardSize.STORY, CardLook(free = true, boxX = 0.5f, boxY = 0.5f, boxW = 0.25f, boxH = 0.08f)))
        keep("art", VerseImage.render(c, verse, CardStyle.ART, CardSize.STORY, true, true, accent, look = CardLook(artCredit = "Madonna and Child (The Lehman Madonna), Andrea della Robbia, ca. 1470–75 · The Met"), art = pic))
    }

    @Test fun customBoxHoldsTheWords() {
        for (s in CardSize.entries) {
            val box = FloatArray(5)
            card(CardStyle.PAPER, s, CardLook(free = true, boxX = 0.5f, boxY = 0.5f, boxW = 0.7f, boxH = 0.4f), box = box)
            assertTrue("$s ${box.toList()}", box[1] >= 0.29f && box[3] <= 0.71f)
            assertEquals(0.15f, box[0], 0.01f); assertEquals(0.85f, box[2], 0.01f)
        }
    }

    @Test fun setupsKeepTheirOwnPicture() {
        ShareSetups.all(c).forEach { ShareSetups.delete(c, it.id) }
        val red = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val blue = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        VerseImage.saveArt(c, red)
        val prefs = SharePrefs("ART", "STORY", false, true, CardLook(vignette = 0.4f, free = true, boxX = 0.3f).toJson())
        val saved = ShareSetups.save(c, " Easter ", prefs, accent, red)!!
        VerseImage.saveArt(c, blue) // another artwork is picked afterwards
        val listed = ShareSetups.all(c).single()
        assertEquals("Easter", listed.name); assertEquals(prefs, listed.prefs); assertNotNull(ShareSetups.thumbnail(c, saved.id))
        assertTrue(ShareSetups.restorePicture(c, listed))
        val back = VerseImage.loadArt(c)!!.getPixel(20, 20)
        assertTrue(Color.red(back) > 200 && Color.blue(back) < 60)
        // Replacing keeps its place and name; renaming and deleting work; nothing is left behind.
        ShareSetups.save(c, listed.name, prefs.copy(style = "PAPER"), accent, blue, replaceId = saved.id)
        assertEquals("PAPER", ShareSetups.all(c).single().prefs.style)
        assertTrue(ShareSetups.rename(c, saved.id, "New name")); assertEquals("New name", ShareSetups.all(c).single().name)
        ShareSetups.delete(c, saved.id)
        assertTrue(ShareSetups.all(c).isEmpty())
        assertEquals(listOf("setups.json"), File(c.filesDir, "share_setups").list()!!.toList())
    }

    @Test fun setupsFixTheAccentAndSurviveDamage() {
        assertEquals("COLOR", ShareSetups.pinned(SharePrefs(style = "ACCENT"), accent).style)
        assertEquals(accent, CardLook.fromJson(ShareSetups.pinned(SharePrefs(style = "ACCENT"), accent).look).color1)
        assertEquals(accent, CardLook.fromJson(ShareSetups.pinned(SharePrefs(style = "FAITH", look = CardLook().toJson()), accent).look).sceneColor)
        val art = SharePrefs("ART", look = CardLook().toJson())
        assertFalse(ShareSetups.restorePicture(c, ShareSetup("missing", "x", art)))
        assertTrue(ShareSetups.restorePicture(c, ShareSetup("missing", "x", SharePrefs("PAPER"))))
    }
}
