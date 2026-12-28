package com.timewgui.mcp

import com.timewgui.domain.applyChanges
import com.timewgui.domain.cli.TimewException
import com.timewgui.domain.cli.TimewTimeoutException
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
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val START_TIMER =
    "Starts a timer for work that goes on now. Give tags, or the task_id of a task, whose tags are then used and which " +
        "becomes in progress if it was to do. Without both, the entry has no tags. started has one entry, or several if the " +
        "timer starts before a time that the user's Timewarrior settings exclude, such as a break. A timer that is " +
        "already running ends when the new one starts: ended is that entry, or null if there was none. If the running " +
        "timer has exactly these tags, it just goes on, and started has its earlier start. Entries can't overlap, so a start in " +
        "the past must be after the start of the running entry and after the end of all others. If there is a field " +
        "task_not_updated, the timer runs, but the status of the task couldn't be changed: don't start it again."

private const val STOP_TIMER =
    "Stops the running timer, now or at an earlier time. Fails if no timer is running. If the user's Timewarrior settings " +
        "exclude times, such as a break, work before one is an entry of its own, and stopped is only the last one."

private const val ADD_ENTRY =
    "Adds an entry for work that is over and wasn't tracked, for example to fill a gap. Give tags or a task_id; without " +
        "both, the entry has no tags. The status of the task doesn't change. added has one entry, or several if the user's " +
        "Timewarrior settings exclude times in between, such as a break. Entries can't overlap, not even with the running " +
        "one. For work that still goes on use start_timer."

private const val EDIT_ENTRY =
    "Corrects one entry, which is identified by its start. Only the fields you give are changed. Returns the entry before " +
        "and after; after has several if a running entry now starts before a time that the user's Timewarrior settings " +
        "exclude. Entries can't overlap, and an entry can't be moved past another one: add it at its new time with " +
        "add_entry, then delete the old one. The end of a running entry can't be set: use stop_timer. If the change fails " +
        "halfway, the error shows the entry as it is then."

private const val DELETE_ENTRY =
    "Deletes one entry, which is identified by its start. Ask the user first and wait for their yes. The answer has " +
        "everything that is needed to add the entry again with add_entry. If it was still running, use start_timer, and " +
        "edit_entry for its note."

private const val OVERLAP = "Entries can't overlap, and there is another one at that time. list_entries shows it."

private const val IN_THE_WAY =
    "The entry can't be moved past another one, because its start and end move one after the other. Add it at its new time " +
        "with add_entry, then delete the old one."

private const val LOOK_FIRST = "Look with list_entries before you try again."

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
        put("started", started.json(shown, time))
        put("ended", ended.json(shown, time).singleOrNull() ?: JsonNull)
        moved?.onFailure { put("task_not_updated", it.message ?: "Your tasks can't be changed.") }
        if (work.task == null) putReasonIfUnavailable(stored)
    }
}

/** Some entries to [show], and [all] that there were at the same moment, which decide on their minutes. */
private class Found(val show: List<Interval>, val all: List<Interval>) {
    fun json(tasks: List<Task>, time: CallTime): JsonArray = entriesJson(show, all, tasks, time)
}

/** Returns the entries of the timer, and the one that ran before if that ended. */
private suspend fun ToolContext.start(tags: List<String>, start: Instant?, time: CallTime): Pair<Found, Found> {
    val before = allEntries()
    val running = before.running()
    if (running != null) {
        val runsSince = running.start.toOutput(time.tz)
        if (running.hasTags(tags)) {
            // timew would change nothing either, but would confirm the new start
            if (start == null || start == running.start) return Found(listOf(running), before) to Found(emptyList(), before)
            throw ToolError("A timer with these tags has been running since $runsSince. Use edit_entry to change its start.")
        }
        // At the same second timew would drop the running entry
        if (start != null && start <= running.start) {
            throw ToolError("The running entry starts at $runsSince. A new one can only start after that.")
        }
        if (start == null && running.start.epochSeconds >= clock.now().epochSeconds) {
            throw ToolError("The running entry has only just started, at $runsSince. Try again in a second.")
        }
    }
    val from = start ?: Instant.fromEpochSeconds(clock.now().epochSeconds)
    timew.start(tags, start?.let(TimewarriorDateFormat::format)).orReason()
    val entries = entriesAfterChange()
    val started = entries.filter { it.start >= from && it.hasTags(tags) }.ifEmpty { throw storedDifferently() }
    val ended = running?.let { entries.find { entry -> entry.start == it.start && !entry.isActive } }
    return Found(started, entries) to Found(listOfNotNull(ended), entries)
}

private suspend fun ToolContext.stopTimer(input: ToolInput): JsonObject {
    val time = CallTime(this)
    val end = input.pastMoment("end", time)
    val stopped = locked {
        val running = allEntries().running() ?: throw ToolError("No timer is running.")
        if (end != null) requireOrder(running.start, end, time.tz)
        timew.stop(end?.let(TimewarriorDateFormat::format)).orReason()
        val entries = entriesAfterChange()
        val entry = entries.find { it.start == running.start && !it.isActive } ?: throw storedDifferently()
        Found(listOf(entry), entries)
    }
    return answer(time) { json -> put("stopped", json(stopped).single()) }
}

private suspend fun ToolContext.addEntry(input: ToolInput): JsonObject {
    val time = CallTime(this)
    val start = input.required("start", input.pastMoment("start", time))
    val end = input.required("end", input.pastMoment("end", time))
    requireOrder(start, end, time.tz)
    val tags = work(input, time, entryStart = start).tags
    val note = input.note().orEmpty()
    val added = locked {
        val before = allEntries()
        timew.checkTexts(tags, note).orReason()
        before.running()?.let { if (it.start >= end && before.hasPartOf(it, start)) storeAsShown(it) }
        timew.track(TimewarriorDateFormat.format(start), TimewarriorDateFormat.format(end), tags).orReason()
        // Not just all that changed: a terminal may have changed others, which must keep their notes. Of those that were
        // there before, timew only accepts one without length at the end of the new one.
        val entries = entriesAfterChange()
        val added = entries.filter { entry ->
            entry.start >= start && entry.start < end && entry.end?.let { it <= end } == true && entry.hasTags(tags) &&
                entry.annotation.isNullOrBlank()
        }.ifEmpty { throw storedDifferently() }
        if (note.isEmpty()) return@locked Found(added, entries)
        val starts = added.map { it.start }
        for (entry in added) {
            timew.onInterval(entry) { id -> timew.annotate(id, note) }
                .onFailure { throw stoppedHalfway("The entry was added, but its note couldn't be stored. ${it.reason()}", time, before, starts) }
        }
        val withNote = entriesAfterChange()
        Found(withNote.filter { it.start in starts }, withNote)
    }
    return answer(time) { json -> put("added", json(added)) }
}

/** Whether an entry that ended by [time] can belong to the same timer as the [running] one. Such parts have the same tags and note. */
private fun List<Interval>.hasPartOf(running: Interval, time: Instant): Boolean = any {
    val end = it.end
    end != null && end <= time && it.tags == running.tags && it.annotation == running.annotation
}

/**
 * If the settings of `timew` exclude times, it shows a [running] entry as several, but stores it as one. An entry added in
 * between would come after that one, and then `timew` no longer finds the timer. It stores them as it shows them when
 * the last one is changed, even to the note it has.
 */
private suspend fun ToolContext.storeAsShown(running: Interval) {
    timew.onInterval(running) { id -> timew.annotate(id, running.annotation.orEmpty()) }.orReason()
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

    val (old, new) = locked {
        val before = allEntries()
        val entry = before.startingAt(at, time.tz)
        if (newEnd != null && entry.isActive) throw ToolError("This entry is still running. Use stop_timer to end it.")
        val start = newStart ?: entry.start
        val end = newEnd ?: entry.end
        if (start != entry.start || end != entry.end) {
            if (end != null) requireOrder(start, end, time.tz)
            // timew would notice that too, but maybe only after the first of two steps
            if (before.any { it.id != entry.id && it.overlaps(start, end) }) throw ToolError(OVERLAP)
        }
        val tags = newTags?.takeUnless { entry.hasTags(it) } ?: entry.tags
        val note = newNote ?: entry.annotation
        // Only the new ones. To remove all tags, timew has to read the old ones.
        timew.checkTexts(
            if (tags == entry.tags) emptyList() else tags.ifEmpty { entry.tags },
            if (note == entry.annotation) "" else note.orEmpty()
        ).orReason()
        timew.onInterval(entry) { id ->
            if (!entry.isActive) timew.applyChanges(id, entry, start, end, tags, note)
            // Its new start can make it several entries, and the ID is only that of the last one
            else timew.applyChanges(id, entry, entry.start, null, tags, note)
                .fold({ timew.applyChanges(id, entry, start, null, entry.tags, entry.annotation) }, { Result.failure(it) })
        }.onFailure {
            // The new time is free, so it can only be on the way there
            throw stoppedHalfway(if (it.isOverlap()) IN_THE_WAY else it.reason(), time, before, listOf(entry.start, start))
        }
        val entries = entriesAfterChange()
        val after = entries.filter {
            // A running one may be several now
            it.start == start ||
                entry.isActive && it.start > start && it.hasTags(tags) && it.annotation.orEmpty() == note.orEmpty()
        }
        Found(listOf(entry), before) to Found(after.ifEmpty { throw storedDifferently() }, entries)
    }
    return answer(time) { json ->
        put("before", json(old).single())
        put("after", json(new))
    }
}

/** Without a second look, which could only fail and then keep back what is needed to add the entry again. */
private suspend fun ToolContext.deleteEntry(input: ToolInput): JsonObject {
    val time = CallTime(this)
    val at = input.required("start", input.moment("start"))
    val deleted = locked {
        val before = allEntries()
        val entry = before.startingAt(at, time.tz)
        timew.onInterval(entry) { id -> timew.deleteInterval(id) }.orReason()
        Found(listOf(entry), before)
    }
    return answer(time) { json -> put("deleted", json(deleted).single()) }
}

/** What to track: the [tags], which are those of the [task] if one was given. */
private class Work(val tags: List<String>, val task: Task?)

/** For an entry that is over, [entryStart] is when it starts. Otherwise a timer is to be started. */
private suspend fun ToolContext.work(input: ToolInput, time: CallTime, entryStart: Instant? = null): Work {
    val tags = input.tags()
    val id = input.text("task_id") ?: return Work(tags.orEmpty(), null)
    if (tags != null) throw ToolError("Give either tags or task_id, not both.")
    val stored = readTasks().orToolError()
    val task = stored.find { it.id == id }
        ?: throw ToolError("No task has the ID $id. list_tasks shows the tasks.")
    if (task.recurrenceRule != null) {
        val day = entryStart?.toLocalDateTime(time.tz)?.date ?: time.today
        val ofDay = (if (day == time.today) tasksWithToday(day) else stored)
            .find { it.recurrenceTemplateId == id && it.scheduledDate?.let(::dateOf) == day }
        val dayName = if (day == time.today) "today" else day.toString()
        val advice = when {
            ofDay != null -> "Use its task for $dayName, with the ID ${ofDay.id}."
            entryStart == null -> "It has no task for today."
            else -> "It has no task for $dayName. Give its tag \"${task.tag}\" in tags instead."
        }
        throw ToolError("“${task.title}” is a repeating task. $advice")
    }
    if (task.status == TaskStatus.ARCHIVED) throw ToolError("“${task.title}” is archived, so no time can be tracked for it.")
    return Work(task.timerTags().map { it.asStored() }, task)
}

/** A time that can be sent to `timew`. */
private fun ToolInput.pastMoment(name: String, time: CallTime): Instant? {
    val moment = moment(name) ?: return null
    if (moment > time.now) throw ToolError("$name is in the future. It is ${time.now.toOutput(time.tz)} now.")
    if (moment < EARLIEST) throw ToolError("$name must be in 1980 or later.")
    return moment
}

private fun ToolInput.tags(): List<String>? {
    val tags = texts("tags")?.map { it.asStored() } ?: return null
    if (tags.any { it.isEmpty() }) throw ToolError("tags has an empty tag.")
    tags.groupBy { it }.values.find { it.size > 1 }?.let { throw ToolError("tags has \"${it.first()}\" twice.") }
    return tags
}

private fun ToolInput.note(): String? = text("note")?.asStored()

/** The way `timew` stores a tag or a note, so that it can be recognized afterwards: with spaces for control characters. */
private fun String.asStored(): String {
    // It ends the text of an argument, so Java refuses to run such a command
    if ('\u0000' in this) throw ToolError("Tags and notes can't have the character U+0000. Leave it out.")
    return replace(Regex("[\\u0001-\\u001F]"), " ").trim()
}

/** Their order means nothing. */
private fun Interval.hasTags(tags: List<String>): Boolean = this.tags.toSet() == tags.toSet()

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

/** Those of other programs may be among them, as the lock doesn't stop a terminal. */
private suspend fun ToolContext.entriesAfterChange(): List<Interval> = timew.exportIntervals()
    .getOrElse { throw ToolError("The change was made, but the entries couldn't be read afterwards. $LOOK_FIRST") }

/** Without comparing IDs, as `timew` gives entries new ones. */
private fun List<Interval>.without(others: List<Interval>): List<Interval> {
    val known = others.mapTo(HashSet()) { it.copy(id = 0) }
    return filter { it.copy(id = 0) !in known }
}

private fun storedDifferently() = ToolError("The change was made, but Timewarrior stored it differently. $LOOK_FIRST")

/** For a change of which a step failed. Shows what the steps before it have changed since [before] in the entries at [starts]. */
private suspend fun ToolContext.stoppedHalfway(
    reason: String, time: CallTime, before: List<Interval>, starts: List<Instant>
): ToolError {
    val entries = timew.exportIntervals().getOrNull()
        ?: return ToolError(if (LOOK_FIRST in reason) reason else "$reason $LOOK_FIRST")
    val tasks = readTasks().getOrDefault(emptyList())
    val changed = entriesJson(entries.filter { it.start in starts }.without(before), entries, tasks, time)
    return ToolError(
        when (changed.size) {
            0 -> reason
            1 -> "$reason The entry is now: ${changed.single()}"
            else -> "$reason The entries are now: $changed"
        }
    )
}

/** Built by [fields], which get what shows entries. */
private suspend fun ToolContext.answer(
    time: CallTime, fields: JsonObjectBuilder.(json: (Found) -> JsonArray) -> Unit
): JsonObject {
    val tasks = readTasks()
    return buildJsonObject {
        fields { it.json(tasks.getOrDefault(emptyList()), time) }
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
        this is TimewTimeoutException -> "$message. The change may have been made anyway. $LOOK_FIRST"
        this is TimewException && output != null -> message.replace(Regex(" @\\d+"), "")
        else -> message
    }
}
