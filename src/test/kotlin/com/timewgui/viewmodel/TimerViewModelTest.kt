package com.timewgui.viewmodel

import com.timewgui.domain.cli.ScriptedTimew
import com.timewgui.domain.model.Interval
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
        val vm = TimerViewModel(timew.cli()) { errors += it }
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
        val vm = TimerViewModel(timew.cli()) { errors += it }
        stopAndWait(vm)
        vm.cancel()
        assertEquals("The timer wasn't stopped: timew stop failed: broken", errors.last())
        assertEquals(true to false, vm.loadFailed to vm.isRunning)
        assertEquals(false, vm.isStopping)
    }

    @Test
    fun `a refused start goes to the dialog, not to the message bar`() = runBlocking {
        val timew = ScriptedTimew(dir, "[ \"$1\" = start ] && echo 'You cannot overlap intervals.' && exit 255\necho '[]'")
        val vm = TimerViewModel(timew.cli()) { errors += it }
        val failure = assertNotNull(vm.start(listOf("api"), "09:05").exceptionOrNull())
        vm.cancel()
        assertEquals("Time after this start is already tracked. Enter a later start time.", startFailure(failure))
        assertEquals(emptyList(), errors)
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
