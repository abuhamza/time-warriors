package com.timewgui.domain

import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.text.ErrorTexts
import com.timewgui.domain.text.Explained
import com.timewgui.domain.text.Phrase
import java.util.UUID
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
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
    /** Only for an open task that doesn't repeat. */
    val planned: DateEdit? = null,
    /** Only for a one-off task. */
    val due: DateEdit? = null,
)

/** A new day, or none any more. */
data class DateEdit(val date: LocalDate?)

class TaskGoneException private constructor(override val phrase: Phrase) : Exception(phrase.english), Explained {
    constructor() : this(Phrase { it.errors.taskGone })
}

/** A change that a task of its kind can't have. */
class TaskRefusedException(override val phrase: Phrase) : IllegalArgumentException(phrase.english), Explained

/** A deleted task can't be put back. Only AI apps do that, so it is always in English. [index] is its place among those that should be. */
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
    planned: LocalDate? = null,
    due: LocalDate? = null,
): List<Task> = this + Task(
    id = UUID.randomUUID().toString(),
    title = title,
    tag = unusedTag(title),
    contextTags = contextTags,
    note = note,
    createdAt = now,
    sortOrder = size,
    recurrenceRule = rule,
).moved(status, now).withDays(DateEdit(planned), DateEdit(due))

/** Changes only what [edit] names. Throws a [TaskGoneException], or a [TaskRefusedException] if the task can't have it. */
fun List<Task>.withEdit(id: String, edit: TaskEdit, now: Long): List<Task> {
    val task = find { it.id == id } ?: throw TaskGoneException()
    val repeats = task.recurrenceRule != null
    task.refuseIf(edit.rule != null && !repeats) { errors, title -> errors.taskDoesNotRepeat(title) }
    task.refuseIf(edit.status != null && repeats) { errors, title -> errors.repeatingHasNoState(title) }
    val edited = task.copy(
        title = edit.title ?: task.title,
        contextTags = edit.contextTags ?: task.contextTags,
        note = edit.note ?: task.note,
        recurrenceRule = edit.rule ?: task.recurrenceRule,
    )
    val moved = if (edit.status == null || edit.status == task.status) edited else edited.moved(edit.status, now)
    val changed = moved.withDays(edit.planned, edit.due)
    return map { if (it.id == id) changed else it }
}

/**
 * For a task whose timer started: it is in progress and on the list of [today]. It may have been finished or deleted
 * meanwhile, and then stays that way.
 */
fun List<Task>.withStarted(id: String, now: Long, today: LocalDate): List<Task> =
    if (none { it.id == id && it.isPlannable }) this
    else withEdit(id, TaskEdit(status = TaskStatus.IN_PROGRESS, planned = DateEdit(today)), now)

/** Plans the tasks with these [ids] for [date], or for no day. Leaves out those that can't be planned, or are gone by now. */
fun List<Task>.withPlanned(ids: Set<String>, date: LocalDate?): List<Task> =
    map { if (it.id in ids && it.isPlannable) it.copy(plannedDate = date) else it }

/**
 * Of the open tasks that were planned for a day before [today], plans the [chosen] ones for it and the [others] for no
 * day. Leaves out those that another program has planned anew since they were shown.
 */
fun List<Task>.withLeftChosen(chosen: Set<String>, others: Set<String>, today: LocalDate): List<Task> {
    val left = filter { it.plannedDate?.let { day -> day < today } == true }.map { it.id }.toSet()
    return withPlanned(chosen intersect left, today).withPlanned(others intersect left, null)
}

/** Removes a task, and with a repeating one also its tasks from [today] on. */
fun List<Task>.withoutTask(id: String, today: java.time.LocalDate): List<Task> {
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

/**
 * Adds the tasks that the repeating ones still have to create for [today]. Each takes the place after the day before
 * it, so that the user needn't sort it again, and the first one comes last.
 */
fun List<Task>.withTasksForToday(today: java.time.LocalDate): List<Task> {
    val todayStart = RecurrenceEngine.startOfDay(today)
    return filter { it.recurrenceRule != null }.fold(this) { tasks, template ->
        val instances = tasks.filter { it.recurrenceTemplateId == template.id }
        when {
            // Also when that instance was deleted since: it must not come back
            template.lastGeneratedDate == todayStart -> tasks
            instances.any { it.scheduledDate == todayStart } -> tasks
            !RecurrenceEngine.shouldGenerateForDate(template, today, instances.size) -> tasks
            else -> {
                val instance = RecurrenceEngine.generateInstance(template, today)
                val updated = tasks.map { if (it.id == template.id) it.copy(lastGeneratedDate = todayStart) else it } + instance
                val before = instances.maxByOrNull { it.scheduledDate ?: 0L }
                if (before == null) updated else updated.withMoved(instance.id, before.id, after = true)
            }
        }
    }
}

/**
 * Puts a task directly before or [after] another one. The order of the list is the user's. Changes nothing if one of the
 * two is gone by now.
 */
fun List<Task>.withMoved(id: String, targetId: String, after: Boolean): List<Task> {
    val task = find { it.id == id } ?: return this
    if (id == targetId || none { it.id == targetId }) return this
    val others = this - task
    val index = others.indexOfFirst { it.id == targetId } + if (after) 1 else 0
    return (others.take(index) + task + others.drop(index)).mapIndexed { place, it -> it.copy(sortOrder = place) }
}

/**
 * The task that a [timer] belongs to, told by its tag. All days of a repeating task share one tag, so of those it is the
 * one with the [preferredId], or else the latest that is open. One in progress counts for the day on which it was
 * started, as an earlier day may have been left in progress. A day after the one on which the timer was started is only
 * taken if there is no other: a timer that runs over midnight stays with its task.
 */
fun runningTask(tasks: List<Task>, timer: Interval, preferredId: String? = null): Task? {
    val candidates = tasks.filter { it.recurrenceRule == null && it.tag in timer.tags }
    val timerDay = dateOf(timer.start.toEpochMilliseconds())
    fun Task.isLaterDay() = scheduledDate?.let { dateOf(it) > timerDay } == true
    return candidates.find { it.id == preferredId }
        ?: candidates.maxWithOrNull(
            compareBy<Task>(
                { it.isOpen }, { !it.isLaterDay() }, { it.workDay }, { it.status == TaskStatus.IN_PROGRESS }, { it.scheduledDate ?: 0L }
            )
        )
}

private val Task.workDay: LocalDate?
    get() = listOfNotNull(scheduledDate?.let(::dateOf), plannedDate.takeIf { status == TaskStatus.IN_PROGRESS }).maxOrNull()

/** The tags of a timer for this task. */
fun Task.timerTags(): List<String> = (contextTags + tag).distinct()

val Task.isOpen: Boolean get() = status == TaskStatus.TODO || status == TaskStatus.IN_PROGRESS

/** The day by which the task should be done: its due date, or as a single day of a repeating task that day. */
val Task.dueDay: LocalDate? get() = dueDate ?: scheduledDate?.let(::dateOf)

/** Whether the task was due before [today] and is still open. */
fun Task.isOverdue(today: LocalDate): Boolean = isOpen && dueDay?.let { it < today } == true

fun dateOf(epochMillis: Long): LocalDate =
    Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault()).date

/** The same for a repeating task and its tasks for single days, which share its tag. */
private val Task.seriesId: String get() = recurrenceTemplateId ?: id

/** Whether the task can be on the list of a day. */
val Task.isPlannable: Boolean get() = isOpen && recurrenceRule == null

private fun Task.refuseIf(impossible: Boolean, reason: (errors: ErrorTexts, title: String) -> String) {
    if (impossible) throw TaskRefusedException(Phrase { reason(it.errors, title) })
}

private fun Task.withDays(planned: DateEdit?, due: DateEdit?): Task {
    refuseIf(due?.date != null && (recurrenceRule != null || recurrenceTemplateId != null)) { errors, title -> errors.repeatingHasNoDue(title) }
    refuseIf(planned?.date != null && recurrenceRule != null) { errors, title -> errors.repeatingNotPlanned(title) }
    refuseIf(planned?.date != null && !isOpen) { errors, title -> errors.onlyOpenPlanned(title) }
    return copy(
        plannedDate = if (planned == null) plannedDate else planned.date,
        dueDate = if (due == null) dueDate else due.date,
    )
}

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
