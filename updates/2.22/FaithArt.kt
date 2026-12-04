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
import android.util.LruCache
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Faith backgrounds for shared verse images, ported from Themed Launcher's ArtRenderer (styles 47, 48,
 * 51, 52, 55 and 59): the faith pictures that carry no verse of their own, so the shared verse is the
 * only text on the card. Every colour is the page cream, the accent, or an Oklab tone between them.
 *
 * Pictures are cached by (style, accent, size), so moving a slider in the share sheet never redraws
 * the background; only the first frame of a new style or size does the work. [render] is safe to call
 * from a background thread.
 */
object FaithArt {
    /** Names in the order they are offered. Saved settings store the index, so only ever append. */
    val NAMES = listOf("Cross at dawn", "Three crosses", "Crosses", "Stained glass", "Ichthys", "Cross of light")

    /** The page colour the launcher uses too (#FCFBF4). */
    const val CREAM = 0xFFFCFBF4.toInt()

    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** True when [style] at this size and accent is already drawn, so callers can skip a placeholder. */
    fun isCached(style: Int, accent: Int, width: Int, height: Int) = cache.get(key(style, accent, width, height)) != null

    /** The picture for [style] (an index into [NAMES]) at [width] x [height]. Never recycle the result: it is shared. */
    fun render(style: Int, accent: Int, width: Int, height: Int): Bitmap {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val k = key(style, accent, w, h)
        cache.get(k)?.let { return it }
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Art(Canvas(bitmap), w.toFloat(), h.toFloat(), style.coerceIn(0, NAMES.lastIndex), accent).draw()
        cache.put(k, bitmap)
        return bitmap
    }

    /**
     * How dark the picture is behind the middle of the card, 0 (cream) to 1 (accent). Lets "Auto" text
     * colour pick light or dark text without sampling pixels.
     */
    fun middleTone(style: Int): Float = when (style) {
        0 -> 0.25f // Cross at dawn: pale sky
        1 -> 0.45f // Three crosses: dusk sky
        2 -> 0.1f // Crosses: cream with a pattern
        3 -> 0.45f // Stained glass: mixed panes
        4 -> 0.08f // Ichthys: cream with fish
        else -> 0.92f // Cross of light: deep accent
    }

    private fun key(style: Int, accent: Int, w: Int, h: Int) = "$style/$accent/$w/$h"
}

private class Art(val c: Canvas, val w: Float, val h: Float, val style: Int, accent: Int) {
    /** One hundredth of the shorter side, so pictures keep their look at any size. */
    val u = min(w, h) / 100f
    /** A fixed seed: the same style always draws the same picture, so nothing shifts between frames. */
    val r = Random(7 * 31 + style)
    val ramp = IntArray(256) { blend(FaithArt.CREAM, accent, it / 255f) }

    fun tone(t: Float) = ramp[(t.coerceIn(0f, 1f) * 255).toInt()]
    fun rf(a: Float, b: Float) = a + r.nextFloat() * (b - a)
    fun fill(t: Float, alpha: Int = 255) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tone(t)
        this.alpha = alpha
        isDither = true
    }
    fun stroke(t: Float, width: Float, alpha: Int = 255) = fill(t, alpha).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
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

    fun field(scale: Int, toneAt: (Float, Float) -> Float) {
        val fw = (w / scale).toInt().coerceAtLeast(1)
        val fh = (h / scale).toInt().coerceAtLeast(1)
        val pixels = IntArray(fw * fh)
        for (y in 0 until fh) for (x in 0 until fw) pixels[y * fw + x] = tone(toneAt(x * scale.toFloat(), y * scale.toFloat()))
        val small = Bitmap.createBitmap(pixels, fw, fh, Bitmap.Config.ARGB_8888)
        c.drawBitmap(small, null, RectF(0f, 0f, w, h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
        small.recycle()
    }

    fun rotated(degrees: Float, x: Float, y: Float, block: () -> Unit) {
        c.save()
        c.rotate(degrees, x, y)
        block()
        c.restore()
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
                cx, cy, radius.coerceAtLeast(1f),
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
            shader = RadialGradient(cx, cy, length.coerceAtLeast(1f), clear or (alpha shl 24), clear, Shader.TileMode.CLAMP)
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
                    moveTo(0f, h)
                    lineTo(0f, h * 0.7f)
                    cubicTo(w * 0.25f, h * 0.68f, w * 0.35f, h * 0.6f, w * 0.5f, h * 0.6f)
                    cubicTo(w * 0.65f, h * 0.6f, w * 0.75f, h * 0.68f, w, h * 0.7f)
                    lineTo(w, h)
                    close()
                }
                c.drawPath(hill, fill(1f))
                c.drawPath(cross(w / 2, h * 0.6f - u * 12, u * 26, u * 2f), fill(1f))
                c.drawPath(cross(w / 2 - u * 19, h * 0.625f - u * 9, u * 19, u * 1.6f), fill(1f))
                c.drawPath(cross(w / 2 + u * 19, h * 0.625f - u * 9, u * 19, u * 1.6f), fill(1f))
                repeat(5) { bird(rf(w * 0.15f, w * 0.85f), rf(h * 0.2f, h * 0.4f), u * rf(1.2f, 2.2f), 0.85f) }
            }
            2 -> { // Crosses
                bg(0.04f)
                val step = u * 12
                var row = 0
                var y = step / 2
                while (y < h + step) {
                    var x = if (row % 2 == 0) step / 2 else step
                    while (x < w + step) {
                        c.drawPath(cross(x, y, u * 5, u * 1f, u * 3.4f), fill(if (row % 2 == 0) 0.55f else 0.32f))
                        c.drawCircle(x + step / 2, y + step * 0.375f, u * 0.45f, fill(0.25f))
                        x += step
                    }
                    y += step * 0.75f
                    row++
                }
            }
            3 -> { // Stained glass
                val cell = u * 9
                val cx = w / 2
                val armY = h * 0.3f
                fun pointX(ix: Int, iy: Int) = (ix + 0.15f + hash(ix, iy, 7) * 0.7f) * cell
                fun pointY(ix: Int, iy: Int) = (iy + 0.15f + hash(ix, iy, 11) * 0.7f) * cell
                field(2) { x, y ->
                    val gx = floor(x / cell).toInt()
                    val gy = floor(y / cell).toInt()
                    var d1 = Float.MAX_VALUE
                    var d2 = Float.MAX_VALUE
                    var bx = 0
                    var by = 0
                    for (oy in -1..1) for (ox in -1..1) {
                        val d = hypot(pointX(gx + ox, gy + oy) - x, pointY(gx + ox, gy + oy) - y)
                        if (d < d1) {
                            d2 = d1
                            d1 = d
                            bx = gx + ox
                            by = gy + oy
                        } else if (d < d2) {
                            d2 = d
                        }
                    }
                    if (d2 - d1 < u * 0.8f) {
                        0.97f
                    } else {
                        val px = pointX(bx, by)
                        val py = pointY(bx, by)
                        val inCross = (abs(px - cx) < u * 6 && py > h * 0.12f && py < h * 0.72f) ||
                            (abs(py - armY) < u * 6 && abs(px - cx) < u * 22)
                        if (inCross) {
                            0.02f + hash(bx, by, 3) * 0.06f
                        } else {
                            val near = (1f - hypot(px - cx, py - armY) / (h * 0.6f)).coerceIn(0f, 1f)
                            0.25f + hash(bx, by, 5) * 0.55f - near * 0.2f
                        }
                    }
                }
                glow(cx, armY, u * 40, 0f, 110)
            }
            4 -> { // Ichthys
                bg(0.06f)
                var y = u * 3
                while (y < h) {
                    ridge(y, u * 0.6f, 4f + rf(0f, 2f), 0.08f + rf(0f, 0.05f), bottom = y + u * 5)
                    y += u * 5
                }
                val step = u * 15
                var row = 0
                var fy = step / 2
                while (fy < h + step) {
                    var fx = if (row % 2 == 0) step / 2 else step
                    while (fx < w + step) {
                        val s = u * rf(3f, 4.6f)
                        val px = fx + rf(-u * 2, u * 2)
                        val py = fy + rf(-u * 2, u * 2)
                        val turn = if (row % 2 == 0) 0f else 180f
                        val t = rf(0.4f, 0.7f)
                        rotated(turn, px, py) { c.drawPath(ichthys(px, py, s), stroke(t, u * 0.55f)) }
                        fx += step
                    }
                    fy += step * 0.8f
                    row++
                }
            }
            else -> { // Cross of light
                sky(0.86f, 1f)
                glow(w / 2, h * 0.42f, u * 70, 0f, 120)
                rays(w / 2, h * 0.36f, 32, h * 0.8f, 0f, 22)
                c.drawPath(cross(w / 2, h * 0.42f, u * 46, u * 4f, u * 28), soft(fill(0f, 130), u * 5))
                c.drawPath(cross(w / 2, h * 0.42f, u * 46, u * 1.3f, u * 26), fill(0f))
            }
        }
    }
}

// ---- Oklab mixing, the same maths as Themed Launcher's IconEngine, so the tones match the launcher ----

private fun opaque(color: Int): Int = color or 0xFF000000.toInt()

private fun blend(from: Int, to: Int, amount: Float): Int {
    val t = amount.coerceIn(0f, 1f)
    if (t <= 0f) return opaque(from)
    if (t >= 1f) return opaque(to)
    val a = toOklab(from)
    val b = toOklab(to)
    return fromOklab(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t)
}

private val LINEAR = FloatArray(256) {
    val c = it / 255f
    if (c <= 0.04045f) c / 12.92f else Math.pow(((c + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
}

private fun encode(linear: Float): Int {
    val c = linear.coerceIn(0f, 1f)
    val s = if (c <= 0.0031308f) c * 12.92f else 1.055f * Math.pow(c.toDouble(), 1.0 / 2.4).toFloat() - 0.055f
    return (s * 255f + 0.5f).toInt().coerceIn(0, 255)
}

private fun toOklab(color: Int): FloatArray {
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

private fun fromOklab(lightness: Float, a: Float, b: Float): Int {
    val l = lightness + 0.3963377774f * a + 0.2158037573f * b
    val m = lightness - 0.1055613458f * a - 0.0638541728f * b
    val s = lightness - 0.0894841775f * a - 1.2914855480f * b
    val r = 4.0767416621f * (l * l * l) - 3.3077115913f * (m * m * m) + 0.2309699292f * (s * s * s)
    val g = -1.2684380046f * (l * l * l) + 2.6097574011f * (m * m * m) - 0.3413193965f * (s * s * s)
    val bl = -0.0041960863f * (l * l * l) - 0.7034186147f * (m * m * m) + 1.7076127010f * (s * s * s)
    return (0xFF shl 24) or (encode(r) shl 16) or (encode(g) shl 8) or encode(bl)
}
