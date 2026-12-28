package com.timewgui.domain

import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.ReportEntry
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.entriesPerDay
import com.timewgui.domain.model.sumDurations
import java.util.TreeSet
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Tracked time by task id, for tasks that have any. Minutes are rounded per day as for the tags. */
fun timeByTask(
    tasks: List<Task>,
    intervals: List<Interval>,
    now: Instant,
    tz: TimeZone = TimeZone.currentSystemDefault()
): Map<String, Duration> =
    entriesByTask(tasks, intervals.entriesPerDay(now, tz), tz)
        .mapValues { (_, entries) -> entries.sumDurations { it.worked } }
        .filterValues { it > Duration.ZERO }

/**
 * Which of the [entries] belong to which task, by task id, for tasks that have any. All days of a repeating task share
 * one tag, so each of them gets what was tracked from its own day until the next one; the repeating task itself gets all.
 */
fun entriesByTask(tasks: List<Task>, entries: List<ReportEntry>, tz: TimeZone): Map<String, List<ReportEntry>> {
    fun Task.day() = scheduledDate?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(tz).date }
    val scheduledDays = tasks.filter { it.recurrenceTemplateId != null }
        .groupBy({ it.recurrenceTemplateId }, { it.day() })
        .mapValues { (_, days) -> days.filterNotNullTo(TreeSet()) }
    val byTag = HashMap<String, MutableList<ReportEntry>>()
    entries.forEach { entry -> entry.tags.forEach { byTag.getOrPut(it) { mutableListOf() } += entry } }
    return tasks.associate { task ->
        val day = task.day()
        val nextDay = day?.let { scheduledDays[task.recurrenceTemplateId]?.higher(it) }
        task.id to byTag[task.tag].orEmpty()
            .filter { (day == null || it.date >= day) && (nextDay == null || it.date < nextDay) }
    }.filterValues { it.isNotEmpty() }
}

/**
 * The task that [interval] was tracked for. While it is running, that is the [runningTask]. Afterwards, of a repeating
 * task it is the one that gets the time of the day on which the interval starts, whatever state its days are in.
 */
fun taskOf(interval: Interval, tasks: List<Task>, tz: TimeZone): Task? {
    val end = interval.end ?: return runningTask(tasks, interval.tags)
    val tagged = tasks.filter { it.tag in interval.tags }
    if (tagged.isEmpty()) return null
    val date = interval.start.toLocalDateTime(tz).date
    val ids = entriesByTask(tagged, listOf(interval).entriesPerDay(date, date, end, tz), tz).keys
    // Several may remain if it has the tags of several tasks
    return runningTask(tagged.filter { it.id in ids }, interval.tags)
}
