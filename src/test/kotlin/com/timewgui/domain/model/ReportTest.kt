package com.timewgui.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.jupiter.api.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import com.timewgui.domain.text.English

class ReportTest {
    // Monday 2 March to Sunday 8 March 2026
    private val monday = LocalDate(2026, 3, 2)
    private val week = ReportPeriod.containing(PeriodKind.WEEK, monday)
    private val sunday = LocalDate(2026, 3, 8)
    private val rules = TargetRules(
        daily = 8.hours,
        weekly = 40.hours,
        workdays = DayOfWeek.entries.take(5).toSet(),
        daysOff = emptyList(),
        balanceStart = LocalDate(2026, 1, 1)
    )

    private fun at(time: String) = Instant.parse("2026-03-${time}Z")

    private fun interval(start: String, end: String?, vararg tags: String) =
        Interval(id = 1, start = at(start), end = end?.let(::at), tags = tags.toList())

    private fun report(
        vararg intervals: Interval,
        period: ReportPeriod = week,
        rules: TargetRules = this.rules,
        today: LocalDate = sunday,
        now: Instant = at("08T12:00:00")
    ) = buildReport(intervals.toList(), period, rules, today, now, TimeZone.UTC)

    private fun Report.day(day: Int) = total.days.single { it.date == LocalDate(2026, 3, day) }

    @Test
    fun `time across midnight is split between the days and clipped to the period`() {
        val report = report(
            interval("01T23:00:00", "02T01:00:00"),
            interval("03T22:00:00", "04T02:30:00"),
            interval("08T23:00:00", "09T04:00:00"),
            now = at("10T00:00:00")
        )

        assertEquals(1.hours, report.day(2).worked)
        assertEquals(2.hours, report.day(3).worked)
        assertEquals(2.5.hours, report.day(4).worked)
        assertEquals(1.hours, report.day(8).worked)
        assertEquals(6.5.hours, report.worked)
        assertEquals(listOf(at("02T00:00:00") to at("02T01:00:00")), report.entries.take(1).map { it.start to it.end })
    }

    @Test
    fun `an interval that ends at midnight has no part on the next day`() {
        val report = report(interval("03T22:00:00", "04T00:00:00"))
        assertEquals(listOf(LocalDate(2026, 3, 3)), report.entries.map { it.date })
    }

    @Test
    fun `only the last part of a running interval is running`() {
        val report = report(interval("03T23:00:00", null), today = LocalDate(2026, 3, 4), now = at("04T00:30:00"))
        assertEquals(listOf(at("04T00:00:00"), null), report.entries.map { it.end })
        assertEquals(listOf(60.minutes, 30.minutes), report.entries.map { it.worked })
    }

    @Test
    fun `entries, days, months and tags add up to the total`() {
        val random = Random(1)
        val intervals = (0 until 300).map {
            val start = at("01T00:00:00") + (it * 7).hours + random.nextInt(3600).seconds
            Interval(id = it, start = start, end = start + random.nextInt(1, 6 * 3600).seconds, tags = listOf("t${it % 4}"))
        }
        val year = ReportPeriod.containing(PeriodKind.YEAR, monday)
        val report = buildReport(intervals, year, rules, LocalDate(2026, 12, 31), at("30T00:00:00"), TimeZone.UTC)

        fun sum(durations: List<Duration>) = durations.fold(Duration.ZERO, Duration::plus)
        assertEquals(report.worked, sum(report.entries.map { it.worked }))
        assertEquals(report.worked, sum(report.spans.map { it.worked }))
        assertEquals(report.worked, sum(report.tags.map { it.worked }))
        assertEquals(report.worked, sum(report.total.days.map { it.worked }))
        assertEquals(100, report.tags.sumOf { it.percent })
        assertEquals(12, report.spans.size)
        // Each day is its exact time rounded down, as on the other screens
        for ((date, entries) in report.entries.groupBy { it.date }) {
            val from = Instant.parse("${date}T00:00:00Z")
            val exact = intervals.totalWithin(from, from + 24.hours, at("30T00:00:00"))
            assertEquals(exact.inWholeMinutes.minutes, sum(entries.map { it.worked }))
        }
    }

    @Test
    fun `several tags count in full for each and untagged time has its own row`() {
        val report = report(
            interval("02T08:00:00", "02T10:00:00", "a", "b"),
            interval("02T10:00:00", "02T11:00:00", "b"),
            interval("02T11:00:00", "02T12:00:00")
        )
        assertEquals(
            listOf(TagShare("b", 3.hours, 75), TagShare("a", 2.hours, 50), TagShare(null, 1.hours, 25)),
            report.tags
        )
        assertEquals(6.hours, report.tagSum)
        assertEquals(4.hours, report.worked)
    }

    @Test
    fun `an unfinished today isn't compared until its target is reached`() {
        val tuesday = LocalDate(2026, 3, 3)
        val before = report(
            interval("02T08:00:00", "02T17:00:00"), interval("03T08:00:00", null),
            today = tuesday, now = at("03T13:00:00")
        )
        assertEquals(1.hours, before.total.difference)
        assertEquals(tuesday, before.total.open?.date)
        assertEquals(8.hours, before.day(3).target)

        val after = report(
            interval("02T08:00:00", "02T17:00:00"), interval("03T08:00:00", null),
            today = tuesday, now = at("03T18:00:00")
        )
        assertEquals(3.hours, after.total.difference)
        assertNull(after.total.open)
    }

    @Test
    fun `missing days, days off and weekends are told apart`() {
        val report = report(
            interval("02T08:00:00", "02T16:00:00"),
            interval("07T08:00:00", "07T10:00:00"),
            rules = rules.copy(daysOff = listOf(ExcludedDateRange(LocalDate(2026, 3, 4), LocalDate(2026, 3, 6), "Holiday")))
        )
        assertTrue(report.day(3).isMissing)
        assertEquals(DayOff("Holiday", isAbsence = false), report.day(4).dayOff)
        assertNull(report.day(3).dayOff)
        assertEquals(false, report.day(8).isWorkday)
        // Monday and Tuesday have a target, Saturday's work counts in full
        assertEquals(10.hours - 16.hours, report.total.difference)
        assertEquals(WeekTarget(16.hours, 40.hours, daysOff = 3), report.weekTarget)
    }

    @Test
    fun `a day off without a reason is still a day off`() {
        val wednesday = LocalDate(2026, 3, 4)
        val report = report(rules = rules.copy(daysOff = listOf(ExcludedDateRange(wednesday, wednesday, " "))))
        val day = report.day(4)
        assertEquals(DayOff(null, isAbsence = false), day.dayOff)
        assertEquals(listOf(Duration.ZERO, false, false), listOf(day.target, day.isMissing, day.isWorkday))
        assertEquals(WeekTarget(32.hours, 40.hours, daysOff = 1), report.weekTarget)
    }

    @Test
    fun `days off have a name in every case`() {
        assertEquals("Holiday", DayOff("Holiday", isAbsence = true).name(English))
        assertEquals("Absence", DayOff(null, isAbsence = true).name(English))
        assertEquals("Day off", DayOff(null, isAbsence = false).name(English))
    }

    @Test
    fun `days before the balance starts aren't compared`() {
        val report = report(
            interval("02T08:00:00", "02T16:00:00"),
            interval("05T08:00:00", "05T17:00:00"),
            rules = rules.copy(balanceStart = LocalDate(2026, 3, 5)),
            today = LocalDate(2026, 3, 6), now = at("06T00:00:00")
        )
        assertEquals(17.hours, report.worked)
        assertEquals(LocalDate(2026, 3, 5), report.total.countedFrom)
        assertEquals(1.hours, report.total.difference)
    }

    @Test
    fun `without a balance only days with tracked time are compared`() {
        val report = report(interval("02T08:00:00", "02T17:00:00"), rules = rules.copy(balanceStart = null))
        assertEquals(1.hours, report.total.difference)
        assertEquals(0, report.total.missingDays)
    }

    @Test
    fun `a period without targets has nothing to compare`() {
        assertNull(report(rules = rules.copy(daily = Duration.ZERO, balanceStart = null)).total.difference)
        assertNull(report(rules = rules.copy(weekly = Duration.ZERO)).weekTarget)
    }

    @Test
    fun `apportion rounds the largest remainders up`() {
        assertEquals(listOf(60L, 0L), apportion(listOf(3600, 59), 60))
        assertEquals(listOf(1L, 2L), apportion(listOf(80, 100), 60))
        assertEquals(emptyList(), apportion(emptyList(), 60))
    }

    @Test
    fun `an empty day says why nothing is tracked`() {
        val holiday = LocalDate(2026, 3, 3)
        val rules = TargetRules(8.hours, 40.hours, DayOfWeek.entries.take(5).toSet(), listOf(ExcludedDateRange(holiday, holiday, "Holiday")), LocalDate(2026, 3, 3))
        val today = LocalDate(2026, 3, 9)
        fun on(day: Int) = rules.emptyDay(LocalDate(2026, 3, day), today)

        assertEquals(EmptyDay.Nothing(isMissing = false), on(2)) // before the balance starts
        assertEquals(EmptyDay.Off(DayOff("Holiday", isAbsence = false)), on(3))
        assertEquals(EmptyDay.Nothing(isMissing = true), on(4))
        assertEquals(EmptyDay.NotAWorkday, on(7))
        assertEquals(EmptyDay.NothingYet, on(9))
        assertEquals(null, on(10))
    }

    private fun figures(first: LocalDate, last: LocalDate, vararg intervals: Interval) =
        rangeFigures(intervals.toList(), first, last, rules, sunday, at("08T12:00:00"), TimeZone.UTC)

    @Test
    fun `a range equals the week report`() {
        val intervals = arrayOf(
            interval("01T23:00:00", "02T07:00:30", "a"),
            interval("03T08:00:00", "03T17:00:00", "a", "b"),
            interval("08T11:00:00", null)
        )
        val report = report(*intervals)
        val figures = figures(monday, sunday, *intervals)

        assertEquals(17.hours, figures.totals.worked)
        assertEquals((-23).hours, figures.totals.difference)
        assertEquals(3, figures.totals.missingDays)
        assertEquals(report.worked, figures.totals.worked)
        assertEquals(report.total.countedWorked, figures.totals.countedWorked)
        assertEquals(report.total.target, figures.totals.target)
        assertEquals(report.total.difference, figures.totals.difference)
        assertEquals(report.total.missingDays, figures.totals.missingDays)
        assertEquals(report.entries, figures.entries)
        assertEquals(report.tags, figures.tags)
        assertEquals(WeekTarget(40.hours, 40.hours, daysOff = 0), figures.weekTarget)
        assertEquals(report.weekTarget, figures.weekTarget)
    }

    @Test
    fun `ten days have no week target`() {
        val figures = figures(LocalDate(2026, 2, 27), sunday, interval("01T10:00:00", "01T12:00:00"))
        assertEquals(10, figures.totals.days.size)
        assertEquals(2.hours, figures.totals.worked)
        assertNull(figures.weekTarget)
    }

    @Test
    fun `seven days from another day than Monday have no week target`() {
        assertNull(figures(LocalDate(2026, 3, 1), LocalDate(2026, 3, 7)).weekTarget)
    }
}
