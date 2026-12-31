package com.sonivo.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Every swipe has a button that does the same, so nobody depends on it. With animations switched off in Android, Compose jumps to the end by itself.

/** As fast as a flick; then a short way is enough. */
private val FLICK = 600.dp

/** Moves something sideways with the finger, turns it over to its neighbour or lets it spring back. */
@Stable
class SwipeState internal constructor(private val scope: CoroutineScope) {
    /** Along the reading direction: negative on the way to the next one. */
    internal val offset = Animatable(0f)
    internal var width by mutableIntStateOf(0)
    internal var gap = 0f
    /** -1 where people read from right to left. */
    internal var sign by mutableIntStateOf(1)
    private val step get() = width + gap
    /** Which neighbour is coming in: -1 the previous, 1 the next, 0 none. */
    val side get() = if (offset.value > 0) -1 else if (offset.value < 0) 1 else 0
    /** Where to draw the item in the middle (0) or its neighbour (-1, 1), in pixels from the middle. */
    fun place(of: Int) = (offset.value + of * step) * sign
    /** How far it is on its way, 0 to 1. */
    val part get() = if (width == 0) 0f else (abs(offset.value) / step).coerceIn(0f, 1f)
    /** Decided by the finger, carried out when the movement ends. */
    internal var pending by mutableStateOf<(() -> Unit)?>(null)
    /** The neighbour was called; it takes over as soon as the player has changed. */
    internal var called by mutableStateOf(false)
    internal fun carryOut() { pending?.let { pending = null; called = true; it() } }

    internal fun drag(by: Float, previous: Boolean, next: Boolean) { if (!called) scope.launch {
        // Where nothing follows, the finger meets resistance.
        val free = if (offset.value + by > 0) previous else next
        offset.snapTo((offset.value + if (free) by else by * .25f).coerceIn(-step, step))
    } }
    internal fun release(velocity: Float, flick: Float, previous: Boolean, next: Boolean, onPrevious: () -> Unit, onNext: () -> Unit) { if (!called) scope.launch {
        // A flick needs a little way too: whoever pulls back in a hurry doesn't want the other neighbour.
        val little = width * .06f; val at = offset.value
        val way = when { at > little && previous && (at > width * .35f || velocity > flick) -> 1; at < -little && next && (at < -width * .35f || velocity < -flick) -> -1; else -> 0 }
        pending = if (way > 0) onPrevious else if (way < 0) onNext else null
        if (way == 0) offset.animateTo(0f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium, 1f), velocity)
        else { offset.animateTo(way * step, spring(Spring.DampingRatioNoBouncy, 900f, 4f), velocity); carryOut() }
    } }
}

/**
 * Starts anew in the middle together with [item], in the same frame: the neighbour that was pulled in and the new item are then one and the
 * same picture. The same track can stand twice in a queue, so [item] has to contain its position.
 */
@Composable
fun rememberSwipe(item: Any?): SwipeState {
    val scope = rememberCoroutineScope()
    val size = remember { IntArray(1) }
    val state = remember(item) { SwipeState(scope).also { it.width = size[0] } }
    SideEffect { size[0] = state.width }
    // Something else came first, such as the end of the track: what the finger wanted has happened already.
    DisposableEffect(state) { onDispose { state.pending = null } }
    // Should nothing follow after all, it comes back.
    LaunchedEffect(state, state.called) { if (state.called) { delay(1_200); state.called = false; state.offset.animateTo(0f) } }
    return state
}

/** The area the finger moves. What lies inside and scrolls sideways itself keeps its own movement. */
fun Modifier.swipeSideways(state: SwipeState, previous: Boolean, next: Boolean, onPrevious: () -> Unit, onNext: () -> Unit): Modifier = composed {
    // Not restarted for a new track: the finger may be on its way to the one after.
    val now by rememberUpdatedState(state)
    val hasPrevious by rememberUpdatedState(previous); val hasNext by rememberUpdatedState(next); val back by rememberUpdatedState(onPrevious); val on by rememberUpdatedState(onNext)
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val gap = with(LocalDensity.current) { 20.dp.toPx() }
    SideEffect { state.sign = sign; state.gap = gap }
    onSizeChanged { now.width = it.width }.pointerInput(sign) {
        val speed = VelocityTracker()
        // A second swipe before the first has settled: the first one counts at once.
        detectHorizontalDragGestures({ speed.resetTracking(); now.carryOut() }, { now.release(speed.calculateVelocity().x * sign, FLICK.toPx(), hasPrevious, hasNext, back, on) }, { now.release(0f, FLICK.toPx(), false, false, {}, {}) }) { c, by -> c.consume(); speed.addPointerInputChange(c); now.drag(by * sign, hasPrevious, hasNext) }
    }
}

/** Leads a page away with the finger, while the one behind it already shows. Provided by the navigation. */
interface PageDrag {
    /** False when the page behind must not show yet; then the page only closes at the end. */
    fun start(): Boolean
    /** 0: in its place, 1: gone. */
    fun move(part: Float)
    fun cancel()
    fun finish()
}
val LocalPageDrag = staticCompositionLocalOf<PageDrag?> { null }

/** Pulls the whole page down to close it. */
fun Modifier.pullToClose(onClose: () -> Unit): Modifier = composed {
    val page = LocalPageDrag.current; val close by rememberUpdatedState(onClose); val height = LocalWindowInfo.current.containerSize.height.coerceAtLeast(1)
    val leading = remember { BooleanArray(1) }
    // The page can go while the finger is still on it. A gesture that never ends would block Android's back.
    DisposableEffect(page) { onDispose { if (leading[0]) { leading[0] = false; page?.cancel() } } }
    pointerInput(page, height) {
        var moved = 0f; val speed = VelocityTracker()
        detectVerticalDragGestures({ moved = 0f; speed.resetTracking(); leading[0] = page?.start() == true }, {
            val gone = moved > height * .2f || moved > 0 && speed.calculateVelocity().y > FLICK.toPx()
            if (leading[0]) { leading[0] = false; if (gone) page?.finish() else page?.cancel() } else if (gone) close()
        }, { if (leading[0]) { leading[0] = false; page?.cancel() } }) { c, by -> c.consume(); speed.addPointerInputChange(c); moved = (moved + by).coerceAtLeast(0f); if (leading[0]) page?.move(moved / height) }
    }
}

/** Opens at once when the finger has gone up a little, without waiting for it to leave. */
fun Modifier.pullUp(onUp: () -> Unit): Modifier = composed {
    val up by rememberUpdatedState(onUp)
    pointerInput(Unit) { var moved = 0f; var done = false; detectVerticalDragGestures({ moved = 0f; done = false }) { c, by -> c.consume(); moved += by; if (!done && abs(moved) > 24.dp.toPx() && moved < 0) { done = true; up() } } }
}
