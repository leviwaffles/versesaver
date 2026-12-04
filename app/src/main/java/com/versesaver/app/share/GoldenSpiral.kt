package com.versesaver.app.share

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.max

/**
 * The golden (Fibonacci) spiral: a 55 by 89 golden rectangle cut into ever smaller squares, each
 * holding a quarter circle, the quarters joining into one clockwise spiral. Laid over a card of any
 * shape, it turns and mirrors around the card's center.
 */
object GoldenSpiral {
    const val PHI = 1.618034f

    /**
     * Which way the spiral is mirrored. (Saved by these names since 2.25: UPSIDE_DOWN is Inverted,
     * flipped top to bottom, and BOTH is Reflection, the two together.)
     */
    enum class Mode(val label: String) { OFF("Off"), UPRIGHT("Upright"), UPSIDE_DOWN("Inverted"), BOTH("Reflection") }

    private const val WIDTH = 55.0
    // 55 times the golden ratio: 88.99, the 89 of the Fibonacci numbers. With exactly 89 the whole
    // numbers run out after ten squares and later ones would fall outside.
    private val HEIGHT = WIDTH * (1 + Math.sqrt(5.0)) / 2

    /** One square and the quarter circle in it, in the rectangle's own units. */
    class Step(val left: Double, val top: Double, val size: Double, val cx: Double, val cy: Double, val from: Float, val endX: Double, val endY: Double)

    /** The first [count] squares. Each is cut off the top, right, bottom, then left, and round again. */
    fun steps(count: Int): List<Step> {
        var x = 0.0
        var y = 0.0
        var w = WIDTH
        var h = HEIGHT
        return (1..count).map { i ->
            when (i % 4) {
                1 -> { val s = w; Step(x, y, s, x, y + s, 270f, x + s, y + s).also { y += s; h -= s } }
                2 -> { val s = h; Step(x + w - s, y, s, x + w - s, y, 0f, x + w - s, y + s).also { w -= s } }
                3 -> { val s = w; Step(x, y + h - s, s, x + w, y + h - s, 90f, x, y + h - s).also { h -= s } }
                else -> { val s = h; Step(x, y, s, x + s, y + s, 180f, x + s, y).also { x += s; w -= s } }
            }
        }
    }

    /** The point the spiral closes in on. */
    val eye: Pair<Double, Double> = steps(40).last().let { it.endX to it.endY }

    /** Twelve squares inward, and one more full turn outward, so the spiral reaches past the card at every angle. */
    private const val SQUARES = 12
    private const val OUTER = 4
    /** The same spiral one turn further out: φ⁴ times larger around the eye (a golden spiral grown by a full turn is itself). */
    private val grow = Matrix().apply { val k = Math.pow(PHI.toDouble(), 4.0).toFloat(); setScale(k, k, eye.first.toFloat(), eye.second.toFloat()) }
    /** How far the squares reach, in the rectangle's units (for checking that they cover a card). */
    internal fun reach(): RectF = RectF(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat()).also { grow.mapRect(it) }

    private val curve: Path by lazy {
        Path().apply {
            steps(OUTER + SQUARES).forEachIndexed { i, s ->
                val box = RectF((s.cx - s.size).toFloat(), (s.cy - s.size).toFloat(), (s.cx + s.size).toFloat(), (s.cy + s.size).toFloat())
                arcTo(box, s.from, 90f, i == 0)
            }
            transform(grow)
        }
    }
    private val boxes: Path by lazy {
        Path().apply { steps(OUTER + SQUARES).forEach { s -> addRect(s.left.toFloat(), s.top.toFloat(), (s.left + s.size).toFloat(), (s.top + s.size).toFloat(), Path.Direction.CW) }; transform(grow) }
    }

    /**
     * Where the spiral goes on a card [w] by [h]: the rectangle scaled to cover the card, then turned
     * [turn] degrees around the card's center, which carries the eye to each of its corners. (Turned
     * around its own eye, a golden spiral only looks larger: a quarter turn and growing φ times are
     * the same thing.) [flip] is 1 upright to −1 inverted, top to bottom across the center (between
     * them while the coin is turning over).
     */
    fun placement(w: Float, h: Float, turn: Float, flip: Float): Matrix = Matrix().apply {
        val k = max(w / WIDTH, h / HEIGHT).toFloat()
        setTranslate(-WIDTH.toFloat() / 2, -HEIGHT.toFloat() / 2)
        postScale(k, k * flip)
        postRotate(turn)
        postTranslate(w / 2, h / 2)
    }

    /**
     * Draws the spiral on [canvas] over a card [w] by [h]: the curve with [line], and the squares
     * it's built from with [squares] (null leaves them out). Nothing is drawn past the card's edge.
     */
    fun draw(canvas: Canvas, w: Float, h: Float, mode: Mode, turn: Float, line: Paint, squares: Paint?, flip: Float = if (mode == Mode.UPSIDE_DOWN) -1f else 1f) {
        if (mode == Mode.OFF) return
        canvas.save()
        canvas.clipRect(0f, 0f, w, h)
        val ways = if (mode == Mode.BOTH) floatArrayOf(1f, -1f) else floatArrayOf(flip)
        for (f in ways) {
            val m = placement(w, h, turn, f)
            if (squares != null) canvas.drawPath(Path().also { boxes.transform(m, it) }, squares)
            canvas.drawPath(Path().also { curve.transform(m, it) }, line)
        }
        canvas.restore()
    }

    /** The twelve quarters alone, for the coin. */
    private val small: Path by lazy {
        Path().apply {
            steps(SQUARES).forEachIndexed { i, s ->
                arcTo(RectF((s.cx - s.size).toFloat(), (s.cy - s.size).toFloat(), (s.cx + s.size).toFloat(), (s.cy + s.size).toFloat()), s.from, 90f, i == 0)
            }
        }
    }

    /** The whole spiral upright inside a [w] by [h] box (the dial's coin). */
    fun glyph(w: Float, h: Float, upsideDown: Boolean = false): Path = Path().also { p ->
        val k = minOf(w / WIDTH, h / HEIGHT).toFloat()
        small.transform(Matrix().apply {
            setTranslate(-WIDTH.toFloat() / 2, -HEIGHT.toFloat() / 2)
            postScale(k, if (upsideDown) -k else k)
            postTranslate(w / 2, h / 2)
        }, p)
    }

    /** The golden lines across a card, as shares of its width or height: 1/φ³, 1/φ², ½, 1/φ, 1 − 1/φ³. */
    val LINES = floatArrayOf(0.236f, 0.382f, 0.5f, 0.618f, 0.764f)
}

/** The dial's feel: each quarter turn holds like a magnet, and the way between goes quickly. */
object SpiralMagnet {
    /** How strong the magnet is. 0 is none; 0.618 makes the stops 0.382 and the midpoints 1.618 times the finger's speed. */
    const val K = 0.618 * 90.0 / (2.0 * Math.PI)

    /** The rotation shown for a finger that has turned [raw] degrees. Always moves the way the finger does. */
    fun magnet(raw: Double): Double = raw - K * Math.sin(2.0 * Math.PI * raw / 90.0)

    /** The stop the dial will come to rest at. */
    fun nearest(raw: Double): Int = Math.floor(raw / 90.0 + 0.5).toInt() * 90

    /** The finger angle that shows [shown]: picks up a dial caught while it is still settling, without a jump. */
    fun rawFor(shown: Double): Double {
        var a = shown - 90.0
        var b = shown + 90.0
        repeat(50) { val m = (a + b) / 2; if (magnet(m) < shown) a = m else b = m }
        return (a + b) / 2
    }

    /** [from] to [to] in degrees, the short way round (a finger crossing ±180°). */
    fun delta(from: Double, to: Double): Double {
        var d = (to - from) % 360.0
        if (d > 180.0) d -= 360.0
        if (d < -180.0) d += 360.0
        return d
    }

    /** [angle] as 0, 90, 180 or 270. */
    fun stop(angle: Int): Int = Math.floorMod(angle, 360)
}
