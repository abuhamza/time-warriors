package com.timewgui.viewmodel

import com.timewgui.domain.cli.ScriptedTimew
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.TimewarriorDateFormat
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.io.TempDir

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateIntervalTest {

    @TempDir
    lateinit var dir: File

    private val errors = CopyOnWriteArrayList<String>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(DirectDispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun interval(start: String, end: String?, tags: List<String> = listOf("a")): Interval {
        val tz = TimeZone.currentSystemDefault()
        return Interval(1, LocalDateTime.parse(start).toInstant(tz), end?.let { LocalDateTime.parse(it).toInstant(tz) }, tags)
    }

    private fun at(time: String) = interval("2026-01-15T$time", null).start

    private val morning = interval("2026-01-15T08:00", "2026-01-15T09:00")

    /** Runs [action] while timew holds [current] and returns the commands before the closing refresh. */
    private fun commandsFor(
        expected: Int,
        body: String = "",
        current: Interval = morning,
        action: TimelineViewModel.() -> Unit
    ): List<String> {
        val timew = ScriptedTimew(dir, body, listOf(current))
        val vm = TimelineViewModel(timew.cli()) { errors += it.english }
        vm.refreshIntervals()
        timew.awaitCalls(1) // the first load
        vm.action()
        val calls = timew.awaitCalls(expected + 3)
        assertEquals("export", calls[1], "should first look up the current ID: $calls")
        assertEquals("export", calls.last().substringBefore(" "), "should end with a refresh: $calls")
        return calls.drop(2).dropLast(1)
    }

    @Test
    fun `moving later than the old end modifies the end first`() {
        val commands = commandsFor(4) { updateInterval(morning, at("10:00"), at("11:00"), listOf("b"), "note") }
        assertEquals(
            listOf("modify end @1 ${utc("2026-01-15T11:00")}", "modify start @1 ${utc("2026-01-15T10:00")}", "retag @1 b", "annotate @1 note"),
            commands
        )
        assertEquals(emptyList(), errors)
    }

    @Test
    fun `moving to start exactly at the old end modifies the end first`() {
        val commands = commandsFor(2) { updateInterval(morning, at("09:00"), at("10:00"), listOf("a"), null) }
        assertEquals(listOf("modify end @1 ${utc("2026-01-15T10:00")}", "modify start @1 ${utc("2026-01-15T09:00")}"), commands)
    }

    @Test
    fun `moving earlier modifies the start first`() {
        val commands = commandsFor(2) { updateInterval(morning, at("06:00"), at("07:00"), listOf("a"), null) }
        assertEquals(listOf("modify start @1 ${utc("2026-01-15T06:00")}", "modify end @1 ${utc("2026-01-15T07:00")}"), commands)
    }

    private fun dragTo(interval: Interval, start: String, end: String?) =
        commandsFor(1, current = interval) {
            val target = interval(start, end)
            changeTimes(interval, target.start, target.end)
        }

    private fun utc(time: String) = TimewarriorDateFormat.format(interval(time, null).start)

    @Test
    fun `dragging an edge modifies only that end`() {
        assertEquals(
            listOf("modify start @1 ${utc("2026-01-15T07:30")}"),
            dragTo(morning, "2026-01-15T07:30", "2026-01-15T09:00")
        )
    }

    @Test
    fun `dragging the right edge modifies the end`() {
        assertEquals(
            listOf("modify end @1 ${utc("2026-01-15T09:30")}"),
            dragTo(morning, "2026-01-15T08:00", "2026-01-15T09:30")
        )
    }

    @Test
    fun `dragging the body moves the interval with one command`() {
        assertEquals(
            listOf("move @1 ${utc("2026-01-15T10:00")}"),
            dragTo(morning, "2026-01-15T10:00", "2026-01-15T11:00")
        )
    }

    @Test
    fun `dragging the running interval modifies its start`() {
        val running = interval("2026-01-15T08:00", null)
        assertEquals(listOf("modify start @1 ${utc("2026-01-15T07:30")}"), dragTo(running, "2026-01-15T07:30", null))
    }

    @Test
    fun `a refused drag is reported and followed by a refresh`() {
        val commands = commandsFor(1, "[ \"$1\" = move ] && echo 'No overlap' && exit 255\nexit 0") {
            val target = interval("2026-01-15T10:00", "2026-01-15T11:00")
            changeTimes(morning, target.start, target.end)
        }
        assertEquals(1, commands.size)
        assertEquals(listOf("The interval's times weren't changed: timew ${commands.single().substringBefore(' ')} failed: No overlap"), errors)
    }

    @Test
    fun `stops at the first failure, returns it and still refreshes`() {
        lateinit var change: Deferred<Result<Unit>>
        val commands = commandsFor(1, "[ \"$1\" = modify ] && echo 'No overlap' && exit 255\nexit 0") {
            change = updateInterval(morning, at("06:00"), at("07:00"), listOf("b"), "note")
        }
        assertEquals(listOf("modify start @1 ${utc("2026-01-15T06:00")}"), commands)
        assertEquals("timew modify failed: No overlap", runBlocking { change.await() }.exceptionOrNull()?.message)
        assertEquals(emptyList(), errors) // the panel shows it
    }

    @Test
    fun `a failure is reported when the form that would show it was closed`() = runBlocking<Unit> {
        val vm = TimelineViewModel(StubTimewCli()) { errors += it.english }
        val change = CompletableDeferred<Result<Unit>>()
        val form = launch(start = CoroutineStart.UNDISPATCHED) { vm.awaitOrReport(change) }
        form.cancelAndJoin()
        change.complete(Result.failure(Exception("refused")))
        assertEquals(listOf("The interval wasn't saved: refused"), errors)

        assertTrue(vm.awaitOrReport(change).isFailure)
        assertEquals(1, errors.size)
    }

    @Test
    fun `unchanged times are not sent`() {
        val overnight = interval("2026-01-15T22:00:30", "2026-01-16T01:00:30")
        val commands = commandsFor(1, current = overnight) { updateInterval(overnight, overnight.start, overnight.end, listOf("b"), null) }
        assertEquals(listOf("retag @1 b"), commands)
    }

    @Test
    fun `the end can move past midnight`() {
        val commands = commandsFor(1) { updateInterval(morning, morning.start, interval("2026-01-16T02:00", null).start, listOf("a"), null) }
        assertEquals(listOf("modify end @1 ${utc("2026-01-16T02:00")}"), commands)
    }

    @Test
    fun `untagged interval is not retagged with an empty list`() {
        val untagged = interval("2026-01-15T08:00", "2026-01-15T09:00", emptyList())
        val commands = commandsFor(1, current = untagged) { updateInterval(untagged, at("08:00"), at("09:00"), emptyList(), "note") }
        assertEquals(listOf("annotate @1 note"), commands)
    }

    @Test
    fun `removing every tag uses untag`() {
        val commands = commandsFor(1) { updateInterval(morning, at("08:00"), at("09:00"), emptyList(), null) }
        assertEquals(listOf("untag @1 a"), commands)
    }
}
