package com.timewgui.domain.cli

import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.TimewarriorDateFormat
import com.timewgui.viewmodel.DirectDispatcher
import com.timewgui.viewmodel.TimelineViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Writes a script into [dir] that runs the installed `timew` on [database], so the developer's own data is never
 * touched, and in the time zone [tz], so date ranges mean the same everywhere. Returns its path.
 */
internal fun realTimew(dir: File, database: File, tz: String = "UTC"): String {
    val wrapper = File(dir, "timew")
    wrapper.writeText(
        "#!/bin/sh\n" +
            "export TIMEWARRIORDB='${database.path}'\n" +
            "export TZ=$tz\n" +
            "exec '${TimewCli.resolveTimewPath()}' \"$@\"\n"
    )
    check(wrapper.setExecutable(true))
    return wrapper.path
}

/** Runs [TimewCli] against the installed `timew`, on a new database per test. Fails, rather than skips, without `timew`. */
@Tag("integration")
class RealTimewTest {

    @TempDir
    lateinit var dir: File

    private lateinit var cli: TimewCli
    private lateinit var config: File

    @BeforeTest
    fun createDatabase() {
        val database = File(dir, "db").apply { check(mkdir()) }
        config = File(database, "timewarrior.cfg").apply { writeText("") }
        cli = TimewCli(realTimew(dir, database))
    }

    @Test
    fun `empty database exports no intervals`() = runBlocking<Unit> {
        assertEquals(emptyList(), intervals())
    }

    @Test
    fun `tracked interval round-trips`() = runBlocking<Unit> {
        track("20260105T080000Z", "20260105T090000Z", "deep work", "café")
        cli.annotate(1, "Prüfung \"A\"").getOrThrow()

        val interval = intervals().single()
        assertEquals(time("20260105T080000Z"), interval.start)
        assertEquals(time("20260105T090000Z"), interval.end)
        assertEquals(listOf("café", "deep work"), interval.tags.sorted())
        assertEquals("Prüfung \"A\"", interval.annotation)
    }

    @Test
    fun `started timer is active until stopped`() = runBlocking<Unit> {
        cli.start(listOf("foo"), startTime = "20260105T080000Z").getOrThrow()
        assertNotNull(cli.getActiveInterval().getOrThrow())

        cli.stop().getOrThrow()
        assertNull(cli.getActiveInterval().getOrThrow())
        val stopped = intervals().single()
        assertNotNull(stopped.end)
        assertEquals(listOf("foo"), stopped.tags)
    }

    @Test
    fun `adding an interval during excluded time keeps the timer visible and stoppable`() = runBlocking<Unit> {
        val day = excludeYesterdaysLunch()
        cli.start(listOf("work"), "${day}T110000Z").getOrThrow()
        val running = assertNotNull(cli.getActiveInterval().getOrThrow())
        assertEquals(time("${day}T130000Z"), running.start)

        addInterval("${day}T121500Z", "${day}T124500Z").getOrThrow()

        assertEquals(running, cli.getActiveInterval().getOrThrow())
        cli.stop("${day}T140000Z").getOrThrow()
        assertNull(cli.getActiveInterval().getOrThrow())
        assertEquals(
            listOf(
                Interval(3, time("${day}T110000Z"), time("${day}T120000Z"), listOf("work")),
                Interval(2, time("${day}T121500Z"), time("${day}T124500Z"), listOf("lunch")),
                Interval(1, time("${day}T130000Z"), time("${day}T140000Z"), listOf("work"))
            ),
            intervals().sortedBy { it.start }
        )
    }

    @Test
    fun `without exclusions adding an interval takes one undo even with matching work on both sides`() = runBlocking<Unit> {
        track("20260105T080000Z", "20260105T100000Z", "work")
        val earlier = intervals()
        cli.start(listOf("work"), "20260105T130000Z").getOrThrow()
        val before = intervals()

        addInterval("20260105T121500Z", "20260105T124500Z").getOrThrow()
        assertEquals(3, intervals().size)
        cli.undo().getOrThrow()
        assertEquals(before, intervals())
        cli.undo().getOrThrow()
        assertEquals(earlier, intervals())
    }

    @Test
    fun `adding the whole excluded time reports that nothing was stored`() = runBlocking<Unit> {
        val day = excludeYesterdaysLunch()
        cli.start(listOf("work"), "${day}T110000Z").getOrThrow()
        val before = intervals()

        val result = addInterval("${day}T120000Z", "${day}T130000Z")

        assertContains(result.exceptionOrNull()?.message.orEmpty(), "excluded")
        assertEquals(before, intervals())
        cli.stop("${day}T140000Z").getOrThrow()
    }

    @Test
    fun `a timer can be stopped at an earlier time`() = runBlocking<Unit> {
        cli.start(listOf("foo"), startTime = "20260105T080000Z").getOrThrow()

        cli.stop("20260105T090000Z").getOrThrow()

        val stopped = Interval(1, time("20260105T080000Z"), time("20260105T090000Z"), listOf("foo"))
        assertEquals(stopped, intervals().single())
    }

    @Test
    fun `command hits the right interval after ids shift`() = runBlocking<Unit> {
        track("20260105T080000Z", "20260105T090000Z", "a")
        val a = intervals().single()
        track("20260105T100000Z", "20260105T110000Z", "b")
        assertNotEquals(a.id, intervals().single { it.tags == listOf("a") }.id)

        cli.onInterval(a) { cli.deleteInterval(it) }.getOrThrow()

        assertEquals(listOf(listOf("b")), intervals().map { it.tags })
    }

    @Test
    fun `edits change only the given interval`() = runBlocking<Unit> {
        track("20260105T080000Z", "20260105T090000Z", "older")
        track("20260105T100000Z", "20260105T110000Z", "newer")
        val older = interval(2)

        cli.modifyStart(1, "20260105T093000Z").getOrThrow()
        cli.modifyEnd(1, "20260105T113000Z").getOrThrow()
        cli.replaceTags(1, listOf("edited")).getOrThrow()

        assertEquals(
            Interval(1, time("20260105T093000Z"), time("20260105T113000Z"), listOf("edited")),
            interval(1)
        )
        assertEquals(older, interval(2))
    }

    @Test
    fun `move keeps the duration and may touch a neighbour, but not overlap it`() = runBlocking<Unit> {
        track("20260105T080000Z", "20260105T090000Z", "moved")
        track("20260105T100000Z", "20260105T110000Z", "neighbour")
        cli.annotate(2, "note").getOrThrow()

        cli.moveInterval(2, "20260105T090000Z").getOrThrow()

        val moved = Interval(2, time("20260105T090000Z"), time("20260105T100000Z"), listOf("moved"), "note")
        assertEquals(moved, interval(2))
        assertContains(cli.moveInterval(2, "20260105T090500Z").exceptionOrNull()?.message.orEmpty(), "overlap")
        assertEquals(moved, interval(2))
    }

    @Test
    fun `running interval's start can be modified`() = runBlocking<Unit> {
        cli.start(listOf("foo"), startTime = "20260105T080000Z").getOrThrow()

        cli.modifyStart(1, "20260105T073000Z").getOrThrow()

        assertEquals(Interval(1, time("20260105T073000Z"), null, listOf("foo")), intervals().single())
    }

    @Test
    fun `split makes two halves`() = runBlocking<Unit> {
        track("20260105T080000Z", "20260105T100000Z", "foo")
        val original = intervals().single()

        cli.splitInterval(1).getOrThrow()
        val (first, second) = intervals().sortedBy { it.start }
        assertEquals(original.start to original.end, first.start to second.end)
        assertEquals(first.end, second.start)
    }

    @Test
    fun `a note that timew would store differently is refused`() = runBlocking<Unit> {
        track("20260105T080000Z", "20260105T100000Z", "foo")
        assertContains(cli.annotate(1, "path C:\\Users").exceptionOrNull()?.message.orEmpty(), "backslash")
        assertEquals(null, intervals().single().annotation)
        cli.annotate(1, "path C:/Users \"x\"").getOrThrow()
        assertEquals("path C:/Users \"x\"", intervals().single().annotation)
    }

    @Test
    fun `an overlapping entry is refused`() = runBlocking<Unit> {
        track("20260105T080000Z", "20260105T100000Z", "foo")
        val before = intervals()

        val result = cli.track("20260105T090000Z", "20260105T110000Z", listOf("bar"))

        assertContains(result.exceptionOrNull()?.message.orEmpty(), "overlap")
        assertEquals(before, intervals())
    }

    @Test
    fun `undo removes the last tracked interval`() = runBlocking<Unit> {
        track("20260105T080000Z", "20260105T090000Z", "kept")
        val kept = intervals().single()
        track("20260105T100000Z", "20260105T110000Z", "undone")

        cli.undo().getOrThrow()

        assertEquals(listOf(kept), intervals())
    }

    @Test
    fun `range export returns only that range`() = runBlocking<Unit> {
        track("20260105T080000Z", "20260105T090000Z", "fifth")
        track("20260107T080000Z", "20260107T090000Z", "seventh")

        val inRange = cli.exportIntervals("2026-01-05 - 2026-01-06").getOrThrow()

        assertEquals(listOf(listOf("fifth")), inRange.map { it.tags })
    }

    @Test
    fun `tag that timew would not store is refused and nothing changes`() = runBlocking<Unit> {
        track("20260105T080000Z", "20260105T090000Z", "older")
        track("20260105T100000Z", "20260105T110000Z", "newer")
        val before = intervals()

        for (word in listOf("week", "today", "5min", "2026", "9:00", "for", "@2", ":adjust", "--help")) {
            val tags = listOf("foo", word)
            val results = mapOf(
                "start" to cli.start(tags),
                "track" to cli.track("20260106T080000Z", "20260106T090000Z", tags),
                "tag" to cli.addTags(1, tags),
                "retag" to cli.replaceTags(1, tags),
                "untag" to cli.removeTags(1, tags)
            )
            results.forEach { (command, result) ->
                assertContains(result.exceptionOrNull()?.message.orEmpty(), "\"#$word\"", message = "$command $word")
            }
            assertEquals(before, intervals(), word)

            track("20260107T080000Z", "20260107T090000Z", "#$word")
            assertEquals(listOf("#$word"), interval(1).tags)
            cli.undo().getOrThrow()
        }
    }

    @Test
    fun `annotation that timew would not store is refused and the old one is kept`() = runBlocking<Unit> {
        track("20260105T080000Z", "20260105T090000Z", "foo")
        cli.annotate(1, "see you today").getOrThrow()

        assertNotNull(cli.annotate(1, "today").exceptionOrNull())
        assertEquals("see you today", interval(1).annotation)

        cli.annotate(1, "").getOrThrow()
        assertNull(interval(1).annotation)
    }

    @Test
    fun `texts can be checked before they are stored`() = runBlocking<Unit> {
        track("20260105T080000Z", "20260105T090000Z", "foo")
        val before = intervals()

        cli.checkTexts(listOf("deep work", "café"), "see you today").getOrThrow()
        cli.checkTexts().getOrThrow()
        for ((tag, note) in listOf("week" to "fine", "fine" to "today", "fine" to "C:\\Users")) {
            val stored = cli.replaceTags(1, listOf(tag)).exceptionOrNull() ?: cli.annotate(1, note).exceptionOrNull()
            assertEquals(assertNotNull(stored).message, cli.checkTexts(listOf(tag), note).exceptionOrNull()?.message)
            cli.replaceTags(1, listOf("foo")).getOrThrow()
        }
        assertEquals(before, intervals())
    }

    @Test
    fun `adding an interval on a holiday keeps the timer`() = runBlocking<Unit> {
        val today = LocalDate.now(ZoneOffset.UTC)
        val holiday = today.minusDays(1)
        config.writeText("define holidays:\n  de:\n    ${holiday.toString().replace('-', '_')} = Holiday\n")
        cli.start(listOf("work"), "${compact(today.minusDays(2))}T110000Z").getOrThrow()
        val running = assertNotNull(cli.getActiveInterval().getOrThrow())

        addInterval("${compact(holiday)}T121500Z", "${compact(holiday)}T124500Z").getOrThrow()

        assertEquals(running, cli.getActiveInterval().getOrThrow())
        cli.stop().getOrThrow()
    }

    /** `timew` then shows only ended parts of the timer, and the open one again once the excluded time is over. */
    @Test
    fun `adding an interval while the current time is excluded doesn't lose the timer`() = runBlocking<Unit> {
        val day = excludeYesterdaysLunch()
        val lunch = config.readText()
        val today = LocalDate.now(ZoneOffset.UTC).toString().replace('-', '_')
        config.appendText("define holidays:\n  de:\n    $today = Holiday\n")
        cli.start(listOf("work"), "${day}T110000Z").getOrThrow()
        val before = intervals()

        val result = addInterval("${day}T121500Z", "${day}T124500Z")

        assertTrue(result.isFailure)
        assertEquals(before, intervals())
        config.writeText(lunch)
        assertEquals(time("${day}T130000Z"), cli.getActiveInterval().getOrThrow()?.start)
    }

    private fun compact(date: LocalDate) = date.toString().replace("-", "")

    private fun excludeYesterdaysLunch(): String {
        val yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(1)
        config.writeText("define exclusions:\n  ${yesterday.dayOfWeek.name.lowercase()} = 12:00-13:00\n")
        return yesterday.toString().replace("-", "")
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun addInterval(start: String, end: String): Result<Unit> {
        Dispatchers.setMain(DirectDispatcher)
        try {
            val timeline = TimelineViewModel(cli)
            val result = timeline.addInterval(time(start), time(end), listOf("lunch"))
            timeline.refreshIntervals().join()
            return result
        } finally {
            Dispatchers.resetMain()
        }
    }

    private suspend fun track(start: String, end: String, vararg tags: String) =
        cli.track(start, end, tags.toList()).getOrThrow()

    private suspend fun intervals(): List<Interval> = cli.exportIntervals().getOrThrow()

    private suspend fun interval(id: Int): Interval = intervals().single { it.id == id }

    private fun time(compact: String) = TimewarriorDateFormat.parse(compact)
}
