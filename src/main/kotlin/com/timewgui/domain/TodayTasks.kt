package com.timewgui.domain

import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import kotlinx.datetime.LocalDate

// What belongs on the list of today's tasks, for the home screen and the MCP server alike.

/**
 * Today's tasks: planned for [today], due by then, or running. First the open ones in the order of the [tasks], then
 * those finished today, the latest first.
 */
fun todaysTasks(tasks: List<Task>, today: LocalDate, runningId: String?): List<Task> {
    val anyway = onListAnyway(tasks, today, runningId)
    val (open, finished) = tasks.filter { task ->
        task.recurrenceRule == null && (task.isOpen || task.isDoneOn(today)) && (task.plannedDate == today || task.id in anyway)
    }.partition { it.isOpen }
    return open + finished.sortedByDescending { it.completedAt }
}

/**
 * The IDs of the tasks that are on the list of [today] without being planned, as they are due by then or running. Of a
 * repeating task only the latest day is due: what was missed before would otherwise fill the list. None is once the
 * repeating task was deleted, as its latest day may have gone with it.
 */
fun onListAnyway(tasks: List<Task>, today: LocalDate, runningId: String?): Set<String> {
    val latestDays = tasks.filter { it.recurrenceTemplateId != null }.groupingBy { it.recurrenceTemplateId }
        .fold(0L) { latest, day -> maxOf(latest, day.scheduledDate ?: 0L) }.toMutableMap()
    val templates = tasks.filter { it.recurrenceRule != null }
    latestDays.keys.retainAll(templates.map { it.id }.toSet())
    // The latest day may be deleted by now
    templates.forEach { template ->
        template.lastGeneratedDate?.let { latestDays[template.id] = maxOf(it, latestDays[template.id] ?: 0L) }
    }
    return tasks.filter { task ->
        val isLatest = task.recurrenceTemplateId == null || task.scheduledDate == latestDays[task.recurrenceTemplateId]
        isLatest && task.dueDay?.let { it <= today } == true
    }.mapTo(HashSet()) { it.id }.apply { runningId?.let(::add) }
}

private fun Task.isDoneOn(day: LocalDate) = status == TaskStatus.DONE && completedAt?.let(::dateOf) == day

/** The open tasks that were planned for a day before [today] and aren't on its list anyway. */
fun leftFromEarlier(tasks: List<Task>, today: LocalDate, runningId: String?): List<Task> {
    val anyway = onListAnyway(tasks, today, runningId)
    return tasks.filter { task ->
        task.isOpen && task.recurrenceTemplateId == null && task.plannedDate?.let { it < today } == true && task.id !in anyway
    }
}
