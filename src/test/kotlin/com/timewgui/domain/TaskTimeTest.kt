package com.timewgui.domain

import kotlin.time.Duration.Companion.seconds
import com.timewgui.domain.model.tagUsage
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toKotlinLocalDate

class TaskTimeTest {

    private val monday = LocalDate.of(2026, 3, 2)

    private fun at(date: LocalDate, hour: Int): Instant =
        Instant.fromEpochMilliseconds(RecurrenceEngine.startOfDay(date)) + hour.hours

    private fun worked(id: Int, date: LocalDate, from: Int, to: Int?, tag: String) =
        Interval(id, at(date, from), to?.let { at(date, it) }, listOf(tag))

    @Test
    fun `each day of a repeating task gets the time from its day until the next one`() {
        val template = Task("t", "Standup", "task:standup", createdAt = 0, recurrenceRule = RecurrenceRule(RecurrenceFrequency.DAILY))
        val first = RecurrenceEngine.generateInstance(template, monday)
        val second = RecurrenceEngine.generateInstance(template, monday.plusDays(2))

        val time = timeByTask(
            tasks = listOf(template, first, second),
            intervals = listOf(
                worked(3, monday, 9, 10, "task:standup"),
                worked(2, monday.plusDays(1), 9, 11, "task:standup"),
                worked(1, monday.plusDays(2), 9, 13, "task:standup"),
            ),
            now = at(monday.plusDays(3), 0)
        )

        assertEquals(mapOf("t" to 7.hours, first.id to 3.hours, second.id to 4.hours), time)
    }

    @Test
    fun `time from before the due date counts`() {
        val task = Task("a", "Docs", "task:docs", createdAt = 0, dueDate = monday.plusDays(4).toKotlinLocalDate())

        assertEquals(mapOf("a" to 2.hours), timeByTask(listOf(task), listOf(worked(1, monday, 9, 11, "task:docs")), at(monday, 12)))
    }

    @Test
    fun `a task has the same time as its tag`() {
        val task = Task("a", "Docs", "task:docs", createdAt = 0)
        val intervals = List(10) { day ->
            val start = at(monday.plusDays(day.toLong()), 8)
            Interval(10 - day, start, start + 1.hours + 25.seconds, listOf("task:docs"))
        }
        val now = at(monday.plusDays(20), 0)

        val time = timeByTask(listOf(task), intervals, now)

        assertEquals(mapOf("a" to 10.hours), time)
        assertEquals(tagUsage(intervals, now).single().total, time["a"])
    }

    @Test
    fun `a running timer counts until now and other tags don't count`() {
        val task = Task("a", "Docs", "task:docs", createdAt = 0)
        val idle = Task("b", "Idle", "task:idle", createdAt = 0)
        val intervals = listOf(worked(2, monday, 8, 9, "docs"), worked(1, monday, 9, null, "task:docs"))

        assertEquals(mapOf("a" to 3.hours), timeByTask(listOf(task, idle), intervals, now = at(monday, 12)))
    }

    @Test
    fun `an entry belongs to the task of the day it starts on`() {
        val template = Task("t", "Standup", "task:standup", createdAt = 0, recurrenceRule = RecurrenceRule(RecurrenceFrequency.DAILY))
        val first = RecurrenceEngine.generateInstance(template, monday).copy(status = TaskStatus.IN_PROGRESS)
        val second = RecurrenceEngine.generateInstance(template, monday.plusDays(2)).copy(status = TaskStatus.DONE)
        val tasks = listOf(template, first, second)
        fun taskOf(date: LocalDate, from: Int, to: Int?, tag: String = "task:standup") =
            taskOf(worked(1, date, from, to, tag), tasks, TimeZone.currentSystemDefault())

        assertEquals(first, taskOf(monday, 9, 10))
        // The first until the next one, also over midnight
        assertEquals(first, taskOf(monday.plusDays(1), 23, 26))
        assertEquals(second, taskOf(monday.plusDays(2), 9, 10))
        assertEquals(second, taskOf(monday.plusDays(3), 9, 10))
        assertNull(taskOf(monday.minusDays(1), 9, 10))
        assertNull(taskOf(monday, 9, 10, tag = "standup"))
    }

    @Test
    fun `a running entry belongs to the task that the app shows as running`() {
        val template = Task("t", "Standup", "task:standup", createdAt = 0, recurrenceRule = RecurrenceRule(RecurrenceFrequency.DAILY))
        // Started again on Tuesday, which also plans it for that day
        val older = RecurrenceEngine.generateInstance(template, monday)
            .copy(status = TaskStatus.IN_PROGRESS, plannedDate = monday.plusDays(1).toKotlinLocalDate())
        val todays = RecurrenceEngine.generateInstance(template, monday.plusDays(1))
        val tasks = listOf(template, older, todays)
        fun taskOf(to: Int?) =
            taskOf(worked(1, monday.plusDays(1), 9, to, "task:standup"), tasks, TimeZone.currentSystemDefault())

        assertEquals(runningTask(tasks, worked(1, monday.plusDays(1), 9, null, "task:standup")), taskOf(to = null))
        assertEquals(older, taskOf(to = null))
        // Once it has ended, it belongs to its day, as its time does
        assertEquals(todays, taskOf(to = 10))
    }

    @Test
    fun `an entry with the tags of several tasks belongs to the open one`() {
        val done = Task("a", "Docs", "task:docs", status = TaskStatus.DONE, createdAt = 0)
        val open = Task("b", "Mail", "task:mail", createdAt = 0)
        val interval = Interval(1, at(monday, 9), at(monday, 10), listOf("task:docs", "task:mail"))

        assertEquals(open, taskOf(interval, listOf(done, open), TimeZone.currentSystemDefault()))
    }
}
