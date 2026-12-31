package com.timewgui.domain

import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.toJavaLocalDate

/** It is Wednesday 30 December 2026. */
class TodayTasksTest {

    private val today = day(30)

    private fun day(day: Int) = LocalDate(2026, Month.DECEMBER, day)

    private fun millis(date: LocalDate) = RecurrenceEngine.startOfDay(date.toJavaLocalDate())

    private fun task(id: String, planned: Int? = null, due: Int? = null) =
        Task(id, id, "task:$id", createdAt = 0, plannedDate = planned?.let(::day), dueDate = due?.let(::day))

    private fun Task.done(day: Int) = copy(status = TaskStatus.DONE, completedAt = millis(day(day)))

    private val template = task("standup").copy(recurrenceRule = RecurrenceRule(RecurrenceFrequency.DAILY), lastGeneratedDate = millis(today))

    private fun standup(day: Int) = template.copy(
        id = "standup $day", recurrenceRule = null, recurrenceTemplateId = "standup", scheduledDate = millis(day(day)), lastGeneratedDate = null
    )

    private fun ids(vararg tasks: Task, runningId: String? = null) = todaysTasks(tasks.toList(), today, runningId).map { it.id }

    @Test
    fun `planned, due, overdue and running tasks are on the list in their order`() {
        val tasks = arrayOf(
            task("other"), task("late", due = 28), task("tomorrow", planned = 31), task("planned", planned = 30),
            task("due later", due = 31), task("due", due = 30), task("running"), task("archived", planned = 30).copy(status = TaskStatus.ARCHIVED)
        )

        assertEquals(listOf("late", "planned", "due", "running"), ids(*tasks, runningId = "running"))
    }

    @Test
    fun `finished tasks stay until midnight, after the open ones`() {
        val tasks = arrayOf(
            task("first", planned = 30).copy(status = TaskStatus.DONE, completedAt = millis(today) + 1),
            task("last", due = 28).copy(status = TaskStatus.DONE, completedAt = millis(today) + 2),
            task("open", planned = 30), task("yesterday", due = 28).done(29), task("unplanned").done(30)
        )

        assertEquals(listOf("open", "last", "first"), ids(*tasks))
    }

    @Test
    fun `of a repeating task only the latest day counts`() {
        assertEquals(listOf("standup 30"), ids(template, standup(28), standup(29), standup(30)))
        assertEquals(listOf("standup 30"), ids(template, standup(29), standup(30).done(30)))
        assertEquals(emptyList(), ids(template, standup(29), standup(30).copy(status = TaskStatus.ARCHIVED)))
        assertEquals(emptyList(), ids(template, standup(29)), "today's was deleted")

        // A weekly one that was missed, also once it no longer repeats
        val weekly = template.copy(lastGeneratedDate = millis(day(28)))
        assertEquals(listOf("standup 28"), ids(weekly, standup(21), standup(28)))
    }

    @Test
    fun `missed days of a deleted repeating task are not due`() {
        val left = listOf(template, standup(29), standup(30)).withoutTask("standup", today.toJavaLocalDate())

        assertEquals(listOf("standup 29"), left.map { it.id })
        assertEquals(emptyList(), ids(*left.toTypedArray()))
    }

    @Test
    fun `an earlier day of a repeating task can be planned`() {
        assertEquals(listOf("standup 29", "standup 30"), ids(template, standup(29).copy(plannedDate = today), standup(30)))
    }

    @Test
    fun `open tasks planned for an earlier day are left from it`() {
        val tasks = listOf(
            task("left", planned = 29), task("older", planned = 3), task("today", planned = 30), task("later", planned = 31),
            task("due", planned = 29, due = 30), task("running", planned = 29), task("finished", planned = 29).done(29),
            task("never planned"), template, standup(29).copy(plannedDate = day(29)), standup(30)
        )

        assertEquals(listOf("left", "older"), leftFromEarlier(tasks, today, runningId = "running").map { it.id })
    }
}
