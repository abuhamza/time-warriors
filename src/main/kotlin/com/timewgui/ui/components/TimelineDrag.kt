package com.timewgui.ui.components

import com.timewgui.domain.model.Interval
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private val SnapStep = 5.minutes
private val MinLength = 5.minutes

internal enum class DragHandle { START, END, BODY }

/** The handles [interval] can be dragged by: an end outside the axis stays put, and so does the end of a running timer. */
internal fun dragHandles(interval: Interval, axis: TimelineAxis): Set<DragHandle> = buildSet {
    val end = interval.end
    if (interval.start >= axis.start && interval.start < axis.end) add(DragHandle.START)
    if (end != null && end > axis.start && end <= axis.end) add(DragHandle.END)
    if (size == 2) add(DragHandle.BODY)
}

/**
 * The block and handle to drag from [x], or null. An edge can be grabbed up to [edgeWidth] away on both sides, but
 * never over another block, and a movable block always keeps its middle half for moving it.
 */
internal fun dragTargetAt(
    x: Float,
    width: Float,
    edgeWidth: Float,
    blocks: List<DisplayInterval>,
    axis: TimelineAxis
): Pair<Interval, DragHandle>? {
    blocks.find { x >= axis.toX(it.clipStart, width) && x <= axis.toX(it.clipEnd, width) }?.let { block ->
        val left = axis.toX(block.clipStart, width)
        val right = axis.toX(block.clipEnd, width)
        val handles = dragHandles(block.interval, axis)
        val edge = if (DragHandle.BODY in handles) minOf(edgeWidth, (right - left) / 4) else edgeWidth
        val handle = when {
            DragHandle.START in handles && x < left + edge -> DragHandle.START
            DragHandle.END in handles && x > right - edge -> DragHandle.END
            DragHandle.BODY in handles -> DragHandle.BODY
            else -> return null
        }
        return block.interval to handle
    }
    return blocks
        .flatMap { block ->
            dragHandles(block.interval, axis).mapNotNull { handle ->
                when (handle) {
                    DragHandle.START -> axis.toX(block.clipStart, width)
                    DragHandle.END -> axis.toX(block.clipEnd, width)
                    DragHandle.BODY -> null
                }?.let { edgeX -> (block.interval to handle) to abs(x - edgeX) }
            }
        }
        .filter { (_, distance) -> distance <= edgeWidth }
        .minByOrNull { (_, distance) -> distance }
        ?.first
}

/**
 * A drag of [interval] by [handle]. The limits are those at the time it started, so data that is refreshed meanwhile
 * can't move the block; timew still has the last word on overlaps.
 */
internal data class IntervalDrag(
    val interval: Interval,
    val handle: DragHandle,
    val earliest: Instant,
    val latest: Instant,
    /** The interval's end, or for a running timer the time the drag started. */
    val end: Instant,
    val preview: Interval = interval,
    /** The button was released and timew is being asked to make the change. */
    val released: Boolean = false
) {
    fun by(delta: Duration): IntervalDrag {
        val shownStart = maxOf(interval.start, earliest)
        val shownEnd = minOf(end, latest)
        val minLength = minOf(MinLength, shownEnd - shownStart)
        val newInterval = when (handle) {
            DragHandle.START -> interval.copy(
                start = snap(interval.start, delta).coerceIn(earliest, shownEnd - minLength)
            )
            DragHandle.END -> interval.copy(end = snap(end, delta).coerceIn(shownStart + minLength, latest))
            DragHandle.BODY -> {
                val length = end - interval.start
                val start = snap(interval.start, delta).coerceIn(earliest, latest - length)
                interval.copy(start = start, end = start + length)
            }
        }
        return copy(preview = newInterval)
    }
}

/** Starts a drag that stays on the axis, between the neighbours in [intervals], and out of the future. */
internal fun startDrag(
    interval: Interval,
    handle: DragHandle,
    intervals: List<Interval>,
    axis: TimelineAxis,
    now: Instant
): IntervalDrag {
    val end = interval.end ?: now
    val others = intervals.filter { it != interval }
    val previousEnd = others
        // timew wants a second between an interval without length and the next one
        .mapNotNull { if (it.end == it.start) it.start + 1.seconds else it.end }
        .filter { it <= interval.start }
        .maxOrNull()
    val nextStart = others.map { it.start }.filter { it >= end }.minOrNull()
    return IntervalDrag(
        interval = interval,
        handle = handle,
        earliest = maxOf(axis.start, previousEnd ?: axis.start),
        // An interval that already ends in the future may stay there, but not go further
        latest = minOf(axis.end, nextStart ?: axis.end, maxOf(now, end)),
        end = end
    )
}

/** Moves [time] by [delta] to the closest full 5 minutes, or back to [time] itself when that is closer. */
private fun snap(time: Instant, delta: Duration): Instant {
    val target = time + delta
    val step = SnapStep.inWholeMilliseconds
    val snapped = Instant.fromEpochMilliseconds((target.toEpochMilliseconds() / step.toDouble()).roundToLong() * step)
    return if (delta.absoluteValue <= (snapped - target).absoluteValue) time else snapped
}
