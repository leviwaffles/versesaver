package com.versesaver.app.ui.components

import android.graphics.DashPathEffect
import android.graphics.Paint
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.versesaver.app.share.GoldenSpiral
import com.versesaver.app.share.SpiralMagnet
import com.versesaver.app.ui.theme.PlexMono
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Ease-out cubic. */
private val EaseOutCubic: Easing = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)
private const val SETTLE_MS = 144
private const val COIN_MS = 233
private const val PAUSE_MS = 233L
private const val DOUBLE_TAP_MS = 250L
private const val AUTO_CLOSE_MS = 3000L
private const val COIN_DEGREES_PER_PX = 1.6f

/** What the overlay shows this instant: its angle, and 1 (upright) to −1 (inverted) while the coin turns over. */
data class SpiralPose(val turn: Float, val flip: Float)

/** Opens the dial on a long press anywhere on a bar, even over its buttons, whose own taps still work. */
fun Modifier.longPressAnywhere(enabled: Boolean, onLongPress: () -> Unit): Modifier = if (!enabled) this else pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val lifted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
            }
            true
        }
        if (lifted == null) {
            onLongPress()
            // The finger is still down: its lift must not also press the button under it.
            do { val e = awaitPointerEvent(PointerEventPass.Initial); e.changes.forEach { it.consume() } } while (e.changes.any { it.pressed })
        }
    }
}

/**
 * The dial in its sheet: soft elevation, 8 dp corners. Closes after three seconds without a touch or
 * on a swipe down. [onPose] follows every movement; [onTurn] and [onMode] are told where it comes to rest.
 */
@Composable
fun SpiralDialSheet(
    turn: Int, mode: GoldenSpiral.Mode, onPose: (SpiralPose) -> Unit, onTurn: (Int) -> Unit, onMode: (GoldenSpiral.Mode) -> Unit,
    onDismiss: () -> Unit, modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val close by rememberUpdatedState(onDismiss)
    val slide = remember { Animatable(0f) }
    var fingers by remember { mutableIntStateOf(0) }
    var lastTouch by remember { mutableLongStateOf(0L) }
    LaunchedEffect(fingers, lastTouch) { if (fingers == 0) { delay(AUTO_CLOSE_MS); close() } }
    val away = with(LocalDensity.current) { 55.dp.toPx() }
    Surface(
        modifier = modifier
            .offset { IntOffset(0, slide.value.roundToInt()) }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        fingers = e.changes.count { it.pressed }
                        lastTouch = android.os.SystemClock.uptimeMillis()
                    }
                }
            }
            // Swipe down on the sheet itself (the dial and coin take their own touches).
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var y = 0f
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        y = (y + c.positionChange().y).coerceAtLeast(0f)
                        c.consume()
                        scope.launch { slide.snapTo(y) }
                    }
                    if (y > away) close() else scope.launch { slide.animateTo(0f, tween(SETTLE_MS, easing = EaseOutCubic)) }
                }
            },
        shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp), color = MaterialTheme.colorScheme.background, shadowElevation = 13.dp
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 34.dp, end = 34.dp, top = 13.dp, bottom = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(width = 34.dp, height = 3.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline))
            Spacer(Modifier.height(21.dp))
            SpiralDial(turn, mode, onPose, onTurn, onMode)
        }
    }
}

/**
 * The Spiral Dial: a fixed track with the four quarter turns, a knurled ring that turns the spiral and
 * holds at each quarter, and a coin in the middle that flips it over (tap or flick) or sets its
 * reflection (double tap).
 */
@Composable
fun SpiralDial(turn: Int, mode: GoldenSpiral.Mode, onPose: (SpiralPose) -> Unit, onTurn: (Int) -> Unit, onMode: (GoldenSpiral.Mode) -> Unit) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val pose by rememberUpdatedState(onPose)
    val rest by rememberUpdatedState(onTurn)
    val setMode by rememberUpdatedState(onMode)
    val ring = remember { Animatable(turn.toFloat()) }            // what shows; runs past 360 rather than jumping back
    val coin = remember { Animatable(if (mode == GoldenSpiral.Mode.UPSIDE_DOWN) 180f else 0f) }
    var reflecting by remember { mutableStateOf(mode == GoldenSpiral.Mode.BOTH) }
    val reflectingNow by rememberUpdatedState(reflecting)

    // Changed from outside (a setup or a sent card opened): the dial takes it up.
    LaunchedEffect(turn) { if (!ring.isRunning && SpiralMagnet.stop(SpiralMagnet.nearest(ring.value.toDouble())) != turn) ring.snapTo(turn.toFloat()) }
    LaunchedEffect(mode) {
        if (mode == GoldenSpiral.Mode.OFF) return@LaunchedEffect
        reflecting = mode == GoldenSpiral.Mode.BOTH
        val down = Math.floorMod((coin.value / 180f).roundToInt(), 2) == 1
        if (!reflecting && !coin.isRunning && down != (mode == GoldenSpiral.Mode.UPSIDE_DOWN)) coin.snapTo(if (mode == GoldenSpiral.Mode.UPSIDE_DOWN) 180f else 0f)
    }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { ring.value to coin.value }.collect { (r, c) -> pose(SpiralPose(r, cos(Math.toRadians(c.toDouble())).toFloat())) }
    }
    fun tick() = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    suspend fun settle(to: Int) {
        ring.animateTo(to.toFloat(), tween(SETTLE_MS, easing = EaseOutCubic))
        rest(SpiralMagnet.stop(to))
    }
    fun inverted(angle: Float) = Math.floorMod((angle / 180f).roundToInt(), 2) == 1
    suspend fun land(target: Float) {
        coin.animateTo(target, tween(COIN_MS, easing = EaseOutCubic))
        reflecting = false
        setMode(if (inverted(target)) GoldenSpiral.Mode.UPSIDE_DOWN else GoldenSpiral.Mode.UPRIGHT)
    }
    fun flip() { tick(); scope.launch { land((coin.value / 180f).roundToInt() * 180f + 180f) } }
    fun reflect() {
        tick()
        reflecting = !reflecting
        setMode(if (reflecting) GoldenSpiral.Mode.BOTH else if (inverted(coin.value)) GoldenSpiral.Mode.UPSIDE_DOWN else GoldenSpiral.Mode.UPRIGHT)
    }
    fun step(by: Int) { scope.launch { tick(); settle(((ring.value / 90f).roundToInt() + by) * 90) } }

    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val shownAngle = Math.floorMod(ring.value.roundToInt(), 360)
    val state = if (reflecting) "Reflection" else if (inverted(coin.value)) "Inverted" else "Upright"
    val coinFill = Color(0xFFFCFBF4)
    val glyphColor = readableOnCream(accent)

    Box(
        Modifier.size(233.dp)
            .semantics {
                contentDescription = "Spiral dial"
                stateDescription = "$shownAngle degrees, $state"
                customActions = listOf(
                    CustomAccessibilityAction("Turn right 90 degrees") { step(1); true },
                    CustomAccessibilityAction("Turn left 90 degrees") { step(-1); true },
                    CustomAccessibilityAction("Flip") { flip(); true },
                    CustomAccessibilityAction(if (reflecting) "Reflection off" else "Reflection on") { reflect(); true }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown() // not ones the coin has taken
                    down.consume()
                    val mid = Offset(size.width / 2f, size.height / 2f)
                    fun angle(p: Offset) = Math.toDegrees(atan2((p.y - mid.y).toDouble(), (p.x - mid.x).toDouble()))
                    var raw = SpiralMagnet.rawFor(ring.value.toDouble())
                    var near = SpiralMagnet.nearest(raw)
                    var last = angle(down.position)
                    var pause: Job? = null
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        val still = c.positionChange() == Offset.Zero // (reads as zero once consumed)
                        c.consume()
                        // Too close to the middle, the angle means nothing.
                        if (still || hypot(c.position.x - mid.x, c.position.y - mid.y) < 13.dp.toPx()) continue
                        val now = angle(c.position)
                        raw += SpiralMagnet.delta(last, now)
                        last = now
                        val n = SpiralMagnet.nearest(raw)
                        if (n != near) { near = n; tick() }
                        val shown = SpiralMagnet.magnet(raw).toFloat()
                        pause?.cancel()
                        scope.launch { ring.snapTo(shown) }
                        pause = scope.launch {
                            // Held still: it slides to the stop on its own, and the finger goes on from there.
                            delay(PAUSE_MS)
                            raw = near.toDouble()
                            settle(near)
                        }
                    }
                    pause?.cancel()
                    scope.launch { settle(near) }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // The fixed track and its four stops.
        Box(Modifier.size(233.dp).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CircleShape))
        for ((label, at) in listOf("0" to Alignment.TopCenter, "90" to Alignment.CenterEnd, "180" to Alignment.BottomCenter, "270" to Alignment.CenterStart)) {
            Text(label, fontFamily = PlexMono, fontSize = 11.sp, lineHeight = 13.sp, color = muted, modifier = Modifier.align(at).padding(5.dp))
        }
        // The ring: 34 knurls and the dot, turning with the spiral.
        val card = MaterialTheme.colorScheme.surfaceContainerLow
        val knurl = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        Canvas(Modifier.size(178.dp).shadow(3.dp, CircleShape).background(card, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CircleShape).graphicsLayer { rotationZ = ring.value }) {
            val r = size.minDimension / 2
            repeat(34) { i ->
                val a = i / 34.0 * 2 * Math.PI
                val x = cos(a).toFloat()
                val y = sin(a).toFloat()
                drawLine(knurl, Offset(center.x + x * (r - 10.dp.toPx()), center.y + y * (r - 10.dp.toPx())), Offset(center.x + x * (r - 3.dp.toPx()), center.y + y * (r - 3.dp.toPx())), strokeWidth = 1.5.dp.toPx())
            }
            drawCircle(accent, 5.dp.toPx(), Offset(center.x, center.y - r + 24.dp.toPx()))
        }
        // The coin.
        Box(
            Modifier.size(89.dp)
                .pointerInput(Unit) {
                    var waiting: Job? = null
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        var moved = 0f
                        var flicking = false
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) { c.consume(); break }
                            val dy = c.positionChange().y
                            c.consume()
                            moved += dy
                            if (!flicking && abs(moved) > viewConfiguration.touchSlop) { flicking = true; waiting?.cancel(); waiting = null }
                            if (flicking) { val to = coin.value - dy * COIN_DEGREES_PER_PX; scope.launch { coin.snapTo(to) } }
                        }
                        if (flicking) {
                            val target = (coin.value / 180f).roundToInt() * 180f
                            tick()
                            scope.launch { land(target) }
                        } else if (waiting?.isActive == true) {
                            waiting?.cancel(); waiting = null
                            reflect()
                        } else waiting = scope.launch { delay(DOUBLE_TAP_MS); flip() }
                    }
                }
                .graphicsLayer { rotationX = coin.value; cameraDistance = 13f * density }
                .shadow(2.dp, CircleShape).background(coinFill, CircleShape).border(2.dp, accent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(width = 34.dp, height = 55.dp)) {
                drawIntoCanvas { k ->
                    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5.dp.toPx(); strokeCap = Paint.Cap.ROUND; color = glyphColor.toArgb() }
                    k.nativeCanvas.drawPath(GoldenSpiral.glyph(size.width, size.height), line)
                    if (reflectingNow) {
                        k.nativeCanvas.drawPath(GoldenSpiral.glyph(size.width, size.height, upsideDown = true), line)
                        val water = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.dp.toPx(); color = glyphColor.toArgb(); pathEffect = DashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()), 0f) }
                        k.nativeCanvas.drawLine(-13.dp.toPx(), size.height / 2, size.width + 13.dp.toPx(), size.height / 2, water)
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(21.dp))
    Text("$shownAngle° · $state", fontFamily = PlexMono, fontSize = 14.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onBackground)
}

/** The accent, darkened only as far as needed to show on the coin's cream (pale accents). */
private fun readableOnCream(c: Color): Color {
    var out = c
    var step = 0
    while (0.96f / (out.luminance() + 0.05f) < 3f && step++ < 12) out = lerp(out, Color.Black, 0.12f)
    return out
}
