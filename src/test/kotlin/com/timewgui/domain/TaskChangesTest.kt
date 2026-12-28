package com.timewgui.domain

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

class TaskChangesTest {

    private val today = LocalDate.of(2026, 12, 28)
    private val daily = RecurrenceRule(RecurrenceFrequency.DAILY)
    private val task = Task("1", "Title", "task:title", listOf("team"), note = "Note", createdAt = 1)
    private val template = Task("t", "Standup", "task:standup", listOf("team"), createdAt = 1, recurrenceRule = daily)

    private fun List<Task>.withNew(title: String, status: TaskStatus = TaskStatus.TODO, rule: RecurrenceRule? = null) =
        withNewTask(title, listOf("team"), "Note", status, rule, now = 5)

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
        val tags = listOf("team", "task:standup")

        assertEquals(current, runningTask(tasks, tags))
        assertEquals(yesterday, runningTask(tasks, tags, preferredId = yesterday.id))
        assertEquals(yesterday, runningTask(tasks.withEdit(current.id, TaskEdit(status = TaskStatus.DONE), now = 5), tags))
        assertNull(runningTask(tasks, listOf("team"), preferredId = yesterday.id))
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
