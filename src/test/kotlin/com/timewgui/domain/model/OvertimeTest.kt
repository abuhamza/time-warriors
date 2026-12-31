package com.timewgui.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class OvertimeTest {

    private fun at(time: String) = Instant.parse("2026-03-$time:00Z")
    private fun interval(start: String, end: String?) = Interval(1, at(start), end?.let(::at), emptyList())

    private val workdays = DayOfWeek.entries.take(5).toSet()

    /** Monday is 2 March 2026. */
    private fun entries(start: Int, now: String, vararg intervals: Interval, excluded: Set<LocalDate> = emptySet()) =
        overtimeEntries(intervals.toList(), LocalDate(2026, 3, start), 8.hours, workdays, excluded, at(now), TimeZone.UTC)

    /** The days of [overtimeBalance], with single days off. */
    private fun overtimeEntries(
        intervals: List<Interval>,
        start: LocalDate,
        dailyTarget: Duration,
        workdays: Set<DayOfWeek>,
        excluded: Set<LocalDate>,
        now: Instant,
        tz: TimeZone
    ): List<DailyOvertimeEntry> {
        val rules = TargetRules(dailyTarget, Duration.ZERO, workdays, excluded.map { ExcludedDateRange(it, it) }, start)
        return overtimeBalance(intervals, start, rules, now, tz).entries
    }

    private fun balances(entries: List<DailyOvertimeEntry>) = entries.map { it.overtime - it.deficit }

    @Test
    fun `missing time counts once the day is over`() {
        val worked = arrayOf(interval("02T09:00", "02T16:00"), interval("03T09:00", "03T10:00"))
        assertEquals(listOf((-1).hours, Duration.ZERO), balances(entries(2, "03T12:00", *worked)))
        assertEquals(listOf((-1).hours, (-7).hours, Duration.ZERO), balances(entries(2, "04T00:00", *worked)))
    }

    @Test
    fun `overtime of today counts right away, also of a running timer`() {
        assertEquals(listOf(30.minutes), balances(entries(2, "02T17:30", interval("02T09:00", null))))
    }

    @Test
    fun `a day off counts the same with and without a reason`() {
        val friday = LocalDate(2026, 3, 6)
        fun balance(reason: String) = overtimeBalance(
            listOf(interval("05T09:00", "05T16:00")), LocalDate(2026, 3, 5),
            TargetRules(8.hours, 40.hours, workdays, listOf(ExcludedDateRange(friday, friday, reason)), LocalDate(2026, 3, 5)),
            at("08T12:00"), TimeZone.UTC
        )
        assertEquals((-1).hours, balance("").net)
        assertEquals(balance("Holiday"), balance(""))
    }

    @Test
    fun `all time counts on weekends and days off`() {
        val entries = entries(
            6, "08T12:00",
            interval("06T09:00", "06T10:00"), interval("07T09:00", "07T11:00"),
            excluded = setOf(LocalDate(2026, 3, 6))
        )
        assertEquals(listOf(1.hours, 2.hours, Duration.ZERO), balances(entries))
        assertEquals(listOf(true, false, false), entries.map { it.isExcluded })
        assertEquals(listOf(false, false, false), entries.map { it.isWorkday })
    }

    @Test
    fun `work across midnight belongs to both days`() {
        val entries = entries(2, "04T12:00", interval("02T20:00", "03T02:00"))
        assertEquals(listOf(4.hours, 2.hours, Duration.ZERO), entries.map { it.worked })
    }

    @Test
    fun `days count in whole minutes`() {
        val seconds = Interval(1, at("02T09:00"), Instant.parse("2026-03-02T17:30:59Z"), emptyList())
        assertEquals(listOf(30.minutes, Duration.ZERO), balances(entries(2, "03T00:00", seconds)))
    }

    @Test
    fun `totals ignore what lies outside`() {
        val list = listOf(interval("01T22:00", "02T01:00"), interval("02T23:30", null), interval("04T09:00", "04T10:00"))
        assertEquals(90.minutes, list.totalWithin(at("02T00:00"), at("03T00:00"), now = at("03T05:00")))
    }

    @Test
    fun `the balance is the sum of its days`() {
        val dayOff = LocalDate(2026, 3, 4)
        val rules = TargetRules(8.hours, 40.hours, workdays, listOf(ExcludedDateRange(dayOff, dayOff)), balanceStart = null)
        val intervals = listOf(
            interval("01T09:00", "01T10:00"), // before the start
            interval("02T09:00", "02T18:00"),
            interval("04T09:00", "04T11:00"),
            interval("06T11:00", null)
        )
        val balance = overtimeBalance(intervals, LocalDate(2026, 3, 2), rules, at("06T12:00"), TimeZone.UTC)

        assertEquals(listOf(1.hours, (-8).hours, 2.hours, (-8).hours, Duration.ZERO), balances(balance.entries))
        assertEquals((-13).hours, balance.net)
        assertEquals(listOf(LocalDate(2026, 3, 3), LocalDate(2026, 3, 5)), balance.missingDays)
    }

    @Test
    fun `a balance that starts in the future is empty`() {
        val rules = TargetRules(8.hours, 40.hours, workdays, emptyList(), balanceStart = null)
        val balance = overtimeBalance(emptyList(), LocalDate(2026, 3, 3), rules, at("02T12:00"), TimeZone.UTC)
        assertEquals(Balance(emptyList(), Duration.ZERO, emptyList()), balance)
    }
}
