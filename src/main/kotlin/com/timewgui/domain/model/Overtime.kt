package com.timewgui.domain.model

import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn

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
    // Each day then only looks at its own intervals, not at those of all the years
    val byDay = HashMap<LocalDate, MutableList<Interval>>()
    intervals.forEach { interval ->
        val last = minOf(today, (interval.end ?: now).toLocalDateTime(tz).date)
        var day = maxOf(start, interval.start.toLocalDateTime(tz).date)
        while (day <= last) {
            byDay.getOrPut(day) { mutableListOf() } += interval
            day = day.plus(DatePeriod(days = 1))
        }
    }
    return generateSequence(start) { it.plus(DatePeriod(days = 1)) }.takeWhile { it <= today }.map { date ->
        val worked = byDay[date].orEmpty().totalWithin(date.atStartOfDayIn(tz), date.plus(DatePeriod(days = 1)).atStartOfDayIn(tz), now)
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
