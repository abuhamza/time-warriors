package com.timewgui.ui.screens

import com.timewgui.domain.DateEdit
import com.timewgui.domain.RecurrenceEngine
import com.timewgui.domain.TaskEdit
import com.timewgui.domain.model.RecurrenceEndType
import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.onListAnyway
import com.timewgui.domain.text.English
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.toJavaLocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TaskListTest {

    private val today = LocalDate(2026, 12, 26)
    private val thursday = LocalDate(2026, 12, 24)

    private fun millis(date: LocalDate) = RecurrenceEngine.startOfDay(date.toJavaLocalDate())

    private fun task(id: String, status: TaskStatus = TaskStatus.TODO, scheduled: LocalDate? = null, completed: LocalDate? = null) =
        Task(id, id, "task:$id", status = status, createdAt = 0, scheduledDate = scheduled?.let(::millis), completedAt = completed?.let(::millis))

    private val template = Task("daily", "daily", "task:daily", createdAt = 0, recurrenceRule = RecurrenceRule(RecurrenceFrequency.DAILY))

    private fun ids(tasks: List<Task>, filter: TaskFilter) =
        taskSections(tasks, filter).associate { section -> section.filter to section.tasks.map { it.id } }

    @Test
    fun `all shows the states in order without empty, archived and repeating ones`() {
        val tasks = listOf(task("a"), task("b", TaskStatus.ARCHIVED), task("c", TaskStatus.DONE), template)

        assertEquals(mapOf(TaskFilter.TODO to listOf("a"), TaskFilter.DONE to listOf("c")), ids(tasks, TaskFilter.ALL))
        assertEquals(mapOf(TaskFilter.ARCHIVED to listOf("b")), ids(tasks, TaskFilter.ARCHIVED))
        assertEquals(mapOf(TaskFilter.REPEATING to listOf("daily")), ids(tasks, TaskFilter.REPEATING))
        assertEquals(emptyMap(), ids(tasks, TaskFilter.IN_PROGRESS))
    }

    @Test
    fun `open tasks keep the order of the list, also overdue ones`() {
        val tasks = listOf(task("b"), task("late", scheduled = thursday), task("a"))

        assertEquals(listOf("b", "late", "a"), ids(tasks, TaskFilter.TODO)[TaskFilter.TODO])
    }

    @Test
    fun `done tasks show the latest first`() {
        val tasks = listOf(task("old", TaskStatus.DONE, completed = thursday), task("new", TaskStatus.DONE, completed = today))

        assertEquals(listOf("new", "old"), ids(tasks, TaskFilter.DONE)[TaskFilter.DONE])
    }

    @Test
    fun `overdue is said in words and only for open tasks`() {
        assertEquals("Overdue, Thu 24 Dec", task("a", scheduled = thursday).dateText(today, English))
        assertEquals("Today", task("a", scheduled = today).dateText(today, English))
        assertEquals("Sat 26 Dec", task("a", TaskStatus.DONE, scheduled = thursday, completed = today).dateText(today, English))
        assertEquals("Thu 24 Dec", task("a", TaskStatus.ARCHIVED, scheduled = thursday).dateText(today, English))
        assertEquals("", task("a").dateText(today, English))
    }

    @Test
    fun `due and planned days are told apart in words`() {
        fun text(planned: LocalDate? = null, due: LocalDate? = null, status: TaskStatus = TaskStatus.TODO) =
            task("a", status, completed = today.takeIf { status == TaskStatus.DONE }).copy(plannedDate = planned, dueDate = due).dateText(today, English)
        val sunday = LocalDate(2026, Month.DECEMBER, 27)

        assertEquals("Overdue, Thu 24 Dec", text(due = thursday))
        assertEquals("Due today", text(due = today))
        assertEquals("Due Sun 27 Dec", text(planned = today, due = sunday))
        assertEquals("Due Tue 29 Dec\nPlanned Sun 27 Dec", text(planned = sunday, due = LocalDate(2026, Month.DECEMBER, 29)))
        assertEquals("Overdue, Thu 24 Dec\nPlanned Sun 27 Dec", text(planned = sunday, due = thursday))
        assertEquals("Planned today", text(planned = today))
        assertEquals("Planned Sun 27 Dec", text(planned = sunday))
        assertEquals("", text(planned = thursday), "over, so it says nothing any more")
        assertEquals("Sat 26 Dec", text(planned = today, due = thursday, status = TaskStatus.DONE))
        assertEquals("Due Thu 24 Dec", text(due = thursday, status = TaskStatus.ARCHIVED))

        // Today's list leaves out what its title says
        val onToday = listOf(task("a").copy(plannedDate = today), task("a", TaskStatus.DONE, completed = today), task("a", scheduled = today), task("a").copy(dueDate = thursday))
        assertEquals(listOf("", "", "", "Overdue, Thu 24 Dec"), onToday.map { it.dateTextOnToday(today, English) })
    }

    @Test
    fun `incomplete repeat rules are refused`() {
        assertNull(RepeatInput(frequency = RecurrenceFrequency.WEEKLY).toRule(English))
        assertNull(RepeatInput(endType = RecurrenceEndType.UNTIL_DATE, endDate = "31/12/2026").toRule(English))
        assertNull(RepeatInput(endType = RecurrenceEndType.AFTER_OCCURRENCES).toRule(English))
        assertNull(RepeatInput(endType = RecurrenceEndType.AFTER_OCCURRENCES, count = "0").toRule(English))
    }

    @Test
    fun `a rule survives editing unchanged`() {
        val rule = RecurrenceRule(RecurrenceFrequency.WEEKLY, setOf(1, 3), RecurrenceEndType.UNTIL_DATE, endDate = millis(today))

        assertEquals(rule, RepeatInput(rule, English).toRule(English))
    }

    @Test
    fun `values of options that aren't picked are left out`() {
        val rule = assertNotNull(RepeatInput(days = setOf(1), endDate = "2026-12-31", count = "5").toRule(English))

        assertEquals(RecurrenceRule(RecurrenceFrequency.DAILY), rule)
    }

    @Test
    fun `rules are described in words`() {
        assertEquals("Every day", ruleDescription(RecurrenceRule(RecurrenceFrequency.DAILY), English))
        assertEquals(
            "Every Mon, Fri, 3 times",
            ruleDescription(RecurrenceRule(RecurrenceFrequency.WEEKLY, setOf(5, 1), RecurrenceEndType.AFTER_OCCURRENCES, maxOccurrences = 3), English)
        )
    }

    @Test
    fun `only fields that differ from the opened task are saved`() {
        val task = task("a").copy(contextTags = listOf("team"), note = "Note")
        val untouched = TaskInput("a", listOf("team"), "Note", TaskStatus.TODO, rule = null)

        assertEquals(TaskEdit(), untouched.changesTo(task))
        assertEquals(TaskEdit(title = "b"), untouched.copy(title = "b").changesTo(task))
        assertEquals(
            TaskEdit(contextTags = emptyList(), note = "", status = TaskStatus.DONE),
            untouched.copy(contextTags = emptyList(), note = "", status = TaskStatus.DONE).changesTo(task)
        )
    }

    @Test
    fun `a rule is only saved if it was changed`() {
        val weekdays = RecurrenceRule(RecurrenceFrequency.WEEKDAYS)
        val untouched = TaskInput("daily", emptyList(), "", status = null, rule = template.recurrenceRule)

        assertEquals(TaskEdit(), untouched.changesTo(template))
        assertEquals(TaskEdit(rule = weekdays), untouched.copy(rule = weekdays).changesTo(template))
    }

    @Test
    fun `a due date is saved when it was set, changed or removed`() {
        val task = task("a").copy(dueDate = today)
        fun changes(due: LocalDate?, task: Task) = TaskInput("a", emptyList(), "", TaskStatus.TODO, rule = null, due).changesTo(task)

        assertEquals(TaskEdit(), changes(today, task))
        assertEquals(TaskEdit(due = DateEdit(thursday)), changes(thursday, task))
        assertEquals(TaskEdit(due = DateEdit(null)), changes(null, task))
        assertEquals(TaskEdit(due = DateEdit(today)), changes(today, task("a")))
    }

    @Test
    fun `the menu offers what changes today's list`() {
        val tomorrow = LocalDate(2026, Month.DECEMBER, 27)
        fun actions(task: Task, runningId: String? = null) = planActions(task, today, onListAnyway(listOf(task), today, runningId))

        assertEquals(listOf(PlanAction.ADD), actions(task("a")))
        assertEquals(listOf(PlanAction.ADD), actions(task("a").copy(plannedDate = thursday)))
        assertEquals(listOf(PlanAction.REMOVE), actions(task("a").copy(plannedDate = today)))
        assertEquals(listOf(PlanAction.ADD, PlanAction.CLEAR), actions(task("a").copy(plannedDate = tomorrow)))
        // It would stay on the list, or can't be on one
        assertEquals(emptyList(), actions(task("a").copy(plannedDate = today, dueDate = today)))
        assertEquals(emptyList(), actions(task("a").copy(plannedDate = today), runningId = "a"))
        assertEquals(emptyList(), actions(task("a", scheduled = today)))
        assertEquals(emptyList(), actions(task("a", TaskStatus.DONE)))
        assertEquals(emptyList(), actions(template))
    }
}
