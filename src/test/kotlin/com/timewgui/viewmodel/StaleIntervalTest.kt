package com.timewgui.viewmodel

import com.timewgui.domain.cli.ScriptedTimew
import com.timewgui.domain.model.Interval
import com.timewgui.ui.components.formatInstantToTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The detail panel and the lists hold intervals as they were when loaded; timew renumbers intervals whenever one is added. */
@OptIn(ExperimentalCoroutinesApi::class)
class StaleIntervalTest {

    @TempDir
    lateinit var dir: File

    private val errors = CopyOnWriteArrayList<String>()

    private val shown = Interval(2, Instant.parse("2026-01-15T08:00:00Z"), Instant.parse("2026-01-15T10:00:00Z"), listOf("a"))
    private val other = Interval(1, Instant.parse("2026-01-15T10:00:00Z"), Instant.parse("2026-01-15T12:00:00Z"), listOf("b"))
    private val timer = Interval(1, Instant.parse("2026-01-15T13:00:00Z"))
    private val afterTimerStart = listOf(shown.copy(id = 3), other.copy(id = 2), timer)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** Runs [action] while timew holds [current] and returns the commands that change data. */
    private fun changes(current: List<Interval>, action: TimelineViewModel.() -> Unit): List<String> {
        val timew = ScriptedTimew(dir, intervals = current)
        val vm = TimelineViewModel(timew.cli()) { errors += it }
        timew.awaitCalls(1) // the initial refresh
        vm.action()
        return timew.changesAfterExports()
    }

    /** Waits for the initial refresh, the ID lookup and the closing refresh. */
    private fun ScriptedTimew.changesAfterExports(): List<String> =
        awaitCalls { calls -> calls.count { it.startsWith("export") } >= 3 }.filterNot { it.startsWith("export") }

    @Test
    fun `delete targets the shown interval after a timer shifted the ids`() {
        assertEquals(listOf("delete @3"), changes(afterTimerStart) { deleteInterval(shown) })
        assertEquals(emptyList(), errors)
    }

    @Test
    fun `delete from a list loaded before the ids shifted targets the selected row`() {
        val timew = ScriptedTimew(dir, intervals = listOf(shown, other))
        val vm = TimelineViewModel(timew.cli()) { errors += it }
        timew.awaitCalls(1) // the initial refresh
        timew.setIntervals(afterTimerStart)
        vm.deleteInterval(vm.intervals.first { it.tags == listOf("a") })
        assertEquals(listOf("delete @3"), timew.changesAfterExports())
    }

    @Test
    fun `continue resumes the clicked interval after a timer shifted the ids`() {
        val timew = ScriptedTimew(dir, intervals = afterTimerStart)
        val vm = TimerViewModel(timew.cli()) { errors += it }
        timew.awaitCalls(1) // the initial state check
        vm.continueTimer(shown)
        assertEquals(listOf("continue @3"), timew.changesAfterExports())
        vm.cancel()
    }

    @Test
    fun `split targets the shown interval after a timer shifted the ids`() {
        assertEquals(listOf("split @3"), changes(afterTimerStart) { splitInterval(shown) })
    }

    @Test
    fun `save targets the shown interval after a timer shifted the ids`() {
        val commands = changes(afterTimerStart) {
            updateInterval(shown, formatInstantToTime(shown.start), formatInstantToTime(shown.end!!), listOf("c"), "note")
        }
        assertEquals(listOf("retag @3 c", "annotate @3 note"), commands)
    }

    @Test
    fun `a drag moves the shown interval after a timer shifted the ids`() {
        val commands = changes(afterTimerStart) {
            changeTimes(shown, Instant.parse("2026-01-15T07:30:00Z"), Instant.parse("2026-01-15T09:30:00Z"))
        }
        assertEquals(listOf("move @3 20260115T073000Z"), commands)
    }

    @Test
    fun `nothing is changed when the shown interval is gone`() {
        assertEquals(emptyList(), changes(listOf(other)) { deleteInterval(shown) })
        assertEquals(1, errors.size, "$errors")
    }

    @Test
    fun `nothing is changed when another interval took its start time`() {
        val replacement = shown.copy(tags = listOf("c"))
        assertEquals(emptyList(), changes(listOf(replacement, other)) { deleteInterval(shown) })
        assertEquals(1, errors.size, "$errors")
    }

    @Test
    fun `a timer that was stopped after opening it is still the same interval`() {
        val running = shown.copy(id = 1, end = null)
        assertEquals(listOf("delete @2"), changes(listOf(shown, other)) { deleteInterval(running) })
    }
}
