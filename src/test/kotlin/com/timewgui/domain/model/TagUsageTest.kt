package com.timewgui.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class TagUsageTest {

    private fun interval(id: Int, start: String, end: String, vararg tags: String) =
        Interval(id, Instant.parse(start), Instant.parse(end), tags.toList())

    @Test
    fun `an interval counts in full for each of its tags`() {
        val old = interval(2, "2026-02-26T08:00:00Z", "2026-02-26T09:00:00Z", "docs")
        val new = interval(1, "2026-02-27T08:00:00Z", "2026-02-27T10:00:00Z", "docs", "api")

        val usage = tagUsage(listOf(old, new))

        assertEquals(listOf("api", "docs"), usage.map { it.name })
        assertEquals(listOf(2.hours, 3.hours), usage.map { it.total })
        assertEquals(listOf(new, old), usage.last().intervals)
    }

    @Test
    fun `untagged time belongs to no tag`() {
        assertEquals(emptyList(), tagUsage(listOf(interval(1, "2026-02-27T08:00:00Z", "2026-02-27T10:00:00Z"))))
    }

    @Test
    fun `totals are the same as in the reports`() {
        // Seconds that only add up to a minute across days
        val intervals = (1..9).map { interval(it, "2026-03-0${it}T08:00:00Z", "2026-03-0${it}T08:10:50Z", "docs") }
        val now = Instant.parse("2026-03-31T12:00:00Z")
        val month = ReportPeriod.containing(PeriodKind.MONTH, LocalDate(2026, 3, 1))
        val rules = TargetRules(daily = 8.hours, weekly = 40.hours, workdays = emptySet(), daysOff = emptyList(), balanceStart = null)
        val report = buildReport(intervals, month, rules, LocalDate(2026, 3, 31), now, TimeZone.UTC)

        assertEquals(90.minutes, tagUsage(intervals, now, TimeZone.UTC).single().total)
        assertEquals(90.minutes, report.tags.single().worked)
    }
}
