package com.versesaver.app.share

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Faith pictures for card backgrounds, after the ones in Themed Launcher (the six without words,
 * so the card's own verse is the only text). Every colour is the cream, the chosen colour or a tone
 * between them, mixed in Oklab.
 */
object FaithScenes {
    /**
     * Where the words go, as shares of the card: left, top, right, bottom (0 and 1 = no limit beyond
     * the usual margin). [inset] is space kept free at the top, for a phone's clock on a wallpaper.
     */
    fun textArea(index: Int, w: Int, h: Int, inset: Float = 0f): FloatArray {
        val u = min(w, h) / 100f
        val top = inset / h
        fun upTo(bottom: Float) = floatArrayOf(0f, top, 1f, bottom.coerceAtLeast(top + 0.18f))
        return when (index) {
            0 -> upTo(((h * 0.66f - u * 29f) / h).coerceAtLeast(0.34f)) // above the top of the cross
            1 -> upTo(((h * 0.6f - u * 30f) / h).coerceAtLeast(0.34f))  // above the middle cross
            5 -> floatArrayOf(0f, ((lightCrossY(h, u, inset) + u * 22f) / h).coerceAtMost(0.62f), 1f, 1f) // under the cross
            6 -> floatArrayOf(0f, ((lightCrossY(h, u, inset) + u * 19f) / h).coerceAtMost(0.62f), 1f, 1f)
            4 -> upTo((h * 0.763f - u * 12f) / h) // above the fish
            7 -> upTo((h * 0.763f - u * 7f) / h)
            10 -> floatArrayOf(0.25f, 0.36f + u * 8f / h, 0.75f, 0.865f) // inside the arch, under the sun
            11 -> floatArrayOf(0.24f, 0.5f - u * 24f / h, 0.76f, 0.5f + u * 24f / h) // inside the ring
            13 -> floatArrayOf(0.14f, top, 0.86f, 0.6f)
            14 -> upTo((h - w * 0.47f) / h) // above the branch
            15 -> upTo((h * 0.58f - u * 13f) / h) // above the sun
            else -> floatArrayOf(0f, top, 1f, 1f)
        }
    }

    /** Stained glass is busy everywhere, so the words get a soft panel. */
    fun needsPanel(index: Int) = index == 3

    /** The scenes that come out differently each time they are shuffled. */
    fun shuffles(index: Int) = index in setOf(0, 1, 3, 5, 12)

    /** The middle of the Cross of light, high on the card to leave room for the words below. */
    internal fun lightCrossY(h: Int, u: Float, inset: Float = 0f) = inset + h * 0.06f + u * 19f

    // (New scenes go at the end: cards and setups remember a scene by its number.)
    val names = listOf(
        "Cross at dawn", "Three crosses", "Quiet crosses", "Stained glass", "Ichthys", "Cross of light",
        "One cross", "Swimming fish", "Aura", "Grain", "Arch", "Halo", "Topo", "Ripple", "Olive", "Dusk"
    )

    /** The order the scenes are offered in. */
    val order = listOf(0, 1, 6, 2, 5, 3, 4, 7, 14, 15, 8, 9, 10, 11, 12, 13)

    /** Draws scene [index] filling [canvas] ([w] by [h]) in tones from cream to [color]. */
    fun draw(canvas: Canvas, w: Int, h: Int, index: Int, color: Int, seed: Int, inset: Float = 0f) {
        Scene(canvas, w.toFloat(), h.toFloat(), color or 0xFF000000.toInt(), index.coerceIn(0, names.size - 1), seed, inset).draw()
    }

    /** A small picture of a scene, for its chip. */
    fun thumbnail(index: Int, color: Int, w: Int, h: Int): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { draw(Canvas(it), w, h, index, color, 0) }
}

private const val CREAM = 0xFFFCFBF4.toInt()

private class Scene(val c: Canvas, val w: Float, val h: Float, val color: Int, val style: Int, seed: Int, val inset: Float = 0f) {
    val u = min(w, h) / 100f
    val r = Random(seed * 31 + style)
    val ramp = IntArray(256) { Oklab.blend(CREAM, color, it / 255f) }

    fun tone(t: Float) = ramp[(t.coerceIn(0f, 1f) * 255).toInt()]
    fun rf(a: Float, b: Float) = a + r.nextFloat() * (b - a)
    fun fill(t: Float, alpha: Int = 255) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = tone(t); this.alpha = alpha; isDither = true }
    fun stroke(t: Float, width: Float, alpha: Int = 255) = fill(t, alpha).apply {
        style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    fun soft(paint: Paint, radius: Float) = paint.apply { maskFilter = BlurMaskFilter(radius.coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL) }
    fun bg(t: Float) = c.drawColor(tone(t))

    fun sky(top: Float, bottom: Float, y0: Float = 0f, y1: Float = h) {
        val paint = Paint().apply {
            isDither = true
            shader = LinearGradient(0f, y0, 0f, y1, IntArray(17) { tone(top + (bottom - top) * it / 16f) }, FloatArray(17) { it / 16f }, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w, h, paint)
    }

    fun ridge(baseY: Float, amp: Float, waves: Float, t: Float, rough: Float = 0f, bottom: Float = h) {
        val path = Path().apply { moveTo(0f, bottom) }
        val a = rf(0f, 6.28f)
        val b = rf(0f, 6.28f)
        var walk = 0f
        val step = w / 140f
        var x = 0f
        while (x <= w + step) {
            walk = (walk + rf(-1f, 1f) * rough).coerceIn(-1f, 1f)
            val y = baseY + amp * (sin(x / w * waves * 6.28f + a) * 0.6f + sin(x / w * waves * 2.3f * 6.28f + b) * 0.4f) + walk * amp
            path.lineTo(x, y.coerceAtMost(bottom))
            x += step
        }
        path.lineTo(w, bottom)
        path.close()
        c.drawPath(path, fill(t))
    }

    fun hash(ix: Int, iy: Int, salt: Int): Float {
        var n = ix * 374761393 + iy * 668265263 + salt * 1274126177
        n = (n xor (n ushr 13)) * 1274126177
        return ((n xor (n ushr 16)) and 0xffff) / 65535f
    }

    /** Fills the picture from a tone for each point, worked out at 1/[scale] size and smoothed up. */
    fun field(scale: Int, toneAt: (Float, Float) -> Float) {
        val fw = (w / scale).toInt().coerceAtLeast(1)
        val fh = (h / scale).toInt().coerceAtLeast(1)
        val pixels = IntArray(fw * fh)
        for (y in 0 until fh) for (x in 0 until fw) pixels[y * fw + x] = tone(toneAt(x * scale.toFloat(), y * scale.toFloat()))
        val small = Bitmap.createBitmap(pixels, fw, fh, Bitmap.Config.ARGB_8888)
        c.drawBitmap(small, null, RectF(0f, 0f, w, h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
    }

    fun rotated(degrees: Float, x: Float, y: Float, block: () -> Unit) {
        c.save(); c.rotate(degrees, x, y); block(); c.restore()
    }

    /** A Latin cross centred on ([cx], [cy]): [height] tall, bars [bar] thick, the crossbar a third of the way down. */
    fun cross(cx: Float, cy: Float, height: Float, bar: Float, width: Float = height * 0.6f): Path = Path().apply {
        val top = cy - height / 2
        val armY = top + height * 0.3f
        addRect(cx - bar / 2, top, cx + bar / 2, cy + height / 2, Path.Direction.CW)
        addRect(cx - width / 2, armY - bar / 2, cx + width / 2, armY + bar / 2, Path.Direction.CW)
    }

    fun glow(cx: Float, cy: Float, radius: Float, t: Float, alpha: Int = 255) {
        val clear = tone(t) and 0x00FFFFFF
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isDither = true
            shader = RadialGradient(
                cx, cy, radius,
                intArrayOf(clear or (alpha shl 24), clear or ((alpha * 0.35f).toInt() shl 24), clear),
                floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP,
            )
        }
        c.drawCircle(cx, cy, radius, paint)
    }

    fun rays(cx: Float, cy: Float, count: Int, length: Float, t: Float, alpha: Int, from: Float = 0f, to: Float = 360f) {
        val clear = tone(t) and 0x00FFFFFF
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isDither = true
            shader = RadialGradient(cx, cy, length, clear or (alpha shl 24), clear, Shader.TileMode.CLAMP)
        }
        val step = (to - from) / count
        for (i in 0 until count) {
            val mid = Math.toRadians((from + step * (i + 0.5f)).toDouble())
            val half = Math.toRadians((step * rf(0.12f, 0.3f)).toDouble())
            c.drawPath(Path().apply {
                moveTo(cx, cy)
                lineTo(cx + (cos(mid - half) * length).toFloat(), cy + (sin(mid - half) * length).toFloat())
                lineTo(cx + (cos(mid + half) * length).toFloat(), cy + (sin(mid + half) * length).toFloat())
                close()
            }, paint)
        }
    }

    fun ichthys(cx: Float, cy: Float, s: Float): Path = Path().apply {
        moveTo(cx - s, cy - s * 0.38f)
        quadTo(cx, cy - s * 0.8f, cx + s, cy)
        quadTo(cx, cy + s * 0.8f, cx - s, cy + s * 0.38f)
    }

    fun bird(x: Float, y: Float, s: Float, t: Float) = c.drawPath(Path().apply {
        moveTo(x - s, y - s * 0.3f)
        quadTo(x - s * 0.4f, y - s * 0.7f, x, y)
        quadTo(x + s * 0.4f, y - s * 0.7f, x + s, y - s * 0.3f)
    }, stroke(t, u * 0.38f))

    fun mix(a: Int, b: Int, t: Float) = Oklab.blend(a, b, t)
    fun paint(argb: Int, alpha: Float = 1f) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb; this.alpha = (alpha * 255).toInt(); isDither = true }
    fun line(argb: Int, width: Float, alpha: Float = 1f) = paint(argb, alpha).apply {
        style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    /** The whole card in a gradient from one color to another. */
    fun wash(from: Int, to: Int, x0: Float = 0f, y0: Float = 0f, x1: Float = 0f, y1: Float = h) =
        c.drawRect(0f, 0f, w, h, Paint().apply { isDither = true; shader = LinearGradient(x0, y0, x1, y1, from, to, Shader.TileMode.CLAMP) })
    /** A soft round patch of color that fades out to nothing. */
    fun blob(cx: Float, cy: Float, radius: Float, argb: Int, alpha: Float) {
        val rgb = argb and 0x00FFFFFF
        fun at(x: Float) = rgb or ((x * alpha * 255).toInt() shl 24)
        c.drawRect(0f, 0f, w, h, Paint().apply {
            isDither = true
            shader = RadialGradient(cx, cy, radius, intArrayOf(at(1f), at(0.8f), at(0.36f), at(0.08f), at(0f)), floatArrayOf(0f, 0.3f, 0.6f, 0.82f, 1f), Shader.TileMode.CLAMP)
        })
    }
    /** A cross as two thin strokes. */
    fun thinCross(cx: Float, cy: Float, height: Float): Path = Path().apply {
        val top = cy - height / 2
        val arm = top + height * 0.3f
        moveTo(cx, top); lineTo(cx, top + height)
        moveTo(cx - height * 0.31f, arm); lineTo(cx + height * 0.31f, arm)
    }
    fun wave(y: Float, amp: Float, waves: Float, phase: Float, closed: Boolean): Path = Path().apply {
        moveTo(-4f, y + amp * sin(phase))
        var x = 0f
        while (x <= w + 8) { lineTo(x, y + amp * sin(x / w * waves * 6.2832f + phase)); x += w / 120f }
        if (closed) { lineTo(w + 8, h); lineTo(-4f, h); close() }
    }
    fun grain(amount: Float) = VerseImage.drawGrain(c, w.toInt(), h.toInt(), amount)

    fun draw() {
        when (style) {

            0 -> { // Cross at dawn
                sky(0.5f, 0.02f, 0f, h * 0.64f)
                glow(w / 2, h * 0.64f, u * 60, 0f)
                rays(w / 2, h * 0.62f, 22, h * 0.7f, 0f, 70, 180f, 360f)
                ridge(h * 0.66f, u * 2.5f, 0.9f, 0.42f)
                ridge(h * 0.72f, u * 3f, 0.7f, 0.68f)
                c.drawPath(cross(w / 2, h * 0.66f - u * 12, u * 26, u * 2.4f), fill(0.92f))
                ridge(h * 0.8f, u * 2f, 1.1f, 0.9f)
            }
            1 -> { // Three crosses
                sky(0.75f, 0.1f, 0f, h * 0.62f)
                glow(w / 2, h * 0.58f, u * 45, 0f)
                c.drawCircle(w / 2, h * 0.58f, u * 13, fill(0f))
                val hill = Path().apply {
                    moveTo(0f, h); lineTo(0f, h * 0.7f)
                    cubicTo(w * 0.25f, h * 0.68f, w * 0.35f, h * 0.6f, w * 0.5f, h * 0.6f)
                    cubicTo(w * 0.65f, h * 0.6f, w * 0.75f, h * 0.68f, w, h * 0.7f)
                    lineTo(w, h); close()
                }
                c.drawPath(hill, fill(1f))
                // The hill's height at x (the two halves mirror each other): find the point on the
                // left curve at that x by halving, then read its y.
                fun groundY(x: Float): Float {
                    val px = min(x, w - x)
                    fun bez(t: Float, a: Float, b: Float, cc: Float, d: Float): Float {
                        val s = 1 - t
                        return s * s * s * a + 3 * s * s * t * b + 3 * s * t * t * cc + t * t * t * d
                    }
                    var lo = 0f; var hi = 1f
                    repeat(24) { val mid = (lo + hi) / 2; if (bez(mid, 0f, w * 0.25f, w * 0.35f, w * 0.5f) < px) lo = mid else hi = mid }
                    return bez(lo, h * 0.7f, h * 0.68f, h * 0.6f, h * 0.6f)
                }
                // Each cross stands on the hill, its foot sunk a little into the ground.
                fun standing(x: Float, tall: Float, bar: Float) = cross(x, groundY(x) + u * 1.5f - tall / 2, tall, bar)
                c.drawPath(standing(w / 2, u * 26, u * 2f), fill(1f))
                c.drawPath(standing(w / 2 - u * 19, u * 19, u * 1.6f), fill(1f))
                c.drawPath(standing(w / 2 + u * 19, u * 19, u * 1.6f), fill(1f))
                // Birds to either side, low in the sky, clear of the words above.
                repeat(5) {
                    val x = if (it % 2 == 0) rf(w * 0.07f, w * 0.27f) else rf(w * 0.73f, w * 0.93f)
                    bird(x, rf(h * 0.6f - u * 24, h * 0.6f - u * 8), u * rf(1.2f, 2.2f), 0.85f)
                }
            }
            2 -> { // Quiet crosses: a few thin ones of different sizes, kept toward the edges
                wash(tone(0.02f), tone(0.13f))
                val spots = listOf(
                    floatArrayOf(0.155f, 0.136f, 11f), floatArrayOf(0.77f, 0.195f, 7.4f), floatArrayOf(0.49f, 0.075f, 4.4f),
                    floatArrayOf(0.867f, 0.805f, 12.6f), floatArrayOf(0.19f, 0.864f, 6.7f), floatArrayOf(0.555f, 0.93f, 4.4f),
                    floatArrayOf(0.075f, 0.52f, 3.7f), floatArrayOf(0.925f, 0.473f, 4.4f)
                )
                spots.forEachIndexed { i, s ->
                    c.drawPath(thinCross(s[0] * w, s[1] * h, s[2] * u), line(tone(0.5f), u * if (s[2] > 9f) 0.52f else 0.4f, 0.55f + (i % 3) * 0.12f))
                }
                grain(0.22f)
            }
            3 -> { // Stained glass
                val cell = u * 9
                val cx = w / 2
                val armY = h * 0.3f
                val salt = r.nextInt(1000)
                fun pointX(ix: Int, iy: Int) = (ix + 0.15f + hash(ix, iy, 7 + salt) * 0.7f) * cell
                fun pointY(ix: Int, iy: Int) = (iy + 0.15f + hash(ix, iy, 11 + salt) * 0.7f) * cell
                field(2) { x, y ->
                    val gx = floor(x / cell).toInt()
                    val gy = floor(y / cell).toInt()
                    var d1 = Float.MAX_VALUE
                    var d2 = Float.MAX_VALUE
                    var bx = 0
                    var by = 0
                    for (oy in -1..1) for (ox in -1..1) {
                        val d = hypot(pointX(gx + ox, gy + oy) - x, pointY(gx + ox, gy + oy) - y)
                        if (d < d1) { d2 = d1; d1 = d; bx = gx + ox; by = gy + oy } else if (d < d2) d2 = d
                    }
                    if (d2 - d1 < u * 0.8f) 0.97f else {
                        val px = pointX(bx, by)
                        val py = pointY(bx, by)
                        val inCross = (abs(px - cx) < u * 6 && py > h * 0.12f && py < h * 0.72f) ||
                            (abs(py - armY) < u * 6 && abs(px - cx) < u * 22)
                        if (inCross) 0.02f + hash(bx, by, 3) * 0.06f
                        else {
                            val near = (1f - hypot(px - cx, py - armY) / (h * 0.6f)).coerceIn(0f, 1f)
                            0.25f + hash(bx, by, 5 + salt) * 0.55f - near * 0.2f
                        }
                    }
                }
                glow(cx, armY, u * 40, 0f, 110)
            }
            4 -> { // Ichthys: one fish over still water
                wash(tone(0.02f), tone(0.14f))
                c.drawPath(ichthys(w * 0.555f, h * 0.763f, u * 17.8f), line(tone(0.62f), u * 0.6f))
                for (i in 0..2) c.drawPath(wave(h * 0.763f + u * (13f + i * 4.4f), u * 0.66f, 2.2f, i * 1.4f, false), line(tone(0.4f), u * 0.38f, 0.75f - i * 0.15f))
                grain(0.18f)
            }
            6 -> { // One cross, thin, in a soft light
                val cy = FaithScenes.lightCrossY(h.toInt(), u, inset)
                bg(0.03f)
                blob(w / 2, cy, u * 62, tone(0.3f), 0.5f)
                c.drawPath(thinCross(w / 2, cy, u * 32), line(tone(0.75f), u * 0.62f))
                grain(0.18f)
            }
            7 -> { // Swimming fish: a small school low on the card
                wash(tone(0.03f), tone(0.1f), w, 0f, 0f, h)
                listOf(
                    floatArrayOf(0.148f, 0.805f, 3.7f, 0.5f), floatArrayOf(0.304f, 0.858f, 3f, 0.65f), floatArrayOf(0.459f, 0.781f, 4.4f, 0.85f),
                    floatArrayOf(0.622f, 0.846f, 3.3f, 0.6f), floatArrayOf(0.778f, 0.763f, 4.1f, 0.8f), floatArrayOf(0.904f, 0.828f, 2.6f, 0.45f)
                ).forEach { f -> c.drawPath(ichthys(f[0] * w, f[1] * h, f[2] * u), line(tone(0.55f), u * 0.5f, f[3])) }
                grain(0.18f)
            }
            8 -> { // Aura: soft patches of color, one of them warm
                c.drawColor(mix(CREAM, 0xFFF3E7DC.toInt(), 0.6f))
                blob(w * 0.2f, h * 0.19f, u * 60, color, 0.55f)
                blob(w * 0.83f, h * 0.37f, u * 56, tone(0.4f), 0.7f)
                blob(w * 0.57f, h * 0.9f, u * 64, 0xFFE8C2A3.toInt(), 0.8f)
                blob(w * 0.91f, h * 0.9f, u * 52, tone(0.6f), 0.5f)
                grain(0.3f)
            }
            9 -> { // Grain: one deep color, lit from a corner, with film texture
                wash(color, mix(color, 0xFF000000.toInt(), 0.45f), w * 0.2f, 0f, w * 0.8f, h)
                blob(w * 0.18f, h * 0.12f, u * 80, mix(color, 0xFFFFFFFF.toInt(), 0.35f), 0.85f)
                grain(0.75f)
            }
            10 -> { // Arch: a window with a sun
                c.drawColor(mix(CREAM, 0xFFEADFCF.toInt(), 0.7f))
                val half = w * 0.307f
                val spring = h * 0.2f + half * 0.95f
                c.drawPath(Path().apply {
                    moveTo(w / 2 - half, h); lineTo(w / 2 - half, spring)
                    arcTo(RectF(w / 2 - half, spring - half, w / 2 + half, spring + half), 180f, 180f)
                    lineTo(w / 2 + half, h); close()
                }, paint(tone(0.17f)))
                c.drawCircle(w / 2, h * 0.35f, u * 6f, paint(tone(0.45f)))
                c.drawLine(w / 2 - half, h * 0.89f, w / 2 + half, h * 0.89f, line(tone(0.35f), u * 0.37f, 0.6f))
                grain(0.18f)
            }
            11 -> { // Halo: a ring of light in the dark
                c.drawColor(mix(0xFF0C0D0F.toInt(), color, 0.12f))
                blob(w / 2, h / 2, u * 75, mix(0xFF111214.toInt(), color, 0.4f), 1f)
                val r = u * 37
                val glow = mix(color, 0xFFFFFFFF.toInt(), 0.4f)
                c.drawCircle(w / 2, h / 2, r, soft(line(glow, u * 4f, 0.5f), u * 5f))
                c.drawCircle(w / 2, h / 2, r, soft(line(glow, u * 1.4f, 0.7f), u * 1.6f))
                c.drawCircle(w / 2, h / 2, r, line(mix(color, 0xFFFFFFFF.toInt(), 0.78f), u * 0.5f, 0.95f))
                grain(0.4f)
            }
            12 -> { // Topo: contour lines from two corners
                bg(0.03f)
                fun ring(cx: Float, cy: Float, rad: Float, a1: Float, a2: Float) = Path().apply {
                    for (k in 0..120) {
                        val t = k / 120f * 6.2832f
                        val q = rad * (1 + 0.12f * sin(3 * t + a1) + 0.07f * sin(5 * t + a2))
                        val x = cx + cos(t) * q * 1.15f
                        val y = cy + sin(t) * q
                        if (k == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                fun hill(cx: Float, cy: Float, count: Int, gap: Float) {
                    val a1 = rf(0f, 6f)
                    val a2 = rf(0f, 6f)
                    for (k in 1..count) c.drawPath(ring(cx, cy, k * gap, a1, a2), line(tone(if (k % 3 == 0) 0.45f else 0.3f), u * if (k % 3 == 0) 0.37f else 0.26f, 0.85f))
                }
                hill(w * 0.78f, h * 0.2f, 9, u * 7f)
                hill(w * 0.11f, h * 0.89f, 7, u * 6.3f)
            }
            13 -> { // Ripple: rings spreading from a corner
                bg(0.05f)
                var rad = u * 15
                var i = 0
                val far = hypot(w, h)
                while (rad < far) {
                    c.drawCircle(0f, h, rad, line(tone(if (i % 2 == 1) 0.3f else 0.45f), u * if (i % 2 == 1) 0.3f else 0.44f, 0.8f * (1f - rad / far * 0.65f)))
                    rad += u * 9.6f; i++
                }
            }
            14 -> { // Olive: a branch across the foot of the card
                c.drawColor(mix(CREAM, 0xFFECE5D4.toInt(), 0.6f))
                val k = w / 270f
                fun px(x: Float) = x * k
                fun py(y: Float) = h - (338f - y) * k
                c.drawPath(Path().apply { moveTo(px(40f), py(332f)); quadTo(px(120f), py(300f), px(222f), py(220f)) }, line(tone(0.55f), k * 1.4f))
                listOf(
                    floatArrayOf(62f, 323f, 14f), floatArrayOf(76f, 318f, -70f), floatArrayOf(98f, 308f, 22f), floatArrayOf(116f, 298f, -76f),
                    floatArrayOf(140f, 284f, 12f), floatArrayOf(156f, 273f, -84f), floatArrayOf(178f, 257f, 4f), floatArrayOf(194f, 245f, -90f), floatArrayOf(218f, 223f, -42f)
                ).forEach { l ->
                    c.save(); c.translate(px(l[0]), py(l[1])); c.rotate(l[2]); c.scale(k, k)
                    c.drawPath(Path().apply { moveTo(0f, 0f); quadTo(13f, -8f, 29f, 0f); quadTo(13f, 8f, 0f, 0f); close() }, paint(tone(0.42f), 0.92f))
                    c.drawLine(2f, 0f, 24f, 0f, line(tone(0.2f), 0.7f, 0.8f))
                    c.restore()
                }
                for (o in listOf(128f to 302f, 168f to 276f)) c.drawOval(RectF(px(o.first - 4), py(o.second - 5), px(o.first + 4), py(o.second + 5)), paint(tone(0.75f)))
                grain(0.18f)
            }
            15 -> { // Dusk: a warm sky over soft hills
                c.drawRect(0f, 0f, w, h, Paint().apply {
                    isDither = true
                    shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(0xFFF6E7D8.toInt(), 0xFFF0CDB4.toInt(), 0xFFE6AE93.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
                })
                c.drawCircle(w * 0.733f, h * 0.58f, u * 11, paint(0xFFFBE5C8.toInt(), 0.95f))
                c.drawPath(wave(h * 0.686f, u * 3f, 1.2f, 1f, true), paint(tone(0.35f)))
                c.drawPath(wave(h * 0.775f, u * 3.7f, 0.9f, 3f, true), paint(tone(0.55f)))
                c.drawPath(wave(h * 0.876f, u * 2.6f, 1.4f, 5f, true), paint(tone(0.8f)))
                grain(0.25f)
            }
            else -> { // Cross of light
                // Smaller and higher than in the launcher, so the verse fits underneath.
                val cy = FaithScenes.lightCrossY(h.toInt(), u, inset)
                sky(0.86f, 1f)
                glow(w / 2, cy, u * 60, 0f, 120)
                rays(w / 2, cy - u * 4, 32, h * 0.9f, 0f, 22)
                c.drawPath(cross(w / 2, cy, u * 34, u * 3.4f, u * 21), soft(fill(0f, 130), u * 4))
                c.drawPath(cross(w / 2, cy, u * 34, u * 1.1f, u * 20), fill(0f))
            }
        }
    }
}

/** Colour mixing in Oklab, where the shades between two colours keep their hue instead of turning grey. */
internal object Oklab {
    private val LINEAR = FloatArray(256) {
        val c = it / 255f
        if (c <= 0.04045f) c / 12.92f else Math.pow(((c + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    }

    private fun encode(linear: Float): Int {
        val c = linear.coerceIn(0f, 1f)
        val s = if (c <= 0.0031308f) c * 12.92f else 1.055f * Math.pow(c.toDouble(), 1.0 / 2.4).toFloat() - 0.055f
        return (s * 255f + 0.5f).toInt().coerceIn(0, 255)
    }

    fun blend(from: Int, to: Int, amount: Float): Int {
        val t = amount.coerceIn(0f, 1f)
        if (t <= 0f) return from or 0xFF000000.toInt()
        if (t >= 1f) return to or 0xFF000000.toInt()
        val a = toLab(from)
        val b = toLab(to)
        return fromLab(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t)
    }

    private fun toLab(color: Int): FloatArray {
        val r = LINEAR[(color shr 16) and 0xFF]
        val g = LINEAR[(color shr 8) and 0xFF]
        val b = LINEAR[color and 0xFF]
        val l = Math.cbrt((0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b).toDouble()).toFloat()
        val m = Math.cbrt((0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b).toDouble()).toFloat()
        val s = Math.cbrt((0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b).toDouble()).toFloat()
        return floatArrayOf(
            0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s,
            1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s,
            0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s,
        )
    }

    private fun fromLab(lightness: Float, a: Float, b: Float): Int {
        val l = lightness + 0.3963377774f * a + 0.2158037573f * b
        val m = lightness - 0.1055613458f * a - 0.0638541728f * b
        val s = lightness - 0.0894841775f * a - 1.2914855480f * b
        val l3 = l * l * l
        val m3 = m * m * m
        val s3 = s * s * s
        val r = 4.0767416621f * l3 - 3.3077115913f * m3 + 0.2309699292f * s3
        val g = -1.2684380046f * l3 + 2.6097574011f * m3 - 0.3413193965f * s3
        val bl = -0.0041960863f * l3 - 0.7034186147f * m3 + 1.7076127010f * s3
        return (0xFF shl 24) or (encode(r) shl 16) or (encode(g) shl 8) or encode(bl)
    }
}
