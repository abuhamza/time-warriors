package com.timewgui.domain

import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.RecurrenceEndType
import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toKotlinLocalDate

class TaskChangesTest {

    private val today = LocalDate.of(2026, 12, 28)
    private val day = today.toKotlinLocalDate()
    private val daily = RecurrenceRule(RecurrenceFrequency.DAILY)
    private val task = Task("1", "Title", "task:title", listOf("team"), note = "Note", createdAt = 1)
    private val template = Task("t", "Standup", "task:standup", listOf("team"), createdAt = 1, recurrenceRule = daily)

    private fun List<Task>.withNew(title: String, status: TaskStatus = TaskStatus.TODO, rule: RecurrenceRule? = null) =
        withNewTask(title, listOf("team"), "Note", status, rule, now = 5)

    private fun timer(startedOn: LocalDate, vararg tags: String) =
        Interval(1, startedOn.toKotlinLocalDate().atTime(22, 0).toInstant(TimeZone.currentSystemDefault()), null, tags.toList())

    @Test
    fun `a new task comes last`() {
        val added = listOf(task).withNew("Fix Login Bug").also { assertEquals(task, it.first()) }.last()

        assertEquals(Task(added.id, "Fix Login Bug", "task:fix-login-bug", listOf("team"), note = "Note", createdAt = 5, sortOrder = 1), added)
        assertEquals(5, emptyList<Task>().withNew("Done before", TaskStatus.DONE).single().completedAt)
    }

    @Test
    fun `same titles get different tags`() {
        val tasks = (1..3).fold(emptyList<Task>()) { tasks, _ -> tasks.withNew("Fix bug") }

        assertEquals(listOf("task:fix-bug", "task:fix-bug-2", "task:fix-bug-3"), tasks.map { it.tag })
        assertEquals(3, tasks.map { it.id }.toSet().size)
    }

    @Test
    fun `an edit leaves other fields alone`() {
        val other = task.copy(id = "2")
        val done = task.copy(status = TaskStatus.DONE, completedAt = 3)

        assertEquals(listOf(done.copy(title = "New"), other), listOf(done, other).withEdit("1", TaskEdit(title = "New"), now = 5))
        assertEquals(listOf(done.copy(note = "")), listOf(done).withEdit("1", TaskEdit(note = ""), now = 5))
        assertEquals(listOf(done.copy(contextTags = emptyList())), listOf(done).withEdit("1", TaskEdit(contextTags = emptyList()), now = 5))
        assertEquals(listOf(done), listOf(done).withEdit("1", TaskEdit(), now = 5))
    }

    @Test
    fun `a state sets the time of completion`() {
        fun Task.moved(status: TaskStatus) = listOf(this).withEdit(id, TaskEdit(status = status), now = 5).single()
        val done = task.copy(status = TaskStatus.DONE, completedAt = 3)

        assertEquals(done.copy(completedAt = 5), task.moved(TaskStatus.DONE))
        assertEquals(done, done.moved(TaskStatus.DONE), "was already done")
        assertEquals(task, done.moved(TaskStatus.TODO))
        assertEquals(done.copy(status = TaskStatus.ARCHIVED), done.moved(TaskStatus.ARCHIVED))
    }

    @Test
    fun `editing a deleted task fails`() {
        val error = assertFailsWith<TaskGoneException> { listOf(task).withEdit("2", TaskEdit(title = "New"), now = 5) }
        assertEquals("This task was deleted in the meantime.", error.message)
    }

    @Test
    fun `only a repeating task has a rule and only others have a state`() {
        val weekdays = RecurrenceRule(RecurrenceFrequency.WEEKDAYS)
        val tasks = listOf(task, template)

        assertFailsWith<IllegalArgumentException> { tasks.withEdit("1", TaskEdit(rule = weekdays), now = 5) }
        assertFailsWith<IllegalArgumentException> { tasks.withEdit("t", TaskEdit(status = TaskStatus.DONE), now = 5) }
        assertEquals(listOf(task, template.copy(recurrenceRule = weekdays)), tasks.withEdit("t", TaskEdit(rule = weekdays), now = 5))
    }

    @Test
    fun `starting an open task plans it for today`() {
        val before = task.copy(plannedDate = day.minus(1, DateTimeUnit.DAY))
        val started = task.copy(status = TaskStatus.IN_PROGRESS, plannedDate = day)

        assertEquals(listOf(started), listOf(before).withStarted("1", now = 5, day))
        assertEquals(listOf(started), listOf(before.copy(status = TaskStatus.IN_PROGRESS)).withStarted("1", now = 5, day))
        for (closed in listOf(before.copy(status = TaskStatus.DONE, completedAt = 3), before.copy(status = TaskStatus.ARCHIVED))) {
            assertEquals(listOf(closed), listOf(closed).withStarted("1", now = 5, day))
        }
        assertEquals(listOf(task), listOf(task).withStarted("deleted", now = 5, day))
    }

    @Test
    fun `only open tasks for single days are planned`() {
        val done = task.copy(id = "2", status = TaskStatus.DONE, completedAt = 3)
        val other = task.copy(id = "3")
        val planned = listOf(task, done, template, other).withPlanned(setOf("1", "2", "t", "deleted"), day)

        assertEquals(listOf(task.copy(plannedDate = day), done, template, other), planned)
        assertEquals(listOf(task, done, template, other), planned.withPlanned(setOf("1"), null))
    }

    @Test
    fun `days can be set and removed`() {
        val dated = task.copy(plannedDate = day, dueDate = day)

        assertEquals(listOf(dated), listOf(task).withEdit("1", TaskEdit(planned = DateEdit(day), due = DateEdit(day)), now = 5))
        assertEquals(listOf(task), listOf(dated).withEdit("1", TaskEdit(planned = DateEdit(null), due = DateEdit(null)), now = 5))
        assertEquals(dated.copy(title = "New"), listOf(dated).withEdit("1", TaskEdit(title = "New"), now = 5).single())
        val added = emptyList<Task>().withNewTask("Title", emptyList(), "", TaskStatus.TODO, null, now = 5, planned = day, due = day).single()
        assertEquals(day to day, added.plannedDate to added.dueDate)
    }

    @Test
    fun `days that a task can't have are refused`() {
        val instance = RecurrenceEngine.generateInstance(template, today)
        val done = task.copy(id = "2", status = TaskStatus.DONE, completedAt = 3)
        val tasks = listOf(task, template, instance, done)
        fun refused(id: String, edit: TaskEdit) = assertFailsWith<IllegalArgumentException> { tasks.withEdit(id, edit, now = 5) }.message

        val due = TaskEdit(due = DateEdit(day))
        assertEquals("“Standup” is a repeating task. Its tasks are due on their own days.", refused("t", due))
        assertEquals("“Standup” is a repeating task. Its tasks are due on their own days.", refused(instance.id, due))
        val planned = TaskEdit(planned = DateEdit(day))
        assertEquals("“Standup” is a repeating task. Only its tasks for single days can be planned.", refused("t", planned))
        assertEquals("“Title” isn't open. Only an open task can be planned.", refused("2", planned))
        assertEquals("“Title” isn't open. Only an open task can be planned.", refused("1", planned.copy(status = TaskStatus.DONE)))
        // In one step
        assertEquals(day, tasks.withEdit("2", planned.copy(status = TaskStatus.TODO), now = 5).last().plannedDate)
        assertFailsWith<IllegalArgumentException> { tasks.withNewTask("New", emptyList(), "", TaskStatus.TODO, daily, now = 5, due = day) }
        assertFailsWith<IllegalArgumentException> { tasks.withNewTask("New", emptyList(), "", TaskStatus.DONE, null, now = 5, planned = day) }
    }

    @Test
    fun `deleting a repeating task keeps its earlier days`() {
        val yesterday = RecurrenceEngine.generateInstance(template, today.minusDays(1))
        val done = RecurrenceEngine.generateInstance(template, today).copy(status = TaskStatus.DONE)
        val tomorrow = RecurrenceEngine.generateInstance(template, today.plusDays(1))

        assertEquals(listOf(task, yesterday), listOf(task, template, yesterday, done, tomorrow).withoutTask("t", today))
    }

    @Test
    fun `deleting one day of a repeating task keeps the rest`() {
        val instance = RecurrenceEngine.generateInstance(template, today)
        assertEquals(listOf(task, template), listOf(task, template, instance).withoutTask(instance.id, today))
    }

    @Test
    fun `deleted tasks come back unchanged and last`() {
        val yesterday = RecurrenceEngine.generateInstance(template, today.minusDays(1))
        val current = RecurrenceEngine.generateInstance(template, today)

        // Those of a repeating task share its tag, whichever of them are still there
        assertEquals(listOf(task, yesterday, template, current), listOf(task, yesterday).withRestored(listOf(template, current)))
        assertEquals(listOf(template, current), listOf(template).withRestored(listOf(current)))
        assertEquals(listOf(yesterday, current), listOf(yesterday).withRestored(listOf(current)))
    }

    @Test
    fun `a task can't come back if its ID or tag is taken`() {
        fun refused(tasks: List<Task>, vararg restored: Task) =
            assertFailsWith<TaskRestoreException> { tasks.withRestored(restored.toList()) }.run { index to message }
        val other = task.copy(id = "2", title = "Other")
        val current = RecurrenceEngine.generateInstance(template, today)

        assertEquals(0 to "A task with the ID 1 already exists.", refused(listOf(task), task))
        assertEquals(1 to "A task with the ID 1 already exists.", refused(emptyList(), task, task))
        val tagTaken = "The tag task:title belongs to another task by now, “Other”."
        assertEquals(0 to tagTaken, refused(listOf(other), task))
        assertEquals(1 to tagTaken, refused(emptyList(), other, task))
        assertEquals(0, refused(listOf(other.copy(tag = "task:standup")), current).first)
        assertEquals(0, refused(listOf(current), template.copy(id = "u")).first)
        assertEquals(0, refused(listOf(current), current.copy(id = "3", recurrenceTemplateId = "u")).first)
    }

    @Test
    fun `only what the app could have stored comes back`() {
        fun refused(task: Task) = assertFailsWith<TaskRestoreException> { emptyList<Task>().withRestored(listOf(task)) }.message

        assertEquals("The title is blank.", refused(task.copy(title = " ")))
        for (tag in listOf("", "work", "task:My task", "task:a_b")) {
            assertEquals("The tag \"$tag\" isn't one that TimewGUI gives a task.", refused(task.copy(tag = tag)))
        }
        // A title without any letter from a to z, a second one of these, and a cut one
        val tasks = listOf("متابعة", "مراجعة", "a".repeat(49) + " b", "Fix bug").fold(emptyList<Task>()) { tasks, title -> tasks.withNew(title) }
        assertEquals(listOf("task:", "task:-2"), tasks.take(2).map { it.tag })
        assertEquals(tasks, emptyList<Task>().withRestored(tasks))
    }

    @Test
    fun `context tags are trimmed, and blank and double ones left out`() {
        assertEquals(listOf("a b", "work"), cleanContextTags(listOf(" a b ", "", "work", " ", "a b")))
    }

    @Test
    fun `today's tasks are created once`() {
        val once = listOf(task, template).withTasksForToday(today)

        val instance = once.single { it.recurrenceTemplateId == "t" }
        assertEquals(RecurrenceEngine.startOfDay(today), instance.scheduledDate)
        assertEquals(once, once.withTasksForToday(today))
        // Nor does one that was deleted come back
        val deleted = once - instance
        assertEquals(deleted, deleted.withTasksForToday(today))
    }

    @Test
    fun `a new day of a repeating task takes the place after the one before`() {
        val other = task.copy(id = "2")
        val yesterday = RecurrenceEngine.generateInstance(template, today.minusDays(1))
        val older = RecurrenceEngine.generateInstance(template, today.minusDays(2))

        val tasks = listOf(yesterday, task, older, template, other).withTasksForToday(today)

        val current = tasks.single { it.scheduledDate == RecurrenceEngine.startOfDay(today) }
        assertEquals(listOf(yesterday.id, current.id, "1", older.id, "t", "2"), tasks.map { it.id })
        assertEquals("t", listOf(template, task).withTasksForToday(today).last().recurrenceTemplateId)
    }

    @Test
    fun `a moved task lands next to the other one`() {
        // Between shown tasks there may be others that the user doesn't see, which stay where they are
        val tasks = listOf("a", "hidden", "b", "c").map { task.copy(id = it) }
        fun moved(id: String, target: String, after: Boolean) = tasks.withMoved(id, target, after).map { it.id }

        assertEquals(listOf("hidden", "b", "a", "c"), moved("a", "b", after = true))
        assertEquals(listOf("a", "hidden", "c", "b"), moved("c", "b", after = false))
        assertEquals(listOf("c", "a", "hidden", "b"), moved("c", "a", after = false))
        assertEquals(listOf(0, 1, 2, 3), tasks.withMoved("a", "b", after = true).map { it.sortOrder })
        // One of the two may be deleted by now
        for ((id, target) in listOf("a" to "deleted", "deleted" to "a", "a" to "a")) assertEquals(tasks, tasks.withMoved(id, target, after = true))
    }

    @Test
    fun `no more tasks are created than the rule allows`() {
        val once = RecurrenceRule(RecurrenceFrequency.DAILY, endType = RecurrenceEndType.AFTER_OCCURRENCES, maxOccurrences = 1)
        val tasks = listOf(template.copy(recurrenceRule = once)).withTasksForToday(today)

        assertEquals(tasks, tasks.withTasksForToday(today.plusDays(1)))
    }

    @Test
    fun `the running task is the preferred one or else the open one of the latest day`() {
        val yesterday = RecurrenceEngine.generateInstance(template, today.minusDays(1))
        val current = RecurrenceEngine.generateInstance(template, today)
        val tasks = listOf(template, yesterday, current)
        val timer = timer(today, "team", "task:standup")

        assertEquals(current, runningTask(tasks, timer))
        assertEquals(yesterday, runningTask(tasks, timer, preferredId = yesterday.id))
        assertEquals(yesterday, runningTask(tasks.withEdit(current.id, TaskEdit(status = TaskStatus.DONE), now = 5), timer))
        assertNull(runningTask(tasks, timer(today, "team"), preferredId = yesterday.id))
    }

    @Test
    fun `a day of a repeating task that was left in progress runs only if it was started again today`() {
        val yesterday = RecurrenceEngine.generateInstance(template, today.minusDays(1))
        val current = RecurrenceEngine.generateInstance(template, today)
        val timer = timer(today, "task:standup")
        fun startedOn(day: java.time.LocalDate) = listOf(template, yesterday, current).withStarted(yesterday.id, 5, day.toKotlinLocalDate())

        assertEquals(current.id, runningTask(startedOn(today.minusDays(1)), timer)?.id)
        assertEquals(yesterday.id, runningTask(startedOn(today), timer)?.id)
    }

    @Test
    fun `a timer that runs over midnight stays with the day it was started on`() {
        val yesterday = RecurrenceEngine.generateInstance(template, today.minusDays(1)).copy(status = TaskStatus.IN_PROGRESS)
        val current = RecurrenceEngine.generateInstance(template, today)
        val overnight = timer(today.minusDays(1), "task:standup")

        assertEquals(yesterday, runningTask(listOf(template, yesterday, current), overnight))
        // Unless there is nothing left to do on that one, or it is gone
        val done = yesterday.copy(status = TaskStatus.DONE)
        assertEquals(current, runningTask(listOf(template, done, current), overnight))
        assertEquals(current, runningTask(listOf(template, current), overnight))
    }

    @Test
    fun `a timer gets the tag of its task once`() {
        assertEquals(listOf("team", "task:title"), task.timerTags())
        assertEquals(listOf("task:title", "team"), task.copy(contextTags = listOf("task:title", "team")).timerTags())
    }

    @Test
    fun `tag of a normal title`() {
        assertEquals("task:fix-login-bug", taskTag("Fix Login Bug"))
    }

    @Test
    fun `special characters in a tag are replaced with hyphens`() {
        assertEquals("task:hello-world-2024", taskTag("Hello, World! 2024"))
    }

    @Test
    fun `leading and trailing hyphens of a tag are stripped`() {
        assertEquals("task:test-title", taskTag("--test title--"))
    }

    @Test
    fun `the tag of a long title is truncated to 50 chars`() {
        val slug = taskTag("a".repeat(100)).removePrefix("task:")
        assertTrue(slug.length <= 50, "Slug should be at most 50 chars, was ${slug.length}")
    }

    @Test
    fun `consecutive special chars in a tag collapse to a single hyphen`() {
        assertEquals("task:foo-bar", taskTag("foo!!!bar"))
    }

    @Test
    fun `a tag is in lowercase`() {
        assertEquals("task:my-awesome-task", taskTag("My AWESOME Task"))
    }
}
