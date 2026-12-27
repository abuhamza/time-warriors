package com.timewgui.ui.screens

import com.timewgui.domain.RecurrenceEngine
import com.timewgui.domain.model.RecurrenceEndType
import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.ui.components.formatDay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toLocalDateTime
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlin.time.Instant

internal enum class TaskFilter(val label: String) {
    ALL("All"), IN_PROGRESS("In progress"), TODO("To do"), DONE("Done"), REPEATING("Repeating"), ARCHIVED("Archived")
}

internal val TaskStatus.label: String
    get() = when (this) {
        TaskStatus.TODO -> "To do"
        TaskStatus.IN_PROGRESS -> "In progress"
        TaskStatus.DONE -> "Done"
        TaskStatus.ARCHIVED -> "Archived"
    }

/** Tasks under one heading. */
internal data class TaskSection(val filter: TaskFilter, val tasks: List<Task>)

private fun Task.belongsTo(filter: TaskFilter): Boolean = when (filter) {
    TaskFilter.REPEATING -> recurrenceRule != null
    TaskFilter.ALL -> recurrenceRule == null && status != TaskStatus.ARCHIVED
    TaskFilter.IN_PROGRESS -> recurrenceRule == null && status == TaskStatus.IN_PROGRESS
    TaskFilter.TODO -> recurrenceRule == null && status == TaskStatus.TODO
    TaskFilter.DONE -> recurrenceRule == null && status == TaskStatus.DONE
    TaskFilter.ARCHIVED -> recurrenceRule == null && status == TaskStatus.ARCHIVED
}

/** The sections to show for [filter], without empty ones. The running task and overdue tasks come first in theirs. */
internal fun taskSections(tasks: List<Task>, filter: TaskFilter, today: LocalDate, runningId: String?): List<TaskSection> {
    val shown = if (filter == TaskFilter.ALL) listOf(TaskFilter.IN_PROGRESS, TaskFilter.TODO, TaskFilter.DONE) else listOf(filter)
    return shown.map { section ->
        val members = tasks.filter { it.belongsTo(section) }
        TaskSection(
            section,
            when (section) {
                TaskFilter.DONE -> members.sortedByDescending { it.completedAt ?: 0L }
                TaskFilter.ARCHIVED -> members.sortedByDescending { it.createdAt }
                else -> members.sortedWith(compareBy({ it.id != runningId }, { !it.isOverdue(today) }))
            }
        )
    }.filter { it.tasks.isNotEmpty() }
}

internal fun dateOf(epochMillis: Long): LocalDate =
    Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault()).date

/** Whether the task was planned for a day before [today] and is still open. */
internal fun Task.isOverdue(today: LocalDate): Boolean =
    scheduledDate != null && dateOf(scheduledDate) < today &&
        (status == TaskStatus.TODO || status == TaskStatus.IN_PROGRESS)

/** What the date column says about the task, empty if it has no date. */
internal fun Task.dateText(today: LocalDate): String {
    if (status == TaskStatus.DONE) return completedAt?.let { formatDay(dateOf(it), today.year) }.orEmpty()
    val date = scheduledDate?.let(::dateOf) ?: return ""
    val day = formatDay(date, today.year)
    return when {
        isOverdue(today) -> "Overdue, $day"
        date == today -> "Today"
        else -> day
    }
}

/** Such as "Mon". The app's texts are English, so this is too. */
internal fun weekdayName(day: Int): String = DayOfWeek.of(day).getDisplayName(TextStyle.SHORT, Locale.ENGLISH)

/** The rule in words, such as "Every Mon, Wed until Fri 29 Jan 2027". */
internal fun ruleDescription(rule: RecurrenceRule): String {
    val days = when (rule.frequency) {
        RecurrenceFrequency.DAILY -> "Every day"
        RecurrenceFrequency.WEEKDAYS -> "Every weekday"
        RecurrenceFrequency.WEEKLY ->
            if (rule.daysOfWeek.isEmpty()) "On no day" else "Every " + rule.daysOfWeek.sorted().joinToString { weekdayName(it) }
    }
    val end = when (rule.endType) {
        RecurrenceEndType.FOREVER -> ""
        RecurrenceEndType.UNTIL_DATE -> rule.endDate?.let { " until ${formatDay(dateOf(it))}" }.orEmpty()
        RecurrenceEndType.AFTER_OCCURRENCES -> rule.maxOccurrences?.let { if (it == 1) ", once" else ", $it times" }.orEmpty()
    }
    return days + end
}

/** The repeat settings of a form as they are typed. */
internal data class RepeatInput(
    val frequency: RecurrenceFrequency = RecurrenceFrequency.DAILY,
    val days: Set<Int> = emptySet(),
    val endType: RecurrenceEndType = RecurrenceEndType.FOREVER,
    val endDate: String = "",
    val count: String = "",
) {
    constructor(rule: RecurrenceRule) : this(
        frequency = rule.frequency,
        days = rule.daysOfWeek,
        endType = rule.endType,
        endDate = rule.endDate?.let { formatDayInput(LocalDate.parse(dateOf(it).toString())) }.orEmpty(),
        count = rule.maxOccurrences?.toString().orEmpty(),
    )

    val parsedEndDate: LocalDate? get() = (parseDay(endDate) as? Parsed.Valid)?.value
    val daysMissing: Boolean get() = frequency == RecurrenceFrequency.WEEKLY && days.isEmpty()
    val endDateInvalid: Boolean get() = endType == RecurrenceEndType.UNTIL_DATE && parsedEndDate == null
    val countInvalid: Boolean get() = endType == RecurrenceEndType.AFTER_OCCURRENCES && (count.toIntOrNull() ?: 0) < 1

    /** Null as long as something is missing: such a rule would never run or never end. */
    fun toRule(): RecurrenceRule? {
        if (daysMissing || endDateInvalid || countInvalid) return null
        return RecurrenceRule(
            frequency = frequency,
            daysOfWeek = if (frequency == RecurrenceFrequency.WEEKLY) days else emptySet(),
            endType = endType,
            endDate = parsedEndDate?.takeIf { endType == RecurrenceEndType.UNTIL_DATE }
                ?.let { RecurrenceEngine.startOfDay(it.toJavaLocalDate()) },
            maxOccurrences = count.toIntOrNull().takeIf { endType == RecurrenceEndType.AFTER_OCCURRENCES },
        )
    }
}
