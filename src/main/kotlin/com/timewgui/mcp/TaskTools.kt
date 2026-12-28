package com.timewgui.mcp

import com.timewgui.domain.RecurrenceEngine
import com.timewgui.domain.TaskEdit
import com.timewgui.domain.TaskGoneException
import com.timewgui.domain.TaskRestoreException
import com.timewgui.domain.cleanContextTags
import com.timewgui.domain.dateOf
import com.timewgui.domain.model.RecurrenceEndType
import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.withEdit
import com.timewgui.domain.withNewTask
import com.timewgui.domain.withTasksForToday
import io.modelcontextprotocol.kotlin.sdk.server.Server
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toJavaLocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val IF_TIME_UNAVAILABLE =
    "If there is a field time_unavailable, the tasks are stored, but their time couldn't be read: don't repeat the call."

private const val ADD_TASKS =
    "Adds tasks to the user's task list: new ones with tasks, or deleted ones with restore. Give one of the two. If one " +
        "task is refused, none is added. A task with repeat is a repeating one: it creates a task for each of its days, " +
        "the one for today right away. added has the tasks as list_tasks shows them, in your order, and after a repeating " +
        "one its task for today if there is one. To track time for a task, give its id to start_timer. $IF_TIME_UNAVAILABLE"

private const val UPDATE_TASKS =
    "Changes tasks. Only the fields you give are changed, and if one task is refused, none is changed. Set finished tasks " +
        "to done with this, don't delete them. A task keeps its tag, and so its time, even with a new title. A change of a " +
        "repeating task counts for the days to come: the task it has already created for today is changed with its own id. " +
        "updated has the tasks as list_tasks shows them, in your order. $IF_TIME_UNAVAILABLE"

private const val DELETE_TASK =
    "Deletes one task. Ask the user first and wait for their yes. Don't delete finished tasks: set them to done with " +
        "update_tasks. A repeating task is deleted with its tasks from today on, also finished ones; those of earlier days " +
        "stay. Entries tracked for a deleted task stay too. deleted has everything that was removed. To undo it, give that " +
        "list unchanged to add_tasks as restore: then the tasks have their time again."

/** The words for the days on which a task can repeat, with the number that a rule stores. */
private val DAYS: Map<String, Int> = DayOfWeek.entries.associate { it.label to it.isoDayNumber }

private val FREQUENCIES: Map<String, RecurrenceFrequency> = RecurrenceFrequency.entries.associateBy { it.name.lowercase() }

/** The last year that the app's own dialog accepts. */
private const val LAST_YEAR = 2099

/** The tools that manage the user's tasks. */
internal fun Server.addTaskTools(context: ToolContext) {
    val note = "note" to textField("Any text, also of several lines.")

    tool(
        context, "add_tasks", ToolKind.CHANGE, ADD_TASKS,
        inputSchema(
            "tasks" to objectsField(
                "The new tasks.",
                "title" to textField("What is to be done, in a few words."),
                "context_tags" to textsField(
                    "Tags that the timer of the task gets besides the task's own tag. Use existing ones, which get_status " +
                        "lists. If left out, the default ones from Settings. An empty list means none."
                ),
                note,
                "status" to choiceField("If left out, todo. Not for a repeating task.", STATUSES.keys),
                "repeat" to repeatField("Makes it a repeating task."),
                required = listOf("title")
            ),
            "restore" to objectsField("Deleted tasks to put back: the list deleted from delete_task, unchanged.")
        )
    ) { context.addTasks(it) }

    tool(
        context, "update_tasks", ToolKind.DESTRUCTIVE, UPDATE_TASKS,
        inputSchema(
            "tasks" to objectsField(
                "The tasks to change, each only once, with at least one field besides id.",
                "id" to textField("The id of the task from list_tasks."),
                "title" to textField("The new title."),
                "context_tags" to textsField("Replaces all context tags, so also give those to keep. An empty list removes them all."),
                "note" to textField("Replaces the note. An empty text removes it."),
                "status" to choiceField("The new status. Not for a repeating task, only for its tasks for single days.", STATUSES.keys),
                "repeat" to repeatField(
                    "Replaces the whole rule of a repeating task. Leave it out to keep the rule. To end a repeating task, " +
                        "give the same rule without count and with until as the last day, today at the earliest: it and " +
                        "its earlier days stay. Only a new task can be made a repeating one."
                ),
                required = listOf("id")
            ),
            required = listOf("tasks")
        )
    ) { context.updateTasks(it) }

    tool(
        context, "delete_task", ToolKind.DESTRUCTIVE, DELETE_TASK,
        inputSchema("id" to textField("The id of the task from list_tasks."), required = listOf("id"))
    ) { context.deleteTask(it) }
}

private fun repeatField(description: String) = objectField(
    "$description Without until and count it never ends; give at most one of them.",
    "frequency" to choiceField("weekdays is Monday to Friday, weekly is on certain days of the week.", FREQUENCIES.keys),
    "days" to choicesField("The days for weekly, at least one. Not for the others.", DAYS.keys),
    "until" to dateField("The last day, such as 2027-01-31."),
    "count" to numberField("After how many tasks it ends, counting those it has already created.", min = 1),
    required = listOf("frequency")
)

private suspend fun ToolContext.addTasks(input: ToolInput): JsonObject {
    val time = CallTime(this)
    val new = input.objects("tasks")
    val deleted = input.rawObjects("restore")
    if (new != null && deleted != null) throw ToolError("Give either tasks or restore, not both.")
    return when {
        new != null -> addNew(new.ifEmpty { throw input.emptyList("tasks") }, time)
        deleted != null -> restore(deleted.ifEmpty { throw input.emptyList("restore") }, time)
        else -> throw ToolError("Give either tasks or restore.")
    }
}

private suspend fun ToolContext.addNew(inputs: List<ToolInput>, time: CallTime): JsonObject {
    val defaultTags = cleanContextTags(settings.defaultContextTags)
    val adds = inputs.map { it.newTask(defaultTags, time) }
    val today = time.today.toJavaLocalDate()
    var added = emptyList<Task>()
    val stored = tasks.change { before ->
        val current = before.withTasksForToday(today)
        // After each one, so that the task for today follows its repeating one
        val all = adds.fold(current) { tasks, add -> add(tasks).withTasksForToday(today) }
        val known = current.mapTo(HashSet()) { it.id }
        added = all.filter { it.id !in known }
        all
    }.orToolError()
    return changedTasks("added", added, stored, time)
}

/** Checks the fields of a new task. Returns what adds it to the others. */
private fun ToolInput.newTask(defaultTags: List<String>, time: CallTime): (List<Task>) -> List<Task> {
    val title = required("title", title())
    val tags = contextTags() ?: defaultTags
    val note = text("note").orEmpty()
    val status = choice("status", STATUSES)
    val rule = rule()?.also { requireNotOver(it, time.today) }
    if (rule != null && status != null) {
        throw refusal("status", "A repeating task has none. Only its tasks for single days have one.")
    }
    return { it.withNewTask(title, tags, note, status ?: TaskStatus.TODO, rule, time.now.toEpochMilliseconds()) }
}

private suspend fun ToolContext.restore(deleted: List<JsonObject>, time: CallTime): JsonObject {
    val stored = tasks.restore(deleted)
        .onFailure { if (it is TaskRestoreException) throw ToolError("restore[${it.index}]: ${it.message}") }
        .orToolError()
    return changedTasks("added", stored.takeLast(deleted.size), stored, time)
}

/** What to change in the task with this [id], as given in [input]. */
private class Change(val input: ToolInput, val id: String, val edit: TaskEdit)

private suspend fun ToolContext.updateTasks(input: ToolInput): JsonObject {
    val time = CallTime(this)
    val changes = input.required("tasks", input.objects("tasks")).ifEmpty { throw input.emptyList("tasks") }.map(::changeOf)
    val ids = mutableSetOf<String>()
    changes.find { !ids.add(it.id) }?.let {
        throw it.input.refusal("id", "The task ${it.id} is given twice. Put all its changes into one object.")
    }
    val today = time.today.toJavaLocalDate()
    val stored = tasks.change { before ->
        // Again afterwards, as a new rule may also count for today
        changes.fold(before.withTasksForToday(today)) { tasks, change -> tasks.with(change, time) }.withTasksForToday(today)
    }.orToolError()
    val byId = stored.associateBy { it.id }
    return changedTasks("updated", ids.map(byId::getValue), stored, time)
}

private fun changeOf(input: ToolInput): Change {
    val id = input.required("id", input.text("id"))
    val edit = TaskEdit(
        title = input.title(),
        contextTags = input.contextTags(),
        note = input.text("note"),
        status = input.choice("status", STATUSES),
        rule = input.rule()
    )
    if (edit == TaskEdit()) {
        throw input.refusal("id", "Nothing to change. Give at least one of title, context_tags, note, status and repeat.")
    }
    return Change(input, id, edit)
}

private fun List<Task>.with(change: Change, time: CallTime): List<Task> {
    val task = find { it.id == change.id } ?: throw change.input.unknownId(change.id)
    // The same rule again changes nothing, so it may also have ended
    val newRule = change.edit.rule?.takeIf { rule -> task.recurrenceRule?.let(::repeatJson) != repeatJson(rule) }
    val changed = try {
        withEdit(change.id, change.edit.copy(rule = newRule), time.now.toEpochMilliseconds())
    } catch (e: IllegalArgumentException) {
        // Only a repeating task can have a rule, and only others a status
        val field = if (task.recurrenceRule == null) "repeat" else "status"
        val template = find { it.id == task.recurrenceTemplateId && it.recurrenceRule != null }
        throw change.input.refusal(
            field, e.message + template?.let { " This is only its task for one day. The repeating task has the ID ${it.id}." }.orEmpty()
        )
    }
    if (newRule != null) {
        change.input.requireNotOver(newRule, time.today)
        val created = count { it.recurrenceTemplateId == task.id }
        if (newRule.maxOccurrences != null && newRule.maxOccurrences <= created) throw change.input.refusal(
            "repeat.count",
            "It has already created $created of its tasks, which count too. Give a higher number, or until to end it."
        )
    }
    return changed
}

private suspend fun ToolContext.deleteTask(input: ToolInput): JsonObject {
    val today = CallTime(this).today.toJavaLocalDate()
    val id = input.required("id", input.text("id"))
    val deleted = tasks.delete(id, today)
        .onFailure { if (it is TaskGoneException) throw input.unknownId(id) }
        .orToolError()
    return buildJsonObject { put("deleted", JsonArray(deleted)) }
}

/** The answer once [changed] are stored. An error would make the AI do it again, so it also comes without the time. */
private suspend fun ToolContext.changedTasks(name: String, changed: List<Task>, stored: List<Task>, time: CallTime): JsonObject {
    val entries = runCatching { allEntries() }
    return buildJsonObject {
        put(name, tasksJson(changed, stored, entries.getOrNull(), time))
        entries.onFailure { put("time_unavailable", it.message ?: "The entries couldn't be read.") }
    }
}

/** In a single line, as in the app. */
private fun ToolInput.title(): String? = text("title")?.replace(Regex("\\R|\t"), " ")?.trim()
    ?.also { if (it.isEmpty()) throw refusal("title", "A task needs a title.") }

private fun ToolInput.contextTags(): List<String>? = texts("context_tags")?.let(::cleanContextTags)

private fun ToolInput.rule(): RecurrenceRule? {
    val repeat = fields("repeat") ?: return null
    val frequency = repeat.required("frequency", repeat.choice("frequency", FREQUENCIES))
    val days = repeat.choices("days", DAYS)
    if (frequency == RecurrenceFrequency.WEEKLY) {
        if (days.isNullOrEmpty()) throw repeat.refusal("days", "weekly needs at least one day, such as [\"mon\"].")
    } else if (days != null) {
        throw repeat.refusal("days", "Only weekly has days.")
    }
    val until = repeat.date("until")
    val count = repeat.number("count")
    if (until != null && count != null) throw repeat.refusal("count", "Give either until or count, not both.")
    if (until != null && until.year > LAST_YEAR) throw repeat.refusal("until", "The last day can't be after $LAST_YEAR.")
    if (count != null && count < 1) throw repeat.refusal("count", "Give 1 or more.")
    return RecurrenceRule(
        frequency = frequency,
        daysOfWeek = days.orEmpty().toSet(),
        endType = when {
            until != null -> RecurrenceEndType.UNTIL_DATE
            count != null -> RecurrenceEndType.AFTER_OCCURRENCES
            else -> RecurrenceEndType.FOREVER
        },
        endDate = until?.let { RecurrenceEngine.startOfDay(it.toJavaLocalDate()) },
        maxOccurrences = count
    )
}

/** For a [rule] from this input that isn't stored yet. */
private fun ToolInput.requireNotOver(rule: RecurrenceRule, today: LocalDate) {
    val until = rule.endDate?.let(::dateOf) ?: return
    if (until < today) throw refusal("repeat.until", "$until is over. Today is $today.")
}

private fun ToolInput.unknownId(id: String) = refusal("id", "No task has the ID $id. list_tasks shows the tasks.")

private fun ToolInput.emptyList(name: String) = refusal(name, "The list is empty.")
