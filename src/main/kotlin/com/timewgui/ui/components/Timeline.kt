package com.timewgui.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timewgui.domain.model.EmptyDay
import com.timewgui.domain.model.Interval
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import com.timewgui.ui.theme.TimewTypography
import java.awt.Cursor
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

private val HourLabelWidth = 48.dp
private val LabelHeight = 24.dp
private val BlocksHeight = 80.dp
private val MinBlockWidthForTag = 48.dp
private val MinBlockWidthForMarks = 14.dp
private val EdgeGrabWidth = 6.dp
internal val DragSlop = 3.dp
private val ResizeStartIcon = PointerIcon(Cursor(Cursor.W_RESIZE_CURSOR))
private val ResizeEndIcon = PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR))
internal val MoveIcon = PointerIcon(Cursor(Cursor.MOVE_CURSOR))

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
    /** Null when intervals can't be dragged here. */
    onIntervalDragged: (suspend (interval: Interval, newStart: Instant, newEnd: Instant?) -> Unit)? = null,
    modifier: Modifier = Modifier,
    startHour: Int = 0,
    endHour: Int = 24,
    /** Interval to outline, because it is being edited. */
    selected: Interval? = null
) {
    val texts = LocalTexts.current
    val tz = TimeZone.currentSystemDefault()
    val now = rememberNow(intervals)

    val dayStart = date.atStartOfDayIn(tz)
    val dayEnd = date.plus(DatePeriod(days = 1)).atStartOfDayIn(tz)
    val axis = remember(date, tz, startHour, endHour) { TimelineAxis(date, tz, startHour, endHour) }

    val filteredIntervals = remember(intervals, date, tz, now) {
        intervals.filter { interval ->
            val end = interval.end ?: now
            interval.start < dayEnd && end > dayStart
        }.sortedBy { it.start }
    }

    val (displayIntervals, gaps) = remember(filteredIntervals, axis, now) {
        computeIntervalsAndGaps(filteredIntervals, dayStart, dayEnd, axis.start, axis.end, now)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        HourLabels(axis)
        DayTimelineContent(
            axis = axis,
            now = now,
            intervals = filteredIntervals,
            displayIntervals = displayIntervals,
            gaps = gaps,
            tagColors = tagColors,
            selected = selected,
            onIntervalSelected = onIntervalSelected,
            onGapClicked = onGapClicked,
            onIntervalDragged = onIntervalDragged,
            modifier = Modifier
                .fillMaxWidth()
                .height(BlocksHeight)
                .semantics {
                    contentDescription = texts.timeline.description(formatDay(date, texts))
                }
        )
    }
}

/** The current time, renewed every minute and whenever [key] changes. */
@Composable
internal fun rememberNow(key: Any?): Instant {
    var minute by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(MINUTE_MS - Clock.System.now().toEpochMilliseconds() % MINUTE_MS)
            minute++
        }
    }
    return remember(key, minute) { Clock.System.now() }
}

private const val MINUTE_MS = 60_000L

/** Full hours to show for these days: the usual working day, and more if something was tracked outside it. */
internal fun shownHours(intervalsByDay: Map<LocalDate, List<Interval>>, tz: TimeZone): IntRange {
    val now = Clock.System.now()
    var first = 7
    var last = 19
    intervalsByDay.forEach { (day, intervals) ->
        intervals.forEach { interval ->
            val start = interval.start.toLocalDateTime(tz)
            val end = (interval.end ?: now).toLocalDateTime(tz)
            first = minOf(first, if (start.date < day) 0 else start.hour)
            last = maxOf(last, if (end.date > day) 24 else end.hour + 1)
        }
    }
    return first..last
}

@Composable
private fun HourLabels(axis: TimelineAxis, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val colors = LocalTimewColors.current
    BoxWithConstraints(modifier.fillMaxWidth().height(LabelHeight).clearAndSetSemantics {}) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val labelWidthPx = with(density) { HourLabelWidth.toPx() }
        // The end needs no label, and in narrow windows only every second or third hour has room for one
        val hourWidthPx = widthPx / (axis.hours.size - 1).coerceAtLeast(1)
        val every = ceil(labelWidthPx / hourWidthPx).toInt().coerceAtLeast(1)
        axis.hours.dropLast(1).filterIndexed { i, _ -> i % every == 0 }.forEach { (hour, instant) ->
            val xPx = axis.toX(instant, widthPx)
            if (xPx + labelWidthPx <= widthPx + 1f) {
                Text(
                    text = "%02d:00".format(hour),
                    style = TimewTypography.monospace.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = with(density) { xPx.toDp() })
                )
            }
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
    axisEnd: Instant,
    now: Instant
): Pair<List<DisplayInterval>, List<Gap>> {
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
    now: Instant,
    intervals: List<Interval>,
    displayIntervals: List<DisplayInterval>,
    gaps: List<Gap>,
    tagColors: Map<String, Color>,
    selected: Interval?,
    onIntervalSelected: (Interval) -> Unit,
    onGapClicked: (gapStart: Instant, gapEnd: Instant) -> Unit,
    onIntervalDragged: (suspend (interval: Interval, newStart: Instant, newEnd: Instant?) -> Unit)?,
    modifier: Modifier
) {
    val colors = LocalTimewColors.current
    val edgeWidthPx = with(LocalDensity.current) { EdgeGrabWidth.toPx() }
    val dragSlopPx = with(LocalDensity.current) { DragSlop.toPx() }
    val scope = rememberCoroutineScope()
    var drag by remember(axis) { mutableStateOf<IntervalDrag?>(null) }
    var pointerIcon by remember(axis) { mutableStateOf(PointerIcon.Default) }
    var hovered by remember(axis) { mutableStateOf<Instant?>(null) } // start of the block under the pointer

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
        tagColors[interval.tags.firstOrNull() ?: ""] ?: colors.textTertiary

    val dragged = drag
    // Matched by start: a refresh may have given the interval another ID
    val shownIntervals = displayIntervals.filter { it.interval.start != dragged?.interval?.start } +
        listOfNotNull(dragged?.let { displayInterval(it.preview, it.end, axis) })

    val dragModifier = if (onIntervalDragged == null) Modifier else Modifier
        .pointerHoverIcon(pointerIcon)
        .pointerInput(axis) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val x = event.changes.first().position.x
                    if (drag != null) continue
                    val width = size.width.toFloat()
                    val target = dragTargetAt(x, width, edgeWidthPx, currentBlocks, axis)
                    hovered = target?.first?.start?.takeIf { event.type != PointerEventType.Exit }
                    pointerIcon = when (target?.second) {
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

                // Blocks of the same color would run into each other
                if (left > 0f) drawLine(colors.bgPrimary, Offset(left, 0f), Offset(left, h), 1.dp.toPx())

                if (blockWidth >= MinBlockWidthForMarks.toPx()) {
                    if (di.interval.isActive) drawCircle(colors.onTag, 3.dp.toPx(), Offset(left + 8.dp.toPx(), 9.dp.toPx()))

                    val isDragged = dragged != null && di.interval === dragged.preview
                    if (isDragged || (dragged == null && di.interval.start == hovered)) {
                        val handles = dragHandles(di.interval, axis)
                        fun grip(x: Float) = drawLine(
                            colors.onTag, Offset(x, h / 2 - 9.dp.toPx()), Offset(x, h / 2 + 9.dp.toPx()), 2.dp.toPx(), StrokeCap.Round
                        )
                        if (DragHandle.START in handles) grip(left + 4.dp.toPx())
                        if (DragHandle.END in handles) grip(right - 4.dp.toPx())
                    }
                }

                if (di.interval.start == selected?.start) {
                    fun frame(inset: Float, color: Color) = drawRect(
                        color = color,
                        topLeft = Offset(left + inset, inset),
                        size = Size((blockWidth - 2 * inset).coerceAtLeast(0f), h - 2 * inset),
                        style = Stroke(2.dp.toPx())
                    )
                    frame(1.dp.toPx(), colors.textPrimary)
                    frame(3.dp.toPx(), colors.onTag)
                }
            }

            // Current time, with a seam in the ground's color so that it stands out on every tag color
            if (now >= axis.start && now <= axis.end) {
                val nowX = now.toX()
                drawLine(colors.bgPrimary, Offset(nowX, 0f), Offset(nowX, h), 4.dp.toPx())
                drawLine(colors.textPrimary, Offset(nowX, 0f), Offset(nowX, h), 2.dp.toPx())
                drawCircle(colors.bgPrimary, 5.dp.toPx(), Offset(nowX, 0f))
                drawCircle(colors.textPrimary, 4.dp.toPx(), Offset(nowX, 0f))
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val density = LocalDensity.current

            shownIntervals.forEach { di ->
                val leftPx = axis.toX(di.clipStart, widthPx)
                val blockWidthPx = axis.toX(di.clipEnd, widthPx) - leftPx
                val blockWidthDp = with(density) { blockWidthPx.toDp() }
                val tags = di.interval.tags.joinToString(", ")

                if (blockWidthPx > 0f) {
                    val leftDp = with(density) { leftPx.toDp() }
                    @OptIn(ExperimentalFoundationApi::class)
                    TooltipArea(
                        tooltip = { IntervalTooltip(di, axis, now) },
                        tooltipPlacement = TooltipPlacement.CursorPoint(
                            alignment = Alignment.BottomCenter,
                            offset = DpOffset(0.dp, 8.dp)
                        ),
                        delayMillis = 400,
                        modifier = Modifier.offset(x = leftDp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(blockWidthDp)
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (blockWidthDp >= MinBlockWidthForTag) {
                                Text(
                                    text = tags,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onTag,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clearAndSetSemantics {}
                                )
                            }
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

@Composable
private fun IntervalTooltip(block: DisplayInterval, axis: TimelineAxis, now: Instant) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    val shape = RoundedCornerShape(TimewDimensions.borderRadiusControl)
    Column(
        Modifier
            .widthIn(max = 320.dp)
            .clip(shape)
            .background(colors.bgSecondary)
            .border(1.dp, colors.border, shape)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            block.interval.tags.joinToString(", ").ifEmpty { texts.common.noTags },
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary
        )
        Text(
            "${timeOfDay(block.startTime, axis.tz)} – ${if (block.interval.isActive && now < axis.end) texts.common.now else endOfDay(block.endTime, block.startTime, axis.tz)}  " +
                formatDurationCompact(block.endTime - block.startTime),
            style = TimewTypography.monospace,
            color = colors.textPrimary
        )
        block.interval.annotation?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        }
    }
}

/** The new times of a dragged interval, in the row of hour marks above its block. */
@Composable
private fun DragTimes(interval: Interval, center: (width: Float) -> Float) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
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
        val end = interval.end?.let { formatInstantToTime(it) } ?: texts.common.now
        Text(
            text = "${formatInstantToTime(interval.start)} – $end  ${formatDurationCompact(interval.duration)}",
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
 * A week as seven rows on one hour scale. Clicking a row, or pressing Enter on it, opens the day; clicking a block
 * selects the interval.
 */
@Composable
fun WeekTimeline(
    startDate: LocalDate,
    intervalsByDay: Map<LocalDate, List<Interval>>,
    tagColors: Map<String, Color>,
    dailyTotals: Map<LocalDate, Duration>,
    /** What to say about a day without tracked time. */
    emptyDay: (LocalDate) -> EmptyDay?,
    onDayClicked: (LocalDate) -> Unit,
    onIntervalSelected: (Interval) -> Unit,
    modifier: Modifier = Modifier,
    selected: Interval? = null,
    rowHeight: Dp = 56.dp
) {
    val tz = TimeZone.currentSystemDefault()
    val now = rememberNow(intervalsByDay)
    val today = now.toLocalDateTime(tz).date
    val hours = remember(intervalsByDay, now) { shownHours(intervalsByDay, tz) }
    val dayColumn = maxOf(104.dp, dayWidth(MaterialTheme.typography.titleMedium, withYear = false) + WeekDayStart)

    Column(modifier = modifier.fillMaxWidth()) {
        HourLabels(
            remember(startDate, tz, hours) { TimelineAxis(startDate, tz, hours.first, hours.last) },
            Modifier.padding(start = dayColumn, end = WeekTotalWidth)
        )
        repeat(7) { i ->
            val day = startDate.plus(DatePeriod(days = i))
            val dayIntervals = intervalsByDay[day] ?: emptyList()
            val axis = remember(day, tz, hours) { TimelineAxis(day, tz, hours.first, hours.last) }
            val (displayIntervals, gaps) = remember(dayIntervals, axis, now) {
                computeIntervalsAndGaps(dayIntervals.sortedBy { it.start }, axis.start, axis.end, axis.start, axis.end, now)
            }
            val empty = if (dayIntervals.isEmpty()) emptyDay(day) else null
            WeekRow(day, today, dailyTotals[day] ?: Duration.ZERO, empty, dayColumn, onClick = { onDayClicked(day) }, Modifier.height(rowHeight)) {
                DayTimelineContent(
                    axis = axis,
                    now = now,
                    intervals = dayIntervals,
                    displayIntervals = displayIntervals,
                    gaps = gaps,
                    tagColors = tagColors,
                    selected = selected,
                    onIntervalSelected = onIntervalSelected,
                    onGapClicked = { _, _ -> onDayClicked(day) },
                    onIntervalDragged = null, // the blocks are too small to drag here
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

private val WeekDayStart = 8.dp
private val WeekTotalWidth = 104.dp

@Composable
private fun WeekRow(
    day: LocalDate,
    today: LocalDate,
    total: Duration,
    empty: EmptyDay?,
    dayColumn: Dp,
    onClick: () -> Unit,
    modifier: Modifier,
    blocks: @Composable () -> Unit
) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val hovered by interactionSource.collectIsHoveredAsState()
    val shape = RoundedCornerShape(TimewDimensions.borderRadiusControl)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .focusRing(focused)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource, LocalIndication.current, role = Role.Button, onClickLabel = texts.timeline.openDay, onClick = onClick
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(dayColumn).padding(start = WeekDayStart)) {
            Text(
                formatDay(day, texts, day.year), // the week above has the year
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                textDecoration = if (hovered) TextDecoration.Underline else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (day == today) Text(texts.common.today, style = MaterialTheme.typography.labelSmall, color = colors.accentText)
        }
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
            blocks()
            if (empty != null) {
                Row(Modifier.padding(horizontal = 8.dp).background(colors.bgTertiary).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (empty.isMissing) {
                        Icon(TimewIcons.Warning, texts.days.countsAsMissing, tint = colors.warning, modifier = Modifier.padding(end = 6.dp).size(16.dp))
                    }
                    Text(
                        empty.name(texts),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (empty.isMissing) colors.warning else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Text(
            text = if (total > Duration.ZERO) formatDurationCompact(total) else "–",
            style = TimewTypography.monospace.copy(fontWeight = FontWeight.Bold),
            color = if (total > Duration.ZERO) colors.textPrimary else colors.textTertiary,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(WeekTotalWidth - 28.dp)
        )
        Icon(
            TimewIcons.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.width(28.dp).padding(start = 6.dp).size(18.dp)
        )
    }
}
