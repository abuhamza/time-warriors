package com.timewgui.mcp

import com.timewgui.domain.RecurrenceEngine
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.cli.realTimew
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.model.TimewarriorDateFormat
import java.io.File
import java.time.LocalDate
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.io.TempDir

/** Runs the tools on the installed `timew`, with a new database per test. Entries without a day are on 5 January 2026. */
@Tag("integration")
class TimeToolsTest {

    @TempDir
    lateinit var home: File

    private lateinit var context: ToolContext

    // The one of the system, as the days of repeating tasks are always stored in that
    private val tz = TimeZone.currentSystemDefault()

    @BeforeTest
    fun createContext() = useTimew()

    /** [before] are lines of a shell script that run before each command. */
    private fun useTimew(tz: TimeZone = this.tz, before: String = "") {
        context = testContext(home, zone = tz, timew = { lock ->
            val script = realTimew(home, File(home, "timewarrior"), tz.id)
            if (before.isNotEmpty()) File(script).run { writeText(readText().replaceFirst("\n", "\n$before\n")) }
            TimewCli(script, sharedLock = lock)
        })
    }

    private fun call(tool: String, arguments: Array<out Pair<String, Any?>>) = runBlocking {
        withTimeout(60.seconds) { testClient(context).callTool(tool, arguments.toMap()) }
    }

    private fun answer(tool: String, vararg arguments: Pair<String, Any?>): JsonObject {
        val result = call(tool, arguments)
        assertNotEquals(true, result.isError, result.text)
        return Json.parseToJsonElement(result.text).jsonObject
    }

    private fun error(tool: String, vararg arguments: Pair<String, Any?>): String {
        val result = call(tool, arguments)
        assertEquals(true, result.isError, result.text)
        assertFalse(Regex("@\\d").containsMatchIn(result.text), result.text)
        assertFalse(":adjust" in result.text, result.text)
        return result.text
    }

    /** The error of a call that must not change any entry or task. */
    private fun refusal(tool: String, vararg arguments: Pair<String, Any?>): String {
        val entries = entries()
        val tasks = tasks()
        return error(tool, *arguments).also {
            assertEquals(entries, entries(), it)
            assertEquals(tasks, tasks(), it)
        }
    }

    private fun entries(): List<Interval> = runBlocking { context.timew.exportIntervals().getOrThrow() }

    private fun entry(start: String): Interval = entries().single { it.start == at(start) }

    private fun tasks(): List<Task> = context.tasks.read().getOrThrow()

    private fun status(id: String): TaskStatus = tasks().single { it.id == id }.status

    private fun store(vararg tasks: Task) = runBlocking<Unit> { context.tasks.change { tasks.toList() }.getOrThrow() }

    private fun task(id: String, status: TaskStatus = TaskStatus.TODO, rule: RecurrenceRule? = null) =
        Task(id, "Title of $id", "task:$id", listOf("office"), status, createdAt = 0, recurrenceRule = rule)

    /** In UTC, such as "09:30" or "2026-02-01T09:30". */
    private fun at(time: String): Instant = Instant.parse((if ('T' in time) time else "2026-01-05T$time") + ":00Z")

    private fun Instant.sent() = toOutput(tz)

    private fun time(time: String) = at(time).sent()

    private fun track(start: String, end: String, vararg tags: String, note: String = "") = runBlocking<Unit> {
        val format = TimewarriorDateFormat::format
        context.timew.track(format(at(start)), format(at(end)), tags.toList()).getOrThrow()
        if (note.isNotEmpty()) context.timew.onInterval(entry(start)) { context.timew.annotate(it, note) }.getOrThrow()
    }

    private fun run(start: String, vararg tags: String) = runBlocking<Unit> {
        context.timew.start(tags.toList(), TimewarriorDateFormat.format(at(start))).getOrThrow()
    }

    private fun JsonObject.string(name: String): String? = getValue(name).takeIf { it != JsonNull }?.jsonPrimitive?.content

    private fun JsonObject.entry(name: String): JsonObject = getValue(name).jsonObject

    private fun JsonObject.tags(): List<String> = getValue("tags").jsonArray.map { it.jsonPrimitive.content }

    private fun assertEntry(start: String, end: String?, tags: List<String>, note: String?, actual: JsonObject) {
        assertEquals(setOf("start", "end", "minutes", "tags", "note", "task"), actual.keys)
        assertEquals(time(start), actual.string("start"))
        assertEquals(end?.let(::time), actual.string("end"))
        assertEquals(tags, actual.tags())
        assertEquals(note, actual.string("note"))
    }

    /** What an [error] ends with. */
    private fun entryNow(error: String) = Json.parseToJsonElement(error.substringAfter("The entry is now: ")).jsonObject

    // All

    @Test
    fun `the tools say what they do to the data`() = runBlocking {
        val hints = testClient(context).listTools().tools.associate { it.name to it.annotations }

        for (name in listOf("start_timer", "stop_timer", "add_entry")) {
            assertEquals(false to false, hints.getValue(name)?.let { it.readOnlyHint to it.destructiveHint }, name)
        }
        for (name in listOf("edit_entry", "delete_entry")) {
            assertEquals(false to true, hints.getValue(name)?.let { it.readOnlyHint to it.destructiveHint }, name)
        }
    }

    @Test
    fun `input that can't be right changes nothing`() {
        track("08:00", "09:00", "a")
        run("10:00", "b")
        store(task("docs"), task("old", TaskStatus.ARCHIVED))
        val future = (Clock.System.now() + 1.days).sent()
        val eight = "start" to time("08:00")
        val free = arrayOf("start" to time("06:00"), "end" to time("07:00"))

        assertContains(refusal("start_timer", "start" to future), "start is in the future")
        assertContains(refusal("stop_timer", "end" to future), "end is in the future")
        assertContains(refusal("add_entry", "start" to time("06:00"), "end" to future), "end is in the future")
        assertContains(refusal("edit_entry", eight, "new_start" to future), "new_start is in the future")
        assertContains(refusal("edit_entry", eight, "new_end" to future), "new_end is in the future")

        assertContains(refusal("add_entry", "start" to time("07:00"), "end" to time("07:00")), "must be after")
        assertContains(refusal("stop_timer", "end" to time("10:00")), "must be after")
        assertContains(refusal("edit_entry", eight, "new_end" to time("08:00")), "must be after")
        assertContains(refusal("edit_entry", eight, "new_start" to time("09:30")), "must be after")

        for (tool in listOf("start_timer" to emptyArray(), "add_entry" to free, "edit_entry" to arrayOf(eight))) {
            val (name, rest) = tool
            assertContains(refusal(name, *rest, "tags" to listOf("a", " ")), "empty tag")
            assertContains(refusal(name, *rest, "tags" to listOf("c", "c ")), "\"c\" twice")
            assertEquals("tags must be a list of texts, such as [\"work\", \"email\"].", refusal(name, *rest, "tags" to "c"))
        }
        for (tool in listOf("start_timer" to emptyArray(), "add_entry" to free)) {
            val (name, rest) = tool
            assertContains(refusal(name, *rest, "tags" to listOf("c"), "task_id" to "docs"), "not both")
            assertContains(refusal(name, *rest, "task_id" to "gone"), "No task has the ID gone")
            assertContains(refusal(name, *rest, "task_id" to "old"), "archived")
        }

        assertEquals("start is missing.", refusal("add_entry", "end" to time("07:00")))
        assertEquals("end is missing.", refusal("add_entry", "start" to time("07:00")))
        assertEquals("start is missing.", refusal("edit_entry", "note" to "x"))
        assertEquals("start is missing.", refusal("delete_entry"))
        assertContains(refusal("edit_entry", eight), "Nothing to change")
    }

    /** `timew` would take such a time for a tag. */
    @Test
    fun `a time that timew can't read is refused`() {
        run("10:00", "b")

        for (year in listOf("1900", "1969", "1970")) {
            val long = "$year-01-02T10:00"
            assertContains(refusal("start_timer", "start" to long), "1980")
            assertContains(refusal("stop_timer", "end" to long), "1980")
            assertContains(refusal("add_entry", "start" to long, "end" to time("07:00")), "1980")
            assertContains(refusal("edit_entry", "start" to time("10:00"), "new_start" to long), "1980")
        }
    }

    @Test
    fun `an entry that starts at no such second, or together with another one, stays`() {
        track("08:00", "09:00", "a")
        for (tool in listOf("edit_entry" to arrayOf("note" to "x"), "delete_entry" to emptyArray())) {
            val (name, rest) = tool
            val second = (at("08:00") + 1.seconds).sent()
            assertContains(refusal(name, "start" to second, *rest), "No entry starts at $second")
        }

        // Not possible with timew itself
        File(home, "timewarrior/data/2026-01.data").appendText("inc 20260105T080000Z - 20260105T083000Z # b\n")
        assertEquals(2, entries().size)
        for (tool in listOf("edit_entry" to arrayOf("note" to "x"), "delete_entry" to emptyArray())) {
            val (name, rest) = tool
            assertEquals(
                "More than one entry starts at ${time("08:00")}. Change it in TimewGUI.",
                refusal(name, "start" to time("08:00"), *rest)
            )
        }
    }

    @Test
    fun `an overlap is refused and changes nothing`() {
        track("08:00", "09:00", "a")
        track("12:00", "13:00", "b")
        run("14:00", "c")

        assertContains(refusal("add_entry", "start" to time("08:30"), "end" to time("09:30")), "can't overlap")
        assertContains(refusal("add_entry", "start" to time("15:00"), "end" to time("16:00")), "can't overlap")
        assertContains(refusal("edit_entry", "start" to time("08:00"), "new_end" to time("12:30")), "can't overlap")
        // Its first step alone would be possible
        assertContains(
            refusal("edit_entry", "start" to time("12:00"), "new_start" to time("10:00"), "new_end" to time("14:30")), "can't overlap"
        )
        assertContains(refusal("edit_entry", "start" to time("14:00"), "new_start" to time("12:30")), "can't overlap")
    }

    @Test
    fun `a tag that timew misreads is refused`() {
        track("08:00", "09:00", "a")
        run("10:00", "b")

        assertContains(refusal("start_timer", "tags" to listOf("week")), "\"#week\"")
        assertContains(refusal("add_entry", "start" to time("06:00"), "end" to time("07:00"), "tags" to listOf("week")), "\"#week\"")
        assertContains(refusal("edit_entry", "start" to time("08:00"), "tags" to listOf("week")), "\"#week\"")
    }

    @Test
    fun `times in the hour that comes twice are stored exactly`() {
        val berlin = TimeZone.of("Europe/Berlin")
        useTimew(berlin)
        val first = "2026-10-25T02:10:00+02:00"
        val second = "2026-10-25T02:10:00+01:00"
        val later = "2026-10-25T02:40:00+01:00"

        val added = answer("add_entry", "start" to first, "end" to second).entry("added")
        assertEquals(listOf(first, second, "60"), listOf("start", "end", "minutes").map { added.string(it) })
        val next = answer("add_entry", "start" to second, "end" to later).entry("added")
        assertEquals(listOf(second, later, "30"), listOf("start", "end", "minutes").map { next.string(it) })
        val edited = answer("edit_entry", "start" to second, "new_start" to "2026-10-25T02:20:00+01:00").entry("after")
        assertEquals("2026-10-25T02:20:00+01:00", edited.string("start"))
        assertEquals("2026-10-25T02:50:00+01:00", answer("start_timer", "start" to "2026-10-25T02:50:00+01:00").entry("started").string("start"))
        assertEquals("2026-10-25T02:55:00+01:00", answer("stop_timer", "end" to "2026-10-25T02:55:00+01:00").entry("stopped").string("end"))
        // Without an offset it is the first one
        assertEquals(first, answer("delete_entry", "start" to "2026-10-25T02:10").entry("deleted").string("start"))
    }

    // start_timer

    @Test
    fun `starts a timer now, with tags or without`() {
        val before = Clock.System.now() - 1.seconds
        val answer = answer("start_timer", "tags" to listOf("work", "deep work"))

        assertEquals(setOf("started", "ended"), answer.keys)
        assertEquals(JsonNull, answer["ended"])
        val running = entries().single()
        assertTrue(running.isActive && running.start in before..Clock.System.now())
        assertEquals(setOf("work", "deep work"), running.tags.toSet())
        assertEquals(running.start.sent(), answer.entry("started").string("start"))
    }

    @Test
    fun `starting names the entry that ended`() {
        track("08:00", "09:00", "a")
        run("10:00", "b")

        val answer = answer("start_timer", "start" to time("11:00"), "tags" to listOf("c"))

        assertEntry("11:00", null, listOf("c"), null, answer.entry("started"))
        assertEntry("10:00", "11:00", listOf("b"), null, answer.entry("ended"))
        assertEquals(3, entries().size)
        val untagged = answer("start_timer", "start" to time("12:00"))
        assertEntry("12:00", null, emptyList(), null, untagged.entry("started"))
        assertEntry("11:00", "12:00", listOf("c"), null, untagged.entry("ended"))
    }

    /** `timew` would drop the running entry if the new one started at the same time. */
    @Test
    fun `a timer can't start before or together with the running one`() {
        track("08:00", "09:00", "a")
        run("10:00", "b")

        for (start in listOf("08:30", "09:30", "10:00")) {
            assertContains(refusal("start_timer", "start" to time(start), "tags" to listOf("c")), "running entry starts at ${time("10:00")}")
        }
        runBlocking { context.timew.stop("20260105T110000Z").getOrThrow() }
        assertContains(refusal("start_timer", "start" to time("10:30"), "tags" to listOf("c")), "can't overlap")
    }

    /** `timew` does nothing then, but says that it started a timer. */
    @Test
    fun `a timer that already runs with these tags goes on`() {
        run("10:00", "b", "c")
        val before = entries()

        val answer = answer("start_timer", "tags" to listOf("c", "b"))

        assertEntry("10:00", null, listOf("b", "c"), null, answer.entry("started"))
        assertEquals(JsonNull, answer["ended"])
        assertEquals(before, entries())
        assertContains(refusal("start_timer", "start" to time("11:00"), "tags" to listOf("c", "b")), "edit_entry")
    }

    @Test
    fun `starting a task moves it to in progress`() {
        store(task("docs"), task("other"))

        val answer = answer("start_timer", "task_id" to "docs", "start" to time("10:00"))

        assertEntry("10:00", null, listOf("office", "task:docs"), null, answer.entry("started"))
        assertEquals("docs", answer.entry("started").entry("task").string("id"))
        assertEquals(listOf(TaskStatus.IN_PROGRESS, TaskStatus.TODO), listOf(status("docs"), status("other")))
        assertEquals(setOf("started", "ended"), answer.keys)
    }

    @Test
    fun `starting a finished task doesn't reopen it`() {
        store(task("docs", TaskStatus.DONE).copy(completedAt = 5))
        val before = tasks()

        answer("start_timer", "task_id" to "docs")

        assertEquals(before, tasks())
        assertTrue(entries().single().isActive)
    }

    @Test
    fun `a task that is finished while its timer starts isn't reopened`() {
        store(task("docs"))
        val file = File(home, "tasks.json")
        val finished = File(home, "finished.json").apply { writeText(file.readText().replace("\"id\": \"docs\",", "\"id\": \"docs\", \"status\": \"DONE\",")) }
        useTimew(before = "[ \"\$1\" = start ] && cp '${finished.path}' '${file.path}'")

        val answer = answer("start_timer", "task_id" to "docs")

        assertEquals(TaskStatus.DONE, status("docs"))
        assertFalse("task_not_updated" in answer)
    }

    @Test
    fun `a repeating task can't be started, but names its task for today`() {
        val daily = RecurrenceRule(RecurrenceFrequency.DAILY)
        store(task("standup", rule = daily), task("done", rule = daily).copy(lastGeneratedDate = RecurrenceEngine.startOfDay(LocalDate.now())))

        val message = error("start_timer", "task_id" to "standup")

        val today = tasks().single { it.recurrenceTemplateId == "standup" }
        assertContains(message, "“Title of standup” is a repeating task")
        assertContains(message, today.id)
        assertEquals(emptyList(), entries())
        assertContains(refusal("add_entry", "start" to time("08:00"), "end" to time("09:00"), "task_id" to "standup"), today.id)
        assertContains(refusal("start_timer", "task_id" to "done"), "no task for today")
        assertEntry(
            "10:00", null, listOf("office", "task:standup"), null,
            answer("start_timer", "task_id" to today.id, "start" to time("10:00")).entry("started")
        )
        assertEquals(TaskStatus.IN_PROGRESS, status(today.id))
    }

    @Test
    fun `no timer starts with a task if the tasks can't be read`() {
        File(home, "tasks.json").writeText("broken")

        assertContains(error("start_timer", "task_id" to "docs"), "Your tasks couldn't be read")

        assertEquals(emptyList(), entries())
        assertEquals("broken", File(home, "tasks.json").readText())
        assertContains(answer("start_timer", "tags" to listOf("a")).string("tasks_unavailable").orEmpty(), "couldn't be read")
    }

    @Test
    fun `the timer runs on if its task can't be updated`() {
        store(task("docs"))
        val file = File(home, "tasks.json")
        useTimew(before = "[ \"\$1\" = start ] && echo broken > '${file.path}'")

        val answer = answer("start_timer", "task_id" to "docs", "start" to time("10:00"))

        assertEntry("10:00", null, listOf("office", "task:docs"), null, answer.entry("started"))
        assertContains(answer.string("task_not_updated").orEmpty(), "Your tasks can't be changed")
        assertTrue(entries().single().isActive)
        assertEquals("broken\n", file.readText())
    }

    // stop_timer

    @Test
    fun `stops the timer now or at a time`() {
        assertEquals("No timer is running.", refusal("stop_timer"))
        track("08:00", "09:00", "a")
        run("10:00", "b")

        assertEntry("10:00", "11:30", listOf("b"), null, answer("stop_timer", "end" to time("11:30")).entry("stopped"))
        assertEquals(at("11:30"), entry("10:00").end)

        run("12:00", "c")
        val stopped = answer("stop_timer")
        assertEquals(setOf("stopped"), stopped.keys)
        assertEquals(assertNotNull(entry("12:00").end).sent(), stopped.entry("stopped").string("end"))
    }

    // add_entry

    @Test
    fun `adds an entry with tags and a note, also between others`() {
        track("08:00", "09:00", "a")
        run("10:00", "b")

        val answer = answer(
            "add_entry", "start" to time("09:00"), "end" to time("10:00"), "tags" to listOf("work", "café"), "note" to "Prüfung \"A\""
        )

        assertEquals(setOf("added"), answer.keys)
        assertEntry("09:00", "10:00", entry("09:00").tags, "Prüfung \"A\"", answer.entry("added"))
        assertEquals(setOf("work", "café"), entry("09:00").tags.toSet())
        assertEquals("Prüfung \"A\"", entry("09:00").annotation)
        assertEquals(listOf(null, null), listOf(entry("08:00").annotation, entry("10:00").annotation))
    }

    @Test
    fun `adds an entry for a task without changing its status`() {
        store(task("docs"))

        val added = answer("add_entry", "start" to time("09:00"), "end" to time("10:00"), "task_id" to "docs", "note" to " ").entry("added")

        assertEntry("09:00", "10:00", listOf("office", "task:docs"), null, added)
        assertEquals("docs", added.entry("task").string("id"))
        assertEquals(TaskStatus.TODO, status("docs"))
    }

    @Test
    fun `a note that fails leaves the entry and says so`() {
        val added = error("add_entry", "start" to time("09:00"), "end" to time("10:00"), "tags" to listOf("a"), "note" to "C:\\Users")

        assertContains(added, "backslash")
        assertEntry("09:00", "10:00", listOf("a"), null, entryNow(added))
        assertEquals(listOf("a"), entry("09:00").tags)

        val edited = error("edit_entry", "start" to time("09:00"), "new_start" to time("08:00"), "tags" to listOf("b"), "note" to "C:\\Users")

        assertContains(edited, "backslash")
        assertEntry("08:00", "10:00", listOf("b"), null, entryNow(edited))
        assertEquals(1, entries().size)
        assertFalse("The entry is now" in refusal("edit_entry", "start" to time("08:00"), "note" to "C:\\Users"))
    }

    // edit_entry

    @Test
    fun `edits only what is given`() {
        track("06:00", "07:00", "other")
        track("08:00", "09:00", "a", "b", note = "Old")
        track("12:00", "13:00", "other")
        val others = { entries().filter { it.tags == listOf("other") }.map { it.copy(id = 0) } }
        val before = others()

        val times = answer("edit_entry", "start" to time("08:00"), "new_start" to time("10:00"), "new_end" to time("11:00"))
        assertEquals(setOf("before", "after"), times.keys)
        assertEntry("08:00", "09:00", listOf("a", "b"), "Old", times.entry("before"))
        assertEntry("10:00", "11:00", listOf("a", "b"), "Old", times.entry("after"))

        assertEntry("07:00", "07:30", listOf("a", "b"), "Old", answer(
            "edit_entry", "start" to time("10:00"), "new_start" to time("07:00"), "new_end" to time("07:30")
        ).entry("after"))
        assertEntry("07:00", "07:30", listOf("c"), "Old", answer("edit_entry", "start" to time("07:00"), "tags" to listOf("c")).entry("after"))
        assertEntry("07:00", "07:30", listOf("c"), "New", answer("edit_entry", "start" to time("07:00"), "note" to "New").entry("after"))
        assertEntry("07:00", "07:30", emptyList(), "New", answer("edit_entry", "start" to time("07:00"), "tags" to emptyList<String>()).entry("after"))
        assertEntry("07:00", "07:30", emptyList(), null, answer("edit_entry", "start" to time("07:00"), "note" to "").entry("after"))
        assertEquals(before, others())
    }

    @Test
    fun `a change that is already stored sends nothing`() {
        track("08:00", "09:00", "a", "b", note = "Note")
        val log = File(home, "calls.log")
        useTimew(before = "echo \"\$1\" >> '${log.path}'")

        val answer = answer(
            "edit_entry", "start" to time("08:00"), "new_start" to time("08:00"), "new_end" to time("09:00"),
            "tags" to listOf("b", "a"), "note" to "Note"
        )

        assertEquals(answer["before"], answer["after"])
        assertEquals(setOf("export"), log.readLines().toSet())
    }

    @Test
    fun `a running entry can't get an end`() {
        run("10:00", "a")

        assertContains(refusal("edit_entry", "start" to time("10:00"), "new_end" to time("11:00"), "note" to "x"), "stop_timer")

        val after = answer("edit_entry", "start" to time("10:00"), "new_start" to time("09:00"), "tags" to listOf("b"), "note" to "x").entry("after")
        assertEntry("09:00", null, listOf("b"), "x", after)
    }

    /** Start and end move one after the other, so meanwhile the entry would lie over the other one. */
    @Test
    fun `an entry can't move past another one`() {
        track("08:00", "09:00", "a")
        track("10:00", "11:00", "b")

        for ((from, start, end) in listOf(Triple("08:00", "12:00", "13:00"), Triple("10:00", "06:00", "07:00"))) {
            val message = refusal("edit_entry", "start" to time(from), "new_start" to time(start), "new_end" to time(end), "tags" to listOf("c"))
            assertContains(message, "past another")
            assertContains(message, "add_entry")
        }
    }

    @Test
    fun `an entry that another program changed is edited as it is now, or not at all`() {
        track("08:00", "09:00", "a")
        track("10:00", "11:00", "b")
        val listed = answer("list_entries", "from" to "2026-01-04", "to" to "2026-01-06")
            .getValue("entries").jsonArray.map { it.jsonObject.string("start") }
        // Shifts the IDs, retags one entry and moves the other
        val terminal = TimewCli(realTimew(home, File(home, "timewarrior")))
        runBlocking {
            terminal.track("20260105T140000Z", "20260105T150000Z", listOf("new")).getOrThrow()
            terminal.onInterval(entry("08:00")) { terminal.replaceTags(it, listOf("theirs")) }.getOrThrow()
            terminal.onInterval(entry("10:00")) { terminal.modifyStart(it, "20260105T103000Z") }.getOrThrow()
        }

        val edited = answer("edit_entry", "start" to listed[0], "note" to "x")
        assertEntry("08:00", "09:00", listOf("theirs"), null, edited.entry("before"))
        assertEntry("08:00", "09:00", listOf("theirs"), "x", edited.entry("after"))
        assertContains(refusal("edit_entry", "start" to listed[1], "note" to "x"), "No entry starts at")
        assertContains(refusal("delete_entry", "start" to listed[1]), "No entry starts at")
    }

    // delete_entry

    @Test
    fun `a deleted entry can be added again`() {
        track("08:00", "09:00", "a", "deep work", note = "Note")
        track("10:00", "11:00", "b")
        val before = entries()

        val answer = answer("delete_entry", "start" to time("08:00"))

        assertEquals(setOf("deleted"), answer.keys)
        val deleted = answer.entry("deleted")
        assertEntry("08:00", "09:00", before.single { it.start == at("08:00") }.tags, "Note", deleted)
        assertEquals(listOf(listOf("b")), entries().map { it.tags })

        answer("add_entry", "start" to deleted.string("start"), "end" to deleted.string("end"), "tags" to deleted.tags(), "note" to deleted.string("note"))
        assertEquals(before, entries())
    }

    @Test
    fun `the running entry can be deleted`() {
        track("08:00", "09:00", "a")
        run("10:00", "b")

        assertEntry("10:00", null, listOf("b"), null, answer("delete_entry", "start" to time("10:00")).entry("deleted"))
        assertEquals(listOf(listOf("a")), entries().map { it.tags })
    }

    @Test
    fun `nothing changes before the database exists`() {
        val database = File(home, "timewarrior").apply { check(deleteRecursively()) }

        for ((tool, arguments) in listOf(
            "start_timer" to emptyArray(), "stop_timer" to emptyArray(),
            "add_entry" to arrayOf("start" to time("08:00"), "end" to time("09:00")),
            "edit_entry" to arrayOf("start" to time("08:00"), "note" to "x"), "delete_entry" to arrayOf("start" to time("08:00"))
        )) assertContains(error(tool, *arguments), "Timewarrior has no data yet")

        assertFalse(database.exists())
    }
}
