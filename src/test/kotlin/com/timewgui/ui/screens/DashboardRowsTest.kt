package com.timewgui.ui.screens

import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.totalWithin
import com.timewgui.ui.components.isRunningIn
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class DashboardRowsTest {

    private val utc = TimeZone.UTC
    private val monday = LocalDate(2026, 3, 2)
    private val tuesday = LocalDate(2026, 3, 3)
    private val week = daysOfWeek(monday)

    private fun at(time: String) = Instant.parse("2026-03-$time:00Z")
    private fun interval(start: String, end: String?) = Interval(id = 1, start = at(start), end = end?.let(::at), tags = emptyList())
    private fun entry(interval: Interval, day: LocalDate, worked: Duration) =
        day.bounds(utc).let { (start, end) -> DashboardRow.Entry(interval, start, end, worked) }

    @Test
    fun `only the last part of a running interval is still running`() {
        val now = at("03T01:00")
        val parts = weekRows(listOf(interval("02T22:00", null)), week, utc, now).filterIsInstance<DashboardRow.Entry>()
        assertEquals(listOf(true, false), parts.map { it.interval.isRunningIn(it.dayEnd, now) })
        assertEquals(false, interval("03T00:10", "03T00:20").isRunningIn(at("04T00:00"), now))
    }

    @Test
    fun `untracked time of five minutes or more gets a row`() {
        val a = interval("02T09:00", "02T10:00")
        val b = interval("02T10:04", "02T11:00")
        val c = interval("02T11:05", null)
        assertEquals(
            listOf(
                entry(a, monday, 1.hours), entry(b, monday, 56.minutes),
                DashboardRow.Gap(at("02T11:00"), at("02T11:05")), entry(c, monday, 55.minutes)
            ),
            dayRows(listOf(c, a, b), monday, utc, now = at("02T12:00"))
        )
    }

    @Test
    fun `week starts with the latest day and has no gaps across midnight`() {
        val first = interval("02T09:00", "02T10:00")
        val second = interval("03T09:00", "03T10:00")
        assertEquals(
            listOf(
                DashboardRow.Day(tuesday, 1.hours),
                entry(second, tuesday, 1.hours),
                DashboardRow.Day(monday, 1.hours),
                entry(first, monday, 1.hours),
            ),
            weekRows(listOf(first, second), week, utc, now = at("04T12:00"))
        )
    }

    @Test
    fun `an interval across midnight is under both days with its part of each`() {
        val night = interval("02T22:00", "03T01:30")
        val morning = interval("03T08:00", "03T09:00")
        assertEquals(
            listOf(
                DashboardRow.Day(tuesday, 2.hours + 30.minutes),
                entry(night, tuesday, 90.minutes),
                DashboardRow.Gap(at("03T01:30"), at("03T08:00")),
                entry(morning, tuesday, 1.hours),
                DashboardRow.Day(monday, 2.hours),
                entry(night, monday, 2.hours),
            ),
            weekRows(listOf(night, morning), week, utc, now = at("04T12:00"))
        )
    }

    @Test
    fun `a running timer counts for today only since midnight`() {
        val timer = interval("02T22:52", null)
        val now = at("03T00:02")
        val rows = weekRows(listOf(timer), week, utc, now)
        assertEquals(listOf(tuesday to 2.minutes, monday to 68.minutes), rows.filterIsInstance<DashboardRow.Day>().map { it.date to it.total })
        assertEquals(listOf(entry(timer, monday, 68.minutes)), dayRows(listOf(timer), monday, utc, now))
    }

    @Test
    fun `entries with odd seconds still add up to the day`() {
        val intervals = listOf(9, 11, 14).map {
            Interval(1, Instant.parse("2026-03-02T%02d:00:00Z".format(it)), Instant.parse("2026-03-02T%02d:50:40Z".format(it)), emptyList())
        }
        val rows = weekRows(intervals, week, utc, now = at("04T12:00"))
        assertEquals(listOf(152.minutes), rows.filterIsInstance<DashboardRow.Day>().map { it.total })
        assertEquals(listOf(51, 51, 50).map { it.minutes }, rows.filterIsInstance<DashboardRow.Entry>().map { it.worked })
    }

    @Test
    fun `the entries of a day add up to its total`() {
        val now = at("08T00:30")
        val intervals = listOf(
            interval("01T23:00", "02T00:45"), // since the Sunday before
            interval("02T22:00", "03T00:00"), // until midnight exactly
            interval("03T20:00", "05T03:00"), // over a whole day
            interval("07T23:00", null),
        )
        val rows = weekRows(intervals, week, utc, now)
        assertEquals(
            listOf("08", "07", "05", "04", "03", "02").map { LocalDate(2026, 3, it.toInt()) },
            rows.filterIsInstance<DashboardRow.Day>().map { it.date }
        )
        week.forEach { date ->
            val sum = dayRows(intervals, date, utc, now).filterIsInstance<DashboardRow.Entry>()
                .fold(Duration.ZERO) { sum, row -> sum + row.worked }
            val (start, end) = date.bounds(utc)
            assertEquals(intervals.totalWithin(start, end, now), sum, "$date")
        }
    }
}
