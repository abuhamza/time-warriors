package com.timewgui.domain

import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.totalWithin
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Tracked time by task id, for tasks that have any. All days of a repeating task share one tag, so each of them gets
 * what was tracked from its own day until the next one; the repeating task itself gets the sum.
 */
fun timeByTask(tasks: List<Task>, intervals: List<Interval>, now: Instant): Map<String, Duration> {
    val scheduledDays = tasks.filter { it.recurrenceTemplateId != null }
        .groupBy({ it.recurrenceTemplateId }, { it.scheduledDate })
    val byTag = HashMap<String, MutableList<Interval>>()
    intervals.forEach { interval -> interval.tags.forEach { byTag.getOrPut(it) { mutableListOf() } += interval } }
    return tasks.associate { task ->
        val day = task.scheduledDate
        val nextDay = scheduledDays[task.recurrenceTemplateId]?.filterNotNull()?.filter { day != null && it > day }?.minOrNull()
        val from = day?.let(Instant::fromEpochMilliseconds) ?: Instant.DISTANT_PAST
        val to = nextDay?.let(Instant::fromEpochMilliseconds) ?: now
        task.id to byTag[task.tag].orEmpty().totalWithin(from, to, now)
    }.filterValues { it > Duration.ZERO }
}
