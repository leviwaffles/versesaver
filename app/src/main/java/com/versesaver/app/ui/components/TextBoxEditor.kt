package com.versesaver.app.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.versesaver.app.share.CardLook
import com.versesaver.app.share.GoldenSpiral
import kotlin.math.abs
import kotlin.math.hypot

/** The words placed by hand, starting from where they are now ([box]: left, top, right, bottom as shares). */
fun CardLook.placedFrom(box: FloatArray?): CardLook {
    if (free) return this
    val b = box ?: floatArrayOf(0.1f, 0.3f, 0.9f, 0.6f)
    return copy(
        free = true,
        boxX = ((b[0] + b[2]) / 2f).coerceIn(0.1f, 0.9f),
        boxY = ((b[1] + b[3]) / 2f).coerceIn(0.1f, 0.9f),
        boxW = (b[2] - b[0]).coerceIn(0.2f, 1f),
        boxH = ((b[3] - b[1]) * 1.08f).coerceIn(0.08f, 1f)
    )
}

/**
 * Over the card preview: press and hold to place the words by hand. While placing, the golden
 * lines show (1/φ², 1/φ and their mirrors), the words' box can be dragged and its corners pulled
 * to resize it, and both snap gently to the golden lines with a light tick. A tap outside the box
 * finishes. Pulling a side's handle moves only that side. The Fibonacci spiral, when chosen, is drawn
 * here as a guide. With a picture behind the words, dragging or pinching the card moves and zooms it
 * ([onPicture] gets the drag as shares of the card, and the zoom).
 */
@Composable
fun TextBoxEditor(
    look: CardLook,
    shownBox: FloatArray?,
    editing: Boolean,
    onEditing: (Boolean) -> Unit,
    onChange: (CardLook) -> Unit,
    modifier: Modifier = Modifier,
    /** The spiral's color, and its angle and flip while the Spiral Dial is moving it (null = as saved). */
    spiralColor: Color = Color.White,
    pose: SpiralPose? = null,
    onPicture: ((dx: Float, dy: Float, zoom: Float) -> Unit)? = null
) {
    val view = LocalView.current
    val lookNow by rememberUpdatedState(look)
    val boxNow by rememberUpdatedState(shownBox)
    val change by rememberUpdatedState(onChange)
    val setEditing by rememberUpdatedState(onEditing)
    val accent = MaterialTheme.colorScheme.primary
    val movePicture by rememberUpdatedState(onPicture)
    // The golden line each axis is held to right now (for the tick and the highlight).
    var snapX by remember { mutableStateOf<Float?>(null) }
    var snapY by remember { mutableStateOf<Float?>(null) }

    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    Canvas(
        modifier
            .semantics { contentDescription = if (editing) "Placing the words. Drag to move, pull a corner or a side to resize, tap outside to finish." else "Preview of the image. Press and hold to place the words by hand." }
            .pointerInput(editing) {
                detectTapGestures(
                    onLongPress = {
                        if (!editing) {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            change(lookNow.placedFrom(boxNow))
                            setEditing(true)
                        }
                    },
                    onTap = { p ->
                        if (editing) {
                            val l = lookNow
                            val inside = abs(p.x / size.width - l.boxX) <= l.boxW / 2 + 0.05f && abs(p.y / size.height - l.boxY) <= l.boxH / 2 + 0.05f
                            if (!inside) { setEditing(false); snapX = null; snapY = null }
                        }
                    }
                )
            }
            .pointerInput(editing, onPicture != null) {
                if (editing || movePicture == null) return@pointerInput
                detectTransformGestures { _, pan, zoom, _ -> movePicture?.invoke(pan.x / size.width, pan.y / size.height, zoom) }
            }
            .pointerInput(editing) {
                if (!editing) return@pointerInput
                // What a drag does: move the box, or resize it from a corner (signs say which).
                var resizing = false
                var side = false // one side only: sx or sy says which, the other is 0
                var edge = 0f
                var sx = 1f
                var sy = 1f
                var x = 0f; var y = 0f; var bw = 0f; var bh = 0f
                val T = 0.012f // how close counts as on a line: light, so it never feels stuck
                val lines = GoldenSpiral.LINES
                val sizes = floatArrayOf(0.236f, 0.382f, 0.5f, 0.618f, 0.764f, 1f)
                /** [v] held to the nearest golden line within reach of the center or either edge. */
                fun snapPos(v: Float, half: Float): Pair<Float, Float?> {
                    if (!lookNow.snap) return v to null // snapping switched off: move freely
                    var best = v; var bestD = T; var line: Float? = null
                    for (g in lines) {
                        val dc = abs(v - g); if (dc < bestD) { bestD = dc; best = g; line = g }          // center on the line
                        val dl = abs(v - half - g); if (dl < bestD) { bestD = dl; best = g + half; line = g } // left or top edge
                        val dr = abs(v + half - g); if (dr < bestD) { bestD = dr; best = g - half; line = g } // right or bottom edge
                    }
                    return best to line
                }
                fun snapSize(v: Float): Float { if (lookNow.snap) for (g in sizes) if (abs(v - g) < T) return g; return v }
                detectDragGestures(
                    onDragStart = { p ->
                        val l = lookNow
                        x = l.boxX; y = l.boxY; bw = l.boxW; bh = l.boxH
                        val cornerR = 32.dp.toPx()
                        val corners = listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f)
                        val hit = corners.firstOrNull { (cx, cy) ->
                            hypot(p.x - (x + cx * bw / 2) * size.width, p.y - (y + cy * bh / 2) * size.height) < cornerR
                        }
                        resizing = hit != null
                        if (hit != null) { sx = hit.first; sy = hit.second }
                        // Near the middle of a side (or anywhere along it): that side alone.
                        side = false
                        if (hit == null) {
                            val px = p.x / size.width
                            val py = p.y / size.height
                            val rx = 24.dp.toPx() / size.width
                            val ry = 24.dp.toPx() / size.height
                            val alongX = abs(px - x) <= bw / 2
                            val alongY = abs(py - y) <= bh / 2
                            // A small box keeps room in its middle to be dragged by.
                            val inX = minOf(rx, bw / 5)
                            val inY = minOf(ry, bh / 5)
                            fun nearSide(v: Float, at: Float, outward: Float, r: Float, inner: Float): Boolean { val d = (v - at) * outward; return d <= r && d >= -inner }
                            val found = when {
                                alongY && nearSide(px, x - bw / 2, -1f, rx, inX) -> -1f to 0f
                                alongY && nearSide(px, x + bw / 2, 1f, rx, inX) -> 1f to 0f
                                alongX && nearSide(py, y - bh / 2, -1f, ry, inY) -> 0f to -1f
                                alongX && nearSide(py, y + bh / 2, 1f, ry, inY) -> 0f to 1f
                                else -> null
                            }
                            if (found != null) {
                                side = true; sx = found.first; sy = found.second
                                edge = if (sx != 0f) x + sx * bw / 2 else y + sy * bh / 2
                            }
                        }
                    },
                    onDragEnd = { snapX = null; snapY = null },
                    onDragCancel = { snapX = null; snapY = null }
                ) { ch, d ->
                    ch.consume()
                    val dx = d.x / size.width
                    val dy = d.y / size.height
                    val l = lookNow
                    if (side) {
                        // The opposite side stays put; this one follows the finger and catches on the golden lines.
                        val least = if (sx != 0f) 0.2f else 0.08f
                        val fixed = if (sx != 0f) l.boxX - sx * l.boxW / 2 else l.boxY - sy * l.boxH / 2
                        val sign = if (sx != 0f) sx else sy
                        edge = (edge + if (sx != 0f) dx else dy).let { if (sign > 0) it.coerceIn((fixed + least).coerceAtMost(1f), 1f) else it.coerceIn(0f, (fixed - least).coerceAtLeast(0f)) }
                        val line = if (l.snap) lines.firstOrNull { abs(edge - it) < T && abs(it - fixed) >= least } else null
                        val at = line ?: edge
                        val length = abs(at - fixed)
                        val mid = (at + fixed) / 2
                        if (sx != 0f) {
                            if (line != null && line != snapX) tick()
                            snapX = line
                            change(l.copy(boxW = length, boxX = mid))
                        } else {
                            if (line != null && line != snapY) tick()
                            snapY = line
                            change(l.copy(boxH = length, boxY = mid))
                        }
                    } else if (resizing) {
                        // From the center, so the words stay where they are while the box grows.
                        bw = (bw + 2 * dx * sx).coerceIn(0.2f, 1f)
                        bh = (bh + 2 * dy * sy).coerceIn(0.08f, 1f)
                        val w2 = snapSize(bw); val h2 = snapSize(bh)
                        val nx = if (w2 != bw) w2 else null; val ny = if (h2 != bh) h2 else null
                        if ((nx != null && nx != snapX) || (ny != null && ny != snapY)) tick()
                        snapX = nx; snapY = ny
                        change(l.copy(boxW = w2, boxH = h2, boxX = l.boxX.coerceIn(w2 / 2, 1 - w2 / 2), boxY = l.boxY.coerceIn(h2 / 2, 1 - h2 / 2)))
                    } else {
                        x = (x + dx).coerceIn(l.boxW / 2, 1 - l.boxW / 2)
                        y = (y + dy).coerceIn(l.boxH / 2, 1 - l.boxH / 2)
                        val (px, lx) = snapPos(x, l.boxW / 2)
                        val (py, ly) = snapPos(y, l.boxH / 2)
                        if ((lx != null && lx != snapX) || (ly != null && ly != snapY)) tick()
                        snapX = lx; snapY = ly
                        change(l.copy(boxX = px, boxY = py))
                    }
                }
            }
    ) {
        val l = look
        val W = size.width
        val H = size.height
        // The Fibonacci spiral as a guide (when it isn't already drawn on the card itself).
        // While the dial is out it is always drawn here, so it can turn smoothly.
        if (l.spiral != GoldenSpiral.Mode.OFF && (!l.spiralOnCard || pose != null)) {
            drawIntoCanvas { c ->
                fun pen(width: Float) = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.STROKE; color = spiralColor.copy(alpha = 0.4f).toArgb(); strokeWidth = width
                }
                GoldenSpiral.draw(
                    c.nativeCanvas, W, H, l.spiral, pose?.turn ?: l.spiralTurn.toFloat(), pen(1.5.dp.toPx()), pen(0.5.dp.toPx()),
                    flip = pose?.flip ?: if (l.spiral == GoldenSpiral.Mode.UPSIDE_DOWN) -1f else 1f
                )
            }
        }
        // The golden lines show whenever they're switched on (fainter until the words are being placed;
        // never on the image itself): strong at 1/φ² and 1/φ, faint at 1/φ³ and its mirror, and the one
        // being held to drawn bolder. Each is a dark line under a light one, to show on any picture.
        val faint = if (editing) 1f else 0.4f
        fun guide(a: Offset, b: Offset, strong: Boolean, held: Boolean) {
            val wide = if (held) 2.5.dp.toPx() else if (editing) 1.dp.toPx() else 0.6.dp.toPx()
            val rim = if (editing) 2.dp.toPx() else 0.8.dp.toPx()
            val dash = if (strong || held) null else PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
            drawLine(Color.Black.copy(alpha = 0.35f * faint), a, b, strokeWidth = wide + rim, pathEffect = dash)
            drawLine((if (held) accent else Color.White).copy(alpha = (if (strong || held) 0.9f else 0.55f) * faint), a, b, strokeWidth = wide, pathEffect = dash)
        }
        for (g in GoldenSpiral.LINES) {
            if (g == 0.5f || !l.guides) continue
            val strong = g == 0.382f || g == 0.618f
            guide(Offset(g * W, 0f), Offset(g * W, H), strong, snapX == g)
            guide(Offset(0f, g * H), Offset(W, g * H), strong, snapY == g)
        }
        if (!editing) return@Canvas
        // The words' box, dashed, with a handle at each corner.
        val left = (l.boxX - l.boxW / 2) * W
        val top = (l.boxY - l.boxH / 2) * H
        val bw = l.boxW * W
        val bh = l.boxH * H
        val dashBox = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx()))
        drawRect(Color.Black.copy(alpha = 0.4f), Offset(left, top), Size(bw, bh), style = Stroke(3.dp.toPx(), pathEffect = dashBox))
        drawRect(Color.White, Offset(left, top), Size(bw, bh), style = Stroke(1.5.dp.toPx(), pathEffect = dashBox))
        for (cx in listOf(left, left + bw)) for (cy in listOf(top, top + bh)) {
            drawCircle(Color.Black.copy(alpha = 0.3f), 8.dp.toPx(), Offset(cx, cy))
            drawCircle(Color.White, 6.5.dp.toPx(), Offset(cx, cy))
            drawCircle(accent, 6.5.dp.toPx(), Offset(cx, cy), style = Stroke(2.dp.toPx()))
        }
        // A short bar in the middle of each side: pull it to move that side alone.
        val long = 22.dp.toPx()
        val thick = 6.dp.toPx()
        fun bar(cx: Float, cy: Float, w: Float, h: Float) {
            val r = androidx.compose.ui.geometry.CornerRadius(minOf(w, h) / 2)
            val g = 1.5.dp.toPx()
            drawRoundRect(Color.Black.copy(alpha = 0.3f), Offset(cx - w / 2 - g, cy - h / 2 - g), Size(w + 2 * g, h + 2 * g), r)
            drawRoundRect(Color.White, Offset(cx - w / 2, cy - h / 2), Size(w, h), r)
            drawRoundRect(accent, Offset(cx - w / 2, cy - h / 2), Size(w, h), r, style = Stroke(1.5.dp.toPx()))
        }
        if (bh > long * 1.6f) for (cx in listOf(left, left + bw)) bar(cx, top + bh / 2, thick, long)
        if (bw > long * 1.6f) for (cy in listOf(top, top + bh)) bar(left + bw / 2, cy, long, thick)
    }
}
