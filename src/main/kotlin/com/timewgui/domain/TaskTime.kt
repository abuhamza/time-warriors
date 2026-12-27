package com.timewgui.domain

import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.ReportEntry
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.entriesPerDay
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Tracked time by task id, for tasks that have any. All days of a repeating task share one tag, so each of them gets
 * what was tracked from its own day until the next one; the repeating task itself gets the sum. Minutes are rounded per
 * day as for the tags.
 */
fun timeByTask(
    tasks: List<Task>,
    intervals: List<Interval>,
    now: Instant,
    tz: TimeZone = TimeZone.currentSystemDefault()
): Map<String, Duration> {
    fun Task.day() = scheduledDate?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(tz).date }
    val scheduledDays = tasks.filter { it.recurrenceTemplateId != null }
        .groupBy({ it.recurrenceTemplateId }, { it.day() })
    val byTag = HashMap<String, MutableList<ReportEntry>>()
    intervals.entriesPerDay(now, tz).forEach { entry -> entry.tags.forEach { byTag.getOrPut(it) { mutableListOf() } += entry } }
    return tasks.associate { task ->
        val day = task.day()
        val nextDay = scheduledDays[task.recurrenceTemplateId]?.filterNotNull()?.filter { day != null && it > day }?.minOrNull()
        task.id to byTag[task.tag].orEmpty()
            .filter { (day == null || it.date >= day) && (nextDay == null || it.date < nextDay) }
            .fold(Duration.ZERO) { sum, entry -> sum + entry.worked }
    }.filterValues { it > Duration.ZERO }
}
