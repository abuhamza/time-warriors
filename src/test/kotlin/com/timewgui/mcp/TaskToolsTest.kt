package com.timewgui.mcp

import com.timewgui.domain.RecurrenceEngine
import com.timewgui.domain.cli.TimewException
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.RecurrenceEndType
import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.settings.SettingKeys
import com.timewgui.domain.settings.StoredSettings
import com.timewgui.domain.text.Phrase
import com.timewgui.viewmodel.StubTimewCli
import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toJavaLocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.io.TempDir

/** It is Monday 28 December 2026, 15:00. */
class TaskToolsTest {

    @TempDir
    lateinit var home: File

    // The one of the system, as the days of repeating tasks are always stored in that
    private val tz = TimeZone.currentSystemDefault()
    private var now = LocalDateTime(2026, 12, 28, 15, 0).toInstant(tz)
    private val timew = StubTimewCli()
    private val preferences = testPreferences().apply { put(SettingKeys.DEFAULT_CONTEXT_TAGS, """["office"]""") }
    private lateinit var context: ToolContext

    private val file get() = File(home, "tasks.json")

    private val docs = Task("docs", "Docs", "task:docs", listOf("office"), note = "Chapter 2", createdAt = millis(21))
    private val mail = Task("mail", "Mail", "task:mail", createdAt = millis(22), sortOrder = 1)
    private val standup = Task(
        "standup", "Standup", "task:standup", listOf("team"), createdAt = millis(20),
        recurrenceRule = RecurrenceRule(RecurrenceFrequency.DAILY), lastGeneratedDate = millis(28)
    )
    private val yesterdays = day("yesterday", 27).copy(status = TaskStatus.DONE, completedAt = millis(27))
    private val todays = day("today", 28)

    @BeforeTest
    fun createContext() {
        val clock = object : Clock {
            override fun now(): Instant = this@TaskToolsTest.now
        }
        context = testContext(home, { timew }, StoredSettings { preferences }, clock, tz)
    }

    private fun millis(day: Int) = RecurrenceEngine.startOfDay(LocalDate(2026, 12, day).toJavaLocalDate())

    private fun day(id: String, day: Int) =
        standup.copy(id = id, recurrenceRule = null, recurrenceTemplateId = "standup", scheduledDate = millis(day), lastGeneratedDate = null)

    private fun call(tool: String, arguments: Array<out Pair<String, Any?>>) = runBlocking {
        withTimeout(30.seconds) { testClient(context).callTool(tool, arguments.toMap()) }
    }

    private fun answer(tool: String, vararg arguments: Pair<String, Any?>): JsonObject {
        val result = call(tool, arguments)
        assertNotEquals(true, result.isError, result.text)
        return Json.parseToJsonElement(result.text).jsonObject
    }

    /** The error of a call that must leave the file as it is, byte for byte. */
    private fun refusal(tool: String, vararg arguments: Pair<String, Any?>): String {
        val before = file.takeIf { it.exists() }?.readText()
        val result = call(tool, arguments)
        assertEquals(true, result.isError, result.text)
        assertEquals(before, file.takeIf { it.exists() }?.readText(), result.text)
        return result.text
    }

    private fun add(vararg tasks: Map<String, Any?>) = answer("add_tasks", "tasks" to tasks.toList()).list("added")

    private fun update(vararg tasks: Map<String, Any?>) = answer("update_tasks", "tasks" to tasks.toList()).list("updated")

    private fun delete(id: String) = answer("delete_task", "id" to id).list("deleted")

    private fun restore(tasks: List<JsonObject>) = answer("add_tasks", "restore" to tasks).list("added")

    private fun refusedTask(vararg fields: Pair<String, Any?>) =
        refusal("add_tasks", "tasks" to listOf(mapOf("title" to "Fine"), mapOf("title" to "Report") + fields))

    private fun refusedChange(vararg changes: Map<String, Any?>) = refusal("update_tasks", "tasks" to changes.toList())

    private fun store(vararg tasks: Task) = runBlocking<Unit> { context.tasks.change { tasks.toList() }.getOrThrow() }

    private fun tasks(): List<Task> = context.tasks.read().getOrThrow()

    private fun task(id: String): Task = tasks().single { it.id == id }

    /** The tasks as they are in the file. */
    private fun storedObjects() = Json.parseToJsonElement(file.readText()).jsonArray.map { it.jsonObject }

    private fun entry(minutes: Int, vararg tags: String) = Interval(1, now - minutes.minutes, now, tags.toList())

    private fun JsonObject.list(name: String): List<JsonObject> = getValue(name).jsonArray.map { it.jsonObject }

    private fun JsonObject.string(name: String): String? = getValue(name).takeIf { it != JsonNull }?.jsonPrimitive?.content

    private fun JsonObject.days() = listOf("planned_date", "due_date", "on_today", "overdue").map { string(it) }

    private fun List<JsonObject>.strings(name: String) = map { it.string(name) }

    @Test
    fun `the tools say what they do to the data`() = runBlocking {
        val hints = testClient(context).listTools().tools.associate { it.name to it.annotations }

        for ((name, destructive) in listOf("add_tasks" to false, "update_tasks" to true, "delete_task" to true)) {
            assertEquals(false to destructive, hints.getValue(name)?.let { it.readOnlyHint to it.destructiveHint }, name)
        }
    }

    @Test
    fun `tasks that can't be read stop the tools`() {
        file.writeText("[{ broken")
        val reason = "Your tasks can't be changed, because $file couldn't be read. Check it, then try again."

        assertEquals(reason, refusal("add_tasks", "tasks" to listOf(mapOf("title" to "Report"))))
        assertEquals(reason, refusal("add_tasks", "restore" to listOf(Json.encodeToJsonElement(Task.serializer(), docs))))
        assertEquals(reason, refusal("update_tasks", "tasks" to listOf(mapOf("id" to "docs", "note" to ""))))
        assertEquals(reason, refusal("delete_task", "id" to "docs"))
    }

    // add_tasks

    @Test
    fun `tasks are added in their order`() {
        store(docs)

        val added = add(
            mapOf("title" to "\n Write\r\nre\tport ", "context_tags" to listOf(" work ", "", "work", "a b"), "note" to " As is\n"),
            mapOf("title" to "Docs", "status" to "in_progress")
        )

        val (old, report, second) = tasks()
        assertEquals(docs, old)
        assertEquals(
            Task(
                report.id, "Write re port", "task:write-re-port", listOf("work", "a b"), note = " As is\n",
                createdAt = now.toEpochMilliseconds(), sortOrder = 1
            ),
            report
        )
        assertEquals("task:docs-2" to TaskStatus.IN_PROGRESS, second.tag to second.status)
        assertEquals(listOf<String?>(report.id, second.id), added.strings("id"))
        assertEquals(listOf<String?>("Write re port", "Docs"), added.strings("title"))
        assertEquals(listOf<String?>("0", "0"), added.strings("tracked_minutes"))
    }

    @Test
    fun `default context tags apply only when none are given`() {
        add(mapOf("title" to "Default"), mapOf("title" to "None", "context_tags" to emptyList<String>()))

        assertEquals(listOf(listOf("office"), emptyList()), tasks().map { it.contextTags })
    }

    @Test
    fun `a new task can have any status`() {
        add(*TaskStatus.entries.map { mapOf("title" to it.label, "status" to it.label) }.toTypedArray())

        val tasks = tasks()
        assertEquals(TaskStatus.entries, tasks.map { it.status })
        assertEquals(listOf(null, null, now.toEpochMilliseconds(), null), tasks.map { it.completedAt })
    }

    @Test
    fun `a new repeating task has its task for today`() {
        val added = add(
            mapOf("title" to "Standup", "repeat" to mapOf("frequency" to "daily")),
            mapOf("title" to "On Sundays", "repeat" to mapOf("frequency" to "weekly", "days" to listOf("sun"))),
            mapOf("title" to "Once")
        )

        val stored = tasks()
        assertEquals(stored.map { it.id }, added.strings("id"))
        assertEquals(listOf("Standup", "Standup", "On Sundays", "Once"), stored.map { it.title })
        val (template, instance) = stored
        assertEquals(template.id to millis(28), instance.recurrenceTemplateId to instance.scheduledDate)
        assertEquals(millis(28), template.lastGeneratedDate)
    }

    @Test
    fun `a rule is stored as the app does`() {
        fun repeat(vararg fields: Pair<String, Any?>) = mapOf("title" to "Rule", "repeat" to mapOf(*fields))
        add(
            repeat("frequency" to "weekdays"),
            repeat("frequency" to "weekly", "days" to listOf("sun", "mon"), "until" to "2026-12-28"),
            repeat("frequency" to "daily", "count" to 3)
        )

        assertEquals(
            listOf(
                RecurrenceRule(RecurrenceFrequency.WEEKDAYS),
                RecurrenceRule(RecurrenceFrequency.WEEKLY, setOf(7, 1), RecurrenceEndType.UNTIL_DATE, endDate = millis(28)),
                RecurrenceRule(RecurrenceFrequency.DAILY, endType = RecurrenceEndType.AFTER_OCCURRENCES, maxOccurrences = 3)
            ),
            tasks().mapNotNull { it.recurrenceRule }
        )
    }

    @Test
    fun `a new task that makes no sense adds none`() {
        store(docs)

        assertEquals("tasks[1].title is missing.", refusedTask("title" to null))
        assertEquals("tasks[1].title: A task needs a title.", refusedTask("title" to " "))
        assertEquals("tasks[1].status must be one of: todo, in_progress, done, archived.", refusedTask("status" to "open"))
        assertContains(refusedTask("status" to "todo", "repeat" to mapOf("frequency" to "daily")), "tasks[1].status: ")
        assertContains(refusedTask("titel" to "x"), "tasks[1].titel is not a known field.")
        assertEquals("Give either tasks or restore.", refusal("add_tasks"))
        assertEquals("tasks: The list is empty.", refusal("add_tasks", "tasks" to emptyList<Any>()))
        assertEquals("restore: The list is empty.", refusal("add_tasks", "restore" to emptyList<Any>()))
        assertEquals(
            "Give either tasks or restore, not both.",
            refusal("add_tasks", "tasks" to listOf(mapOf("title" to "Report")), "restore" to emptyList<Any>())
        )
    }

    @Test
    fun `a rule that makes no sense is refused`() {
        fun refused(vararg fields: Pair<String, Any?>) = refusedTask("repeat" to mapOf(*fields)).also { assertContains(it, "tasks[1].repeat.") }

        assertEquals("tasks[1].repeat.frequency is missing.", refused("count" to 3))
        assertEquals("tasks[1].repeat.frequency must be one of: daily, weekdays, weekly.", refused("frequency" to "monthly"))
        assertContains(refused("frequency" to "daily", "days" to listOf("mon")), "repeat.days: ")
        assertContains(refused("frequency" to "weekly"), "repeat.days: ")
        assertContains(refused("frequency" to "weekly", "days" to emptyList<String>()), "repeat.days: ")
        assertEquals(
            "tasks[1].repeat.days must be a list of any of: mon, tue, wed, thu, fri, sat, sun.",
            refused("frequency" to "weekly", "days" to listOf("mon", "Tuesday"))
        )
        assertContains(refused("frequency" to "daily", "until" to "2026-12-31", "count" to 3), "not both")
        for (count in listOf(0, -1)) assertContains(refused("frequency" to "daily", "count" to count), "repeat.count: ")
        for (count in listOf(3.5, "3")) {
            assertEquals("tasks[1].repeat.count must be a whole number, such as 3.", refused("frequency" to "daily", "count" to count))
        }
        assertEquals(
            "tasks[1].repeat.until: 2026-12-27 is over. Today is 2026-12-28.", refused("frequency" to "daily", "until" to "2026-12-27")
        )
        // The app's dialog couldn't save such a task anymore
        assertContains(refused("frequency" to "daily", "until" to "2100-01-01"), "2099")
    }

    // update_tasks

    @Test
    fun `only the given fields change, in the order of the input`() {
        store(docs, mail)
        timew.exportResult = Result.success(listOf(entry(30, "office", "task:docs")))

        val updated = update(
            mapOf("id" to "mail", "context_tags" to listOf("work ", "work"), "note" to "Soon"),
            mapOf("id" to "docs", "title" to " Manual ", "note" to null)
        )

        assertEquals(listOf(docs.copy(title = "Manual"), mail.copy(contextTags = listOf("work"), note = "Soon")), tasks())
        assertEquals(listOf<String?>("mail", "docs"), updated.strings("id"))
        assertEquals(listOf<String?>("0", "30"), updated.strings("tracked_minutes"))
        assertEquals(listOf<String?>("task:mail", "task:docs"), updated.strings("tag"))
    }

    @Test
    fun `one unknown ID changes nothing`() {
        // Also not the task for today, which is missing
        store(docs, standup.copy(lastGeneratedDate = null))

        assertEquals(
            "tasks[1].id: No task has the ID gone. list_tasks shows the tasks.",
            refusedChange(mapOf("id" to "docs", "title" to "New"), mapOf("id" to "gone", "title" to "New"))
        )
    }

    @Test
    fun `a change that makes no sense changes nothing`() {
        store(docs, mail)
        fun refused(vararg fields: Pair<String, Any?>) = refusedChange(mapOf("id" to "docs", "note" to "New"), mapOf("id" to "mail", *fields))

        assertEquals("tasks[1].title: A task needs a title.", refused("title" to ""))
        assertContains(refused(), "tasks[1].id: Nothing to change.")
        assertContains(refused("title" to null), "tasks[1].id: Nothing to change.")
        assertEquals("tasks[1].status must be one of: todo, in_progress, done, archived.", refused("status" to "DONE"))
        assertContains(refused("id" to "docs", "title" to "New"), "tasks[1].id: ")
        assertEquals("tasks[0].id is missing.", refusedChange(mapOf("title" to "New")))
        assertEquals("tasks: The list is empty.", refusedChange())
        assertEquals("tasks is missing.", refusal("update_tasks"))
    }

    @Test
    fun `a completed task gets its date`() {
        store(docs, mail)

        val done = update(mapOf("id" to "docs", "status" to "done")).single()

        assertEquals("2026-12-28", done.string("completed_at"))
        assertEquals(listOf(docs.copy(status = TaskStatus.DONE, completedAt = now.toEpochMilliseconds()), mail), tasks())
        assertNull(update(mapOf("id" to "docs", "status" to "todo")).single().string("completed_at"))
    }

    @Test
    fun `a rule stays unless one is given, also with null`() {
        store(docs, standup)

        assertNotEquals(JsonNull, update(mapOf("id" to "standup", "title" to "Daily", "repeat" to null)).single()["repeat"])
        assertEquals(listOf(docs, standup.copy(title = "Daily")), tasks())
        assertContains(refusedChange(mapOf("id" to "standup", "repeat" to null)), "tasks[0].id: Nothing to change.")
    }

    @Test
    fun `a repeating task ends with today as its last day`() {
        store(standup, yesterdays, todays)
        timew.exportResult = Result.success(
            listOf(entry(30, "team", "task:standup"), Interval(2, now - 25.hours, now - 24.hours, listOf("team", "task:standup")))
        )
        fun minutes() = answer("list_tasks").list("tasks").associate { it.string("id") to it.string("tracked_minutes") }
        fun tasksOfEntries() = answer("list_entries", "from" to "2026-12-27", "to" to "2026-12-28").list("entries").map { it["task"] }
        val minutesBefore = minutes()
        val tasksBefore = tasksOfEntries()
        assertEquals(mapOf<String?, String?>("standup" to "90", "yesterday" to "60", "today" to "30"), minutesBefore)

        update(mapOf("id" to "standup", "repeat" to mapOf("frequency" to "daily", "until" to "2026-12-28")))

        assertEquals(listOf(yesterdays, todays), tasks().drop(1))
        assertEquals(minutesBefore, minutes())
        assertEquals(tasksBefore, tasksOfEntries())
        now += 24.hours
        assertEquals(minutesBefore, minutes())
        assertEquals(listOf(yesterdays, todays), tasks().drop(1))
    }

    @Test
    fun `a new count must leave a task to create`() {
        store(standup, yesterdays, todays)
        fun change(frequency: String, count: Int) = mapOf("id" to "standup", "repeat" to mapOf("frequency" to frequency, "count" to count))

        for (count in 1..2) assertEquals(
            "tasks[0].repeat.count: It has already created 2 of its tasks, which count too. Give a higher number, or until to end it.",
            refusedChange(change("daily", count))
        )
        update(change("daily", 3))
        assertEquals(3, task("standup").recurrenceRule?.maxOccurrences)

        // The same rule again changes nothing, also once it has ended
        store(standup.copy(recurrenceRule = task("standup").recurrenceRule), day("26", 26), yesterdays, todays)
        update(change("daily", 3))
        assertContains(refusedChange(change("weekdays", 3)), "already created 3 of its tasks")
    }

    @Test
    fun `a rule can be replaced`() {
        store(standup.copy(lastGeneratedDate = null, recurrenceRule = RecurrenceRule(RecurrenceFrequency.WEEKLY, setOf(7))))

        update(mapOf("id" to "standup", "repeat" to mapOf("frequency" to "weekdays")))

        // Now it also repeats today
        val (template, instance) = tasks()
        assertEquals(RecurrenceRule(RecurrenceFrequency.WEEKDAYS), template.recurrenceRule)
        assertEquals("standup" to millis(28), instance.recurrenceTemplateId to instance.scheduledDate)
    }

    @Test
    fun `a rule that has ended can be given again but not changed`() {
        val ended = RecurrenceRule(RecurrenceFrequency.DAILY, endType = RecurrenceEndType.UNTIL_DATE, endDate = millis(27))
        store(standup.copy(recurrenceRule = ended))

        update(mapOf("id" to "standup", "title" to "Daily", "repeat" to mapOf("frequency" to "daily", "until" to "2026-12-27")))
        assertEquals("Daily" to ended, task("standup").run { title to recurrenceRule })

        assertEquals(
            "tasks[0].repeat.until: 2026-12-27 is over. Today is 2026-12-28.",
            refusedChange(mapOf("id" to "standup", "repeat" to mapOf("frequency" to "weekdays", "until" to "2026-12-27")))
        )
    }

    @Test
    fun `only a repeating task has a rule and only others have a status`() {
        store(docs, standup, todays)
        val daily = mapOf("frequency" to "daily")

        assertContains(refusedChange(mapOf("id" to "docs", "repeat" to daily)), "tasks[0].repeat: “Docs” doesn't repeat.")
        assertContains(refusedChange(mapOf("id" to "today", "repeat" to daily)), "the ID standup")
        assertContains(refusedChange(mapOf("id" to "standup", "status" to "done")), "tasks[0].status: “Standup” is a repeating task.")
    }

    @Test
    fun `what the app changes between two calls is kept`() {
        val id = add(mapOf("title" to "Report")).single().string("id")!!
        runBlocking { context.tasks.change { tasks -> tasks.map { it.copy(note = "From the app") } + mail }.getOrThrow() }

        val updated = update(mapOf("id" to id, "title" to "Letter")).single()

        assertEquals("From the app", updated.string("note"))
        assertEquals(listOf("Letter" to "From the app", "Mail" to ""), tasks().map { it.title to it.note })
    }

    @Test
    fun `tasks are stored even if the entries can't be read`() {
        timew.exportResult = Result.failure(TimewException(Phrase { "Timewarrior is gone." }))
        val added = answer("add_tasks", "tasks" to listOf(mapOf("title" to "Report")))
        assertEquals("Timewarrior is gone.", added.string("time_unavailable"))
        assertEquals(listOf(null, null), added.list("added").single().run { listOf(string("tracked_minutes"), string("running")) })

        assertEquals(true, File(home, "timewarrior").delete())
        val updated = answer("update_tasks", "tasks" to listOf(mapOf("id" to tasks().single().id, "note" to "New")))
        assertContains(updated.string("time_unavailable").orEmpty(), "Timewarrior has no data in")
        assertEquals("New", tasks().single().note)
    }

    // Planned and due days

    @Test
    fun `tasks are added with their days`() {
        val (planned, late, later) = add(
            mapOf("title" to "Planned", "planned_date" to "2026-12-28"),
            mapOf("title" to "Late", "due_date" to "2026-12-24"),
            mapOf("title" to "Later", "planned_date" to "2026-12-30", "due_date" to "2026-12-31")
        )

        assertEquals(listOf<String?>("2026-12-28", null, "true", "false"), planned.days())
        assertEquals(listOf<String?>(null, "2026-12-24", "true", "true"), late.days())
        assertEquals(listOf<String?>("2026-12-30", "2026-12-31", "false", "false"), later.days())
        assertEquals(LocalDate(2026, Month.DECEMBER, 31), tasks().last().dueDate)
    }

    @Test
    fun `days change only when they are given, and an empty text removes them`() {
        store(docs, mail)
        update(mapOf("id" to "docs", "planned_date" to "2026-12-28", "due_date" to "2026-12-31"))

        assertEquals(listOf<String?>("2026-12-28", "2026-12-31", "true", "false"), update(mapOf("id" to "docs", "note" to "New", "due_date" to null)).single().days())
        assertEquals(listOf<String?>(null, null, "false", "false"), update(mapOf("id" to "docs", "planned_date" to "", "due_date" to "")).single().days())
    }

    @Test
    fun `a day of a repeating task can be planned`() {
        store(standup, yesterdays.copy(status = TaskStatus.TODO, completedAt = null), todays)

        assertEquals("true", update(mapOf("id" to "yesterday", "planned_date" to "2026-12-28")).single().string("on_today"))
    }

    @Test
    fun `days that make no sense are refused`() {
        store(docs.copy(status = TaskStatus.DONE, completedAt = millis(27)), standup, todays)
        fun refused(id: String, vararg fields: Pair<String, Any?>) = refusedChange(mapOf("id" to id) + fields)
        val daily = mapOf("frequency" to "daily")

        assertEquals("tasks[0].planned_date: 2026-12-27 is over. Today is 2026-12-28.", refused("today", "planned_date" to "2026-12-27"))
        assertContains(refused("today", "planned_date" to "tomorrow"), "tasks[0].planned_date must be a date")
        assertContains(refused("docs", "planned_date" to "2026-12-28"), "tasks[0].planned_date: “Docs” isn't open.")
        assertContains(refused("standup", "planned_date" to "2026-12-28"), "tasks[0].planned_date: “Standup” is a repeating task.")
        for (id in listOf("standup", "today")) {
            assertContains(refused(id, "due_date" to "2026-12-31"), "tasks[0].due_date: “Standup” is a repeating task.")
        }
        assertContains(refusedTask("planned_date" to "2026-12-27"), "tasks[1].planned_date: 2026-12-27 is over.")
        assertContains(refusedTask("planned_date" to "2026-12-28", "status" to "done"), "tasks[1].planned_date: ")
        assertContains(refusedTask("planned_date" to "2026-12-28", "repeat" to daily), "tasks[1].planned_date: ")
        assertContains(refusedTask("due_date" to "2026-12-28", "repeat" to daily), "tasks[1].due_date: ")
        // Reopened in the same step
        assertEquals("true", update(mapOf("id" to "docs", "status" to "todo", "planned_date" to "2026-12-28")).single().string("on_today"))
    }

    // delete_task and restore

    @Test
    fun `a deleted task is returned as it was stored`() {
        store(docs, mail)
        val stored = storedObjects().first()

        assertEquals(listOf(stored), delete("docs"))

        assertEquals(listOf(mail), tasks())
        assertEquals("id: No task has the ID docs. list_tasks shows the tasks.", refusal("delete_task", "id" to "docs"))
        assertEquals("id is missing.", refusal("delete_task"))
    }

    @Test
    fun `a renamed task comes back with its tag and time`() {
        store(docs, mail)
        timew.exportResult = Result.success(listOf(entry(45, "office", "task:docs")))
        update(mapOf("id" to "docs", "title" to "Manual"))
        val stored = storedObjects().first()

        val restored = restore(delete("docs")).single()

        assertEquals(listOf("Manual", "task:docs", "45"), listOf("title", "tag", "tracked_minutes").map { restored.string(it) })
        assertEquals(listOf(mail, docs.copy(title = "Manual")), tasks())
        assertEquals(stored, storedObjects().last())
    }

    @Test
    fun `a repeating task comes back with its template`() {
        store(docs, standup, yesterdays, todays)
        val (_, template, _, instance) = storedObjects()

        val deleted = delete("standup")
        assertEquals(listOf(template, instance), deleted)
        assertEquals(listOf(docs, yesterdays), tasks())

        assertEquals(listOf<String?>("standup", "today"), restore(deleted).strings("id"))
        assertEquals(listOf(template, instance), storedObjects().takeLast(2))
        // Nor does it get a second task for today
        answer("list_tasks")
        assertEquals(listOf(docs, yesterdays, standup, todays), tasks())
    }

    @Test
    fun `an unknown field comes back too`() {
        val object1 = """{"id":"1","title":"One","tag":"task:one","note":"","createdAt":0,"priority":{"level":1.5}}"""
        val rule = """{"frequency":"DAILY","interval":2}"""
        val object2 = """{"id":"2","title":"Two","tag":"task:two","createdAt":0,"lastGeneratedDate":${millis(28)},"recurrenceRule":$rule}"""
        file.writeText("[$object1,$object2]")

        val deleted = delete("1") + delete("2")
        assertEquals(listOf(object1, object2), deleted.map { it.toString() })
        restore(deleted)

        assertEquals(listOf(object1, object2), storedObjects().map { it.toString() })
    }

    @Test
    fun `restoring twice fails`() {
        store(docs, mail)
        val deleted = delete("docs")
        restore(deleted)

        assertContains(refusal("add_tasks", "restore" to deleted), "restore[0]: ")
        val mailObject = delete("mail").single()
        assertContains(refusal("add_tasks", "restore" to listOf(mailObject, mailObject)), "restore[1]: ")
    }

    @Test
    fun `what isn't a task can't be restored`() {
        store(docs, mail)
        val task = delete("docs").single()

        assertEquals("restore[1]: This isn't a valid task.", refusal("add_tasks", "restore" to listOf(task, task - "tag")))
        assertEquals(
            "restore[0]: The title is blank.", refusal("add_tasks", "restore" to listOf(task + ("title" to JsonPrimitive(""))))
        )
        assertContains(refusal("add_tasks", "restore" to listOf(task + ("tag" to JsonPrimitive("work")))), "restore[0]: The tag \"work\"")
        assertContains(refusal("add_tasks", "restore" to listOf("docs")), "restore must be a list of objects")
    }

    @Test
    fun `a task whose tag is taken can't be restored`() {
        store(docs)
        val deleted = delete("docs")
        assertEquals("task:docs", add(mapOf("title" to "Docs")).single().string("tag"))

        assertContains(refusal("add_tasks", "restore" to deleted), "restore[0]: The tag task:docs belongs to another task")
    }
}
