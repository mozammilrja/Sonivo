package com.sonivo.core.ui

import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Drag-to-reorder for the rows of one LazyColumn whose string keys share the prefix `q-`. */
class ReorderState(private val list: LazyListState, private val scope: CoroutineScope) {
    internal var onMove: (Int, Int) -> Unit = { _, _ -> }
    internal var onDrop: (Int, Int) -> Unit = { _, _ -> }
    private var key by mutableStateOf<Any?>(null)
    private var offset by mutableFloatStateOf(0f)
    private var from = 0
    private var at = 0

    @Composable fun itemModifier(k: Any): Modifier = if (key == k) Modifier.zIndex(1f).graphicsLayer { translationY = offset; shadowElevation = 12f } else Modifier

    internal fun start(k: Any, position: Int) { key = k; offset = 0f; from = position; at = position }
    internal fun drag(dy: Float) {
        offset += dy
        val rows = list.layoutInfo.visibleItemsInfo
        val me = rows.firstOrNull { it.key == key } ?: return
        val middle = me.offset + offset + me.size / 2
        val target = rows.firstOrNull { it.key != key && (it.key as? String)?.startsWith("q-") == true && middle > it.offset && middle < it.offset + it.size }
        if (target != null) {
            val to = at + (target.index - me.index)
            onMove(at, to)
            offset += me.offset - target.offset
            at = to
        }
        val view = list.layoutInfo
        val edge = when { me.offset + offset < view.viewportStartOffset -> -24f; me.offset + offset + me.size > view.viewportEndOffset -> 24f; else -> 0f }
        if (edge != 0f) scope.launch { offset += list.scrollBy(edge) }
    }
    internal fun end() { if (key != null && from != at) onDrop(from, at); key = null; offset = 0f }
}

@Composable
fun rememberReorder(list: LazyListState, onMove: (Int, Int) -> Unit, onDrop: (Int, Int) -> Unit = { _, _ -> }): ReorderState {
    val scope = rememberCoroutineScope()
    return remember(list) { ReorderState(list, scope) }.also { it.onMove = onMove; it.onDrop = onDrop }
}

/** Grip at the end of a row. Screen readers get "Move up" and "Move down" instead of dragging. */
@Composable
fun DragHandle(state: ReorderState, key: Any, position: Int, count: Int, onStep: (Int) -> Unit) {
    val res = LocalResources.current
    val index by rememberUpdatedState(position)
    Box(
        Modifier.size(Space.touch).semantics {
            customActions = listOfNotNull(if (position > 0) CustomAccessibilityAction(res.getString(R.string.move_up)) { onStep(position - 1); true } else null, if (position < count - 1) CustomAccessibilityAction(res.getString(R.string.move_down)) { onStep(position + 1); true } else null)
        }.pointerInput(key) { detectDragGestures({ state.start(key, index) }, state::end, state::end) { c, d -> c.consume(); state.drag(d.y) } },
        Alignment.Center,
    ) { SIcon(R.drawable.ic_drag_handle, stringResource(R.string.reorder), size = Sizing.icon, tint = Sonivo.colors.textSecondary) }
}
