package com.timewgui.viewmodel

import com.timewgui.domain.cli.ScriptedTimew
import com.timewgui.domain.cli.TimewException
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.TimewarriorDateFormat
import com.timewgui.domain.text.Phrase
import com.timewgui.ui.components.startFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class TimerViewModelTest {

    @TempDir
    lateinit var dir: File

    private val errors = CopyOnWriteArrayList<String>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(DirectDispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** Waits for the view model, not for timew: it reads the last answer after the command is through. */
    private fun stopAndWait(vm: TimerViewModel) {
        await { vm.hasAnswered }
        vm.stopTimer()
        await { !vm.isStopping }
    }

    private fun stopWhenTimewRefuses(export: String) {
        val timew = ScriptedTimew(dir, "[ \"$1\" = stop ] && echo 'refused' && exit 255\necho '$export'")
        val vm = TimerViewModel(timew.cli()) { errors += it.english }
        stopAndWait(vm)
        vm.cancel()
    }

    @Test
    fun `stopping a timer already stopped elsewhere is not an error`() {
        stopWhenTimewRefuses("[]")
        assertEquals(emptyList(), errors)
    }

    @Test
    fun `failing to stop a running timer is reported`() {
        stopWhenTimewRefuses("""[{"id":1,"start":"20260115T080000Z"}]""")
        assertEquals(listOf("The timer wasn't stopped: timew stop failed: refused"), errors)
    }

    @Test
    fun `failing to stop is reported when timew can't say whether the timer runs`() {
        val timew = ScriptedTimew(dir, "echo broken && exit 255")
        val vm = TimerViewModel(timew.cli()) { errors += it.english }
        stopAndWait(vm)
        vm.cancel()
        assertEquals("The timer wasn't stopped: timew stop failed: broken", errors.last())
        assertEquals(true to false, vm.loadFailed to vm.isRunning)
        assertEquals(false, vm.isStopping)
    }

    /** Clicks stop on the row of [shown] while timew has [running], and returns the commands other than reading. */
    private fun stopRow(shown: Interval, running: Interval?): List<String> {
        val timew = ScriptedTimew(dir, intervals = listOfNotNull(running))
        val vm = TimerViewModel(timew.cli()) { errors += it.english }
        await { vm.hasAnswered }
        vm.stopTimer(shown)
        await { !vm.isStopping }
        vm.cancel()
        return timew.calls().filterNot { it.startsWith("export") }
    }

    private fun running(tag: String, minutes: Int) =
        Interval(1, TimewarriorDateFormat.parse(TimewarriorDateFormat.format(Clock.System.now() - minutes.minutes)), null, listOf(tag))

    @Test
    fun `the stop button of a row stops the timer it names`() {
        val api = running("api", 40)
        assertEquals(listOf("stop"), stopRow(api, api))
    }

    @Test
    fun `the stop button of an outdated row leaves another timer running and says so`() {
        assertEquals(emptyList(), stopRow(running("api", 40), running("docs", 2)))
        assertEquals(listOf("The timer wasn't stopped: Another timer was started in the meantime."), errors)
    }

    @Test
    fun `the stop button of a row whose timer was stopped elsewhere does nothing`() {
        assertEquals(emptyList(), stopRow(running("api", 40), null))
        assertEquals(emptyList(), errors)
    }

    @Test
    fun `a refused start goes to the dialog, not to the message bar`() = runBlocking {
        val timew = ScriptedTimew(dir, "[ \"$1\" = start ] && echo 'You cannot overlap intervals.' && exit 255\necho '[]'")
        val vm = TimerViewModel(timew.cli()) { errors += it.english }
        val failure = assertNotNull(vm.start(listOf("api"), "09:05").exceptionOrNull())
        vm.cancel()
        assertEquals("Time after this start is already tracked. Enter a later start time.", startFailure(failure).english)
        assertEquals(emptyList(), errors)
    }

    @Test
    fun `an overlap is recognised by what timew said, not by the app's own words`() {
        val own = TimewException(Phrase { "Both timers overlap." })
        assertEquals("Both timers overlap.", startFailure(own).english)
        val timews = TimewException(Phrase { "Refusé." }, output = "You cannot overlap intervals.")
        assertEquals("Time after this start is already tracked. Enter a later start time.", startFailure(timews).english)
        val other = TimewException(Phrase { "Refusé." }, output = "The data file is locked.")
        assertEquals("Timewarrior refused this change: The data file is locked.", startFailure(other).english)
    }

    @Test
    fun `the clock runs from the first load on and follows changes made in the terminal`() {
        fun running(tag: String, minutes: Long) =
            Interval(1, Clock.System.now() - minutes.minutes, null, listOf(tag))
        // The 40th minute is over in a second
        val api = running("api", 40).let { it.copy(start = it.start + 1.seconds) }
        val stub = StubTimewCli(Result.success(listOf(api)))
        val vm = TimerViewModel(stub)
        assertEquals(39.minutes, vm.elapsedTime)
        await { vm.elapsedTime == 40.minutes }

        stub.exportResult = Result.success(listOf(running("docs", 2)))
        vm.refreshActiveState()
        await { vm.activeInterval?.tags == listOf("docs") }
        assertEquals(2, vm.elapsedTime.inWholeMinutes)

        stub.exportResult = Result.success(emptyList())
        vm.refreshActiveState()
        await { !vm.isRunning }
        assertEquals(Duration.ZERO, vm.elapsedTime)
        vm.cancel()
    }

    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000
        while (!condition()) {
            check(System.nanoTime() < deadline) { "timed out" }
            Thread.sleep(20)
        }
    }
}
