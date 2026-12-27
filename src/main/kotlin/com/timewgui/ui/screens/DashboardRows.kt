package com.timewgui.ui.screens

import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.durationWithin
import com.timewgui.domain.model.toWholeMinutes
import com.timewgui.domain.model.totalWithin
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Pauses shorter than this aren't worth a row. */
private val MinGap = 5.minutes

/** A row in a table of tracked time. */
internal sealed interface DashboardRow {
    data class Day(val date: LocalDate, val total: Duration) : DashboardRow

    /** The part of [interval] between [dayStart] and [dayEnd], [worked] in whole minutes. */
    data class Entry(val interval: Interval, val dayStart: Instant, val dayEnd: Instant, val worked: Duration) : DashboardRow

    /** Untracked time between two intervals of the same day. */
    data class Gap(val start: Instant, val end: Instant) : DashboardRow
}

/** Rows of the day in order of time, with the untracked time in between. */
internal fun dayRows(intervals: List<Interval>, date: LocalDate, tz: TimeZone, now: Instant): List<DashboardRow> = buildList {
    val (dayStart, dayEnd) = date.bounds(tz)
    var lastEnd: Instant? = null
    val ofDay = intervals.within(dayStart, dayEnd, now).sortedBy { it.start }
    val durations = ofDay.map { it.durationWithin(dayStart, dayEnd, now) }.toWholeMinutes()
    for ((interval, worked) in ofDay.zip(durations)) {
        lastEnd?.let { if (interval.start - it >= MinGap) add(DashboardRow.Gap(it, interval.start)) }
        add(DashboardRow.Entry(interval, dayStart, dayEnd, worked))
        lastEnd = interval.end
    }
}

/**
 * Rows of those [days] that have tracked time, the latest day first, each under a heading with its total. An interval
 * that crosses midnight is under both days, each with its own part, so that the rows add up to the totals.
 */
internal fun weekRows(intervals: List<Interval>, days: List<LocalDate>, tz: TimeZone, now: Instant): List<DashboardRow> =
    days.sortedDescending().flatMap { date ->
        val rows = dayRows(intervals, date, tz, now)
        if (rows.isEmpty()) rows else listOf(DashboardRow.Day(date, intervals.minutesOn(date, tz, now))) + rows
    }

/** Monday to Sunday of the week that [date] is in. */
internal fun daysOfWeek(date: LocalDate): List<LocalDate> {
    val monday = date.minus(DatePeriod(days = date.dayOfWeek.ordinal))
    return List(7) { monday.plus(DatePeriod(days = it)) }
}

/** Start and end of the day, which is 23 or 25 hours long when the clocks change. */
internal fun LocalDate.bounds(tz: TimeZone): Pair<Instant, Instant> =
    atStartOfDayIn(tz) to plus(DatePeriod(days = 1)).atStartOfDayIn(tz)

/** Time tracked on [date] in whole minutes, the unit in which days are shown and added up. */
internal fun List<Interval>.minutesOn(date: LocalDate, tz: TimeZone, now: Instant): Duration {
    val (start, end) = date.bounds(tz)
    return totalWithin(start, end, now).inWholeMinutes.minutes
}

/** The intervals that have a part between [start] and [end]. */
internal fun List<Interval>.within(start: Instant, end: Instant, now: Instant): List<Interval> =
    filter { it.start < end && (it.end ?: now) > start }
