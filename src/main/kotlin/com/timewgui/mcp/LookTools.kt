package com.timewgui.mcp

import com.timewgui.domain.dateOf
import com.timewgui.domain.entriesByTask
import com.timewgui.domain.isOpen
import com.timewgui.domain.isOverdue
import com.timewgui.domain.model.DayPattern
import com.timewgui.domain.model.DayStatus
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.PeriodKind
import com.timewgui.domain.model.RangeFigures
import com.timewgui.domain.model.RecurrenceEndType
import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.ReportDay
import com.timewgui.domain.model.ReportPeriod
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.model.dayPatterns
import com.timewgui.domain.model.durationWithin
import com.timewgui.domain.model.entriesPerDay
import com.timewgui.domain.model.overtimeBalance
import com.timewgui.domain.model.rangeFigures
import com.timewgui.domain.model.sumDurations
import com.timewgui.domain.settings.StoredSettings
import com.timewgui.domain.taskOf
import com.timewgui.domain.timeByTask
import com.timewgui.domain.withTasksForToday
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** The most entries or tasks in one answer. */
private const val MAX_LISTED = 500
private const val MAX_ANALYZED_DAYS = 366

/** Longer ranges are analyzed by week. */
private const val MAX_SINGLE_DAYS = 31

/** Including today. */
private const val DAYS_OF_USED_TAGS = 90

private const val GET_STATUS =
    "Shows how things stand now: the local time, the running entry, today's worked time and target, the overtime balance " +
        "and the tags to choose from. Good to call first. All durations are whole minutes. " +
        "running is null if no timer runs. today.target_minutes is null if today isn't compared with a target. " +
        "balance.minutes is the overtime since the day in balance.since, negative if time is missing; today's missing time " +
        "counts only once the day is over. balance.workdays_without_time are past workdays on which nothing was tracked: " +
        "each lowers the balance, though it may be an absence that nobody entered. If there is no balance, " +
        "balance.unavailable says why. absences_last_synced is only there if absences come from absence.io, and null before " +
        "the first sync. tags are those of the last 90 days, the one with the most time first. default_context_tags are " +
        "given to new tasks."

private const val LIST_ENTRIES =
    "Lists time entries, oldest first: what was done when, with tags, note and task. For sums use analyze_time instead, " +
        "since the minutes of each entry are rounded down. An entry is identified by its start. end is null while it is running. " +
        "Returns at most 500 entries, but always whole days, so a single day can have more. If continue_from is a date, there " +
        "are more entries: call again with it as from. An entry over midnight is returned whole if it touches the range, " +
        "so it can start before from, and can come again on the next page."

private const val ANALYZE_TIME =
    "Analyzes where the time went, for a recap or to find what interrupts the work or drags on. All durations are whole " +
        "minutes. The range can have at most 366 days. " +
        "difference_minutes compares worked time with the target, but only on days that count: not before the overtime " +
        "balance starts, and not today until its target is reached. So it can differ from worked_minutes minus " +
        "target_minutes, and both are null if no day counts. week_target_minutes is only given for exactly one week from " +
        "Monday to Sunday. tags: an entry with several tags counts for each of them, so they can add up to more than 100 " +
        "percent; tag null is time without a tag. tasks: those with time in the range and all open ones. range_minutes is " +
        "their time in the range, tracked_minutes all their time. One with repeats true has the sum of its single days, " +
        "which are listed too, so don't add both. " +
        "Up to 31 days you get days and gaps, for more only weeks, from Monday to Sunday and cut at the ends of the range. " +
        "Days to come are left out. switches is how often the work changed to other tags. longest_block_minutes is the longest " +
        "work with the same tags, with pauses under 5 minutes. untracked_minutes is all time between the first and the last " +
        "entry of a day that has no entry, and gaps are its parts of 5 minutes or more. A gap is untracked time, which isn't " +
        "necessarily lost time: it may be a break or work that wasn't tracked."

private const val LIST_TASKS =
    "Lists the user's tasks, the newest first, at most 500; more is true if there are others. tracked_minutes is all time " +
        "tracked for the task, in whole minutes. Entries belong to a task by its tag. overdue means planned for a day " +
        "before today and still open. A task with repeat is a repeating one: it creates a task for each of its days, which " +
        "names it in recurrence_template_id. It has the sum of their time, and its own status means nothing."

/** The tools that only look. */
internal fun Server.addLookTools(context: ToolContext) {
    tool(context, "get_status", ToolKind.LOOK, GET_STATUS, ToolSchema()) { context.status() }

    val range = arrayOf(
        "from" to dateField("The first day, such as 2026-12-21."),
        "to" to dateField("The last day, which is included.")
    )
    val tags = textsField("Only entries that have all of these tags, spelled exactly the same.")
    tool(
        context, "list_entries", ToolKind.LOOK, LIST_ENTRIES, inputSchema(*range, "tags" to tags, required = listOf("from", "to"))
    ) { input -> context.entries(input.range(), input.texts("tags").orEmpty()) }

    tool(
        context, "analyze_time", ToolKind.LOOK, ANALYZE_TIME, inputSchema(*range, required = listOf("from", "to"))
    ) { input ->
        val days = input.range()
        val count = days.start.daysUntil(days.endInclusive) + 1
        if (count > MAX_ANALYZED_DAYS) throw ToolError(
            "${days.start} to ${days.endInclusive} is $count days. At most $MAX_ANALYZED_DAYS can be analyzed at once."
        )
        context.analysis(days)
    }

    val status = choiceField(
        "Only tasks with this status, without repeating ones. If left out, you get all but archived ones.",
        TaskStatus.entries.map { it.label }
    )
    tool(context, "list_tasks", ToolKind.LOOK, LIST_TASKS, inputSchema("status" to status)) { input ->
        context.taskList(input.text("status")?.let(::statusOf))
    }
}

/** When a tool was called. Taken once, so that everything in its answer fits together. */
private class CallTime(context: ToolContext) {
    val now: Instant = context.clock.now()
    val tz: TimeZone = context.zone()
    val today: LocalDate = now.toLocalDateTime(tz).date
}

private suspend fun ToolContext.status(): JsonObject {
    val time = CallTime(this)
    val entries = allEntries()
    val tasks = readTasks()
    val rules = settings.targetRules()
    val today = rangeFigures(entries, time.today, time.today, rules, time.today, time.now, time.tz).totals.days.single()
    val tagsSince = time.today.minus(DatePeriod(days = DAYS_OF_USED_TAGS - 1))
    val usedTags = rangeFigures(entries, tagsSince, time.today, rules, time.today, time.now, time.tz).tags.mapNotNull { it.tag }

    return buildJsonObject {
        put("now", time.now.toOutput(time.tz))
        put("time_zone", time.tz.id)
        put("database", database.label)
        put("running", entries.running()?.let { entryJson(it, tasks.getOrDefault(emptyList()), time.now, time.tz) } ?: JsonNull)
        putReasonIfUnavailable(tasks)
        putJsonObject("today") {
            put("worked_minutes", today.worked.inWholeMinutes)
            put("target_minutes", today.target.inWholeMinutes.takeIf { today.status != DayStatus.NOT_COUNTED })
            put("day_off", today.dayOff)
        }
        put("balance", settings.balanceJson(entries, time))
        if (settings.absenceIoEnabled) put("absences_last_synced", localTime(settings.absenceIoLastSync, time.tz))
        put("tags", usedTags.toJson())
        put("default_context_tags", settings.defaultContextTags.toJson())
    }
}

private fun StoredSettings.balanceJson(entries: List<Interval>, time: CallTime): JsonObject = buildJsonObject {
    val start = overtimeStartDate
    when {
        !overtimeEnabled -> put("unavailable", "Overtime tracking is off in Settings.")
        start == null -> put("unavailable", "No start date is set for the balance.")
        else -> {
            val balance = overtimeBalance(entries, start, targetRules(), time.now, time.tz)
            put("minutes", balance.net.inWholeMinutes)
            put("since", start.toString())
            put("workdays_without_time", balance.missingDays.map { it.toString() }.toJson())
        }
    }
}

/** From the form in which the app stores it, such as "2026-12-26 14:05". Null before the first sync. */
private fun localTime(stored: String, tz: TimeZone): String? =
    runCatching { LocalDateTime.parse(stored.replace(' ', 'T')) }.getOrNull()?.toInstant(tz)?.toOutput(tz)

private suspend fun ToolContext.entries(days: ClosedRange<LocalDate>, tags: List<String>): JsonObject {
    val time = CallTime(this)
    // Not by timew, which would read a tag such as "week" as a date
    val byDay = allEntries()
        .filter { it.tags.containsAll(tags) && it.touches(days, time) }
        .sortedBy { it.start }
        .groupBy { maxOf(it.start.toLocalDateTime(time.tz).date, days.start) }
        .toList()
    val tasks = readTasks()

    val sizes = byDay.runningFold(0) { sum, (_, ofDay) -> sum + ofDay.size }.drop(1)
    val fitting = sizes.count { it <= MAX_LISTED }.coerceAtLeast(1)
    return buildJsonObject {
        put("entries", byDay.take(fitting).flatMap { it.second }.mapToJson {
            entryJson(it, tasks.getOrDefault(emptyList()), time.now, time.tz)
        })
        put("continue_from", byDay.getOrNull(fitting)?.first?.toString())
        putReasonIfUnavailable(tasks)
    }
}

/** Whether the reports show it on one of these [days]. */
private fun Interval.touches(days: ClosedRange<LocalDate>, time: CallTime) =
    listOf(this).entriesPerDay(days.start, days.endInclusive, time.now, time.tz).isNotEmpty()

private suspend fun ToolContext.analysis(days: ClosedRange<LocalDate>): JsonObject {
    val time = CallTime(this)
    val entries = allEntries()
    val tasks = tasksWithToday(time.today)
    val figures = rangeFigures(entries, days.start, days.endInclusive, settings.targetRules(), time.today, time.now, time.tz)
    val totals = figures.totals

    return buildJsonObject {
        put("worked_minutes", totals.worked.inWholeMinutes)
        put("target_minutes", totals.target.inWholeMinutes.takeIf { totals.difference != null })
        put("difference_minutes", totals.difference?.inWholeMinutes)
        put("week_target_minutes", figures.weekTarget?.target?.inWholeMinutes)
        put("tags", figures.tags.mapToJson { share ->
            buildJsonObject {
                put("tag", share.tag)
                put("minutes", share.worked.inWholeMinutes)
                put("percent", share.percent)
            }
        })
        put("tasks", analyzedTasks(tasks, entries, days, time))
        putPatterns(figures, days, time)
    }
}

/** Those with time on these [days], the most first, then the other open ones. */
private fun analyzedTasks(tasks: List<Task>, entries: List<Interval>, days: ClosedRange<LocalDate>, time: CallTime): JsonArray {
    val byTask = entriesByTask(tasks, entries.entriesPerDay(time.now, time.tz), time.tz)
    return tasks
        .map { task -> task to byTask[task.id].orEmpty().filter { it.worked > Duration.ZERO } }
        .map { (task, all) -> Triple(task, all, all.filter { it.date in days }.sumDurations { it.worked }) }
        .filter { (task, _, inRange) -> inRange > Duration.ZERO || task.isOpen && task.recurrenceRule == null }
        .sortedByDescending { (_, _, inRange) -> inRange }
        .mapToJson { (task, all, inRange) ->
            buildJsonObject {
                put("id", task.id)
                put("title", task.title)
                put("status", task.status.label)
                put("repeats", task.recurrenceRule != null)
                put("range_minutes", inRange.inWholeMinutes)
                put("tracked_minutes", all.sumDurations { it.worked }.inWholeMinutes)
                put("created", dateOf(task.createdAt).toString())
                put("last_tracked", all.maxOfOrNull { it.date }?.toString())
            }
        }
}

private fun JsonObjectBuilder.putPatterns(figures: RangeFigures, days: ClosedRange<LocalDate>, time: CallTime) {
    val patterns = dayPatterns(figures.entries, time.now).associateBy { it.date }
    if (days.start.daysUntil(days.endInclusive) < MAX_SINGLE_DAYS) {
        put("days", figures.totals.days.mapToJson { day ->
            buildJsonObject {
                put("date", day.date.toString())
                putWork(listOf(day), patterns)
            }
        })
        put("gaps", patterns.values.flatMap { it.gaps }.mapToJson { gap ->
            buildJsonObject {
                put("start", gap.start.toOutput(time.tz))
                put("end", gap.end.toOutput(time.tz))
                put("minutes", (gap.end - gap.start).inWholeMinutes)
            }
        })
    } else {
        val weeks = figures.totals.days.groupBy { ReportPeriod.containing(PeriodKind.WEEK, it.date) }
        put("weeks", weeks.toList().mapToJson { (week, ofWeek) ->
            buildJsonObject {
                put("from", maxOf(week.start, days.start).toString())
                put("to", minOf(week.end, days.endInclusive).toString())
                putWork(ofWeek, patterns)
            }
        })
    }
}

/** How the work on these [days] is spread, taken together. Only days with time have one of the [patterns]. */
private fun JsonObjectBuilder.putWork(days: List<ReportDay>, patterns: Map<LocalDate, DayPattern>) {
    val worked = days.mapNotNull { patterns[it.date] }
    put("worked_minutes", days.sumDurations { it.worked }.inWholeMinutes)
    put("switches", worked.sumOf { it.switches })
    put("longest_block_minutes", (worked.maxOfOrNull { it.longestBlock } ?: Duration.ZERO).inWholeMinutes)
    put("untracked_minutes", worked.sumDurations { it.untracked }.inWholeMinutes)
}

/** With a [status] without the repeating tasks, as in the app: only their tasks for single days have one. */
private suspend fun ToolContext.taskList(status: TaskStatus?): JsonObject {
    val time = CallTime(this)
    val entries = allEntries()
    val tasks = tasksWithToday(time.today)
    val tracked = timeByTask(tasks, entries, time.now, time.tz)
    val running = entries.running()?.let { taskOf(it, tasks, time.now, time.tz) }

    val listed = tasks
        .filter {
            val repeats = it.recurrenceRule != null
            if (status == null) repeats || it.status != TaskStatus.ARCHIVED else !repeats && it.status == status
        }
        .sortedByDescending { it.createdAt }
    return buildJsonObject {
        put("tasks", listed.take(MAX_LISTED).mapToJson {
            taskJson(it, tracked[it.id] ?: Duration.ZERO, it.id == running?.id, time.today)
        })
        put("more", listed.size > MAX_LISTED)
    }
}

/** An entry as all tools show it, whole and never with its `timew` ID. */
internal fun entryJson(interval: Interval, tasks: List<Task>, now: Instant, tz: TimeZone): JsonObject = buildJsonObject {
    put("start", interval.start.toOutput(tz))
    put("end", interval.end?.toOutput(tz))
    put("minutes", interval.durationWithin(interval.start, interval.end ?: now, now).inWholeMinutes)
    put("tags", interval.tags.toJson())
    put("note", interval.annotation?.takeIf { it.isNotBlank() })
    val task = taskOf(interval, tasks, now, tz)
    put("task", task?.let { buildJsonObject { put("id", it.id); put("title", it.title) } } ?: JsonNull)
}

/** A task as all tools show it. [tracked] is all its time. */
internal fun taskJson(task: Task, tracked: Duration, running: Boolean, today: LocalDate): JsonObject = buildJsonObject {
    put("id", task.id)
    put("title", task.title)
    put("tag", task.tag)
    put("context_tags", task.contextTags.toJson())
    put("status", task.status.label)
    put("note", task.note)
    put("created_at", dateOf(task.createdAt).toString())
    put("completed_at", task.completedAt?.let { dateOf(it).toString() })
    put("sort_order", task.sortOrder)
    put("repeat", task.recurrenceRule?.let(::repeatJson) ?: JsonNull)
    put("recurrence_template_id", task.recurrenceTemplateId)
    put("scheduled_date", task.scheduledDate?.let { dateOf(it).toString() })
    put("last_generated_date", task.lastGeneratedDate?.let { dateOf(it).toString() })
    put("tracked_minutes", tracked.inWholeMinutes)
    put("running", running)
    put("overdue", task.isOverdue(today))
}

/** Only with the fields that count for this [rule]. */
private fun repeatJson(rule: RecurrenceRule): JsonObject = buildJsonObject {
    put("frequency", rule.frequency.name.lowercase())
    if (rule.frequency == RecurrenceFrequency.WEEKLY) {
        put("days", DayOfWeek.entries.filter { it.ordinal + 1 in rule.daysOfWeek }.map { it.name.take(3).lowercase() }.toJson())
    }
    if (rule.endType == RecurrenceEndType.UNTIL_DATE) rule.endDate?.let { put("until", dateOf(it).toString()) }
    if (rule.endType == RecurrenceEndType.AFTER_OCCURRENCES) rule.maxOccurrences?.let { put("count", it) }
}

private val TaskStatus.label: String get() = name.lowercase()

private fun statusOf(label: String): TaskStatus = TaskStatus.entries.find { it.label == label }
    ?: throw ToolError("status must be one of: ${TaskStatus.entries.joinToString { it.label }}.")

private fun ToolInput.range(): ClosedRange<LocalDate> {
    val from = required("from", date("from"))
    val to = required("to", date("to"))
    if (from > to) throw ToolError("from ($from) is after to ($to).")
    return from..to
}

private suspend fun ToolContext.allEntries(): List<Interval> {
    database.requireExisting()
    return timew.exportIntervals().orToolError()
}

private fun List<Interval>.running(): Interval? = find { it.isActive }

private suspend fun ToolContext.readTasks(): Result<List<Task>> = withContext(Dispatchers.IO) { tasks.read() }

/** Stores the tasks that repeating ones still have to create for [today], since the app may be closed. */
private suspend fun ToolContext.tasksWithToday(today: LocalDate): List<Task> {
    val stored = readTasks().orToolError()
    val day = today.toJavaLocalDate()
    return if (stored.withTasksForToday(day) == stored) stored
    else tasks.change { it.withTasksForToday(day) }.orToolError()
}

/** For tools that also have an answer without the [tasks]. */
private fun JsonObjectBuilder.putReasonIfUnavailable(tasks: Result<List<Task>>) {
    tasks.onFailure { put("tasks_unavailable", it.message ?: "Your tasks couldn't be read.") }
}

private fun List<String>.toJson(): JsonArray = mapToJson { JsonPrimitive(it) }

private fun <T> List<T>.mapToJson(transform: (T) -> JsonElement) = JsonArray(map(transform))
