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
import java.time.ZoneOffset
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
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
    private var tz = TimeZone.currentSystemDefault()

    @BeforeTest
    fun createContext() = useTimew()

    /** [before] are lines of a shell script that run before each command. They can use `"$TIMEW" "$@"` for the command itself. */
    private fun useTimew(tz: TimeZone = this.tz, before: String = "", timeout: Duration = 30.seconds, clock: Clock = Clock.System) {
        this.tz = tz
        context = testContext(home, zone = tz, clock = clock, timew = { lock ->
            val script = realTimew(home, File(home, "timewarrior"), tz.id)
            // After the lines that choose the database
            val lines = "TIMEW='${TimewCli.resolveTimewPath()}'\n$before"
            File(script).run { writeText(readText().replaceFirst("\nexec ", "\n$lines\nexec ")) }
            TimewCli(script, timeout = timeout, sharedLock = lock)
        })
    }

    /** Excludes 12:00 to 13:00 yesterday, in UTC. Returns yesterday's date. */
    private fun excludeYesterdaysLunch(): String {
        val yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(1)
        File(home, "timewarrior/timewarrior.cfg").writeText("exclusions.${yesterday.dayOfWeek.name.lowercase()} = 12:00-13:00\n")
        useTimew(TimeZone.UTC)
        return yesterday.toString()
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

    private fun JsonObject.list(name: String): List<JsonObject> = getValue(name).jsonArray.map { it.jsonObject }

    /** The only one in the list. */
    private fun JsonObject.one(name: String): JsonObject = list(name).single()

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
    fun `the note of a deleted running entry comes back with edit_entry`() = runBlocking {
        assertContains(testClient(context).listTools().tools.single { it.name == "delete_entry" }.description.orEmpty(), "edit_entry")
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
    fun `after a time-out the change may have been made`() {
        useTimew(before = "[ \"\$1\" = track ] && \"\$TIMEW\" \"\$@\" && sleep 30", timeout = 2.seconds)

        val message = error("add_entry", "start" to time("08:00"), "end" to time("09:00"), "tags" to listOf("a"))

        assertContains(message, "timed out")
        assertContains(message, "may have been made")
        assertContains(message, "list_entries")
        assertEquals(listOf("a"), entry("08:00").tags)
    }

    @Test
    fun `times in the hour that comes twice are stored exactly`() {
        val berlin = TimeZone.of("Europe/Berlin")
        useTimew(berlin)
        val first = "2026-10-25T02:10:00+02:00"
        val second = "2026-10-25T02:10:00+01:00"
        val later = "2026-10-25T02:40:00+01:00"

        val added = answer("add_entry", "start" to first, "end" to second).one("added")
        assertEquals(listOf(first, second, "60"), listOf("start", "end", "minutes").map { added.string(it) })
        val next = answer("add_entry", "start" to second, "end" to later).one("added")
        assertEquals(listOf(second, later, "30"), listOf("start", "end", "minutes").map { next.string(it) })
        val edited = answer("edit_entry", "start" to second, "new_start" to "2026-10-25T02:20:00+01:00").one("after")
        assertEquals("2026-10-25T02:20:00+01:00", edited.string("start"))
        assertEquals("2026-10-25T02:50:00+01:00", answer("start_timer", "start" to "2026-10-25T02:50:00+01:00").one("started").string("start"))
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
        assertEquals(running.start.sent(), answer.one("started").string("start"))
    }

    @Test
    fun `starting names the entry that ended`() {
        track("08:00", "09:00", "a")
        run("10:00", "b")

        val answer = answer("start_timer", "start" to time("11:00"), "tags" to listOf("c"))

        assertEntry("11:00", null, listOf("c"), null, answer.one("started"))
        assertEntry("10:00", "11:00", listOf("b"), null, answer.entry("ended"))
        assertEquals(3, entries().size)
        val untagged = answer("start_timer", "start" to time("12:00"))
        assertEntry("12:00", null, emptyList(), null, untagged.one("started"))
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

    @Test
    fun `a timer can't start in the second in which the running one began`() {
        run("10:00", "b")
        useTimew(clock = object : Clock {
            override fun now() = at("10:00") + 700.milliseconds
        })

        assertContains(refusal("start_timer", "tags" to listOf("c")), "only just started")
    }

    /** `timew` does nothing then, but says that it started a timer. */
    @Test
    fun `a timer that already runs with these tags goes on`() {
        run("10:00", "b", "c")
        val before = entries()

        val answer = answer("start_timer", "tags" to listOf("c", "b"))

        assertEntry("10:00", null, listOf("b", "c"), null, answer.one("started"))
        assertEquals(JsonNull, answer["ended"])
        assertEquals(before, entries())
        assertContains(refusal("start_timer", "start" to time("11:00"), "tags" to listOf("c", "b")), "edit_entry")
    }

    @Test
    fun `starting a task moves it to in progress`() {
        store(task("docs"), task("other"))

        val answer = answer("start_timer", "task_id" to "docs", "start" to time("10:00"))

        assertEntry("10:00", null, listOf("office", "task:docs"), null, answer.one("started"))
        assertEquals("docs", answer.one("started").entry("task").string("id"))
        assertEquals(listOf(TaskStatus.IN_PROGRESS, TaskStatus.TODO), listOf(status("docs"), status("other")))
        assertEquals(setOf("started", "ended"), answer.keys)
    }

    @Test
    fun `starting a task plans it for today, also if it is in progress`() {
        useTimew(TimeZone.UTC, clock = object : Clock {
            override fun now() = at("12:00")
        })
        store(task("docs"), task("report", TaskStatus.IN_PROGRESS))

        answer("start_timer", "task_id" to "docs", "start" to time("10:00"))
        answer("start_timer", "task_id" to "report", "start" to time("11:00"))

        assertEquals(listOf("2026-01-05", "2026-01-05"), tasks().map { it.plannedDate.toString() })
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
        assertContains(refusal("start_timer", "task_id" to "done"), "no task for today")
        assertEntry(
            "10:00", null, listOf("office", "task:standup"), null,
            answer("start_timer", "task_id" to today.id, "start" to time("10:00")).one("started")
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

        assertEntry("10:00", null, listOf("office", "task:docs"), null, answer.one("started"))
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
        assertEntry("09:00", "10:00", entry("09:00").tags, "Prüfung \"A\"", answer.one("added"))
        assertEquals(setOf("work", "café"), entry("09:00").tags.toSet())
        assertEquals("Prüfung \"A\"", entry("09:00").annotation)
        assertEquals(listOf(null, null), listOf(entry("08:00").annotation, entry("10:00").annotation))
    }

    @Test
    fun `adds an entry for a task without changing its status`() {
        store(task("docs"))

        val added = answer("add_entry", "start" to time("09:00"), "end" to time("10:00"), "task_id" to "docs", "note" to " ").one("added")

        assertEntry("09:00", "10:00", listOf("office", "task:docs"), null, added)
        assertEquals("docs", added.entry("task").string("id"))
        assertEquals(TaskStatus.TODO, status("docs"))
    }

    @Test
    fun `an entry for a repeating task needs the task of its day`() {
        val daily = RecurrenceRule(RecurrenceFrequency.DAILY)
        val yesterday = LocalDate.now().minusDays(1)
        val template = task("standup", rule = daily)
        val past = RecurrenceEngine.generateInstance(template, yesterday)
        store(template, past, task("done", rule = daily).copy(lastGeneratedDate = RecurrenceEngine.startOfDay(LocalDate.now())))
        fun span(day: LocalDate) = arrayOf("start" to "${day}T00:00:00", "end" to "${day}T00:00:01")

        assertEquals(
            "“Title of standup” is a repeating task. Use its task for $yesterday, with the ID ${past.id}.",
            refusal("add_entry", *span(yesterday), "task_id" to "standup")
        )
        val before = yesterday.minusDays(1)
        assertEquals(
            "“Title of standup” is a repeating task. It has no task for $before. Give its tag \"task:standup\" in tags instead.",
            refusal("add_entry", *span(before), "task_id" to "standup")
        )
        val message = error("add_entry", *span(LocalDate.now()), "task_id" to "standup")
        val todays = tasks().single { it.recurrenceTemplateId == "standup" && it.id != past.id }
        assertContains(message, "Use its task for today, with the ID ${todays.id}.")
        assertEquals(
            "“Title of done” is a repeating task. It has no task for today. Give its tag \"task:done\" in tags instead.",
            refusal("add_entry", *span(LocalDate.now()), "task_id" to "done")
        )

        val added = answer("add_entry", *span(yesterday), "task_id" to past.id).one("added")
        assertEquals(past.id, added.entry("task").string("id"))
    }

    @Test
    fun `a text that can't be stored is refused before anything changes`() {
        track("08:00", "09:00", "a", note = "Old")
        val eight = "start" to time("08:00")
        val move = arrayOf(eight, "new_start" to time("07:00"), "new_end" to time("07:30"))
        val free = arrayOf("start" to time("10:00"), "end" to time("11:00"), "tags" to listOf("b"))

        assertContains(refusal("edit_entry", *move, "tags" to listOf("b", "week"), "note" to "New"), "\"#week\"")
        assertContains(refusal("edit_entry", *move, "tags" to listOf("b"), "note" to "week"), "\"#week\"")
        assertContains(refusal("edit_entry", *move, "note" to "C:\\Users"), "backslash")
        assertContains(refusal("edit_entry", eight, "note" to "C:\\Users"), "backslash")
        assertContains(refusal("add_entry", *free, "note" to "week"), "\"#week\"")
        assertContains(refusal("add_entry", *free, "note" to "C:\\Users"), "backslash")
    }

    /** Another program may have stored them. */
    @Test
    fun `old texts that couldn't be stored again don't keep the entry from other changes`() {
        track("06:00", "07:00", "a")
        val data = File(home, "timewarrior/data")
        File(data, "2026-01.data").appendText(
            "inc 20260105T080000Z - 20260105T090000Z # week # \"today\"\ninc 20260105T100000Z - 20260105T110000Z # b # \"today\"\n"
        )
        File(data, "tags.data").writeText("""{"a":{"count":1},"b":{"count":1},"week":{"count":1}}""")

        val noted = answer("edit_entry", "start" to time("08:00"), "note" to "New", "new_end" to time("09:30")).one("after")
        val tagged = answer("edit_entry", "start" to time("10:00"), "tags" to listOf("c")).one("after")

        assertEntry("08:00", "09:30", listOf("week"), "New", noted)
        assertEntry("10:00", "11:00", listOf("c"), "today", tagged)
    }

    @Test
    fun `a note that fails leaves the entry and says so`() {
        useTimew(before = "[ \"\$1\" = annotate ] && echo 'The disk is full' && exit 1")

        val added = error("add_entry", "start" to time("09:00"), "end" to time("10:00"), "tags" to listOf("a"), "note" to "Note")

        assertContains(added, "The disk is full")
        assertEntry("09:00", "10:00", listOf("a"), null, entryNow(added))
        assertEquals(listOf("a"), entry("09:00").tags)

        val edited = error("edit_entry", "start" to time("09:00"), "new_start" to time("08:00"), "tags" to listOf("b"), "note" to "Note")

        assertContains(edited, "The disk is full")
        assertEntry("08:00", "10:00", listOf("b"), null, entryNow(edited))
        assertEquals(1, entries().size)
        assertFalse("The entry is now" in refusal("edit_entry", "start" to time("08:00"), "note" to "Note"))
    }

    /** Rounded down on its own, an entry would have a minute less wherever 21 is expected. */
    @Test
    fun `answers have the minutes of the day at that moment`() {
        useTimew(TimeZone.UTC)
        val nine = "start" to time("09:00")
        val ten = "start" to time("10:00")
        fun JsonObject.minutes() = string("minutes")

        assertEquals("20", answer("add_entry", nine, "end" to "2026-01-05T09:20:20").one("added").minutes())
        answer("start_timer", ten, "tags" to listOf("a"))
        assertEquals("21", answer("stop_timer", "end" to "2026-01-05T10:20:40").entry("stopped").minutes())
        assertEquals("21", answer("add_entry", "start" to time("11:00"), "end" to "2026-01-05T11:20:50").one("added").minutes())
        answer("delete_entry", "start" to time("11:00"))

        // 20:20 and 20:40 before, 20:20 and 20:20 after
        val shorter = answer("edit_entry", ten, "new_end" to "2026-01-05T10:20:20")
        assertEquals("21" to "20", shorter.entry("before").minutes() to shorter.one("after").minutes())
        // 20:50 and 20:20 after
        val longer = answer("edit_entry", nine, "new_end" to "2026-01-05T09:20:50")
        assertEquals("20" to "21", longer.entry("before").minutes() to longer.one("after").minutes())
        // Without the other one it would have 20
        assertEquals("21", answer("delete_entry", nine).entry("deleted").minutes())

        run("12:00", "b")
        val next = answer("start_timer", "start" to "2026-01-05T12:20:50", "tags" to listOf("c"))
        assertEquals("21", next.entry("ended").minutes())
    }

    // Times that the settings of timew exclude

    @Test
    fun `an entry over an excluded time is added as several, all with the note`() {
        val day = excludeYesterdaysLunch()

        val added = answer(
            "add_entry", "start" to time("${day}T09:00"), "end" to time("${day}T16:00"), "tags" to listOf("a"), "note" to "Note"
        ).list("added")

        assertEquals(2, added.size)
        assertEntry("${day}T09:00", "${day}T12:00", listOf("a"), "Note", added[0])
        assertEntry("${day}T13:00", "${day}T16:00", listOf("a"), "Note", added[1])
        assertEquals(listOf("Note", "Note"), entries().map { it.annotation })
    }

    @Test
    fun `all entries of a timer over an excluded time are shown`() {
        val day = excludeYesterdaysLunch()

        val started = answer("start_timer", "start" to time("${day}T09:00"), "tags" to listOf("a")).list("started")

        assertEquals(2, started.size)
        assertEntry("${day}T09:00", "${day}T12:00", listOf("a"), null, started[0])
        assertEntry("${day}T13:00", null, listOf("a"), null, started[1])
        val next = answer("start_timer", "start" to time("${day}T16:00"), "tags" to listOf("b"))
        assertEntry("${day}T13:00", "${day}T16:00", listOf("a"), null, next.entry("ended"))
        assertEntry("${day}T16:00", null, listOf("b"), null, next.one("started"))
        assertEntry("${day}T16:00", "${day}T17:00", listOf("b"), null, answer("stop_timer", "end" to time("${day}T17:00")).entry("stopped"))
        assertEquals(3, entries().size)
    }

    @Test
    fun `a running entry that begins before an excluded time gets its tags and note in all parts`() {
        val day = excludeYesterdaysLunch()
        run("${day}T14:00", "a")

        val after = answer(
            "edit_entry", "start" to time("${day}T14:00"), "new_start" to time("${day}T09:00"), "tags" to listOf("b"), "note" to "Note"
        ).list("after")

        assertEquals(2, after.size)
        assertEntry("${day}T09:00", "${day}T12:00", listOf("b"), "Note", after[0])
        assertEntry("${day}T13:00", null, listOf("b"), "Note", after[1])
    }

    /** `timew` would no longer find the running timer then. */
    @Test
    fun `an entry in the excluded time of a running timer doesn't break the timer`() {
        val day = excludeYesterdaysLunch()
        run("${day}T09:00", "a")
        val before = entries().map { it.copy(id = 0) }

        val added = answer("add_entry", "start" to time("${day}T12:15"), "end" to time("${day}T12:45"), "tags" to listOf("b"))

        assertEntry("${day}T12:15", "${day}T12:45", listOf("b"), null, added.one("added"))
        assertEquals(before, entries().map { it.copy(id = 0) }.filter { it.tags == listOf("a") })
        assertEntry("${day}T13:00", "${day}T14:00", listOf("a"), null, answer("stop_timer", "end" to time("${day}T14:00")).entry("stopped"))
    }

    @Test
    fun `an entry on a holiday doesn't break the running timer`() {
        val today = LocalDate.now(ZoneOffset.UTC)
        val holiday = today.minusDays(1)
        File(home, "timewarrior/timewarrior.cfg")
            .writeText("define holidays:\n  de:\n    ${holiday.toString().replace('-', '_')} = Holiday\n")
        useTimew(TimeZone.UTC)
        run("${today.minusDays(2)}T09:00", "a")

        answer("add_entry", "start" to time("${holiday}T12:15"), "end" to time("${holiday}T12:45"), "tags" to listOf("b"))

        assertTrue(entries().single { it.id == 1 }.isActive)
        answer("stop_timer")
    }

    @Test
    fun `adding an entry leaves the running one alone without excluded times`() {
        // The same tags or the same note alone don't make them parts of one entry
        track("06:00", "07:00", "b", note = "Other")
        track("07:00", "08:00", "a")
        run("10:00", "b")
        val log = File(home, "calls.log")
        useTimew(before = "echo \"\$1\" >> '${log.path}'")

        answer("add_entry", "start" to time("08:30"), "end" to time("09:00"), "tags" to listOf("c"))

        val calls = log.readLines()
        assertContains(calls, "track")
        assertEquals(emptySet(), calls.toSet() - setOf("export", "tag", "track"))
    }

    /** Another program may have stored it. */
    @Test
    fun `an old note of the running entry doesn't keep others from being added`() {
        track("06:00", "07:00", "a")
        val data = File(home, "timewarrior/data")
        File(data, "2026-01.data").appendText("inc 20260105T100000Z # b # \"today\"\n")
        File(data, "tags.data").writeText("""{"a":{"count":1},"b":{"count":1}}""")

        val added = answer("add_entry", "start" to time("08:00"), "end" to time("09:00"), "tags" to listOf("c")).one("added")

        assertEntry("08:00", "09:00", listOf("c"), null, added)
        assertEquals("today", entry("10:00").annotation)
        assertTrue(entry("10:00").isActive)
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
        assertEntry("10:00", "11:00", listOf("a", "b"), "Old", times.one("after"))

        assertEntry("07:00", "07:30", listOf("a", "b"), "Old", answer(
            "edit_entry", "start" to time("10:00"), "new_start" to time("07:00"), "new_end" to time("07:30")
        ).one("after"))
        assertEntry("07:00", "07:30", listOf("c"), "Old", answer("edit_entry", "start" to time("07:00"), "tags" to listOf("c")).one("after"))
        assertEntry("07:00", "07:30", listOf("c"), "New", answer("edit_entry", "start" to time("07:00"), "note" to "New").one("after"))
        assertEntry("07:00", "07:30", emptyList(), "New", answer("edit_entry", "start" to time("07:00"), "tags" to emptyList<String>()).one("after"))
        assertEntry("07:00", "07:30", emptyList(), null, answer("edit_entry", "start" to time("07:00"), "note" to "").one("after"))
        assertEquals(before, others())
    }

    @Test
    fun `later entries with the same tags and note are not part of the edited one`() {
        track("08:00", "09:00", "a")
        track("10:00", "11:00", "a")

        assertEntry("08:00", "08:30", listOf("a"), null, answer("edit_entry", "start" to time("08:00"), "new_end" to time("08:30")).one("after"))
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

        assertEquals(answer.entry("before"), answer.one("after"))
        assertEquals(setOf("export"), log.readLines().toSet())
    }

    @Test
    fun `a running entry can't get an end`() {
        run("10:00", "a")

        assertContains(refusal("edit_entry", "start" to time("10:00"), "new_end" to time("11:00"), "note" to "x"), "stop_timer")

        val after = answer("edit_entry", "start" to time("10:00"), "new_start" to time("09:00"), "tags" to listOf("b"), "note" to "x").one("after")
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
        assertEntry("08:00", "09:00", listOf("theirs"), "x", edited.one("after"))
        assertContains(refusal("edit_entry", "start" to listed[1], "note" to "x"), "No entry starts at")
        assertContains(refusal("delete_entry", "start" to listed[1]), "No entry starts at")
    }

    // Changes from a terminal, which the lock doesn't stop

    /** Has a terminal run these [commands], each the arguments of `timew`, before the tool's own [command]. */
    private fun terminalBefore(command: String, vararg commands: String) = useTimew(
        before = "if [ \"\$1\" = $command ]; then\n" + commands.joinToString("") { "\"\$TIMEW\" $it > /dev/null || exit 9\n" } + "fi"
    )

    @Test
    fun `adding an entry never touches one that a terminal changed meanwhile`() {
        run("10:00", "a")
        runBlocking { context.timew.onInterval(entry("10:00")) { context.timew.annotate(it, "Own") }.getOrThrow() }
        terminalBefore("track", "stop 20260105T110000Z")

        val answer = answer(
            "add_entry", "start" to time("08:00"), "end" to time("09:00"), "tags" to listOf("a"), "note" to "New"
        )

        assertEntry("08:00", "09:00", listOf("a"), "New", answer.one("added"))
        assertEquals(listOf("New", "Own"), entries().map { it.annotation })
        assertEquals(at("11:00"), entry("10:00").end)
    }

    @Test
    fun `adding an entry never touches a running one that is shown as several meanwhile`() {
        val day = excludeYesterdaysLunch()
        val config = File(home, "timewarrior/timewarrior.cfg")
        val excluded = File(home, "excluded.cfg").also { config.copyTo(it) }
        config.writeText("")
        run("${day}T09:00", "a")
        useTimew(before = "[ \"\$1\" = track ] && cp '${excluded.path}' '${config.path}'")

        val answer = answer(
            "add_entry", "start" to time("${day}T07:00"), "end" to time("${day}T08:00"), "tags" to listOf("a"), "note" to "New"
        )

        assertEntry("${day}T07:00", "${day}T08:00", listOf("a"), "New", answer.one("added"))
        assertEquals(listOf("New", null, null), entries().map { it.annotation })
    }

    /** An older entry can't be taken for a new one in the break, as there can't be both. */
    @Test
    fun `an entry over a break is refused if another one is in the break`() {
        val day = excludeYesterdaysLunch()
        track("${day}T12:15", "${day}T12:45", "a")

        assertContains(refusal("add_entry", "start" to time("${day}T09:00"), "end" to time("${day}T16:00"), "tags" to listOf("a"), "note" to "New"), "can't overlap")
    }

    @Test
    fun `entries that a terminal adds in the break of a new one are not taken for it`() {
        val day = excludeYesterdaysLunch()
        val date = day.replace("-", "")
        // Right after it, as timew refuses the new entry otherwise
        useTimew(
            before = "if [ \"\$1\" = track ]; then\n\"\$TIMEW\" \"\$@\" || exit 9\n" +
                "\"\$TIMEW\" track ${date}T121000Z - ${date}T122000Z other\n" +
                "\"\$TIMEW\" track ${date}T123000Z - ${date}T124000Z a\n\"\$TIMEW\" annotate @2 Own\nexit\nfi"
        )

        val added = answer(
            "add_entry", "start" to time("${day}T09:00"), "end" to time("${day}T16:00"), "tags" to listOf("a"), "note" to "New"
        ).list("added")

        assertEquals(listOf("${day}T09:00", "${day}T13:00").map(::time), added.map { it.string("start") })
        assertEquals(
            listOf("09:00" to "New", "12:10" to null, "12:30" to "Own", "13:00" to "New").map { (start, note) -> at("${day}T$start") to note },
            entries().map { it.start to it.annotation }
        )
    }

    @Test
    fun `answers leave out what a terminal added meanwhile`() {
        terminalBefore("start", "track 20260105T060000Z - 20260105T063000Z a")
        assertEntry("10:00", null, listOf("a"), null, answer("start_timer", "start" to time("10:00"), "tags" to listOf("a")).one("started"))
        terminalBefore("start", "track 20260105T063000Z - 20260105T070000Z b")
        val next = answer("start_timer", "tags" to listOf("b"))
        assertEquals(null, next.one("started").string("end"))
        assertEquals(time("10:00"), next.entry("ended").string("start"))

        val running = next.one("started").string("start")
        terminalBefore("stop", "track 20260105T070000Z - 20260105T073000Z b")
        // timew refuses to stop a timer in the second in which it started
        Thread.sleep(1100)
        assertEquals(running, answer("stop_timer").entry("stopped").string("start"))

        terminalBefore("modify", "track 20260105T073000Z - 20260105T080000Z a")
        val after = answer("edit_entry", "start" to time("10:00"), "new_start" to time("09:00")).one("after")
        assertEquals(time("09:00"), after.string("start"))
        assertEquals(6, entries().size)
    }

    @Test
    fun `a running entry moved to before a break shows its last part, although that looks as before`() {
        val day = excludeYesterdaysLunch()
        run("${day}T13:00", "a")

        val after = answer("edit_entry", "start" to time("${day}T13:00"), "new_start" to time("${day}T09:00")).list("after")

        assertEquals(listOf("${day}T09:00", "${day}T13:00").map(::time), after.map { it.string("start") })
    }

    /** `timew` accepts a new entry that ends where one without length is. */
    @Test
    fun `an entry without length at the end of a new one is not taken for it`() {
        track("09:00", "09:00", "a")

        val added = answer("add_entry", "start" to time("08:00"), "end" to time("09:00"), "tags" to listOf("a"), "note" to "New")

        assertEntry("08:00", "09:00", listOf("a"), "New", added.one("added"))
        assertEquals(listOf("New", null), entries().map { it.annotation })
    }

    @Test
    fun `control characters in tags and notes become spaces, as timew stores them`() {
        val controls = ('\u0001'..'\u001F').joinToString("") { "x$it" } + "x"
        val stored = List(32) { "x" }.joinToString(" ")
        val tags = listOf(controls, "a\u007Fb")

        val added = answer("add_entry", "start" to time("08:00"), "end" to time("09:00"), "tags" to tags, "note" to controls).one("added")

        assertEquals(setOf(stored, "a\u007Fb"), added.tags().toSet())
        assertEquals(stored, added.string("note"))
        assertEquals(setOf(stored, "a\u007Fb"), answer("start_timer", "tags" to tags).one("started").tags().toSet())
    }

    @Test
    fun `a text with the character that no command can have is refused`() {
        track("08:00", "09:00", "a")
        val eight = "start" to time("08:00")
        val free = arrayOf("start" to time("10:00"), "end" to time("11:00"))

        assertContains(refusal("start_timer", "tags" to listOf("a\u0000b")), "U+0000")
        assertContains(refusal("add_entry", *free, "note" to "a\u0000b"), "U+0000")
        assertContains(refusal("edit_entry", eight, "new_end" to time("08:30"), "note" to "a\u0000b"), "U+0000")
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
        )) assertContains(error(tool, *arguments), "Timewarrior has no data in $database")

        assertFalse(database.exists())
    }
}
