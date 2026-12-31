package com.sonivo.core.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Far enough to be meant, short enough for a thumb. */
private val FAR = 56.dp

/**
 * A swipe to the side: [onNext] when the finger moves towards the start, as when turning a page. What lies inside and scrolls sideways
 * itself keeps its own movement. Every swipe has a button that does the same, so nobody depends on it.
 */
fun Modifier.swipeSideways(enabled: Boolean = true, onPrevious: () -> Unit, onNext: () -> Unit): Modifier = composed {
    val previous by rememberUpdatedState(onPrevious); val next by rememberUpdatedState(onNext); val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    if (!enabled) this else pointerInput(rtl) {
        var moved = 0f
        detectHorizontalDragGestures({ moved = 0f }, { val way = if (rtl) -moved else moved; if (way > FAR.toPx()) previous() else if (way < -FAR.toPx()) next() }, { moved = 0f }) { c, by -> c.consume(); moved += by }
    }
}

/** A swipe down or up, such as closing the player or opening it. */
fun Modifier.swipeUpDown(onDown: () -> Unit = {}, onUp: () -> Unit = {}): Modifier = composed {
    val down by rememberUpdatedState(onDown); val up by rememberUpdatedState(onUp)
    pointerInput(Unit) {
        var moved = 0f
        detectVerticalDragGestures({ moved = 0f }, { if (moved > FAR.toPx()) down() else if (moved < -FAR.toPx()) up() }, { moved = 0f }) { c, by -> c.consume(); moved += by }
    }
}
