package com.timewgui.ui.screens

import com.timewgui.domain.RecurrenceEngine
import com.timewgui.domain.dateOf
import com.timewgui.domain.dueDay
import com.timewgui.domain.isOpen
import com.timewgui.domain.isOverdue
import com.timewgui.domain.isPlannable
import com.timewgui.domain.model.RecurrenceEndType
import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.ui.components.formatDay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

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
internal data class TaskSection(val filter: TaskFilter, val tasks: List<Task>) {
    /** Only open tasks have an order of the user's. */
    val canBeSorted: Boolean get() = filter == TaskFilter.TODO || filter == TaskFilter.IN_PROGRESS
}

private fun Task.belongsTo(filter: TaskFilter): Boolean = when (filter) {
    TaskFilter.REPEATING -> recurrenceRule != null
    TaskFilter.ALL -> recurrenceRule == null && status != TaskStatus.ARCHIVED
    TaskFilter.IN_PROGRESS -> recurrenceRule == null && status == TaskStatus.IN_PROGRESS
    TaskFilter.TODO -> recurrenceRule == null && status == TaskStatus.TODO
    TaskFilter.DONE -> recurrenceRule == null && status == TaskStatus.DONE
    TaskFilter.ARCHIVED -> recurrenceRule == null && status == TaskStatus.ARCHIVED
}

/** The sections to show for [filter], without empty ones. Open tasks stay in the order of the list, which is the user's. */
internal fun taskSections(tasks: List<Task>, filter: TaskFilter): List<TaskSection> {
    val shown = if (filter == TaskFilter.ALL) listOf(TaskFilter.IN_PROGRESS, TaskFilter.TODO, TaskFilter.DONE) else listOf(filter)
    return shown.map { section ->
        val members = tasks.filter { it.belongsTo(section) }
        TaskSection(
            section,
            when (section) {
                TaskFilter.DONE -> members.sortedByDescending { it.completedAt ?: 0L }
                TaskFilter.ARCHIVED -> members.sortedByDescending { it.createdAt }
                else -> members
            }
        )
    }.filter { it.tasks.isNotEmpty() }
}

/** What the date column says about the task, empty if there is nothing to say. */
internal fun Task.dateText(today: LocalDate): String {
    if (status == TaskStatus.DONE) return completedAt?.let { formatDay(dateOf(it), today.year) }.orEmpty()
    val due = dueDay
    val planned = plannedDate?.takeIf { isOpen && it >= today }
    val plannedText = when (planned) {
        null -> ""
        today -> "Planned today"
        else -> "Planned ${formatDay(planned, today.year)}"
    }
    return when {
        due != null -> {
            val day = formatDay(due, today.year)
            when {
                isOverdue(today) -> "Overdue, $day"
                // A single day of a repeating task is that day's by nature
                dueDate == null -> if (due == today) "Today" else day
                due == today -> "Due today"
                else -> "Due $day"
            }.let { if (planned != null && planned > today) "$it\n$plannedText" else it }
        }
        else -> plannedText
    }
}

/** The same on today's list, where it goes without saying that a task is planned for, repeats or was finished today. */
internal fun Task.dateTextOnToday(today: LocalDate): String = if (isOpen && (dueDate != null || isOverdue(today))) dateText(today) else ""

/** How the menu of a task changes the day for which it is planned. */
internal enum class PlanAction(val label: String) {
    ADD("Add to today"), REMOVE("Remove from today"), CLEAR("Clear planned day")
}

/** Only what makes a difference. [onListAnyway] has the tasks that are due or running, and so on today's list in any case. */
internal fun planActions(task: Task, today: LocalDate, onListAnyway: Set<String>): List<PlanAction> {
    if (!task.isPlannable) return emptyList()
    val staysAnyway = task.id in onListAnyway
    val planned = task.plannedDate
    return listOfNotNull(
        PlanAction.ADD.takeIf { !staysAnyway && planned != today },
        PlanAction.REMOVE.takeIf { !staysAnyway && planned == today },
        PlanAction.CLEAR.takeIf { planned != null && planned > today },
    )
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
