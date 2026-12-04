package com.versesaver.app.share

import android.graphics.Matrix
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The spiral's construction and where it lands, and how the dial's magnet feels. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class SpiralDialTest {
    @Test fun squaresAreFibonacciAndTheArcsJoin() {
        val s = GoldenSpiral.steps(12)
        listOf(55, 34, 21, 13, 8, 5, 3, 2).forEachIndexed { i, n -> assertEquals(n.toDouble(), s[i].size, 0.2) }
        // From the spec's table: the first four arcs' ends.
        assertEquals(55.0, s[0].endX, 0.1); assertEquals(55.0, s[0].endY, 0.1)
        assertEquals(21.0, s[1].endX, 0.1); assertEquals(89.0, s[1].endY, 0.1)
        assertEquals(0.0, s[2].endX, 0.1); assertEquals(68.0, s[2].endY, 0.1)
        assertEquals(13.0, s[3].endX, 0.1); assertEquals(55.0, s[3].endY, 0.1)
        for (i in 0 until 12) {
            val st = s[i]
            val a = Math.toRadians(st.from.toDouble())
            val b = Math.toRadians(st.from + 90.0) // clockwise
            assertEquals(st.endX, st.cx + st.size * Math.cos(b), 1e-6); assertEquals(st.endY, st.cy + st.size * Math.sin(b), 1e-6)
            if (i > 0) assertTrue("arc $i starts where ${i - 1} ended", hypot(st.cx + st.size * Math.cos(a) - s[i - 1].endX, st.cy + st.size * Math.sin(a) - s[i - 1].endY) < 1e-6)
        }
    }

    @Test fun theEyeIsWhereItClosesIn() {
        val (x, y) = GoldenSpiral.eye
        assertTrue("$x $y", x in 0.0..55.0 && y in 55.0..89.0)
        val late = GoldenSpiral.steps(30).last()
        assertTrue(hypot(late.endX - x, late.endY - y) < 0.01)
    }

    @Test fun itPivotsOnTheCenterAndCoversTheCard() {
        for ((w, h) in listOf(1080f to 1080f, 1080f to 1350f, 1080f to 1920f, 1080f to 2400f)) {
            fun at(turn: Int, f: Float, x: Double, y: Double) = floatArrayOf(x.toFloat(), y.toFloat()).also { GoldenSpiral.placement(w, h, turn.toFloat(), f).mapPoints(it) }
            val (ex, ey) = GoldenSpiral.eye
            val e = at(0, 1f, ex, ey)
            // Half a turn puts the eye straight across the center; flipping mirrors it top to bottom.
            val half = at(180, 1f, ex, ey)
            assertEquals(w - e[0], half[0], 1f); assertEquals(h - e[1], half[1], 1f)
            val over = at(0, -1f, ex, ey)
            assertEquals(e[0], over[0], 1f); assertEquals(h - e[1], over[1], 1f)
            for (turn in 0 until 360 step 15) for (f in listOf(1f, -1f)) {
                val c = at(turn, f, 27.5, 27.5 * GoldenSpiral.PHI)
                assertTrue("center moved", hypot(c[0] - w / 2, c[1] - h / 2) < 1f)
            }
            // How much of the card the rectangle covers at every angle.
            for (turn in 0 until 360 step 15) for (f in listOf(1f, -1f)) {
                val back = Matrix().also { GoldenSpiral.placement(w, h, turn.toFloat(), f).invert(it) }
                var inside = 0
                for (i in 0..20) for (j in 0..20) {
                    val p = floatArrayOf(w * i / 20, h * j / 20).also { back.mapPoints(it) }
                    if (GoldenSpiral.reach().apply { inset(-0.01f, -0.01f) }.contains(p[0], p[1])) inside++
                }
                assertEquals("covers ${w.toInt()}x${h.toInt()} at $turn, flip $f", 441, inside)
            }
        }
    }

    @Test fun theMagnetHoldsAtStopsAndHurriesBetween() {
        fun speed(r: Double) = (SpiralMagnet.magnet(r + 0.01) - SpiralMagnet.magnet(r - 0.01)) / 0.02
        for (n in -4..4) {
            assertEquals(n * 90.0, SpiralMagnet.magnet(n * 90.0), 1e-9)
            assertEquals(0.382, speed(n * 90.0), 0.002)
            assertEquals(1.618, speed(n * 90.0 + 45), 0.002)
        }
        var last = -1000.0
        var r = -400.0
        while (r < 400) { val m = SpiralMagnet.magnet(r); assertTrue(m > last); last = m; assertEquals(r, SpiralMagnet.rawFor(m), 1e-6); r += 0.7 }
        assertEquals(0, SpiralMagnet.nearest(44.0)); assertEquals(90, SpiralMagnet.nearest(46.0)); assertEquals(-90, SpiralMagnet.nearest(-46.0)); assertEquals(360, SpiralMagnet.nearest(340.0))
        assertEquals(270, SpiralMagnet.stop(-90)); assertEquals(0, SpiralMagnet.stop(720))
    }

    @Test fun theAngleWrapsWithoutJumping() {
        assertEquals(4.0, SpiralMagnet.delta(178.0, -178.0), 1e-9); assertEquals(-4.0, SpiralMagnet.delta(-178.0, 178.0), 1e-9)
        assertEquals(10.0, SpiralMagnet.delta(0.0, 10.0), 1e-9)
    }

    @Test fun theLookKeepsItsTurn() {
        val l = CardLook(spiral = GoldenSpiral.Mode.BOTH, spiralTurn = 270)
        assertEquals(l, CardLook.fromJson(l.toJson()))
        assertEquals(0, CardLook.fromJson("{\"spiral\":\"UPRIGHT\"}").spiralTurn)
        assertEquals(GoldenSpiral.Mode.UPSIDE_DOWN, CardLook.fromJson("{\"spiral\":\"UPSIDE_DOWN\"}").spiral) // saved before 2.27
        assertTrue(abs(CardLook.fromJson("{\"spiralTurn\":91}").spiralTurn - 90) == 0)
    }
}
