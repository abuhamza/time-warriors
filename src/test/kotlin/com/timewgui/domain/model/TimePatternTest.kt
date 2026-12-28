package com.timewgui.domain.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class TimePatternTest {

    private val now = at("31T12:00")

    private fun at(time: String) = Instant.parse("2026-03-$time:00Z")

    private fun interval(start: String, end: String?, vararg tags: String) = Interval(1, at(start), end?.let(::at), tags.toList())

    private fun patterns(vararg intervals: Interval, now: Instant = this.now, tz: TimeZone = TimeZone.UTC) =
        dayPatterns(intervals.toList().entriesPerDay(now, tz), now)

    @Test
    fun `a day has blocks, switches and gaps`() {
        val day = patterns(
            interval("02T09:00", "02T10:00", "a"),
            interval("02T10:03", "02T11:00", "a"),
            interval("02T11:00", "02T11:30", "b"),
            interval("02T12:30", "02T13:00", "b")
        ).single()

        assertEquals(LocalDate(2026, 3, 2), day.date)
        assertEquals(177.minutes, day.worked)
        assertEquals(
            listOf(
                Block(at("02T09:00"), at("02T11:00"), setOf("a")),
                Block(at("02T11:00"), at("02T11:30"), setOf("b")),
                Block(at("02T12:30"), at("02T13:00"), setOf("b"))
            ),
            day.blocks
        )
        assertEquals(1, day.switches)
        assertEquals(2.hours, day.longestBlock)
        assertEquals(listOf(Gap(at("02T11:30"), at("02T12:30"))), day.gaps)
        assertEquals(63.minutes, day.untracked)
    }

    @Test
    fun `the order of tags doesn't matter`() {
        val day = patterns(interval("02T09:00", "02T10:00", "a", "b"), interval("02T10:00", "02T11:00", "b", "a")).single()
        assertEquals(listOf(Block(at("02T09:00"), at("02T11:00"), setOf("a", "b"))), day.blocks)
        assertEquals(0, day.switches)
    }

    @Test
    fun `five minutes are a gap and end a block`() {
        val day = patterns(interval("02T09:00", "02T10:00", "a"), interval("02T10:05", "02T11:00", "a")).single()
        assertEquals(2, day.blocks.size)
        assertEquals(listOf(Gap(at("02T10:00"), at("02T10:05"))), day.gaps)
    }

    @Test
    fun `an entry over midnight counts on both days`() {
        val days = patterns(interval("03T09:00", "03T10:00", "b"), interval("02T22:00", "03T01:00", "a"))
        assertEquals(listOf(LocalDate(2026, 3, 2), LocalDate(2026, 3, 3)), days.map { it.date })
        assertEquals(listOf(2.hours, 2.hours), days.map { it.worked })
        assertEquals(listOf(2.hours, 1.hours), days.map { it.longestBlock })
        assertEquals(listOf(Duration.ZERO, 8.hours), days.map { it.untracked })
    }

    @Test
    fun `a day with one entry has no gaps`() {
        val day = patterns(interval("02T09:00", "02T10:00", "a")).single()
        assertEquals(emptyList(), day.gaps)
        assertEquals(Duration.ZERO, day.untracked)
        assertEquals(0, day.switches)
    }

    @Test
    fun `a running entry ends now`() {
        val day = patterns(interval("02T09:00", null, "a"), now = at("02T10:30")).single()
        assertEquals(listOf(Block(at("02T09:00"), at("02T10:30"), setOf("a"))), day.blocks)
    }

    @Test
    fun `entries without length are left out`() {
        val days = patterns(
            interval("02T09:00", "02T10:00", "a"), interval("02T10:30", "02T10:30", "b"), interval("02T11:00", "02T12:00", "a"),
            interval("04T09:00", "04T09:00", "a")
        )
        assertEquals(listOf(LocalDate(2026, 3, 2)), days.map { it.date })
        assertEquals(0, days.single().switches)
        assertEquals(listOf(Gap(at("02T10:00"), at("02T11:00"))), days.single().gaps)
    }

    @Test
    fun `worked is in whole minutes, block lengths are exact`() {
        val day = patterns(Interval(1, at("02T09:00"), Instant.parse("2026-03-02T09:30:59Z"), listOf("a"))).single()
        assertEquals(30.minutes, day.worked)
        assertEquals(Instant.parse("2026-03-02T09:30:59Z") - at("02T09:00"), day.longestBlock)
    }

    @Test
    fun `overlapping entries leave no gap where something is tracked`() {
        val day = patterns(
            interval("02T09:00", "02T12:00", "a"),
            interval("02T10:00", "02T11:00", "b"),
            interval("02T12:30", "02T13:00", "b")
        ).single()
        assertEquals(listOf(3.hours, 1.hours, 30.minutes), day.blocks.map { it.end - it.start })
        assertEquals(1, day.switches)
        assertEquals(listOf(Gap(at("02T12:00"), at("02T12:30"))), day.gaps)
        assertEquals(30.minutes, day.untracked)
    }

    @Test
    fun `a block that contains another entry ends at the later end`() {
        val day = patterns(interval("02T09:00", "02T12:00", "a"), interval("02T10:00", "02T11:00", "a")).single()
        assertEquals(listOf(Block(at("02T09:00"), at("02T12:00"), setOf("a"))), day.blocks)
        assertEquals(Duration.ZERO, day.untracked)
    }

    @Test
    fun `the day on which summer time starts has 23 hours`() {
        // In Berlin, 29 March goes from 23:00Z to 22:00Z, and 02:00 is followed by 03:00
        val days = patterns(
            interval("28T22:30", "29T02:00", "a"), // 23:30 to 04:00
            interval("29T08:00", "29T09:00", "a"),
            interval("29T21:00", "29T23:00", "a"), // 23:00 to 01:00
            tz = TimeZone.of("Europe/Berlin")
        )
        assertEquals((28..30).map { LocalDate(2026, 3, it) }, days.map { it.date })
        assertEquals(listOf(30.minutes, 5.hours, 1.hours), days.map { it.worked })
        assertEquals(3.hours, days[1].longestBlock)
        assertEquals(18.hours, days[1].untracked)
        assertEquals(at("29T22:00"), days[1].blocks.last().end)
    }
}
