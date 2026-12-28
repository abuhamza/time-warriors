package com.timewgui.domain.model

import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** The overtime balance. [net] is the sum of its [entries], [missingDays] are past workdays without tracked time. */
data class Balance(val entries: List<DailyOvertimeEntry>, val net: Duration, val missingDays: List<LocalDate>)

/**
 * The balance from [start] to today, whatever start [rules] have. Time beyond the daily target, and all time on days
 * off, is overtime. Time missing on a workday is a deficit, but not while the day is [DayStatus.OPEN]. The days are those
 * of the reports, so that both agree.
 */
fun overtimeBalance(intervals: List<Interval>, start: LocalDate, rules: TargetRules, now: Instant, tz: TimeZone): Balance {
    val today = now.toLocalDateTime(tz).date
    val entries = intervals.entriesPerDay(start, today, now, tz)
    val totals = DayTotals(rules.copy(balanceStart = start).days(entries, start, today, today))
    return Balance(
        entries = totals.days.map { it.overtimeEntry() },
        net = totals.difference ?: Duration.ZERO,
        missingDays = totals.days.filter { it.isMissing }.map { it.date }
    )
}

/** The days of [overtimeBalance], with single days off. */
fun overtimeEntries(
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

private fun ReportDay.overtimeEntry() = DailyOvertimeEntry(
    date = date,
    worked = worked,
    target = target,
    isWorkday = isWorkday,
    overtime = (worked - target).coerceAtLeast(Duration.ZERO),
    deficit = if (status == DayStatus.OPEN) Duration.ZERO else (target - worked).coerceAtLeast(Duration.ZERO),
    isExcluded = dayOff != null
)
