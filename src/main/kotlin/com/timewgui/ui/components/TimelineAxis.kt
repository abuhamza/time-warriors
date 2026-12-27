package com.timewgui.ui.components

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/** Maps the time between two full hours of [date] to pixels. A day with a DST change is 23 or 25 hours long. */
internal data class TimelineAxis(
    val date: LocalDate,
    val tz: TimeZone,
    val startHour: Int = 0,
    val endHour: Int = 24
) {
    val start: Instant = instantOf(startHour)
    val end: Instant = instantOf(endHour)

    /** The full hours to mark, without those a DST change skips. */
    val hours: List<Pair<Int, Instant>> = (startHour..endHour)
        .map { it to instantOf(it) }
        .filter { (hour, instant) -> instant.toLocalDateTime(tz).hour == hour % 24 }

    fun toX(instant: Instant, width: Float): Float = ((instant - start) / (end - start)).toFloat() * width

    fun toInstant(x: Float, width: Float): Instant = start + toDuration(x.coerceIn(0f, width), width)

    fun toDuration(dx: Float, width: Float): Duration =
        ((end - start).inWholeMilliseconds * dx.toDouble() / width).roundToLong().milliseconds

    private fun instantOf(hour: Int): Instant =
        date.plus(DatePeriod(days = hour / 24)).atTime(hour % 24, 0).toInstant(tz)
}
