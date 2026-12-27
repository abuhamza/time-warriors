package com.timewgui.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.timewgui.domain.model.Interval
import kotlinx.coroutines.launch
import java.awt.Cursor
import kotlin.math.abs
import kotlin.time.Clock
import kotlinx.datetime.DatePeriod
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewTypography
import kotlin.time.Duration

private val LabelHeight = 24.dp
private val BlocksHeight = 80.dp
private val MinBlockWidthForTag = 48.dp
private val ActiveBorderWidthPx = 2f
private val CurrentTimeLineWidthPx = 1f
private val PulsingDotRadius = 4f
private val EdgeGrabWidth = 6.dp
private val DragSlop = 3.dp
private val ResizeStartIcon = PointerIcon(Cursor(Cursor.W_RESIZE_CURSOR))
private val ResizeEndIcon = PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR))
private val MoveIcon = PointerIcon(Cursor(Cursor.MOVE_CURSOR))

/**
 * Horizontal day timeline showing intervals from 00:00 to 24:00 (or configurable hours).
 * Uses Canvas for rendering. Click intervals to select, click gaps to fill. Drag an interval or one of its edges to
 * change its times; the new position stays on screen until [onIntervalDragged] returns.
 */
@Composable
fun DayTimeline(
    date: kotlinx.datetime.LocalDate,
    intervals: List<Interval>,
    tagColors: Map<String, Color>,
    onIntervalSelected: (Interval) -> Unit,
    onGapClicked: (gapStart: Instant, gapEnd: Instant) -> Unit,
    onIntervalDragged: suspend (interval: Interval, newStart: Instant, newEnd: Instant?) -> Unit,
    modifier: Modifier = Modifier,
    startHour: Int = 0,
    endHour: Int = 24
) {
    val tz = TimeZone.currentSystemDefault()
    val density = LocalDensity.current
    val colors = LocalTimewColors.current

    val dayStart = date.atStartOfDayIn(tz)
    val dayEnd = date.plus(DatePeriod(days = 1)).atStartOfDayIn(tz)
    val axis = remember(date, tz, startHour, endHour) { TimelineAxis(date, tz, startHour, endHour) }

    val filteredIntervals = remember(intervals, date, tz) {
        intervals.filter { interval ->
            val end = interval.end ?: Clock.System.now()
            interval.start < dayEnd && end > dayStart
        }.sortedBy { it.start }
    }

    val (displayIntervals, gaps) = remember(filteredIntervals, axis) {
        computeIntervalsAndGaps(filteredIntervals, dayStart, dayEnd, axis.start, axis.end)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val totalWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)

        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(LabelHeight)
            ) {
                axis.hours.forEach { (hour, instant) ->
                    val xPx = axis.toX(instant, totalWidthPx)
                    Text(
                        text = "%02d:00".format(hour),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset(x = with(density) { xPx.toDp() })
                    )
                }
            }

            DayTimelineContent(
                axis = axis,
                intervals = filteredIntervals,
                displayIntervals = displayIntervals,
                gaps = gaps,
                tagColors = tagColors,
                onIntervalSelected = onIntervalSelected,
                onGapClicked = onGapClicked,
                onIntervalDragged = onIntervalDragged,
                pulseAlpha = pulseAlpha,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(BlocksHeight)
            )
        }
    }
}

internal data class DisplayInterval(
    val interval: Interval,
    val startTime: Instant,
    val endTime: Instant,
    val clipStart: Instant,
    val clipEnd: Instant
)

private data class Gap(
    val start: Instant,
    val end: Instant
)

/**
 * The part of a gap that can be tracked, or null if there is none. The future can't be tracked, and neither can
 * anything after the start of a running timer.
 */
internal fun capGap(start: Instant, end: Instant, activeStart: Instant?, now: Instant): Pair<Instant, Instant>? {
    val cappedEnd = minOf(end, activeStart ?: now, now)
    return if (start < cappedEnd) start to cappedEnd else null
}

/** The part of [interval] on the axis, up to [end]. */
private fun displayInterval(interval: Interval, end: Instant, axis: TimelineAxis): DisplayInterval {
    val clipStart = maxOf(interval.start, axis.start)
    val clipEnd = minOf(interval.end ?: end, axis.end)
    return DisplayInterval(interval, clipStart, clipEnd, clipStart, clipEnd)
}

private fun computeIntervalsAndGaps(
    intervals: List<Interval>,
    dayStart: Instant,
    dayEnd: Instant,
    axisStart: Instant,
    axisEnd: Instant
): Pair<List<DisplayInterval>, List<Gap>> {
    val now = Clock.System.now()
    val displayIntervals = mutableListOf<DisplayInterval>()
    val gaps = mutableListOf<Gap>()

    var lastEnd = axisStart

    for (interval in intervals) {
        val effectiveStart = maxOf(interval.start, dayStart)
        val effectiveEnd = interval.end?.let { minOf(it, dayEnd) }
            ?: minOf(now, dayEnd)

        if (effectiveStart >= effectiveEnd) continue

        val clipStart = maxOf(effectiveStart, axisStart)
        val clipEnd = minOf(effectiveEnd, axisEnd)

        if (clipStart < clipEnd) {
            if (lastEnd < effectiveStart) {
                val gapStart = maxOf(lastEnd, axisStart)
                val gapEnd = minOf(effectiveStart, axisEnd)
                if (gapStart < gapEnd) {
                    gaps.add(Gap(gapStart, gapEnd))
                }
            }

            displayIntervals.add(
                DisplayInterval(
                    interval = interval,
                    startTime = effectiveStart,
                    endTime = effectiveEnd,
                    clipStart = clipStart,
                    clipEnd = clipEnd
                )
            )
            lastEnd = effectiveEnd
        }
    }

    if (lastEnd < axisEnd) {
        gaps.add(Gap(maxOf(lastEnd, axisStart), axisEnd))
    }

    return displayIntervals to gaps
}

@Composable
private fun DayTimelineContent(
    axis: TimelineAxis,
    intervals: List<Interval>,
    displayIntervals: List<DisplayInterval>,
    gaps: List<Gap>,
    tagColors: Map<String, Color>,
    onIntervalSelected: (Interval) -> Unit,
    onGapClicked: (gapStart: Instant, gapEnd: Instant) -> Unit,
    onIntervalDragged: (suspend (interval: Interval, newStart: Instant, newEnd: Instant?) -> Unit)?,
    pulseAlpha: Float,
    modifier: Modifier
) {
    val colors = LocalTimewColors.current
    val edgeWidthPx = with(LocalDensity.current) { EdgeGrabWidth.toPx() }
    val dragSlopPx = with(LocalDensity.current) { DragSlop.toPx() }
    val scope = rememberCoroutineScope()
    var drag by remember(axis) { mutableStateOf<IntervalDrag?>(null) }
    var pointerIcon by remember(axis) { mutableStateOf(PointerIcon.Default) }

    // The gesture outlives a refresh, so it reads these instead of restarting with them
    val currentIntervals by rememberUpdatedState(intervals)
    val currentBlocks by rememberUpdatedState(displayIntervals)
    val currentGaps by rememberUpdatedState(gaps)
    val currentOnSelected by rememberUpdatedState(onIntervalSelected)
    val currentOnGapClicked by rememberUpdatedState(onGapClicked)
    val currentOnDragged by rememberUpdatedState(onIntervalDragged)

    fun blockAt(x: Float, width: Float): DisplayInterval? {
        val instant = axis.toInstant(x, width)
        return currentBlocks.find { instant >= it.clipStart && instant <= it.clipEnd }
    }

    fun click(x: Float, width: Float) {
        val block = blockAt(x, width)
        val instant = axis.toInstant(x, width)
        val gap = currentGaps.find { instant >= it.start && instant <= it.end }
        when {
            block != null -> currentOnSelected(block.interval)
            gap != null -> currentOnGapClicked(gap.start, gap.end)
        }
    }

    fun release(finished: IntervalDrag) {
        val preview = finished.preview
        if (preview == finished.interval) {
            drag = null
            return
        }
        drag = finished.copy(released = true)
        scope.launch {
            currentOnDragged?.invoke(finished.interval, preview.start, preview.end)
            drag = null
        }
    }

    fun blockColor(interval: Interval): Color =
        tagColors[interval.tags.firstOrNull() ?: ""] ?: colors.accent.copy(alpha = 0.6f)

    val dragged = drag
    // Matched by start: a refresh may have given the interval another ID
    val shownIntervals = displayIntervals.filter { it.interval.start != dragged?.interval?.start } +
        listOfNotNull(dragged?.let { displayInterval(it.preview, it.end, axis) })

    val dragModifier = if (onIntervalDragged == null) Modifier else Modifier
        .pointerHoverIcon(pointerIcon)
        .pointerInput(axis) {
            awaitPointerEventScope {
                while (true) {
                    val x = awaitPointerEvent().changes.first().position.x
                    if (drag != null) continue
                    val width = size.width.toFloat()
                    pointerIcon = when (dragTargetAt(x, width, edgeWidthPx, currentBlocks, axis)?.second) {
                        DragHandle.START -> ResizeStartIcon
                        DragHandle.END -> ResizeEndIcon
                        DragHandle.BODY -> MoveIcon
                        null -> if (blockAt(x, width) != null) PointerIcon.Hand else PointerIcon.Default
                    }
                }
            }
        }

    // On the parent of the labels, which would otherwise take the clicks from the blocks below them
    Box(
        modifier = modifier
            .then(dragModifier)
            .pointerInput(axis) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val width = size.width.toFloat()
                    val target = if (currentOnDragged == null || drag != null) null
                    else dragTargetAt(down.position.x, width, edgeWidthPx, currentBlocks, axis)
                    if (target == null) {
                        waitForUpOrCancellation()?.let {
                            it.consume()
                            click(down.position.x, width)
                        }
                        return@awaitEachGesture
                    }

                    var dragging = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        if (change == null || change.isConsumed) { // the system cancelled the gesture
                            drag = null
                            break
                        }
                        change.consume()
                        if (!change.pressed) {
                            // The drag is gone if Escape cancelled it
                            if (dragging) drag?.let { release(it) } else click(down.position.x, width)
                            break
                        }
                        val dx = change.position.x - down.position.x
                        if (!dragging && abs(dx) >= dragSlopPx) {
                            dragging = true
                            val (interval, handle) = target
                            drag = startDrag(interval, handle, currentIntervals, axis, Clock.System.now())
                        }
                        if (dragging) drag = drag?.by(axis.toDuration(dx, size.width.toFloat()))
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun Instant.toX(): Float = axis.toX(this, w)

            // Hour grid lines
            axis.hours.forEach { (_, instant) ->
                val x = instant.toX()
                if (x in 0f..w) {
                    drawLine(
                        color = colors.border,
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 1f
                    )
                }
            }

            // Gaps
            gaps.forEach { gap ->
                val left = gap.start.toX()
                val right = gap.end.toX()
                if (right > left) {
                    drawRect(color = colors.bgTertiary, topLeft = Offset(left, 0f), size = Size(right - left, h))
                    drawLine(
                        color = colors.border,
                        start = Offset(left, 0f),
                        end = Offset(right, 0f),
                        strokeWidth = 1f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))
                    )
                    drawLine(
                        color = colors.border,
                        start = Offset(left, h),
                        end = Offset(right, h),
                        strokeWidth = 1f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))
                    )
                }
            }

            // Where the dragged interval was
            dragged?.let {
                val original = displayInterval(it.interval, it.end, axis)
                val left = original.clipStart.toX()
                drawRect(
                    color = blockColor(it.interval).copy(alpha = 0.3f),
                    topLeft = Offset(left, 0f),
                    size = Size(original.clipEnd.toX() - left, h)
                )
            }

            // Intervals
            shownIntervals.forEach { di ->
                val left = di.clipStart.toX()
                val right = di.clipEnd.toX()
                val blockWidth = right - left

                drawRect(color = blockColor(di.interval), topLeft = Offset(left, 0f), size = Size(blockWidth, h))

                if (di.interval.isActive) {
                    drawLine(
                        color = colors.success,
                        start = Offset(left, 0f),
                        end = Offset(left, h),
                        strokeWidth = ActiveBorderWidthPx
                    )
                    val dotY = h / 2f
                    drawCircle(
                        color = colors.success.copy(alpha = pulseAlpha),
                        radius = PulsingDotRadius,
                        center = Offset(left + PulsingDotRadius + 2, dotY)
                    )
                }
            }

            // Current time line
            val now = Clock.System.now()
            if (now >= axis.start && now <= axis.end) {
                val nowX = now.toX()
                drawLine(
                    color = colors.destructive,
                    start = Offset(nowX, 0f),
                    end = Offset(nowX, h),
                    strokeWidth = CurrentTimeLineWidthPx
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val density = LocalDensity.current

            shownIntervals.forEach { di ->
                val leftPx = axis.toX(di.clipStart, widthPx)
                val blockWidthPx = axis.toX(di.clipEnd, widthPx) - leftPx
                val blockWidthDp = with(density) { blockWidthPx.toDp() }
                val tag = di.interval.tags.firstOrNull() ?: ""

                if (blockWidthDp >= MinBlockWidthForTag && tag.isNotEmpty()) {
                    val leftDp = with(density) { leftPx.toDp() }
                    @OptIn(ExperimentalFoundationApi::class)
                    TooltipArea(
                        tooltip = {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.bgSecondary.copy(alpha = 0.95f)
                            ) {
                                val startLdt = di.startTime.toLocalDateTime(axis.tz)
                                val endLdt = di.clipEnd.toLocalDateTime(axis.tz)
                                Text(
                                    text = buildString {
                                        append(tag)
                                        if (di.interval.tags.size > 1) append(", ${di.interval.tags.drop(1).joinToString()}")
                                        append("\n")
                                        append("%02d:%02d - %02d:%02d".format(
                                            startLdt.hour, startLdt.minute,
                                            endLdt.hour, endLdt.minute
                                        ))
                                        append("\n${di.interval.durationFormatted}")
                                        di.interval.annotation?.let { append("\n$it") }
                                    },
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        },
                        tooltipPlacement = TooltipPlacement.CursorPoint(
                            alignment = Alignment.BottomCenter,
                            offset = DpOffset(0.dp, 8.dp)
                        ),
                        delayMillis = 400,
                        modifier = Modifier.offset(x = leftDp)
                    ) {
                        Box(
                            modifier = Modifier
                                .height(BlocksHeight)
                                .width(blockWidthDp)
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (dragged != null) {
            DragTimes(dragged.preview, center = { width ->
                val block = displayInterval(dragged.preview, dragged.end, axis)
                (axis.toX(block.clipStart, width) + axis.toX(block.clipEnd, width)) / 2
            })
            if (!dragged.released) EscapeHandler { drag = null }
        }
    }
}

/** The new times of a dragged interval, in the row of hour marks above its block. */
@Composable
private fun DragTimes(interval: Interval, center: (width: Float) -> Float) {
    val colors = LocalTimewColors.current
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = colors.textPrimary,
        modifier = Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(constraints.maxWidth, 0) {
                val left = center(constraints.maxWidth.toFloat()).toInt() - placeable.width / 2
                placeable.place(left.coerceIn(0, maxOf(0, constraints.maxWidth - placeable.width)), -placeable.height - 2)
            }
        }
    ) {
        val end = interval.end?.let { formatInstantToTime(it) } ?: "now"
        Text(
            text = "${formatInstantToTime(interval.start)} - $end  ${interval.durationFormatted}",
            style = TimewTypography.monospace,
            color = colors.bgPrimary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

/** Takes the keyboard focus while it is shown and calls [onEscape] for the Escape key. */
@Composable
private fun EscapeHandler(onEscape: () -> Unit) {
    val focusRequester = remember { FocusRequester() }
    Box(
        Modifier
            .onKeyEvent { event ->
                (event.key == Key.Escape && event.type == KeyEventType.KeyDown).also { if (it) onEscape() }
            }
            .focusRequester(focusRequester)
            .focusable()
    )
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
}

/**
 * Week view: 7 rows (Mon-Sun), each row is a mini day timeline.
 * Daily totals right-aligned in monospace. Click a day row to drill into Day view.
 */
@Composable
fun WeekTimeline(
    startDate: LocalDate,
    intervalsByDay: Map<LocalDate, List<Interval>>,
    tagColors: Map<String, Color>,
    dailyTotals: Map<LocalDate, Duration>,
    onDayClicked: (LocalDate) -> Unit,
    onIntervalSelected: (Interval) -> Unit,
    modifier: Modifier = Modifier
) {
    val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val colors = LocalTimewColors.current

    Column(modifier = modifier.fillMaxWidth()) {
        repeat(7) { i ->
            val day = startDate.plus(DatePeriod(days = i))
            val dayIntervals = intervalsByDay[day] ?: emptyList()
            val total = dailyTotals[day] ?: Duration.ZERO
            val totalStr = formatDurationForDisplay(total)
            val tz = TimeZone.currentSystemDefault()
            val axis = remember(day, tz) { TimelineAxis(day, tz) }
            val (displayIntervals, gaps) = remember(dayIntervals, axis) {
                computeIntervalsAndGaps(
                    dayIntervals.sortedBy { it.start },
                    axis.start, axis.end, axis.start, axis.end
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(BlocksHeight + LabelHeight + 8.dp)
                    .clickable { onDayClicked(day) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dayLabels[i],
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    modifier = Modifier.widthIn(min = 32.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(BlocksHeight)
                ) {
                    DayTimelineContent(
                        axis = axis,
                        intervals = dayIntervals,
                        displayIntervals = displayIntervals,
                        gaps = gaps,
                        tagColors = tagColors,
                        onIntervalSelected = onIntervalSelected,
                        onGapClicked = { _, _ -> },
                        onIntervalDragged = null, // the blocks are too small to drag here
                        pulseAlpha = 1f,
                        modifier = Modifier.fillMaxWidth().height(BlocksHeight)
                    )
                }
                Text(
                    text = totalStr,
                    style = TimewTypography.monospace,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}

private fun formatDurationForDisplay(d: Duration): String {
    val totalMinutes = d.inWholeMinutes
    if (totalMinutes < 60) return "${totalMinutes}m"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (minutes == 0L) "${hours}h" else "${hours}h ${minutes}m"
}
