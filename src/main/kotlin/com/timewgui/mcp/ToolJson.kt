package com.timewgui.mcp

import com.timewgui.domain.dateOf
import com.timewgui.domain.isOverdue
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.RecurrenceEndType
import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.model.wholeMinutes
import com.timewgui.domain.taskOf
import com.timewgui.domain.timeByTask
import com.timewgui.domain.todaysTasks
import kotlin.time.Duration
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The [shown] ones of [entries], which are all that there were at that moment, as all tools show them. */
internal fun entriesJson(shown: List<Interval>, entries: List<Interval>, tasks: List<Task>, time: CallTime): JsonArray {
    val minutes = entries.wholeMinutes(time.now, time.tz)
    return shown.mapToJson { entryJson(it, minutes.getValue(it), tasks, time.tz) }
}

/** An entry as a whole and never with its `timew` ID. */
private fun entryJson(interval: Interval, worked: Duration, tasks: List<Task>, tz: TimeZone): JsonObject = buildJsonObject {
    put("start", interval.start.toOutput(tz))
    put("end", interval.end?.toOutput(tz))
    put("minutes", worked.inWholeMinutes)
    put("tags", interval.tags.toJson())
    put("note", interval.annotation?.takeIf { it.isNotBlank() })
    val task = taskOf(interval, tasks, tz)
    put("task", task?.let { buildJsonObject { put("id", it.id); put("title", it.title) } } ?: JsonNull)
}

/** The [shown] ones of [tasks] as all tools show them. Without the [entries], their time and which one is running are null. */
internal fun tasksJson(shown: List<Task>, tasks: List<Task>, entries: List<Interval>?, time: CallTime): JsonArray {
    val tracked = entries?.let { timeByTask(tasks, it, time.now, time.tz) }
    val running = entries?.running()?.let { taskOf(it, tasks, time.tz) }
    val places = tasks.withIndex().associate { (place, task) -> task.id to place }
    val onToday = todaysTasks(tasks, time.today, running?.id).mapTo(HashSet()) { it.id }
    return shown.mapToJson { task ->
        taskJson(
            task, places[task.id], tracked?.let { it[task.id] ?: Duration.ZERO }, entries?.let { task.id == running?.id },
            task.id in onToday, time.today
        )
    }
}

/** [place] is where it is in the user's order, and [tracked] all its time. */
private fun taskJson(
    task: Task, place: Int?, tracked: Duration?, running: Boolean?, onToday: Boolean, today: LocalDate
): JsonObject = buildJsonObject {
    put("id", task.id)
    put("title", task.title)
    put("tag", task.tag)
    put("context_tags", task.contextTags.toJson())
    put("status", task.status.label)
    put("note", task.note)
    put("created_at", dateOf(task.createdAt).toString())
    put("completed_at", task.completedAt?.let { dateOf(it).toString() })
    put("sort_order", place)
    put("repeat", task.recurrenceRule?.let(::repeatJson) ?: JsonNull)
    put("recurrence_template_id", task.recurrenceTemplateId)
    put("scheduled_date", task.scheduledDate?.let { dateOf(it).toString() })
    put("last_generated_date", task.lastGeneratedDate?.let { dateOf(it).toString() })
    put("planned_date", task.plannedDate?.toString())
    put("due_date", task.dueDate?.toString())
    put("tracked_minutes", tracked?.inWholeMinutes)
    put("running", running)
    put("overdue", task.isOverdue(today))
    put("on_today", onToday)
}

/** Only with the fields that count for this [rule]. */
internal fun repeatJson(rule: RecurrenceRule): JsonObject = buildJsonObject {
    put("frequency", rule.frequency.name.lowercase())
    if (rule.frequency == RecurrenceFrequency.WEEKLY) {
        put("days", DayOfWeek.entries.filter { it.ordinal + 1 in rule.daysOfWeek }.map { it.label }.toJson())
    }
    if (rule.endType == RecurrenceEndType.UNTIL_DATE) rule.endDate?.let { put("until", dateOf(it).toString()) }
    if (rule.endType == RecurrenceEndType.AFTER_OCCURRENCES) rule.maxOccurrences?.let { put("count", it) }
}

internal val TaskStatus.label: String get() = name.lowercase()

internal val DayOfWeek.label: String get() = name.take(3).lowercase()

/** The words for a status. */
internal val STATUSES: Map<String, TaskStatus> = TaskStatus.entries.associateBy { it.label }

internal fun List<String>.toJson(): JsonArray = mapToJson { JsonPrimitive(it) }

internal fun <T> List<T>.mapToJson(transform: (T) -> JsonElement) = JsonArray(map(transform))

/** For tools that also have an answer without the [tasks]. */
internal fun JsonObjectBuilder.putReasonIfUnavailable(tasks: Result<List<Task>>) {
    tasks.onFailure { put("tasks_unavailable", it.message ?: "Your tasks couldn't be read.") }
}
