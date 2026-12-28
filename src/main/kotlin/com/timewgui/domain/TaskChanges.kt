package com.timewgui.domain

import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import java.time.LocalDate
import java.util.UUID
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

// The rules for changing the task list, shared by the app and the MCP server. Meant for TaskRepository.change, so that
// they start from the tasks as they are stored.

/** What to change in a task. Null leaves a field as it is. */
data class TaskEdit(
    val title: String? = null,
    val contextTags: List<String>? = null,
    val note: String? = null,
    /** Not for a repeating task. */
    val status: TaskStatus? = null,
    /** Only for a repeating task. */
    val rule: RecurrenceRule? = null,
)

class TaskGoneException : Exception("This task was deleted in the meantime.")

/** A deleted task can't be put back. [index] is its place among those that should be. */
class TaskRestoreException(val index: Int, message: String) : Exception(message)

fun taskTag(title: String): String {
    val slug = title
        .lowercase()
        .replace(Regex("[^a-z0-9]"), "-")
        .replace(Regex("-+"), "-")
        .trim('-')
        .take(50)
    return "task:$slug"
}

/** What [taskTag] makes, if need be with a number. All versions of the app have built it like this. */
private val TASK_TAG = Regex("task:[a-z0-9-]*")

/** The context tags of a task as they are stored: trimmed, without blank ones and each only once. */
fun cleanContextTags(tags: List<String>): List<String> = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

/** Adds a task, or with a [rule] a repeating one, whose task for today comes from [withTasksForToday]. */
fun List<Task>.withNewTask(
    title: String,
    contextTags: List<String>,
    note: String,
    status: TaskStatus,
    rule: RecurrenceRule?,
    now: Long,
): List<Task> = this + Task(
    id = UUID.randomUUID().toString(),
    title = title,
    tag = unusedTag(title),
    contextTags = contextTags,
    note = note,
    createdAt = now,
    sortOrder = size,
    recurrenceRule = rule,
).moved(status, now)

/** Changes only what [edit] names. Throws a [TaskGoneException], or an [IllegalArgumentException] if the task can't have it. */
fun List<Task>.withEdit(id: String, edit: TaskEdit, now: Long): List<Task> {
    val task = find { it.id == id } ?: throw TaskGoneException()
    val repeats = task.recurrenceRule != null
    require(edit.rule == null || repeats) { "“${task.title}” doesn't repeat. Only a new task can be made a repeating one." }
    require(edit.status == null || !repeats) { "“${task.title}” is a repeating task. Only its tasks for single days have a state." }
    val edited = task.copy(
        title = edit.title ?: task.title,
        contextTags = edit.contextTags ?: task.contextTags,
        note = edit.note ?: task.note,
        recurrenceRule = edit.rule ?: task.recurrenceRule,
    )
    val changed = if (edit.status == null || edit.status == task.status) edited else edited.moved(edit.status, now)
    return map { if (it.id == id) changed else it }
}

/** For a task whose timer started. It may have been finished or deleted meanwhile, and then stays that way. */
fun List<Task>.withStarted(id: String, now: Long): List<Task> =
    if (none { it.id == id && it.status == TaskStatus.TODO }) this
    else withEdit(id, TaskEdit(status = TaskStatus.IN_PROGRESS), now)

/** Removes a task, and with a repeating one also its tasks from [today] on. */
fun List<Task>.withoutTask(id: String, today: LocalDate): List<Task> {
    val todayStart = RecurrenceEngine.startOfDay(today)
    return filterNot { it.id == id || (it.recurrenceTemplateId == id && (it.scheduledDate == null || it.scheduledDate >= todayStart)) }
}

/**
 * Puts [deleted] tasks back, unchanged and last. Throws a [TaskRestoreException] if one has the ID of another task, or
 * the tag of an unrelated one, whose time it would then get. Also if the app can't have stored it.
 */
fun List<Task>.withRestored(deleted: List<Task>): List<Task> = deleted.foldIndexed(this) { index, tasks, task ->
    if (task.title.isBlank()) throw TaskRestoreException(index, "The title is blank.")
    if (!TASK_TAG.matches(task.tag)) {
        throw TaskRestoreException(index, "The tag \"${task.tag}\" isn't one that TimewGUI gives a task.")
    }
    if (tasks.any { it.id == task.id }) throw TaskRestoreException(index, "A task with the ID ${task.id} already exists.")
    tasks.find { it.tag == task.tag && it.seriesId != task.seriesId }?.let {
        throw TaskRestoreException(index, "The tag ${task.tag} belongs to another task by now, “${it.title}”.")
    }
    tasks + task
}

/** Adds the tasks that the repeating ones still have to create for [today]. */
fun List<Task>.withTasksForToday(today: LocalDate): List<Task> {
    val todayStart = RecurrenceEngine.startOfDay(today)
    return filter { it.recurrenceRule != null }.fold(this) { tasks, template ->
        val instances = tasks.filter { it.recurrenceTemplateId == template.id }
        when {
            // Also when that instance was deleted since: it must not come back
            template.lastGeneratedDate == todayStart -> tasks
            instances.any { it.scheduledDate == todayStart } -> tasks
            !RecurrenceEngine.shouldGenerateForDate(template, today, instances.size) -> tasks
            else -> tasks.map { if (it.id == template.id) it.copy(lastGeneratedDate = todayStart) else it } +
                RecurrenceEngine.generateInstance(template, today)
        }
    }
}

/**
 * The task a timer with [activeTags] belongs to, told by its tag. All days of a repeating task share one tag, so of
 * those it is the one with the [preferredId], or else the latest that is open.
 */
fun runningTask(tasks: List<Task>, activeTags: List<String>, preferredId: String? = null): Task? {
    val candidates = tasks.filter { it.recurrenceRule == null && it.tag in activeTags }
    return candidates.find { it.id == preferredId }
        ?: candidates.maxWithOrNull(
            compareBy({ it.status == TaskStatus.IN_PROGRESS }, { it.status == TaskStatus.TODO }, { it.scheduledDate ?: 0L })
        )
}

/** The tags of a timer for this task. */
fun Task.timerTags(): List<String> = (contextTags + tag).distinct()

val Task.isOpen: Boolean get() = status == TaskStatus.TODO || status == TaskStatus.IN_PROGRESS

/** Whether the task was planned for a day before [today] and is still open. */
fun Task.isOverdue(today: kotlinx.datetime.LocalDate): Boolean =
    scheduledDate != null && dateOf(scheduledDate) < today && isOpen

fun dateOf(epochMillis: Long): kotlinx.datetime.LocalDate =
    Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault()).date

/** The same for a repeating task and its tasks for single days, which share its tag. */
private val Task.seriesId: String get() = recurrenceTemplateId ?: id

private fun Task.moved(status: TaskStatus, now: Long) = when (status) {
    TaskStatus.DONE -> copy(status = status, completedAt = now)
    TaskStatus.TODO, TaskStatus.IN_PROGRESS -> copy(status = status, completedAt = null)
    TaskStatus.ARCHIVED -> copy(status = status)
}

/** Time is counted by tag, so two tasks with the same title need different ones. */
private fun List<Task>.unusedTag(title: String): String {
    val tag = taskTag(title)
    val used = map { it.tag }.toSet()
    return generateSequence(2) { it + 1 }.map { "$tag-$it" }.let { sequenceOf(tag) + it }.first { it !in used }
}
