package com.timewgui.mcp

import com.timewgui.domain.RecurrenceEngine
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.PeriodKind
import com.timewgui.domain.model.RecurrenceEndType
import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.ReportPeriod
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.model.buildReport
import com.timewgui.domain.model.overtimeBalance
import com.timewgui.domain.settings.SettingKeys
import com.timewgui.domain.settings.StoredSettings
import com.timewgui.ui.screens.DashboardRow
import com.timewgui.ui.screens.dayRows
import com.timewgui.viewmodel.StubTimewCli
import java.io.File
import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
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
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.io.TempDir

/** It is Monday 28 December 2026, 15:00. */
class LookToolsTest {

    @TempDir
    lateinit var home: File

    // The one of the system, as the days of repeating tasks are always stored in that
    private val tz = TimeZone.currentSystemDefault()
    private val today = LocalDate(2026, 12, 28)
    private val now = at(28, 15)
    private val clock = object : Clock {
        override fun now() = this@LookToolsTest.now
    }

    private val monday = listOf(
        entry(at(28, 9), at(28, 10), "work"),
        entry(at(28, 10, 3), at(28, 11), "work"),
        entry(at(28, 11, 20), at(28, 12), "mail"),
        entry(at(28, 14), null, "work", "task:docs", note = "Chapter 2"),
    )
    private val lastWeek = listOf(
        entry(at(22, 9), at(22, 17, 30), "work"),
        entry(at(23, 9), at(23, 12), "work"),
        entry(at(23, 12, 30), at(23, 14), "mail"),
    )
    private val docs = Task("docs-id", "Docs", "task:docs", status = TaskStatus.IN_PROGRESS, createdAt = millis(21))
    private val standup = Task(
        "standup-id", "Standup", "task:standup", createdAt = millis(20), recurrenceRule = RecurrenceRule(RecurrenceFrequency.DAILY)
    )

    private fun at(day: Int, hour: Int, minute: Int = 0): Instant = LocalDateTime(2026, 12, day, hour, minute).toInstant(tz)

    private fun millis(day: Int) = RecurrenceEngine.startOfDay(LocalDate(2026, 12, day).toJavaLocalDate())

    /** Each with an ID that no figure in these tests has. */
    private fun entry(start: Instant, end: Instant?, vararg tags: String, note: String? = null) =
        Interval(987654, start, end, tags.toList(), note)

    private fun preferences(overtimeSince: String? = null) = testPreferences().apply {
        if (overtimeSince != null) {
            putBoolean(SettingKeys.OVERTIME_ENABLED, true)
            put(SettingKeys.OVERTIME_START_DATE, overtimeSince)
        }
    }

    private fun context(
        entries: List<Interval> = lastWeek + monday,
        tasks: List<Task> = emptyList(),
        preferences: Preferences = preferences(),
    ): ToolContext {
        val context = testContext(home, { StubTimewCli(Result.success(entries)) }, StoredSettings { preferences }, clock, tz)
        if (tasks.isNotEmpty()) runBlocking { context.tasks.change { tasks }.getOrThrow() }
        return context
    }

    private fun ToolContext.call(tool: String, vararg arguments: Pair<String, Any?>) = runBlocking {
        withTimeout(30.seconds) { testClient(this@call).callTool(tool, arguments.toMap()) }
    }

    private fun ToolContext.answer(tool: String, vararg arguments: Pair<String, Any?>): JsonObject {
        val result = call(tool, *arguments)
        assertNotEquals(true, result.isError, result.text)
        return Json.parseToJsonElement(result.text).jsonObject
    }

    private fun ToolContext.error(tool: String, vararg arguments: Pair<String, Any?>): String {
        val result = call(tool, *arguments)
        assertEquals(true, result.isError, result.text)
        return result.text
    }

    private fun json(text: String) = Json.parseToJsonElement(text)

    private fun JsonObject.list(name: String): List<JsonObject> = getValue(name).jsonArray.map { it.jsonObject }

    private fun JsonObject.number(name: String): Int = getValue(name).jsonPrimitive.int

    private fun JsonObject.string(name: String): String? = getValue(name).takeIf { it != JsonNull }?.jsonPrimitive?.content

    private fun JsonObject.only(vararg names: String) = JsonObject(names.associateWith { getValue(it) })

    private val range = arrayOf("from" to "2026-12-21", "to" to "2026-12-28")
    private val allTools = listOf(
        "get_status" to emptyArray(), "list_entries" to range, "analyze_time" to range, "list_tasks" to emptyArray()
    )

    // get_status

    @Test
    fun `the status shows what is running, today and the tags in use`() {
        val old = entry(at(28, 9) - (100 * 24 * 60).minutes, at(28, 17) - (100 * 24 * 60).minutes, "old")
        val preferences = preferences().apply { put(SettingKeys.DEFAULT_CONTEXT_TAGS, """["office","a, b"]""") }

        val status = context(listOf(old) + lastWeek + monday, listOf(docs), preferences).answer("get_status")

        assertEquals(now.toOutput(tz), status.string("now"))
        assertEquals(tz.id, status.string("time_zone"))
        assertEquals(File(home, "timewarrior").path, status.string("database"))
        assertEquals(
            json(
                """{"start": "${at(28, 14).toOutput(tz)}", "end": null, "minutes": 60, "tags": ["work", "task:docs"],
                    "note": "Chapter 2", "task": {"id": "docs-id", "title": "Docs"}}"""
            ),
            status["running"]
        )
        assertEquals(json("""{"worked_minutes": 217, "target_minutes": 480, "day_off": null}"""), status["today"])
        assertEquals(json("""["work", "mail", "task:docs"]"""), status["tags"])
        assertEquals(json("""["office", "a, b"]"""), status["default_context_tags"])
        assertFalse("absences_last_synced" in status)
        assertFalse("tasks_unavailable" in status)
    }

    @Test
    fun `without a running timer and on a day off the status says so`() {
        val preferences = preferences(overtimeSince = "2026-12-22").apply {
            put(SettingKeys.EXCLUDED_DATE_RANGES, """[{"start":"2026-12-28","end":"2026-12-31","label":"Vacation"}]""")
        }

        val status = context(lastWeek, preferences = preferences).answer("get_status")

        assertEquals(JsonNull, status["running"])
        assertEquals(json("""{"worked_minutes": 0, "target_minutes": 0, "day_off": "Vacation"}"""), status["today"])
    }

    @Test
    fun `a day off without a reason has a name`() {
        fun dayOff(source: String) = context(
            preferences = preferences(overtimeSince = "2026-12-22").apply {
                put(SettingKeys.EXCLUDED_DATE_RANGES, """[{"start":"2026-12-28","end":"2026-12-28","source":"$source"}]""")
            }
        ).answer("get_status")["today"]!!.jsonObject.string("day_off")

        assertEquals("Day off", dayOff("MANUAL"))
        assertEquals("Absence", dayOff("ABSENCE_IO"))
    }

    @Test
    fun `a day that isn't compared has no target`() {
        val status = context(preferences = preferences(overtimeSince = "2026-12-29")).answer("get_status")

        assertEquals(json("""{"worked_minutes": 217, "target_minutes": null, "day_off": null}"""), status["today"])
    }

    @Test
    fun `without overtime there is a reason instead of a balance`() {
        assertEquals(
            json("""{"unavailable": "Overtime tracking is off in Settings."}"""), context().answer("get_status")["balance"]
        )
        val withoutStart = preferences().apply { putBoolean(SettingKeys.OVERTIME_ENABLED, true) }
        assertEquals(
            json("""{"unavailable": "No start date is set for the balance."}"""),
            context(preferences = withoutStart).answer("get_status")["balance"]
        )
    }

    @Test
    fun `the last sync of absences is a local time, and only there if absence_io is on`() {
        val preferences = preferences().apply { putBoolean(SettingKeys.ABSENCE_IO_ENABLED, true) }
        assertEquals(JsonNull, context(preferences = preferences).answer("get_status")["absences_last_synced"])

        preferences.put(SettingKeys.ABSENCE_IO_LAST_SYNC, "2026-12-26 14:05")

        val status = context(preferences = preferences).answer("get_status")
        assertEquals(at(26, 14, 5).toOutput(tz), status.string("absences_last_synced"))
    }

    @Test
    fun `figures equal those of the app`() {
        val preferences = preferences(overtimeSince = "2026-12-22")
        val context = context(preferences = preferences)
        val entries = lastWeek + monday
        val rules = StoredSettings { preferences }.targetRules()
        val report = buildReport(
            entries, ReportPeriod.containing(PeriodKind.WEEK, LocalDate(2026, 12, 21)), rules, today, now, tz
        )
        val balance = overtimeBalance(entries, LocalDate(2026, 12, 22), rules, now, tz)

        val analysis = context.answer("analyze_time", "from" to "2026-12-21", "to" to "2026-12-27")
        val shown = context.answer("get_status").getValue("balance").jsonObject

        assertEquals(report.total.difference?.inWholeMinutes?.toInt(), analysis.number("difference_minutes"))
        assertEquals(report.worked.inWholeMinutes.toInt(), analysis.number("worked_minutes"))
        assertEquals(report.total.target.inWholeMinutes.toInt(), analysis.number("target_minutes"))
        assertEquals(balance.net.inWholeMinutes.toInt(), shown.number("minutes"))
        // 30 minutes more on Tuesday, 3.5 hours less on Wednesday, nothing on Thursday and Friday; Monday isn't over
        assertEquals(30 - 210 - 480 - 480, shown.number("minutes"))
        assertEquals("2026-12-22", shown.string("since"))
        assertEquals(json("""["2026-12-24", "2026-12-25"]"""), shown["workdays_without_time"])
    }

    // list_entries

    @Test
    fun `entries come oldest first and only from the range`() {
        val entries = context().answer("list_entries", "from" to "2026-12-23", "to" to "2026-12-27")

        assertEquals(JsonNull, entries["continue_from"])
        assertEquals(
            json(
                """[{"start": "${at(23, 9).toOutput(tz)}", "end": "${at(23, 12).toOutput(tz)}", "minutes": 180,
                     "tags": ["work"], "note": null, "task": null},
                    {"start": "${at(23, 12, 30).toOutput(tz)}", "end": "${at(23, 14).toOutput(tz)}", "minutes": 90,
                     "tags": ["mail"], "note": null, "task": null}]"""
            ),
            entries["entries"]
        )
    }

    @Test
    fun `an entry over midnight is whole on both days, but not on a day that it only ends at`() {
        val context = context(listOf(entry(at(22, 22), at(23, 2)), entry(at(23, 20), at(24, 0))))
        fun starts(day: String) = context.answer("list_entries", "from" to day, "to" to day).list("entries").map { it.string("start") }

        assertEquals(listOf<String?>(at(22, 22).toOutput(tz)), starts("2026-12-22"))
        assertEquals(listOf<String?>(at(22, 22).toOutput(tz), at(23, 20).toOutput(tz)), starts("2026-12-23"))
        assertEquals(emptyList(), starts("2026-12-24"))
        val whole = context.answer("list_entries", "from" to "2026-12-23", "to" to "2026-12-23").list("entries").first()
        assertEquals(240, whole.number("minutes"))
    }

    /** Three entries of 20:40 minutes, of which only two get a minute more. */
    @Test
    fun `the minutes of the entries of a day add up to its time`() {
        val entries = List(3) { entry(at(28, 9 + it), at(28, 9 + it, 20) + 40.seconds, if (it == 1) "mail" else "work") }
        val day = arrayOf("from" to "2026-12-28", "to" to "2026-12-28")
        // The app sorts them by their start, too
        val context = context(entries.reversed())
        fun minutes(vararg tags: String) =
            context.answer("list_entries", *day, "tags" to tags.toList()).list("entries").map { it.number("minutes") }

        assertEquals(listOf(21, 21, 20), minutes())
        assertEquals(62, context.answer("analyze_time", *day).number("worked_minutes"))
        assertEquals(listOf(21, 20), minutes("work"))
        assertEquals(listOf(21), minutes("mail"))
    }

    @Test
    fun `an entry over midnight has the minutes of its two rows in the app`() {
        val overnight = entry(at(22, 23) + 20.seconds, at(23, 1, 1) + 40.seconds)
        val entries = listOf(entry(at(22, 9), at(22, 9, 30) + 20.seconds), overnight, entry(at(23, 9), at(23, 10) + 30.seconds))
        val rows = listOf(22, 23).flatMap { dayRows(entries, LocalDate(2026, 12, it), tz, now) }.filterIsInstance<DashboardRow.Entry>()
        val expected = rows.filter { it.interval == overnight }.map { it.worked.inWholeMinutes.toInt() }

        // Rounded down on its own it would have 121. Only the second day is asked for, but the first one counts as well.
        val listed = context(entries).answer("list_entries", "from" to "2026-12-23", "to" to "2026-12-23").list("entries").first()

        assertEquals(listOf(60, 62), expected)
        assertEquals(122, listed.number("minutes"))
    }

    @Test
    fun `the running entry has its share of the day's minutes`() {
        val entries = listOf(entry(at(28, 9), at(28, 9, 20) + 20.seconds), entry(at(28, 14, 39) + 20.seconds, null))

        assertEquals(21, context(entries).answer("get_status").getValue("running").jsonObject.number("minutes"))
    }

    @Test
    fun `only entries with all given tags are listed, also with a tag that timew reads as a date`() {
        val context = context(
            listOf(
                entry(at(28, 8), at(28, 9), "week", "work"), entry(at(28, 9), at(28, 10), "work"), entry(at(28, 10), at(28, 11), "week")
            )
        )
        fun starts(vararg tags: String) =
            context.answer("list_entries", *range, "tags" to tags.toList()).list("entries").map { it.string("start") }

        assertEquals(listOf<String?>(at(28, 8).toOutput(tz), at(28, 10).toOutput(tz)), starts("week"))
        assertEquals(listOf<String?>(at(28, 8).toOutput(tz)), starts("week", "work"))
        assertEquals(3, starts().size)
        assertEquals(emptyList(), starts("Week"))
    }

    @Test
    fun `entries over 500 continue on a full day`() {
        // The first belongs to the 21st, although it started before
        val overnight = entry(at(20, 23), at(21, 1), "first")
        fun many(day: Int, count: Int) = List(count) { entry(at(day, 2) + it.minutes, at(day, 2) + (it + 1).minutes, "d$day") }
        val context = context(listOf(overnight) + many(21, 299) + many(22, 200) + many(24, 1) + many(25, 600) + many(26, 1))
        fun page(from: String) = context.answer("list_entries", "from" to from, "to" to "2026-12-28").let { page ->
            page.list("entries").groupingBy { it.getValue("tags").jsonArray.single().jsonPrimitive.content }.eachCount() to
                page.string("continue_from")
        }

        assertEquals(mapOf("first" to 1, "d21" to 299, "d22" to 200) to "2026-12-24", page("2026-12-21"))
        assertEquals(mapOf("d24" to 1) to "2026-12-25", page("2026-12-24"))
        // A single day is never cut
        assertEquals(mapOf("d25" to 600) to "2026-12-26", page("2026-12-25"))
        assertEquals(mapOf("d26" to 1) to null, page("2026-12-26"))
    }

    @Test
    fun `a repeating task's entry belongs to the task of its day`() {
        val first = RecurrenceEngine.generateInstance(standup, LocalDate(2026, 12, 22).toJavaLocalDate())
        val second = RecurrenceEngine.generateInstance(standup, LocalDate(2026, 12, 23).toJavaLocalDate())
        val context = context(
            listOf(entry(at(22, 9), at(22, 10), "task:standup"), entry(at(23, 9), at(23, 10), "task:standup")),
            listOf(standup, first.copy(status = TaskStatus.IN_PROGRESS), second.copy(status = TaskStatus.DONE))
        )

        val tasks = context.answer("list_entries", *range).list("entries").map { it.getValue("task").jsonObject.string("id") }

        assertEquals(listOf<String?>(first.id, second.id), tasks)
    }

    @Test
    fun `every tool names the running task that the app shows`() {
        val older = RecurrenceEngine.generateInstance(standup, LocalDate(2026, 12, 27).toJavaLocalDate())
            .copy(status = TaskStatus.IN_PROGRESS, plannedDate = today) // As starting it today does
        val todays = RecurrenceEngine.generateInstance(standup, today.toJavaLocalDate())
        val context = context(listOf(entry(at(28, 14), null, "task:standup")), listOf(standup, older, todays))

        val status = context.answer("get_status").getValue("running").jsonObject
        val listed = context.answer("list_entries", *range).list("entries").single()
        val tasks = context.answer("list_tasks").list("tasks")

        assertEquals(older.id, status.getValue("task").jsonObject.string("id"))
        assertEquals(older.id, listed.getValue("task").jsonObject.string("id"))
        assertEquals(listOf<String?>(older.id), tasks.filter { it.string("running") == "true" }.map { it.string("id") })
        // The time still counts for the task of its day
        assertEquals(listOf(0, 60), listOf(older, todays).map { task -> tasks.single { it.string("id") == task.id }.number("tracked_minutes") })
    }

    // analyze_time

    @Test
    fun `a day is analyzed with its switches and gaps`() {
        val analysis = context().answer("analyze_time", "from" to "2026-12-27", "to" to "2026-12-28")

        assertEquals(
            json(
                """[{"date": "2026-12-27", "worked_minutes": 0, "switches": 0, "longest_block_minutes": 0, "untracked_minutes": 0},
                    {"date": "2026-12-28", "worked_minutes": 217, "switches": 2, "longest_block_minutes": 120, "untracked_minutes": 143}]"""
            ),
            analysis["days"]
        )
        assertEquals(
            json(
                """[{"start": "${at(28, 11).toOutput(tz)}", "end": "${at(28, 11, 20).toOutput(tz)}", "minutes": 20},
                    {"start": "${at(28, 12).toOutput(tz)}", "end": "${at(28, 14).toOutput(tz)}", "minutes": 120}]"""
            ),
            analysis["gaps"]
        )
        assertEquals(
            json(
                """[{"tag": "work", "minutes": 177, "percent": 81}, {"tag": "task:docs", "minutes": 60, "percent": 28},
                    {"tag": "mail", "minutes": 40, "percent": 18}]"""
            ),
            analysis["tags"]
        )
        assertFalse("weeks" in analysis)
        // Today isn't over, and without a balance an empty day before isn't compared
        assertEquals(
            json("""{"worked_minutes": 217, "target_minutes": null, "difference_minutes": null, "week_target_minutes": null}"""),
            analysis.only("worked_minutes", "target_minutes", "difference_minutes", "week_target_minutes")
        )
    }

    @Test
    fun `more than 31 days are summed up by week`() {
        val context = context()
        val month = context.answer("analyze_time", "from" to "2026-11-28", "to" to "2026-12-28")
        assertTrue("days" in month && "gaps" in month && "weeks" !in month)

        val analysis = context.answer("analyze_time", "from" to "2026-11-27", "to" to "2026-12-28")

        assertTrue("days" !in analysis && "gaps" !in analysis)
        val weeks = analysis.list("weeks")
        assertEquals(
            listOf(
                "2026-11-27" to "2026-11-29", "2026-11-30" to "2026-12-06", "2026-12-07" to "2026-12-13",
                "2026-12-14" to "2026-12-20", "2026-12-21" to "2026-12-27", "2026-12-28" to "2026-12-28"
            ),
            weeks.map { it.string("from") to it.string("to") }
        )
        assertEquals(
            json(
                """{"from": "2026-12-21", "to": "2026-12-27", "worked_minutes": 780, "switches": 1,
                    "longest_block_minutes": 510, "untracked_minutes": 30}"""
            ),
            weeks[4]
        )
    }

    @Test
    fun `workdays without time are named, also if they aren't compared`() {
        val oneDay = listOf(entry(at(21, 9), at(21, 17), "work"))
        fun week(preferences: Preferences) =
            context(oneDay, preferences = preferences).answer("analyze_time", "from" to "2026-12-21", "to" to "2026-12-27")
                .only("target_minutes", "difference_minutes", "workdays_without_time", "missing_days_count")
        val empty = """["2026-12-22", "2026-12-23", "2026-12-24", "2026-12-25"]"""

        assertEquals(
            json("""{"target_minutes": 480, "difference_minutes": 0, "workdays_without_time": $empty, "missing_days_count": false}"""),
            week(preferences())
        )
        assertEquals(
            json("""{"target_minutes": 2400, "difference_minutes": -1920, "workdays_without_time": $empty, "missing_days_count": true}"""),
            week(preferences(overtimeSince = "2026-12-21"))
        )
        // Tuesday and Wednesday are before the start of the balance
        assertEquals(
            json("""{"target_minutes": 960, "difference_minutes": -960, "workdays_without_time": $empty, "missing_days_count": false}"""),
            week(preferences(overtimeSince = "2026-12-24"))
        )
    }

    @Test
    fun `days off, today and days to come are no workdays without time`() {
        for (since in listOf(null, "2026-12-21")) {
            val preferences = preferences(since).apply {
                put(SettingKeys.EXCLUDED_DATE_RANGES, """[{"start":"2026-12-24","end":"2026-12-25"}]""")
            }

            val analysis = context(lastWeek, preferences = preferences).answer("analyze_time", "from" to "2026-12-21", "to" to "2026-12-31")

            assertEquals(json("""["2026-12-21"]"""), analysis["workdays_without_time"])
        }
    }

    @Test
    fun `the current week ends today, or with a later entry`() {
        val planned = entry(at(30, 9), at(30, 10), "work")
        fun lastWeek(entries: List<Interval>) = context(entries)
            .answer("analyze_time", "from" to "2026-11-20", "to" to "2027-01-10").list("weeks").last()
            .let { it.string("from") to it.string("to") }

        assertEquals("2026-12-28" to "2026-12-28", lastWeek(monday))
        assertEquals("2026-12-28" to "2026-12-30", lastWeek(monday + planned))
    }

    @Test
    fun `only an exact week has the weekly target`() {
        val context = context()
        fun target(from: String, to: String) = context.answer("analyze_time", "from" to from, "to" to to)["week_target_minutes"]

        assertEquals<JsonElement?>(JsonPrimitive(2400), target("2026-12-21", "2026-12-27"))
        assertEquals<JsonElement?>(JsonNull, target("2026-12-21", "2026-12-28"))
        assertEquals<JsonElement?>(JsonNull, target("2026-12-22", "2026-12-28"))
    }

    @Test
    fun `tasks with time in the range and open ones are analyzed`() {
        val tasks = listOf(
            docs,
            Task("idle-id", "Idle", "task:idle", createdAt = millis(1)),
            Task("old-id", "Old", "task:old", status = TaskStatus.ARCHIVED, createdAt = millis(1)),
            Task("filed-id", "Filed", "task:filed", status = TaskStatus.ARCHIVED, createdAt = millis(1)),
            Task("done-id", "Done", "task:done", status = TaskStatus.DONE, createdAt = millis(1)),
        )
        val entries = listOf(
            entry(at(10, 9), at(10, 11), "task:docs"), entry(at(10, 11), at(10, 12), "task:old"),
            entry(at(10, 12), at(10, 13), "task:done"), entry(at(22, 9), at(22, 10), "task:docs"),
            entry(at(22, 10), at(22, 11), "task:filed"), entry(at(28, 9), at(28, 9, 30), "task:docs")
        )

        val analysis = context(entries, tasks).answer("analyze_time", "from" to "2026-12-21", "to" to "2026-12-27")

        assertEquals(
            json(
                """[{"id": "docs-id", "title": "Docs", "status": "in_progress", "repeats": false, "range_minutes": 60,
                     "tracked_minutes": 210, "created": "2026-12-21", "last_tracked": "2026-12-28"},
                    {"id": "filed-id", "title": "Filed", "status": "archived", "repeats": false, "range_minutes": 60,
                     "tracked_minutes": 60, "created": "2026-12-01", "last_tracked": "2026-12-22"},
                    {"id": "idle-id", "title": "Idle", "status": "todo", "repeats": false, "range_minutes": 0,
                     "tracked_minutes": 0, "created": "2026-12-01", "last_tracked": null}]"""
            ),
            analysis["tasks"]
        )
    }

    @Test
    fun `a repeating task is only analyzed if it has time in the range`() {
        val yesterday = RecurrenceEngine.generateInstance(standup, LocalDate(2026, 12, 27).toJavaLocalDate())
        val context = context(listOf(entry(at(27, 9), at(27, 10), "task:standup")), listOf(standup, yesterday))
        fun repeating(day: String) =
            context.answer("analyze_time", "from" to day, "to" to day).list("tasks").filter { it.string("repeats") == "true" }

        assertEquals(listOf<String?>("standup-id"), repeating("2026-12-27").map { it.string("id") })
        assertEquals(emptyList(), repeating("2026-12-28"))
    }

    @Test
    fun `a range that makes no sense is refused`() {
        val context = context()
        for (tool in listOf("list_entries", "analyze_time")) {
            assertEquals(
                "from (2026-12-28) is after to (2026-12-27).",
                context.error(tool, "from" to "2026-12-28", "to" to "2026-12-27")
            )
            assertEquals("from is missing.", context.error(tool, "to" to "2026-12-27"))
            assertEquals("to is missing.", context.error(tool, "from" to "2026-12-27"))
        }
        context.answer("analyze_time", "from" to "2025-12-28", "to" to "2026-12-28")
        assertEquals(
            "2025-12-27 to 2026-12-28 is 367 days. At most 366 can be analyzed at once.",
            context.error("analyze_time", "from" to "2025-12-27", "to" to "2026-12-28")
        )
    }

    // list_tasks

    @Test
    fun `a task is shown with every field`() {
        val full = Task(
            "full-id", "Full", "task:full", listOf("office"), TaskStatus.DONE, "A note", createdAt = millis(20) + 5000,
            completedAt = millis(22) + 5000, sortOrder = 3, recurrenceTemplateId = "gone", scheduledDate = millis(21),
            plannedDate = LocalDate(2026, Month.DECEMBER, 21), dueDate = LocalDate(2026, Month.DECEMBER, 23)
        )
        val context = context(listOf(entry(at(21, 9), at(21, 10), "task:full")), listOf(full))

        assertEquals(
            json(
                """{"id": "full-id", "title": "Full", "tag": "task:full", "context_tags": ["office"], "status": "done",
                    "note": "A note", "created_at": "2026-12-20", "completed_at": "2026-12-22", "sort_order": 0, "repeat": null,
                    "recurrence_template_id": "gone", "scheduled_date": "2026-12-21", "last_generated_date": null,
                    "planned_date": "2026-12-21", "due_date": "2026-12-23",
                    "tracked_minutes": 60, "running": false, "overdue": false, "on_today": false}"""
            ),
            context.answer("list_tasks").list("tasks").single()
        )
    }

    @Test
    fun `the order of tasks is that of the app`() {
        // Numbers as they are after others were deleted
        val tasks = listOf(docs.copy(id = "first", sortOrder = 2, createdAt = millis(1)), docs.copy(id = "second", sortOrder = 2))

        val listed = context(tasks = tasks).answer("list_tasks").list("tasks")
        assertEquals(mapOf<String?, String?>("first" to "0", "second" to "1"), listed.associate { it.string("id") to it.string("sort_order") })
    }

    @Test
    fun `no field of a task is forgotten`() {
        val shown = context(tasks = listOf(docs)).answer("list_tasks").list("tasks").single().keys
        val stored = Task.serializer().descriptor.elementNames

        assertEquals(
            stored.map { it.replace(Regex("[A-Z]")) { letter -> "_" + letter.value.lowercase() } }
                .map { if (it == "recurrence_rule") "repeat" else it } + listOf("tracked_minutes", "running", "overdue", "on_today"),
            shown.toList()
        )
    }

    @Test
    fun `the repeat rule says when and until when`() {
        fun repeat(rule: RecurrenceRule): JsonElement? {
            // Had its task for today, which was deleted
            val task = standup.copy(recurrenceRule = rule, lastGeneratedDate = millis(28))
            return context(tasks = listOf(task)).answer("list_tasks").list("tasks").single()["repeat"]
        }

        assertEquals(json("""{"frequency": "weekdays"}"""), repeat(RecurrenceRule(RecurrenceFrequency.WEEKDAYS)))
        assertEquals(
            json("""{"frequency": "weekly", "days": ["mon", "sun"], "until": "2026-12-31"}"""),
            repeat(
                RecurrenceRule(RecurrenceFrequency.WEEKLY, setOf(7, 1), RecurrenceEndType.UNTIL_DATE, endDate = millis(31))
            )
        )
        assertEquals(
            json("""{"frequency": "daily", "count": 5}"""),
            repeat(RecurrenceRule(RecurrenceFrequency.DAILY, endType = RecurrenceEndType.AFTER_OCCURRENCES, maxOccurrences = 5))
        )
    }

    @Test
    fun `tasks say whether they are running or overdue`() {
        val late = Task("late-id", "Late", "task:late", createdAt = millis(1), scheduledDate = millis(27))

        val tasks = context(tasks = listOf(docs, late)).answer("list_tasks").list("tasks")

        assertEquals(
            listOf(Triple("docs-id", "true", "false"), Triple("late-id", "false", "true")),
            tasks.map { Triple(it.string("id"), it.string("running"), it.string("overdue")) }
        )
        assertEquals(listOf<String?>("true", "true"), tasks.map { it.string("on_today") })
    }

    @Test
    fun `tasks can be asked for by status`() {
        val tasks = TaskStatus.entries.mapIndexed { index, status ->
            Task("$status", "$status", "task:$index", status = status, createdAt = millis(20 - index))
        }
        // A repeating task itself has no status that counts
        val context = context(tasks = tasks + standup.copy(createdAt = millis(1), lastGeneratedDate = millis(28)))
        fun ids(vararg status: Pair<String, String>) = context.answer("list_tasks", *status).list("tasks").map { it.string("id") }

        assertEquals(listOf<String?>("TODO", "IN_PROGRESS", "DONE", "standup-id"), ids())
        for (status in TaskStatus.entries) {
            assertEquals(listOf<String?>("$status"), ids("status" to status.name.lowercase()))
        }
        assertEquals("status must be one of: todo, in_progress, done, archived.", context.error("list_tasks", "status" to "TODO"))
    }

    @Test
    fun `the newest 500 tasks are listed`() {
        fun tasks(count: Int) = List(count) { Task("$it", "Task $it", "task:$it", createdAt = millis(1) + it) }
        val all = context(tasks = tasks(500)).answer("list_tasks")
        assertEquals("false", all.string("more"))
        assertEquals(500, all.list("tasks").size)

        val some = context(tasks = tasks(501)).answer("list_tasks")

        assertEquals("true", some.string("more"))
        assertEquals((500 downTo 1).map { "$it" }, some.list("tasks").map { it.string("id") })
    }

    @Test
    fun `a repeating task has its task for today while the app is closed`() {
        for ((tool, arguments) in listOf("list_tasks" to emptyArray(), "analyze_time" to range)) {
            val context = context(tasks = listOf(standup.copy(lastGeneratedDate = null)))

            val shown = context.answer(tool, *arguments).list("tasks").map { it.string("id") }

            val stored = context.tasks.read().getOrThrow().single { it.recurrenceTemplateId == "standup-id" }
            assertEquals(millis(28), stored.scheduledDate)
            assertContains(shown, stored.id)
        }
    }

    @Test
    fun `looking writes nothing if no task is missing`() {
        val context = context(tasks = listOf(docs, standup.copy(lastGeneratedDate = millis(28))))
        // Every change of the tasks creates it
        val lock = File(home, "tasks.lock")
        assertTrue(lock.delete())

        for ((tool, arguments) in allTools) context.answer(tool, *arguments)

        assertFalse(lock.exists())
    }

    // All of them

    @Test
    fun `no timew ID appears`() {
        val context = context(tasks = listOf(docs), preferences = preferences(overtimeSince = "2026-12-22"))
        for ((tool, arguments) in allTools) {
            val answer = context.answer(tool, *arguments)
            assertFalse("987654" in answer.toString(), tool)
        }
        for (entry in context.answer("list_entries", *range).list("entries")) assertFalse("id" in entry)
    }

    @Test
    fun `without a database every tool says what to do`() {
        val context = context()
        assertTrue(File(home, "timewarrior").delete())

        for ((tool, arguments) in allTools) {
            assertEquals(
                "Timewarrior has no data in ${File(home, "timewarrior")}. Open TimewGUI once, or correct TIMEWARRIORDB in the " +
                    "setup of this server.",
                context.error(tool, *arguments), tool
            )
        }
    }

    @Test
    fun `tasks that can't be read stop only the tools about tasks`() {
        val context = context()
        val file = File(home, "tasks.json").apply { writeText("[{") }
        val reason = "Your tasks couldn't be read. Check $file, then try again."

        assertEquals(reason, context.error("list_tasks"))
        assertEquals(reason, context.error("analyze_time", *range))
        val status = context.answer("get_status")
        assertEquals(reason, status.string("tasks_unavailable"))
        assertEquals(JsonNull, assertNotNull(status["running"]).jsonObject["task"])
        val entries = context.answer("list_entries", *range)
        assertEquals(reason, entries.string("tasks_unavailable"))
        assertTrue(entries.list("entries").all { it["task"] == JsonNull })
        assertEquals("[{", file.readText())
    }
}
