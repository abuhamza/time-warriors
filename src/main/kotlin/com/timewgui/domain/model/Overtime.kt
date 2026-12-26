package com.timewgui.domain.model

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * One entry per day from [start] to today. Time beyond [dailyTarget], and all time on days off, is overtime. Time missing
 * on a workday is a deficit, but only once the day is over: today would otherwise start with a full day missing.
 * Days count in whole minutes, as they are shown, so that the balance is the sum of the visible figures.
 */
fun overtimeEntries(
    intervals: List<Interval>,
    start: LocalDate,
    dailyTarget: Duration,
    workdays: Set<DayOfWeek>,
    excluded: Set<LocalDate>,
    now: Instant,
    tz: TimeZone
): List<DailyOvertimeEntry> {
    val clock = object : Clock { override fun now() = now }
    val today = clock.todayIn(tz)
    return generateSequence(start) { it.plus(DatePeriod(days = 1)) }.takeWhile { it <= today }.map { date ->
        val worked = intervals.totalWithin(date.atStartOfDayIn(tz), date.plus(DatePeriod(days = 1)).atStartOfDayIn(tz), now)
            .inWholeMinutes.minutes
        val isExcluded = date in excluded
        val isWorkday = date.dayOfWeek in workdays && !isExcluded
        val target = if (isWorkday) dailyTarget.inWholeMinutes.minutes else Duration.ZERO
        DailyOvertimeEntry(
            date = date,
            worked = worked,
            target = target,
            isWorkday = isWorkday,
            overtime = (worked - target).coerceAtLeast(Duration.ZERO),
            deficit = if (date < today) (target - worked).coerceAtLeast(Duration.ZERO) else Duration.ZERO,
            isExcluded = isExcluded,
        )
    }.toList()
}
