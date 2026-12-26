package com.timewgui.ui.components

import com.timewgui.domain.model.Interval
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class TimelineDragTest {

    private val berlin = TimeZone.of("Europe/Berlin")
    private val day = TimelineAxis(LocalDate(2026, 1, 15), berlin)
    private val evening = at("20:00")

    /** "HH:mm" on the 15th, or a full date and time. */
    private fun at(time: String): Instant =
        LocalDateTime.parse(if ('T' in time) time else "2026-01-15T$time").toInstant(berlin)

    private fun interval(start: String, end: String?) = Interval(1, at(start), end?.let(::at), listOf("a"))

    private fun drag(
        interval: Interval,
        handle: DragHandle,
        delta: Duration,
        vararg others: Interval,
        axis: TimelineAxis = day,
        now: Instant = evening
    ): Interval = startDrag(interval, handle, listOf(interval, *others), axis, now).by(delta).preview

    private val block = interval("10:00", "11:00")

    // Moving and snapping

    @Test
    fun `edges snap to 5 minutes`() {
        assertEquals(interval("09:35", "11:00"), drag(block, DragHandle.START, (-24).minutes))
        assertEquals(interval("10:00", "11:25"), drag(block, DragHandle.END, 26.minutes))
    }

    @Test
    fun `body keeps its length when it snaps`() {
        val odd = interval("10:02:20", "11:03:50")
        assertEquals(interval("10:30", "11:31:30"), drag(odd, DragHandle.BODY, 28.minutes))
    }

    @Test
    fun `a drag that ends where it began changes nothing, even off the grid`() {
        val odd = interval("10:02:20", "11:03:50")
        DragHandle.entries.forEach { handle ->
            assertEquals(odd, drag(odd, handle, Duration.ZERO))
            assertEquals(odd, drag(odd, handle, 30.seconds))
        }
    }

    @Test
    fun `each step is measured from the original, not from the last preview`() {
        val drag = startDrag(block, DragHandle.BODY, listOf(block), day, evening)
        assertEquals(interval("10:05", "11:05"), drag.by(2.hours).by(5.minutes).preview)
    }

    // Limits

    @Test
    fun `stops at the neighbours`() {
        val before = interval("08:00", "09:12")
        val after = interval("12:03", "13:00")
        assertEquals(interval("09:12", "11:00"), drag(block, DragHandle.START, (-3).hours, before, after))
        assertEquals(interval("10:00", "12:03"), drag(block, DragHandle.END, 3.hours, before, after))
        assertEquals(interval("09:12", "10:12"), drag(block, DragHandle.BODY, (-3).hours, before, after))
        assertEquals(interval("11:03", "12:03"), drag(block, DragHandle.BODY, 3.hours, before, after))
    }

    @Test
    fun `touching neighbours leave no room to move`() {
        val others = arrayOf(interval("09:00", "10:00"), interval("11:00", "12:00"))
        assertEquals(block, drag(block, DragHandle.BODY, 1.hours, *others))
        assertEquals(block, drag(block, DragHandle.BODY, (-1).hours, *others))
    }

    @Test
    fun `stays a second behind a neighbour without length, which timew counts as overlap`() {
        assertEquals(interval("09:12:01", "11:00"), drag(block, DragHandle.START, (-3).hours, interval("09:12", "09:12")))
    }

    @Test
    fun `stops at a running timer`() =
        assertEquals(interval("10:00", "12:03"), drag(block, DragHandle.END, 3.hours, interval("12:03", null)))

    @Test
    fun `stops at both midnights`() {
        val now = at("2026-01-17T12:00")
        assertEquals(interval("00:00", "11:00"), drag(block, DragHandle.START, (-20).hours, now = now))
        assertEquals(interval("10:00", "2026-01-16T00:00"), drag(block, DragHandle.END, 20.hours, now = now))
        assertEquals(interval("00:00", "01:00"), drag(block, DragHandle.BODY, (-20).hours, now = now))
        assertEquals(interval("23:00", "2026-01-16T00:00"), drag(block, DragHandle.BODY, 20.hours, now = now))
    }

    @Test
    fun `does not end in the future`() {
        val now = at("11:32")
        assertEquals(interval("10:00", "11:32"), drag(block, DragHandle.END, 3.hours, now = now))
        assertEquals(interval("10:32", "11:32"), drag(block, DragHandle.BODY, 3.hours, now = now))
    }

    @Test
    fun `an interval that already ends in the future can't go further`() {
        val now = at("09:00")
        assertEquals(block, drag(block, DragHandle.END, 1.hours, now = now))
        assertEquals(interval("10:00", "10:30"), drag(block, DragHandle.END, (-30).minutes, now = now))
    }

    @Test
    fun `keeps at least 5 minutes`() {
        assertEquals(interval("10:55", "11:00"), drag(block, DragHandle.START, 3.hours))
        assertEquals(interval("10:00", "10:05"), drag(block, DragHandle.END, (-3).hours))
    }

    @Test
    fun `an interval under 5 minutes can grow but not shrink`() {
        val short = interval("10:00", "10:03")
        assertEquals(short, drag(short, DragHandle.START, 1.hours))
        assertEquals(short, drag(short, DragHandle.END, (-1).hours))
        assertEquals(interval("10:00", "10:15"), drag(short, DragHandle.END, 12.minutes))
    }

    // Midnight and the running interval

    @Test
    fun `only the edge in the shown day can be dragged, and not the body`() {
        val overnight = interval("22:00", "2026-01-16T02:00")
        val nextDay = TimelineAxis(LocalDate(2026, 1, 16), berlin)
        assertEquals(setOf(DragHandle.START), dragHandles(overnight, day))
        assertEquals(setOf(DragHandle.END), dragHandles(overnight, nextDay))
        assertEquals(emptySet(), dragHandles(interval("2026-01-14T22:00", "2026-01-16T02:00"), day))
        assertEquals(DragHandle.entries.toSet(), dragHandles(interval("22:00", "2026-01-16T00:00"), day))
    }

    @Test
    fun `the edge of an overnight interval keeps 5 minutes in the shown day`() {
        val overnight = interval("22:00", "2026-01-16T02:00")
        val nextDay = TimelineAxis(LocalDate(2026, 1, 16), berlin)
        val now = at("2026-01-17T12:00")
        assertEquals(interval("23:55", "2026-01-16T02:00"), drag(overnight, DragHandle.START, 5.hours, now = now))
        assertEquals(
            interval("22:00", "2026-01-16T00:05"),
            drag(overnight, DragHandle.END, (-5).hours, axis = nextDay, now = now)
        )
    }

    @Test
    fun `only the start of the running interval can be dragged`() {
        val running = interval("10:00", null)
        assertEquals(setOf(DragHandle.START), dragHandles(running, day))
        assertEquals(emptySet(), dragHandles(interval("2026-01-14T22:00", null), day))
        assertEquals(interval("09:12", null), drag(running, DragHandle.START, (-3).hours, interval("08:00", "09:12")))
        assertEquals(interval("10:27", null), drag(running, DragHandle.START, 3.hours, now = at("10:32")))
    }

    // Days with a DST change

    @Test
    fun `body keeps its real length across a DST change`() {
        val spring = TimelineAxis(LocalDate(2026, 3, 29), berlin)
        val now = at("2026-04-01T00:00")
        val moved = drag(
            interval("2026-03-29T01:00", "2026-03-29T01:45"), DragHandle.BODY, 30.minutes, axis = spring, now = now
        )
        assertEquals(interval("2026-03-29T01:30", "2026-03-29T03:15"), moved)
        assertEquals(45.minutes, moved.duration)
    }

    @Test
    fun `last hour of a 25-hour day can be reached`() {
        val autumn = TimelineAxis(LocalDate(2026, 10, 25), berlin)
        val late = interval("2026-10-25T20:00", "2026-10-25T21:00")
        val dragged = drag(late, DragHandle.END, 5.hours, axis = autumn, now = at("2026-11-01T00:00"))
        assertEquals(interval("2026-10-25T20:00", "2026-10-26T00:00"), dragged)
    }

    // Hit testing on a day of 2400 px, so 100 px are an hour

    private fun targetAt(x: Float, vararg intervals: Interval): DragHandle? {
        val blocks = intervals.map { DisplayInterval(it, it.start, it.end ?: evening, it.start, it.end ?: evening) }
        return dragTargetAt(x, 2400f, 6f, blocks, day)?.second
    }

    @Test
    fun `edges can be grabbed from both sides`() {
        assertEquals(DragHandle.START, targetAt(995f, block))
        assertEquals(DragHandle.START, targetAt(1005f, block))
        assertEquals(DragHandle.BODY, targetAt(1050f, block))
        assertEquals(DragHandle.END, targetAt(1095f, block))
        assertEquals(DragHandle.END, targetAt(1105f, block))
        assertNull(targetAt(990f, block))
        assertNull(targetAt(1110f, block))
    }

    @Test
    fun `a narrow block keeps its middle for moving and its edges beside it`() {
        val narrow = interval("10:00", "10:05") // 8.3 px
        assertEquals(DragHandle.START, targetAt(996f, narrow))
        assertEquals(DragHandle.START, targetAt(1001f, narrow))
        assertEquals(DragHandle.BODY, targetAt(1004f, narrow))
        assertEquals(DragHandle.END, targetAt(1007f, narrow))
        assertEquals(DragHandle.END, targetAt(1012f, narrow))
    }

    @Test
    fun `an edge is not grabbed over a neighbour`() {
        val next = interval("11:00", "12:00")
        assertEquals(DragHandle.END, targetAt(1098f, block, next))
        assertEquals(DragHandle.START, targetAt(1102f, block, next))
    }

    @Test
    fun `a small gap is shared by the closest edges`() {
        val next = interval("11:05", "12:00")
        assertEquals(DragHandle.END, targetAt(1102f, block, next))
        assertEquals(DragHandle.START, targetAt(1106f, block, next))
    }

    @Test
    fun `parts that can't be dragged are no target`() {
        val running = interval("19:00", null)
        assertEquals(DragHandle.START, targetAt(1902f, running))
        assertNull(targetAt(1950f, running))
        assertNull(targetAt(1998f, running))
        assertNull(targetAt(2002f, running))
    }
}
