package com.versesaver.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.versesaver.app.data.OfflineBible
import com.versesaver.app.share.ShareVerse
import com.versesaver.app.ui.components.ShareVerseSheet
import com.versesaver.app.ui.components.SoftCard
import com.versesaver.app.ui.screens.BibleScreen
import com.versesaver.app.ui.screens.ReviewSummary
import com.versesaver.app.ui.screens.SearchScreen
import com.versesaver.app.ui.theme.DefaultAccent
import com.versesaver.app.ui.theme.VerseSaverTheme
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertTrue
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowDialog

/** Opens screens off-screen, to see that they draw. With -Pcards=<folder> the drawings are written there. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w400dp-h860dp-xhdpi")
class ScreensTest {
    private var shown: ComponentActivity? = null
    @org.junit.After fun close() { shown?.finish(); settle(10) }

    private fun settle(times: Int = 40) = repeat(times) { shadowOf(Looper.getMainLooper()).idleFor(50, TimeUnit.MILLISECONDS); Thread.sleep(25) }

    private fun shoot(name: String, v: View): Bitmap {
        val b = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        System.getProperty("cards.out")?.let { d -> File(d).mkdirs(); File(d, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return b
    }

    /** A drawing with something on it: more than a few colors. */
    private fun busy(b: Bitmap): Boolean {
        val seen = HashSet<Int>()
        for (x in 0 until b.width step 7) for (y in 0 until b.height step 7) { seen += b.getPixel(x, y); if (seen.size > 12) return true }
        return false
    }

    private fun show(name: String, dialog: Boolean = false, wait: Int = 40, content: @Composable () -> Unit) {
        OfflineBible.init(RuntimeEnvironment.getApplication())
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        a.setContent { VerseSaverTheme(DefaultAccent, null, false) { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        settle(wait)
        val v = if (dialog) ShadowDialog.getLatestDialog()!!.window!!.decorView else a.window.decorView
        assertTrue("$name is empty (${v.width}x${v.height})", busy(shoot(name, v)))
        shown = a
    }

    private val verse = ShareVerse("Psalm 23:1-3", "The LORD is my shepherd; I shall not want. He maketh me to lie down in green pastures: he leadeth me beside the still waters. He restoreth my soul.", "KJV")

    @Test fun review() = show("u_review", wait = 20) { Box(Modifier.padding(20.dp)) { SoftCard { ReviewSummary(9, listOf(1 to "grace", 4 to "the righteousness of God", 7 to "faith"), {}, {}, {}, {}) } } }
    @Test fun reviewAllRight() = show("u_review_all", wait = 20) { Box(Modifier.padding(20.dp)) { SoftCard { ReviewSummary(6, emptyList(), {}, {}, {}, {}) } } }
    @Test fun bible() = show("u_bible") { BibleScreen("Psalm 23:4", onBack = {}) }
    @Test fun search() = show("u_search") { SearchScreen({}, {}, { _, _, _ -> }, {}, {}) }
    @Test fun share() = show("u_share", dialog = true, wait = 60) { ShareVerseSheet(verse, onDismiss = {}) }
    private fun tap(v: View, x: Float, y: Float, hold: Boolean = false) {
        val t = android.os.SystemClock.uptimeMillis()
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x, y, 0))
        if (hold) settle(50)
        val u = android.os.SystemClock.uptimeMillis()
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, u, android.view.MotionEvent.ACTION_UP, x, y, 0))
        settle(14)
    }

    private fun drag(v: View, x0: Float, y0: Float, x1: Float, y1: Float) {
        val t = android.os.SystemClock.uptimeMillis()
        fun send(a: Int, x: Float, y: Float) = v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, android.os.SystemClock.uptimeMillis(), a, x, y, 0))
        send(android.view.MotionEvent.ACTION_DOWN, x0, y0)
        for (i in 1..12) { settle(1); send(android.view.MotionEvent.ACTION_MOVE, x0 + (x1 - x0) * i / 12, y0 + (y1 - y0) * i / 12) }
        send(android.view.MotionEvent.ACTION_UP, x1, y1)
        settle(10)
    }

    /** Taps through the share menu: every tool, then the words placed by hand and one side pulled. */
    @Test fun shareTools() {
        show("u_tools", dialog = true, wait = 60) { ShareVerseSheet(verse, onDismiss = {}) }
        val v = ShadowDialog.getLatestDialog()!!.window!!.decorView
        tap(v, 489f, 1155f); shoot("v_scenes", v)
        tap(v, 243f, 1650f); shoot("v_text", v)
        drag(v, 400f, 1520f, 400f, 1150f); shoot("v_text2", v)
        drag(v, 400f, 1520f, 400f, 1150f); shoot("v_text3", v)
        tap(v, 559f, 1650f); tap(v, 500f, 1380f); shoot("v_effects", v)
        drag(v, 400f, 1520f, 400f, 1200f); shoot("v_effects2", v)
        tap(v, 717f, 1650f); shoot("v_shape", v)
        tap(v, 400f, 560f, hold = true); shoot("v_place", v)
        val before = shoot("v_place", v)
        drag(v, 690f, 365f, 560f, 365f)
        val after = shoot("v_side", v)
        assertTrue("pulling a side changes the card", !before.sameAs(after))
    }

    @Test fun art() {
        org.junit.Assume.assumeTrue(System.getProperty("art.live") != null)
        show("v_art", dialog = true, wait = 400) { com.versesaver.app.ui.components.ArtSearchDialog(onPick = { _, _ -> }, onDismiss = {}, verse = verse) }
        val v = ShadowDialog.getLatestDialog()!!.window!!.decorView
        tap(v, 300f, 330f); settle(500)
        shoot("v_gallery", ShadowDialog.getLatestDialog()!!.window!!.decorView)
    }

    /** The update line shows, opens its notes, and stays away for good once closed. */
    @Test fun updateLine() {
        val c = RuntimeEnvironment.getApplication()
        com.versesaver.app.update.AppUpdater.init(c)
        val f = com.versesaver.app.update.AppUpdater::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val state = f.get(com.versesaver.app.update.AppUpdater) as kotlinx.coroutines.flow.MutableStateFlow<com.versesaver.app.update.UpdateState>
        val release = com.versesaver.app.update.Release(9999, "2.27", emptyList(), "", 1, "Automatic backups; search inside the Bible")
        state.value = com.versesaver.app.update.UpdateState.Available(release)
        try {
            show("x_update", wait = 20) { androidx.compose.foundation.layout.Column(Modifier.padding(20.dp)) { SoftCard { androidx.compose.material3.Text("Bible") }; com.versesaver.app.ui.components.UpdateLine() } }
            val v = shown!!.window.decorView
            tap(v, 120f, 190f); shoot("x_update_open", v)
            com.versesaver.app.update.AppUpdater.hide(); settle(10)
            shoot("x_update_hidden", v)
            assertTrue(com.versesaver.app.update.AppUpdater.hidden.value == 9999)
            assertTrue(c.getSharedPreferences("updates", 0).getInt("hidden", 0) == 9999)
            assertTrue("still there for Settings", state.value is com.versesaver.app.update.UpdateState.Available)
        } finally { state.value = com.versesaver.app.update.UpdateState.None }
    }

    /** Long-press the top bar, turn the ring past 45°, tap the coin, double-tap it, then leave it alone. */
    @Test fun spiralDial() {
        show("z_start", dialog = true, wait = 60) { ShareVerseSheet(verse, onDismiss = {}) }
        val v = ShadowDialog.getLatestDialog()!!.window!!.decorView
        tap(v, 320f, 60f, hold = true); settle(16)
        val open = shoot("z_open", v)
        // The dial's middle: centered, above the readout (21), the bottom padding (34) and the line (21), in xhdpi pixels.
        val cx = 400f
        val cy = v.height - (34 + 21 + 21) * 2f - 233f
        fun turn(from: Double, to: Double, lift: Boolean) {
            val t = android.os.SystemClock.uptimeMillis()
            fun send(a: Int, deg: Double) = v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, android.os.SystemClock.uptimeMillis(), a,
                (cx + 150 * Math.cos(Math.toRadians(deg))).toFloat(), (cy + 150 * Math.sin(Math.toRadians(deg))).toFloat(), 0))
            send(android.view.MotionEvent.ACTION_DOWN, from)
            for (i in 1..20) { send(android.view.MotionEvent.ACTION_MOVE, from + (to - from) * i / 20); settle(1) }
            shoot(if (lift) "z_turning" else "z_turning2", v)
            send(android.view.MotionEvent.ACTION_UP, to)
            settle(14)
        }
        turn(-90.0, -25.0, true) // 65° of finger: comes to rest at 90
        val turned = shoot("z_90", v)
        assertTrue("the spiral turned", !open.sameAs(turned))
        tap(v, cx, cy); settle(24)
        val flipped = shoot("z_inverted", v)
        assertTrue("the coin flipped it", !turned.sameAs(flipped))
        // Two quick taps.
        val t = android.os.SystemClock.uptimeMillis()
        repeat(2) {
            v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, android.os.SystemClock.uptimeMillis(), android.view.MotionEvent.ACTION_DOWN, cx, cy, 0)); settle(1)
            v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, android.os.SystemClock.uptimeMillis(), android.view.MotionEvent.ACTION_UP, cx, cy, 0)); settle(1)
        }
        settle(16); shoot("z_reflection", v)
        settle(140) // three seconds and more without a touch
        shoot("z_closed", v)
    }

    /** The dial in Layout, in the scrolling panel: turning it must turn the spiral, not scroll the panel. */
    @Test fun dialInLayout() {
        kotlinx.coroutines.runBlocking {
            com.versesaver.app.data.SettingsRepository(RuntimeEnvironment.getApplication()).setSharePrefs(
                com.versesaver.app.data.SettingsRepository.SharePrefs(look = com.versesaver.app.share.CardLook(spiral = com.versesaver.app.share.GoldenSpiral.Mode.UPRIGHT, guides = false).toJson()))
        }
        show("l_start", dialog = true, wait = 60) { ShareVerseSheet(verse, onDismiss = {}) }
        val v = ShadowDialog.getLatestDialog()!!.window!!.decorView
        tap(v, 401f, 1650f)
        repeat(3) { drag(v, 60f, 1520f, 60f, 1120f) }
        val before = shoot("l_dial", v)
        // The ring, found by its white disc: from its top round to its right side.
        val cx = 400f
        val cy = dialMiddle(before)
        val t = android.os.SystemClock.uptimeMillis()
        fun send(a: Int, deg: Double) = v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, android.os.SystemClock.uptimeMillis(), a,
            (cx + 130 * Math.cos(Math.toRadians(deg))).toFloat(), (cy + 130 * Math.sin(Math.toRadians(deg))).toFloat(), 0))
        send(android.view.MotionEvent.ACTION_DOWN, 180.0)
        for (i in 1..20) { send(android.view.MotionEvent.ACTION_MOVE, 180.0 + 70.0 * i / 20); settle(1) }
        shoot("l_turning", v)
        send(android.view.MotionEvent.ACTION_UP, 250.0)
        settle(30)
        val after = shoot("l_turned", v)
        assertTrue("the spiral turned", !before.sameAs(after))
        assertTrue("the panel stayed put", kotlin.math.abs(dialMiddle(after) - cy) < 3f)
    }

    /** The middle of the dial in a drawing: halfway between the coin's accent rims down the center line. */
    private fun dialMiddle(b: Bitmap): Float {
        val rim = android.graphics.Color.rgb(0x2F, 0x4A, 0x3A)
        val ys = (1090 until 1590).filter { y -> b.getPixel(400, y) == rim }
        return (ys.first() + ys.last()) / 2f
    }

    /** A short verse dragged past one taller than the screen, down and back up, by holding the finger near the edge. */
    @Test fun dragPastATallVerse() {
        val app = RuntimeEnvironment.getApplication()
        val db = com.versesaver.app.data.AppDatabase.get(app)
        val long = (1..60).joinToString(" ") { "and the word of the Lord came again," }
        val folder = kotlinx.coroutines.runBlocking {
            val r = com.versesaver.app.data.VerseRepository(db.dao())
            val f = r.addFolder("Tall test")
            for (n in listOf("Short C", "Tall", "Short A")) r.addVerse(com.versesaver.app.data.Verse(folderId = f, reference = n, text = if (n == "Tall") long else "A short one."))
            f
        }
        fun order() = kotlinx.coroutines.runBlocking { db.dao().observeVerses(folder).first().map { it.reference } }
        assertTrue(order() == listOf("Short A", "Tall", "Short C"))
        show("t_start", wait = 40) {
            val vm: com.versesaver.app.ui.MainViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            com.versesaver.app.ui.screens.FolderScreen(vm, folder, onBack = {}, onOpenVerse = {})
        }
        val v = shown!!.window.decorView
        // Where a card's title is on screen, from what Compose says is shown.
        fun yOf(text: String): Float {
            fun find(w: View): androidx.compose.ui.platform.ViewRootForTest? = w as? androidx.compose.ui.platform.ViewRootForTest
                ?: (w as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
            fun all(n: androidx.compose.ui.semantics.SemanticsNode): List<androidx.compose.ui.semantics.SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
            val node = all(find(v)!!.semanticsOwner.unmergedRootSemanticsNode).first { n ->
                (n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null })?.any { t -> t.text == text } == true
            }
            return node.boundsInWindow.center.y
        }
        val x = 400f
        fun hold(from: Float, to: Float, name: String) {
            val t = android.os.SystemClock.uptimeMillis()
            fun send(a: Int, y: Float) = v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, android.os.SystemClock.uptimeMillis(), a, x, y, 0))
            send(android.view.MotionEvent.ACTION_DOWN, from)
            settle(30)
            for (i in 1..20) { send(android.view.MotionEvent.ACTION_MOVE, from + (to - from) * i / 20f); settle(1) }
            shoot("${name}_moving", v)
            settle(80) // finger held still near the edge: the list keeps scrolling
            shoot("${name}_held", v)
            send(android.view.MotionEvent.ACTION_UP, to)
            settle(30)
            shoot("${name}_after", v)
        }
        hold(yOf("Short A"), 1640f, "t_down")
        assertTrue("down: ${order()}", order().indexOf("Short A") > order().indexOf("Tall"))
        hold(yOf("Short A"), 200f, "t_up")
        assertTrue("up: ${order()}", order().first() == "Short A")
    }

    /** Hold the top verse, drag it below the next one, let go: the folder keeps the new order. A quick tap still opens a verse. */
    @Test fun dragAVerse() {
        val app = RuntimeEnvironment.getApplication()
        val db = com.versesaver.app.data.AppDatabase.get(app)
        val folder = kotlinx.coroutines.runBlocking {
            val r = com.versesaver.app.data.VerseRepository(db.dao())
            val f = r.addFolder("Order test")
            for (n in listOf("Psalm 23:1", "John 3:16", "Romans 8:28")) r.addVerse(com.versesaver.app.data.Verse(folderId = f, reference = n, text = "Text of $n, long enough to fill a line or two on the card."))
            f
        }
        fun order() = kotlinx.coroutines.runBlocking { db.dao().observeVerses(folder).first().map { it.reference } }
        assertTrue(order() == listOf("Romans 8:28", "John 3:16", "Psalm 23:1"))
        var opened = 0L
        show("o_start", wait = 40) {
            val vm: com.versesaver.app.ui.MainViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            com.versesaver.app.ui.screens.FolderScreen(vm, folder, onBack = {}, onOpenVerse = { opened = it })
        }
        val v = shown!!.window.decorView
        val first = shoot("o_before", v)
        // The cards: the first starts below the top bar.
        val x = 400f
        val y0 = 300f
        val t = android.os.SystemClock.uptimeMillis()
        fun send(a: Int, y: Float) = v.dispatchTouchEvent(android.view.MotionEvent.obtain(t, android.os.SystemClock.uptimeMillis(), a, x, y, 0))
        send(android.view.MotionEvent.ACTION_DOWN, y0)
        settle(30) // held
        for (i in 1..12) { send(android.view.MotionEvent.ACTION_MOVE, y0 + i * 12f); settle(1) }
        shoot("o_gliding", v)
        for (i in 13..30) { send(android.view.MotionEvent.ACTION_MOVE, y0 + i * 12f); settle(1) }
        shoot("o_dragging", v)
        send(android.view.MotionEvent.ACTION_UP, y0 + 360f)
        settle(30)
        shoot("o_after", v)
        assertTrue("order is ${order()}", order().first() != "Romans 8:28" && order().size == 3)
        assertTrue("a held verse doesn't open", opened == 0L)
        tap(v, x, y0); settle(10)
        assertTrue("a tap opens it", opened != 0L)
    }

    @Test @Config(qualifiers = "w860dp-h400dp-land-xhdpi") fun shareSideways() = show("u_share_wide", dialog = true, wait = 60) { ShareVerseSheet(verse, onDismiss = {}) }
}
