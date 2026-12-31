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
import com.timewgui.domain.text.Texts
import com.timewgui.ui.components.formatDay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate

internal enum class TaskFilter {
    ALL, IN_PROGRESS, TODO, DONE, REPEATING, ARCHIVED;

    fun label(texts: Texts): String = when (this) {
        ALL -> texts.tasks.all
        IN_PROGRESS -> texts.tasks.inProgress
        TODO -> texts.tasks.toDo
        DONE -> texts.tasks.done
        REPEATING -> texts.tasks.repeatingOnes
        ARCHIVED -> texts.tasks.archived
    }
}

internal fun TaskStatus.label(texts: Texts): String = when (this) {
    TaskStatus.TODO -> texts.tasks.stateToDo
    TaskStatus.IN_PROGRESS -> texts.tasks.stateInProgress
    TaskStatus.DONE -> texts.tasks.stateDone
    TaskStatus.ARCHIVED -> texts.tasks.stateArchived
}

/** In the menu of a task that has another state. */
internal fun TaskStatus.moveLabel(texts: Texts): String = when (this) {
    TaskStatus.TODO -> texts.tasks.moveToToDo
    TaskStatus.IN_PROGRESS -> texts.tasks.moveToInProgress
    TaskStatus.DONE -> texts.tasks.moveToDone
    TaskStatus.ARCHIVED -> texts.tasks.archive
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
internal fun Task.dateText(today: LocalDate, texts: Texts): String {
    if (status == TaskStatus.DONE) return completedAt?.let { formatDay(dateOf(it), texts, today.year) }.orEmpty()
    val due = dueDay
    val planned = plannedDate?.takeIf { isOpen && it >= today }
    val plannedText = when (planned) {
        null -> ""
        today -> texts.tasks.plannedToday
        else -> texts.tasks.planned(formatDay(planned, texts, today.year))
    }
    return when {
        due != null -> {
            val day = formatDay(due, texts, today.year)
            when {
                isOverdue(today) -> texts.tasks.overdue(day)
                // A single day of a repeating task is that day's by nature
                dueDate == null -> if (due == today) texts.common.today else day
                due == today -> texts.tasks.dueToday
                else -> texts.tasks.dueOn(day)
            }.let { if (planned != null && planned > today) "$it\n$plannedText" else it }
        }
        else -> plannedText
    }
}

/** The same on today's list, where it goes without saying that a task is planned for, repeats or was finished today. */
internal fun Task.dateTextOnToday(today: LocalDate, texts: Texts): String = if (isOpen && (dueDate != null || isOverdue(today))) dateText(today, texts) else ""

/** How the menu of a task changes the day for which it is planned. */
internal enum class PlanAction {
    ADD, REMOVE, CLEAR;

    fun label(texts: Texts): String = when (this) {
        ADD -> texts.tasks.addToToday
        REMOVE -> texts.tasks.removeFromToday
        CLEAR -> texts.tasks.clearPlanned
    }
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

/** The rule in words, such as "Every Mon, Wed until Fri 29 Jan 2027". */
internal fun ruleDescription(rule: RecurrenceRule, texts: Texts): String {
    val days = when (rule.frequency) {
        RecurrenceFrequency.DAILY -> texts.tasks.everyDay
        RecurrenceFrequency.WEEKDAYS -> texts.tasks.everyWeekday
        RecurrenceFrequency.WEEKLY ->
            if (rule.daysOfWeek.isEmpty()) texts.tasks.onNoDay
            else texts.tasks.everyOf(rule.daysOfWeek.sorted().joinToString { texts.dates.weekdaysShort[it - 1] })
    }
    return when (rule.endType) {
        RecurrenceEndType.FOREVER -> null
        RecurrenceEndType.UNTIL_DATE -> rule.endDate?.let { texts.tasks.ruleUntil(days, formatDay(dateOf(it), texts)) }
        RecurrenceEndType.AFTER_OCCURRENCES -> rule.maxOccurrences?.let { texts.tasks.ruleTimes(days, it) }
    } ?: days
}

/** The repeat settings of a form as they are typed. */
internal data class RepeatInput(
    val frequency: RecurrenceFrequency = RecurrenceFrequency.DAILY,
    val days: Set<Int> = emptySet(),
    val endType: RecurrenceEndType = RecurrenceEndType.FOREVER,
    val endDate: String = "",
    val count: String = "",
) {
    constructor(rule: RecurrenceRule, texts: Texts) : this(
        frequency = rule.frequency,
        days = rule.daysOfWeek,
        endType = rule.endType,
        endDate = rule.endDate?.let { formatDayInput(LocalDate.parse(dateOf(it).toString()), texts) }.orEmpty(),
        count = rule.maxOccurrences?.toString().orEmpty(),
    )

    fun parsedEndDate(texts: Texts): LocalDate? = (parseDay(endDate, texts) as? Parsed.Valid)?.value
    val daysMissing: Boolean get() = frequency == RecurrenceFrequency.WEEKLY && days.isEmpty()
    fun endDateInvalid(texts: Texts): Boolean = endType == RecurrenceEndType.UNTIL_DATE && parsedEndDate(texts) == null
    val countInvalid: Boolean get() = endType == RecurrenceEndType.AFTER_OCCURRENCES && (count.toIntOrNull() ?: 0) < 1

    /** Null as long as something is missing: such a rule would never run or never end. */
    fun toRule(texts: Texts): RecurrenceRule? {
        if (daysMissing || endDateInvalid(texts) || countInvalid) return null
        return RecurrenceRule(
            frequency = frequency,
            daysOfWeek = if (frequency == RecurrenceFrequency.WEEKLY) days else emptySet(),
            endType = endType,
            endDate = parsedEndDate(texts)?.takeIf { endType == RecurrenceEndType.UNTIL_DATE }
                ?.let { RecurrenceEngine.startOfDay(it.toJavaLocalDate()) },
            maxOccurrences = count.toIntOrNull().takeIf { endType == RecurrenceEndType.AFTER_OCCURRENCES },
        )
    }
}
