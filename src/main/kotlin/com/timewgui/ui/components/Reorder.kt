package com.timewgui.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull

/** Where a row of a list is, in pixels from the top of the list. */
internal data class RowBounds(val key: Any, val top: Float, val bottom: Float)

/** The place directly before or [after] the row with the [targetKey]. */
internal data class Drop(val targetKey: Any, val after: Boolean)

/**
 * Where the row [draggedKey] lands when its middle is dragged to [center]. Null if that is where it is, or if it is
 * gone. [order] has the keys of all rows that can change places, [visible] the bounds of those that are in view.
 */
internal fun dropTarget(order: List<Any>, visible: List<RowBounds>, draggedKey: Any, center: Float): Drop? {
    val from = order.indexOf(draggedKey)
    val others = visible.filter { it.key != draggedKey }
    if (from < 0 || others.isEmpty()) return null
    val passed = others.lastOrNull { (it.top + it.bottom) / 2 < center }
    return when {
        passed == null -> Drop(others.first().key, after = false).takeIf { order.getOrNull(from + 1) != it.targetKey }
        else -> Drop(passed.key, after = true).takeIf { order.getOrNull(from - 1) != it.targetKey }
    }
}

/** Whether the row [key] makes room for the dragged one, which would land at [drop]: one place up (-1), down (1) or not (0). */
internal fun stepOf(order: List<Any>, key: Any, draggedKey: Any, drop: Drop?): Int {
    if (drop == null) return 0
    val index = order.indexOf(key)
    val from = order.indexOf(draggedKey)
    val target = order.indexOf(drop.targetKey)
    if (index < 0 || from < 0 || target < 0) return 0
    return when {
        index in from + 1..if (drop.after) target else target - 1 -> -1
        index in (if (drop.after) target + 1 else target) until from -> 1
        else -> 0
    }
}

/** Rows of a lazy column that can be dragged to another place among those of their group. */
@Stable
internal class ReorderState(private val list: LazyListState) {
    /** The keys of the rows that can change places with each other. */
    private var groups: List<List<Any>> by mutableStateOf(emptyList())
    private var listTop = 0f

    /** From the top of the list. */
    private var pointer by mutableFloatStateOf(0f)

    /** How far the pointer was from the middle of the dragged row when it took it. */
    private var grip = 0f
    private val center get() = pointer + grip

    /** The key of the row that is dragged, or was just dropped and isn't in its new place yet. */
    var dragged: Any? by mutableStateOf(null)
        private set
    private var isReleased by mutableStateOf(false)

    /** The group of the dragged row. */
    private val order: List<Any> by derivedStateOf { dragged?.let { key -> groups.find { key in it } }.orEmpty() }

    private val drop: Drop? by derivedStateOf { dragged?.let { dropTarget(order, visibleRows(order), it, center) } }
    private var draggedHeight = 0f
    private var awayMiddle by mutableFloatStateOf(0f)

    private fun visibleRows(keys: List<Any>) = list.layoutInfo.visibleItemsInfo.filter { it.key in keys }
        .map { RowBounds(it.key, it.offset.toFloat(), (it.offset + it.size).toFloat()) }

    private fun middleOf(key: Any): Float? = visibleRows(listOf(key)).singleOrNull()?.let { (it.top + it.bottom) / 2 }

    /** How far to draw the row from where it stands in the list: at the pointer, or aside to make room. */
    fun shiftOf(key: Any): Float {
        val draggedKey = dragged ?: return 0f
        if (key != draggedKey) return stepOf(order, key, draggedKey, drop) * draggedHeight
        return center - (middleOf(key) ?: awayMiddle)
    }

    /** For the dragged row: the list no longer says where it is once it is scrolled out of view. */
    fun placeDragged(coordinates: LayoutCoordinates) {
        awayMiddle = coordinates.positionInRoot().y - listTop + coordinates.size.height / 2f
    }

    /** Returns whether the row can be dragged now. */
    fun start(key: Any, pointerInRoot: Float): Boolean {
        if (dragged != null) return false
        val row = visibleRows(listOf(key)).singleOrNull() ?: return false
        draggedHeight = row.bottom - row.top
        drag(pointerInRoot)
        grip = (row.top + row.bottom) / 2 - pointer
        isReleased = false
        dragged = key
        return true
    }

    fun drag(pointerInRoot: Float) {
        pointer = pointerInRoot - listTop
    }

    fun cancel() {
        dragged = null
    }

    /** Returns where the row was dropped. It stays there on the screen until the list has the new order. */
    fun release(): Drop? = drop.also { if (it == null) cancel() else isReleased = true }

    fun placeList(coordinates: LayoutCoordinates) {
        listTop = coordinates.positionInRoot().y
    }

    @Composable
    fun Effects(groups: List<List<Any>>) {
        SideEffect {
            if (this.groups == groups) return@SideEffect
            // Or else the list would follow the moved row if that was at its top
            if (isReleased) list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
            this.groups = groups
        }
        LaunchedEffect(isReleased, dragged) {
            if (dragged == null) return@LaunchedEffect
            if (isReleased) {
                // Not for long: the change may have failed
                withTimeoutOrNull(600.milliseconds) { snapshotFlow { this@ReorderState.groups }.drop(1).first() }
                isReleased = false
                cancel()
            } else {
                while (isActive) {
                    withFrameNanos {}
                    scrollAtEdge()
                }
            }
        }
    }

    /** Scrolls while the row is held at the upper or lower edge, the faster the nearer, until the end of its group. */
    private suspend fun scrollAtEdge() {
        val height = list.layoutInfo.viewportSize.height.toFloat()
        val zone = height * 0.12f
        if (zone <= 0f) return
        val beyond = when {
            pointer < zone -> pointer - zone
            pointer > height - zone -> pointer - (height - zone)
            else -> return
        }
        val rows = visibleRows(order)
        val atEnd = if (beyond > 0) rows.lastOrNull()?.let { it.key == order.last() && it.bottom <= height - zone }
        else rows.firstOrNull()?.let { it.key == order.first() && it.top >= zone }
        if (atEnd == true) return
        list.scrollBy(beyond.coerceIn(-zone, zone) / zone * 14f)
    }
}

/** For the root of a row: moves it with the pointer, or aside where the dragged row would land. */
@Composable
internal fun Modifier.reorderRow(state: ReorderState, key: Any): Modifier {
    val colors = LocalTimewColors.current
    // So that a drag only recomposes its own row
    val isDragged by remember(state, key) { derivedStateOf { state.dragged == key } }
    return zIndex(if (isDragged) 1f else 0f)
        .then(if (isDragged) Modifier.onGloballyPositioned(state::placeDragged) else Modifier)
        .graphicsLayer { translationY = state.shiftOf(key) }
        .drawWithContent {
            drawContent()
            val inset = 20.dp.toPx() // Of the table from the edge of the page
            if (isDragged) drawRoundRect(
                colors.textOnCardPrimary, Offset(inset, 0f), Size(size.width - 2 * inset, size.height),
                CornerRadius(TimewDimensions.borderRadiusControl.toPx()), Stroke(2.dp.toPx())
            )
        }
}

/**
 * Drags the row [key] to another place. Not a stop for Tab, as the menu of the row moves it by keyboard. It takes the
 * focus when it is used, so that Escape can end the drag.
 */
@Composable
internal fun DragHandle(state: ReorderState, key: Any, onDrop: (Drop) -> Unit) {
    val colors = LocalTimewColors.current
    val focus = remember { FocusRequester() }
    var reachable by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val isDragged by remember(state, key) { derivedStateOf { state.dragged == key } }
    val currentOnDrop by rememberUpdatedState(onDrop)
    // Keeps the row, and with it this gesture, when the list is scrolled away from it
    val container by rememberUpdatedState(LocalPinnableContainer.current)
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(20.dp, 32.dp)
            .focusRing(focused && !isDragged, color = colors.textOnCardPrimary)
            .onGloballyPositioned { coordinates[0] = it }
            .pointerHoverIcon(MoveIcon)
            .pointerInput(state, key) {
                fun inRoot(position: Offset): Float = coordinates[0]?.takeIf { it.isAttached }?.localToRoot(position)?.y ?: 0f
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val startY = inRoot(down.position)
                    var dragging = false
                    val pinned = container?.pin()
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change == null || change.isConsumed) break // the system cancelled the gesture
                            change.consume()
                            if (!change.pressed) {
                                // The drag is gone if Escape cancelled it
                                if (dragging && state.dragged == key) state.release()?.let(currentOnDrop)
                                dragging = false
                                break
                            }
                            val y = inRoot(change.position)
                            if (!dragging) {
                                if (abs(y - startY) < DragSlop.toPx()) continue
                                dragging = state.start(key, y)
                                if (!dragging) break
                                reachable = true
                                focus.requestFocus()
                            }
                            if (state.dragged == key) state.drag(y)
                        }
                    } finally {
                        if (dragging) state.cancel()
                        pinned?.release()
                    }
                }
            }
            .onKeyEvent { event ->
                val ends = event.key == Key.Escape && event.type == KeyEventType.KeyDown && state.dragged == key
                if (ends) state.cancel()
                ends
            }
            .onFocusChanged {
                if (focused && !it.isFocused) reachable = false
                focused = it.isFocused
            }
            .focusRequester(focus)
            .focusProperties { canFocus = reachable }
            .focusable()
            // The menu of the row does the same, and the name would become part of that of the row
            .clearAndSetSemantics {},
    ) {
        Icon(TimewIcons.DragIndicator, contentDescription = null, tint = colors.textOnCardTertiary, modifier = Modifier.size(18.dp))
    }
}
