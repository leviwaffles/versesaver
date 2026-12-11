package com.versesaver.app.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp

/**
 * Press and hold an item of a LazyColumn, then drag it to a new place. While dragging, [working] is
 * the order shown; [onDrop][reorderable] is told the new order when the finger lifts. Items only trade
 * places with ones that [sameGroup] says go together (so pinned verses stay above the others).
 *
 * The other items glide from where they were to their new places, and a dropped item glides into
 * its place too.
 */
class Reorder<K : Any>(
    private val list: LazyListState,
    private val scope: CoroutineScope,
    private val sameGroup: (K, K) -> Boolean,
    private val speed: Float,
    private val tick: () -> Unit
) {
    /** The order while a drag is going on (or just after, until the saved order arrives). */
    var working by mutableStateOf<List<K>?>(null)
    var dragging by mutableStateOf<K?>(null)
        private set
    /** How far the dragged item is drawn from its place in the list. */
    var offset by mutableFloatStateOf(0f)
        private set
    /** How far other items are drawn from their places while they glide there. */
    private val shifts = mutableStateMapOf<Any, Float>()
    fun shiftOf(key: Any): Float = shifts[key] ?: 0f

    /** Where in the item the finger is, from its top. */
    private var grab = 0f
    /** After a swap: the layout it was made on, and where everything was drawn just before. */
    private var swappedOn: Any? = null
    private var snap = false
    private var snapTop = 0f
    private val before = HashMap<Any, Float>()

    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var loop: Job? = null

    private fun info(key: Any): LazyListItemInfo? = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    fun start(key: K, order: List<K>, grabY: Float) {
        working = order; dragging = key; offset = 0f; grab = grabY; swappedOn = null; snap = false
        shifts.remove(key)
        if (loop?.isActive != true) loop = scope.launch { frames() }
    }

    /**
     * Moves the dragged item by [dy]. It trades places with the one above or below once it is closer to
     * the place it would take than to its own, so crossing a tall verse means dragging across it (the
     * list scrolls along near the edge), and it never flips straight back.
     */
    fun move(dy: Float) {
        offset += dy
        wake.trySend(Unit)
        val key = dragging ?: return
        val order = working ?: return
        if (snap || list.layoutInfo === swappedOn) return // the last swap hasn't been laid out yet
        val me = info(key) ?: return
        val top = me.offset + offset
        val i = order.indexOf(key)
        val above = order.getOrNull(i - 1)?.takeIf { sameGroup(key, it) }?.let(::info)
        val below = order.getOrNull(i + 1)?.takeIf { sameGroup(key, it) }?.let(::info)
        val upTo = above?.offset?.toFloat()
        val downTo = below?.let { (it.offset + it.size - me.size).toFloat() }
        val (other, slot) = when {
            above != null && upTo != null && top < (upTo + me.offset) / 2f -> above to upTo
            below != null && downTo != null && top > (downTo + me.offset) / 2f -> below to downTo
            else -> return
        }
        @Suppress("UNCHECKED_CAST")
        val to = order.indexOf(other.key as K)
        before.clear()
        list.layoutInfo.visibleItemsInfo.forEach { if (it.key != key) before[it.key] = it.offset + shiftOf(it.key) }
        working = order.toMutableList().apply { removeAt(i); add(to, key) }
        // Everything else stays where it is: the item takes the other's place and the other moves over
        // by the item's height. (Its place is kept on screen, or the item would be let go.)
        val l = list.layoutInfo
        val keep = slot.coerceIn(l.viewportStartOffset - me.size * 0.5f, l.viewportEndOffset - me.size * 0.5f)
        list.requestScrollToItem(me.index + (to - i), -keep.toInt())
        snapTop = top
        offset = 0f
        swappedOn = list.layoutInfo
        snap = true
        tick()
    }

    /** Puts the dragged item down; it glides from where it was drawn into its place. */
    fun end(): List<K>? {
        val key = dragging ?: return null
        if (!snap && abs(offset) > 0.5f) shifts[key] = offset
        val o = working
        dragging = null; offset = 0f; snap = false
        wake.trySend(Unit)
        return o
    }

    /** One loop for scrolling and gliding; it sleeps when there's nothing to do, and ends when the drag and glides are over. */
    private suspend fun frames() {
        try {
            var last = 0L
            while (dragging != null || shifts.isNotEmpty()) {
                val now = withFrameNanos { it }
                val ms = if (last == 0L) 16f else ((now - last) / 1_000_000f).coerceIn(1f, 50f)
                last = now
                val scrolling = dragging != null && frame()
                val gliding = glide(ms)
                if (!scrolling && !gliding && dragging != null) { last = 0L; wake.receive() }
            }
        } finally {
            shifts.clear()
        }
    }

    /** Brings every gliding item a step closer to its place, quickly at first, then gently. */
    private fun glide(ms: Float): Boolean {
        if (shifts.isEmpty()) return false
        val k = exp(-ms / 70f)
        for (key in shifts.keys.toList()) {
            val v = shifts.getValue(key) * k
            if (abs(v) < 0.5f) shifts.remove(key) else shifts[key] = v
        }
        return shifts.isNotEmpty()
    }

    /**
     * Once a frame while dragging: after a swap, starts the others gliding from where they were drawn;
     * near the top or bottom, keeps scrolling, faster the closer the finger is to the edge.
     */
    private suspend fun frame(): Boolean {
        val key = dragging ?: return false
        val l = list.layoutInfo
        if (snap) {
            if (l === swappedOn) return true // not laid out yet: look again next frame
            snap = false
            info(key)?.let { offset = snapTop + offset - it.offset }
            l.visibleItemsInfo.forEach { item ->
                if (item.key == key) return@forEach
                val was = before[item.key] ?: return@forEach
                val d = was - item.offset
                if (abs(d) > 0.5f) shifts[item.key] = d else shifts.remove(item.key)
            }
            before.clear()
            return true
        }
        val me = info(key) ?: return false
        val finger = me.offset + offset + grab
        val zone = (l.viewportEndOffset - l.viewportStartOffset) * 0.14f
        val upIn = (l.viewportStartOffset + zone - finger) / zone
        val downIn = (finger - (l.viewportEndOffset - zone)) / zone
        val by = when {
            upIn > 0f && list.canScrollBackward -> -speed * upIn.coerceAtMost(1f)
            downIn > 0f && list.canScrollForward -> speed * downIn.coerceAtMost(1f)
            else -> return false
        }
        // The content moves under the item, so move the item along with it to stay under the finger.
        move(list.scrollBy(by))
        return true
    }
}

@Composable
fun <K : Any> rememberReorder(list: LazyListState, sameGroup: (K, K) -> Boolean): Reorder<K> {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val speed = 18f * LocalDensity.current.density
    val group by rememberUpdatedState(sameGroup)
    return remember(list) {
        Reorder(list, scope, { a, b -> group(a, b) }, speed) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }
}

/**
 * On a list item: press and hold to pick it up, then drag. It takes the touch before the item's own
 * taps and swipes see it, so a held item is never opened or swiped. A quick tap or swipe works as before.
 */
fun <K : Any> Modifier.reorderable(r: Reorder<K>, key: K, order: () -> List<K>, onDrop: (List<K>) -> Unit): Modifier = this.then(Modifier.composed {
    val view = LocalView.current
    val drop by rememberUpdatedState(onDrop)
    val now by rememberUpdatedState(order)
    val lifted = r.dragging == key
    // Where this item is on screen: the finger is followed in screen terms, since the item itself moves.
    val place = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    fun screenY(p: androidx.compose.ui.geometry.Offset) = place[0]?.takeIf { it.isAttached }?.localToRoot(p)?.y ?: p.y
    Modifier
        .zIndex(if (lifted) 2f else if (r.shiftOf(key) != 0f) 1f else 0f)
        .onGloballyPositioned { place[0] = it }
        .pointerInput(key) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                    }
                    false
                } ?: true
                if (!held) return@awaitEachGesture
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                r.start(key, now(), down.position.y)
                var last = screenY(down.position)
                try {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        val c = e.changes.firstOrNull { it.id == down.id }
                        e.changes.forEach { it.consume() }
                        if (c == null || !c.pressed) break
                        val y = screenY(c.position)
                        val dy = y - last
                        last = y
                        r.move(dy)
                    }
                } finally {
                    // Also when the touch is taken away (a call comes in): it is put down where it is.
                    r.end()?.let { drop(it) }
                }
            }
        }
        .graphicsLayer {
            translationY = if (lifted) r.offset else r.shiftOf(key)
            val s = if (lifted) 1.02f else 1f
            scaleX = s; scaleY = s
        }
        .then(if (lifted) Modifier.shadow(8.dp, CardShape) else Modifier)
})
