package com.timewgui.mcp

import com.timewgui.domain.applyChanges
import com.timewgui.domain.cli.TimewException
import com.timewgui.domain.dateOf
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.model.TimewarriorDateFormat
import com.timewgui.domain.timerTags
import com.timewgui.domain.withStarted
import io.modelcontextprotocol.kotlin.sdk.server.Server
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val START_TIMER =
    "Starts a timer for work that goes on now. Give tags, or the task_id of a task, whose tags are then used and which " +
        "becomes in progress if it was to do. Without both, the entry has no tags. A timer that is already running ends " +
        "when the new one starts: ended is that entry, or null if there was none. If the running timer has exactly these " +
        "tags, it just goes on, and started is that entry with its earlier start. Entries can't overlap, so a start in " +
        "the past must be after the start of the running entry and after the end of all others. If there is a field " +
        "task_not_updated, the timer runs, but the status of the task couldn't be changed: don't start it again."

private const val STOP_TIMER = "Stops the running timer, now or at an earlier time. Fails if no timer is running."

private const val ADD_ENTRY =
    "Adds an entry for work that is over and wasn't tracked, for example to fill a gap. Give tags or a task_id; without " +
        "both, the entry has no tags. The status of the task doesn't change. Entries can't overlap, not even with the " +
        "running one. For work that still goes on use start_timer."

private const val EDIT_ENTRY =
    "Corrects one entry, which is identified by its start. Only the fields you give are changed. Returns the entry before " +
        "and after. Entries can't overlap, and an entry can't be moved past another one: add it at its new time with " +
        "add_entry, then delete the old one. The end of a running entry can't be set: use stop_timer. If the change fails " +
        "halfway, the error shows the entry as it is then."

private const val DELETE_ENTRY =
    "Deletes one entry, which is identified by its start. Ask the user first and wait for their yes. The answer has " +
        "everything that is needed to add the entry again with add_entry, or with start_timer if it was still running."

private const val OVERLAP = "Entries can't overlap, and there is another one at that time. list_entries shows it."

private const val IN_THE_WAY =
    "The entry can't be moved past another one, because its start and end move one after the other. Add it at its new time " +
        "with add_entry, then delete the old one."

/** Those before 1970 `timew` takes for a tag, without an error. */
private val EARLIEST = Instant.parse("1980-01-01T00:00:00Z")

/** The tools that track and correct time. */
internal fun Server.addTimeTools(context: ToolContext) {
    val taskId = "task_id" to textField("The id of a task from list_tasks, instead of tags.")
    val tags = "tags" to textsField("The tags, such as [\"work\", \"email\"]. Use existing ones, which get_status lists.")
    val entry = "start" to textField("The start of the entry, exactly as list_entries returns it.")

    tool(
        context, "start_timer", ToolKind.CHANGE, START_TIMER,
        inputSchema(tags, taskId, "start" to textField("When the work began, such as 2026-12-28T14:30. If left out, now."))
    ) { context.startTimer(it) }

    tool(
        context, "stop_timer", ToolKind.CHANGE, STOP_TIMER,
        inputSchema("end" to textField("When the work ended, such as 2026-12-28T14:30. If left out, now."))
    ) { context.stopTimer(it) }

    tool(
        context, "add_entry", ToolKind.CHANGE, ADD_ENTRY,
        inputSchema(
            "start" to textField("When the work began, such as 2026-12-28T14:30."),
            "end" to textField("When it ended. Not in the future."),
            tags, taskId, "note" to textField("What was done."),
            required = listOf("start", "end")
        )
    ) { context.addEntry(it) }

    tool(
        context, "edit_entry", ToolKind.DESTRUCTIVE, EDIT_ENTRY,
        inputSchema(
            entry,
            "new_start" to textField("The new start, such as 2026-12-28T14:30."),
            "new_end" to textField("The new end."),
            "tags" to textsField("Replaces all tags, so also give those to keep. An empty list removes them all."),
            "note" to textField("Replaces the note. An empty text removes it."),
            required = listOf("start")
        )
    ) { context.editEntry(it) }

    tool(
        context, "delete_entry", ToolKind.DESTRUCTIVE, DELETE_ENTRY, inputSchema(entry, required = listOf("start"))
    ) { context.deleteEntry(it) }
}

private suspend fun ToolContext.startTimer(input: ToolInput): JsonObject {
    val time = CallTime(this)
    val start = input.pastMoment("start", time)
    val work = work(input, time)
    val (started, ended) = locked { start(work.tags, start, time) }

    // Only now, as in the app. The timer runs in any case, and an error would make the AI start it again.
    val moved = if (work.task?.status == TaskStatus.TODO) {
        tasks.change { it.withStarted(work.task.id, time.now.toEpochMilliseconds()) }
    } else null
    val stored = if (moved?.isSuccess == true) moved else readTasks()
    val shown = stored.getOrDefault(listOfNotNull(work.task))
    return buildJsonObject {
        put("started", entryJson(started, shown, time.now, time.tz))
        put("ended", ended?.let { entryJson(it, shown, time.now, time.tz) } ?: JsonNull)
        moved?.onFailure { put("task_not_updated", it.message ?: "Your tasks can't be changed.") }
        if (work.task == null) putReasonIfUnavailable(stored)
    }
}

/** Returns the running entry, and the one that ran before if that ended. */
private suspend fun ToolContext.start(tags: List<String>, start: Instant?, time: CallTime): Pair<Interval, Interval?> {
    val before = allEntries().running()
    if (before != null) {
        val runsSince = before.start.toOutput(time.tz)
        if (before.tags.toSet() == tags.toSet()) {
            // timew would change nothing either, but would confirm the new start
            if (start == null || start == before.start) return before to null
            throw ToolError("A timer with these tags has been running since $runsSince. Use edit_entry to change its start.")
        }
        // At the same time timew would drop the running entry
        if (start != null && start <= before.start) {
            throw ToolError("The running entry starts at $runsSince. A new one can only start after that.")
        }
    }
    timew.start(tags, start?.let(TimewarriorDateFormat::format)).orReason()
    val entries = entriesAfterChange()
    val started = entries.running() ?: throw ToolError("The timer was started, but isn't running anymore.")
    return started to before?.let { entries.find { entry -> entry.start == it.start && !entry.isActive } }
}

private suspend fun ToolContext.stopTimer(input: ToolInput): JsonObject {
    val time = CallTime(this)
    val end = input.pastMoment("end", time)
    val stopped = locked {
        val running = allEntries().running() ?: throw ToolError("No timer is running.")
        if (end != null) requireOrder(running.start, end, time.tz)
        timew.stop(end?.let(TimewarriorDateFormat::format)).orReason()
        entryAfterChange(running.start, time.tz)
    }
    return answer(time, "stopped" to stopped)
}

private suspend fun ToolContext.addEntry(input: ToolInput): JsonObject {
    val time = CallTime(this)
    val start = input.required("start", input.pastMoment("start", time))
    val end = input.required("end", input.pastMoment("end", time))
    requireOrder(start, end, time.tz)
    val tags = work(input, time).tags
    val note = input.note().orEmpty()
    val added = locked {
        database.requireExisting()
        timew.track(TimewarriorDateFormat.format(start), TimewarriorDateFormat.format(end), tags).orReason()
        val added = entryAfterChange(start, time.tz)
        if (note.isEmpty()) return@locked added
        timew.onInterval(added) { id -> timew.annotate(id, note) }
            .onFailure { throw stoppedHalfway("The entry was added, but without its note. ${it.reason()}", time, start) }
        entryAfterChange(start, time.tz)
    }
    return answer(time, "added" to added)
}

private suspend fun ToolContext.editEntry(input: ToolInput): JsonObject {
    val time = CallTime(this)
    val at = input.required("start", input.moment("start"))
    val newStart = input.pastMoment("new_start", time)
    val newEnd = input.pastMoment("new_end", time)
    val newTags = input.tags()
    val newNote = input.note()
    if (listOf(newStart, newEnd, newTags, newNote).all { it == null }) {
        throw ToolError("Nothing to change. Give at least one of new_start, new_end, tags and note.")
    }

    val (before, after) = locked {
        val entries = allEntries()
        val entry = entries.startingAt(at, time.tz)
        if (newEnd != null && entry.isActive) throw ToolError("This entry is still running. Use stop_timer to end it.")
        val start = newStart ?: entry.start
        val end = newEnd ?: entry.end
        if (start != entry.start || end != entry.end) {
            if (end != null) requireOrder(start, end, time.tz)
            // timew would notice that too, but maybe only after the first of two steps
            if (entries.any { it.id != entry.id && it.overlaps(start, end) }) throw ToolError(OVERLAP)
        }
        // Their order means nothing
        val tags = newTags?.takeIf { it.toSet() != entry.tags.toSet() } ?: entry.tags
        timew.onInterval(entry) { id -> timew.applyChanges(id, entry, start, end, tags, newNote ?: entry.annotation) }
            .onFailure {
                // The new time is free, so it can only be on the way there
                val reason = if (it.isOverlap()) IN_THE_WAY else it.reason()
                throw stoppedHalfway(reason, time, entry.start, start, unchanged = entry)
            }
        entry to entryAfterChange(start, time.tz)
    }
    return answer(time, "before" to before, "after" to after)
}

/** Without a second look, which could only fail and then keep back what is needed to add the entry again. */
private suspend fun ToolContext.deleteEntry(input: ToolInput): JsonObject {
    val time = CallTime(this)
    val at = input.required("start", input.moment("start"))
    val deleted = locked {
        val entry = allEntries().startingAt(at, time.tz)
        timew.onInterval(entry) { id -> timew.deleteInterval(id) }.orReason()
        entry
    }
    return answer(time, "deleted" to deleted)
}

/** What to track: the [tags], which are those of the [task] if one was given. */
private class Work(val tags: List<String>, val task: Task?)

private suspend fun ToolContext.work(input: ToolInput, time: CallTime): Work {
    val tags = input.tags()
    val id = input.text("task_id") ?: return Work(tags.orEmpty(), null)
    if (tags != null) throw ToolError("Give either tags or task_id, not both.")
    val task = readTasks().orToolError().find { it.id == id }
        ?: throw ToolError("No task has the ID $id. list_tasks shows the tasks.")
    if (task.recurrenceRule != null) {
        val ofToday = tasksWithToday(time.today)
            .find { it.recurrenceTemplateId == id && it.scheduledDate?.let(::dateOf) == time.today }
        throw ToolError(
            "“${task.title}” is a repeating task. " +
                if (ofToday == null) "It has no task for today." else "Use its task for today, with the ID ${ofToday.id}."
        )
    }
    if (task.status == TaskStatus.ARCHIVED) throw ToolError("“${task.title}” is archived, so no time can be tracked for it.")
    return Work(task.timerTags(), task)
}

/** A time that can be sent to `timew`. */
private fun ToolInput.pastMoment(name: String, time: CallTime): Instant? {
    val moment = moment(name) ?: return null
    if (moment > time.now) throw ToolError("$name is in the future. It is ${time.now.toOutput(time.tz)} now.")
    if (moment < EARLIEST) throw ToolError("$name must be in 1980 or later.")
    return moment
}

/** Without spaces around them, as `timew` stores them. */
private fun ToolInput.tags(): List<String>? {
    val tags = texts("tags")?.map { it.trim() } ?: return null
    if (tags.any { it.isEmpty() }) throw ToolError("tags has an empty tag.")
    tags.groupBy { it }.values.find { it.size > 1 }?.let { throw ToolError("tags has \"${it.first()}\" twice.") }
    return tags
}

private fun ToolInput.note(): String? = text("note")?.trim()

private fun requireOrder(start: Instant, end: Instant, tz: TimeZone) {
    if (end <= start) throw ToolError("The end (${end.toOutput(tz)}) must be after the start (${start.toOutput(tz)}).")
}

private fun Interval.overlaps(from: Instant, to: Instant?): Boolean {
    val end = end
    return (to == null || start < to) && (end == null || end > from)
}

private fun List<Interval>.startingAt(start: Instant, tz: TimeZone): Interval {
    val found = filter { it.start == start }
    if (found.isEmpty()) throw ToolError("No entry starts at ${start.toOutput(tz)}. list_entries shows the entries.")
    return found.singleOrNull() ?: throw ToolError("More than one entry starts at ${start.toOutput(tz)}. Change it in TimewGUI.")
}

/** Keeps the app from changing entries during [block], which may throw a [ToolError]. */
private suspend fun <T> ToolContext.locked(block: suspend () -> T): T = timew.exclusively { Result.success(block()) }.orToolError()

private suspend fun ToolContext.entriesAfterChange(): List<Interval> = timew.exportIntervals().getOrElse {
    throw ToolError("The change was made, but the entries couldn't be read afterwards. Look before you try again. ${it.reason()}")
}

/** By its start, as `timew` may have given it another ID. */
private suspend fun ToolContext.entryAfterChange(start: Instant, tz: TimeZone): Interval =
    entriesAfterChange().singleOrNull { it.start == start } ?: throw ToolError(
        "The change was made, but Timewarrior stored it differently: ${start.toOutput(tz)} isn't the start of one entry. " +
            "Look with list_entries before you try again."
    )

/**
 * For a change of which only the last steps failed. The entry now starts at one of [starts]. If it is still
 * [unchanged], the [reason] is all there is to say.
 */
private suspend fun ToolContext.stoppedHalfway(
    reason: String, time: CallTime, vararg starts: Instant, unchanged: Interval? = null
): ToolError {
    val entries = timew.exportIntervals().getOrDefault(emptyList())
    val entry = starts.firstNotNullOfOrNull { start -> entries.singleOrNull { it.start == start } }
        ?: return ToolError("$reason Look at the entry with list_entries before you try again.")
    if (entry.copy(id = 0) == unchanged?.copy(id = 0)) return ToolError(reason)
    val json = entryJson(entry, readTasks().getOrDefault(emptyList()), time.now, time.tz)
    return ToolError("$reason The entry is now: $json")
}

private suspend fun ToolContext.answer(time: CallTime, vararg entries: Pair<String, Interval>): JsonObject {
    val tasks = readTasks()
    return buildJsonObject {
        entries.forEach { (name, entry) -> put(name, entryJson(entry, tasks.getOrDefault(emptyList()), time.now, time.tz)) }
        putReasonIfUnavailable(tasks)
    }
}

private fun <T> Result<T>.orReason(): T = getOrElse { throw ToolError(it.reason()) }

private fun Throwable.isOverlap() = "cannot overlap" in (this as? TimewException)?.output.orEmpty()

/** In words for the AI: without the IDs of `timew`, and without its advice to use `:adjust`. */
private fun Throwable.reason(): String {
    val message = message.orEmpty()
    return when {
        isOverlap() -> OVERLAP
        this is TimewException && output != null -> message.replace(Regex(" @\\d+"), "")
        else -> message
    }
}
