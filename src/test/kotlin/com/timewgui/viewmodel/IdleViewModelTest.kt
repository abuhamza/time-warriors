package com.timewgui.viewmodel

import com.timewgui.domain.cli.ScriptedTimew
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.idle.IdleDetector
import com.timewgui.domain.model.Interval
import com.timewgui.domain.system.SharedLock
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.io.TempDir

@OptIn(ExperimentalCoroutinesApi::class)
class IdleViewModelTest {

    @TempDir
    lateinit var dir: File
    private val running = Interval(1, Instant.parse("2026-01-15T08:00:00Z"), null, listOf("a"))

    private val appState = mockk<AppState> {
        every { idleDetectionEnabled } returns true
        every { idleThresholdMinutes } returns 5
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(DirectDispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** The view model after its first poll, 30 seconds before the next one. */
    private fun afterFirstPoll(idleMillis: Long?, timerRunning: Boolean = true): IdleViewModel {
        val timer = mockk<TimerViewModel> {
            every { isRunning } returns timerRunning
            every { activeInterval } returns null
        }
        val polled = CountDownLatch(1)
        val detector = IdleDetector { idleMillis.also { polled.countDown() } }
        val vm = IdleViewModel(StubTimewCli(), timer, appState, detector)
        assertTrue(polled.await(10, TimeUnit.SECONDS))
        Thread.sleep(200) // the view model handles the answer after the detector returned it
        vm.cancel()
        return vm
    }

    @Test
    fun `an unavailable idle time is shown as such and keeps the stored setting`() {
        val vm = afterFirstPoll(idleMillis = null)
        assertFalse(vm.isAvailable)
        assertFalse(vm.isIdleDialogShowing)
        verify(exactly = 0) { appState.updateIdleDetectionEnabled(any()) }
    }

    @Test
    fun `an active user is available but not idle`() {
        val vm = afterFirstPoll(idleMillis = 0)
        assertTrue(vm.isAvailable)
        assertFalse(vm.isIdleDialogShowing)
    }

    @Test
    fun `the dialog opens at the threshold`() {
        val vm = afterFirstPoll(idleMillis = 300_000)
        assertTrue(vm.isIdleDialogShowing)
        assertEquals(5, vm.idleDurationMinutes)
    }

    @Test
    fun `without a timer the availability is known but no dialog opens`() {
        val vm = afterFirstPoll(idleMillis = 600_000, timerRunning = false)
        assertTrue(vm.isAvailable)
        assertFalse(vm.isIdleDialogShowing)
    }

    /** Leaves while the timer of task "a" runs, then discards the idle time while timew holds [current]. */
    private fun discardWhile(current: List<Interval>): List<String> {
        val timew = ScriptedTimew(dir, intervals = current)
        discardIdleTime(timew.cli())
        return timew.changes()
    }

    /** Runs [meanwhile] once the view model has begun to discard the idle time. */
    private fun discardIdleTime(cli: TimewCli, meanwhile: () -> Unit = {}) {
        val timer = mockk<TimerViewModel>(relaxed = true) {
            every { isRunning } returns true
            every { activeInterval } returns running
        }
        val vm = IdleViewModel(cli, timer, appState, IdleDetector { 300_000 })
        val deadline = System.nanoTime() + 10_000_000_000
        while (!vm.isIdleDialogShowing && System.nanoTime() < deadline) Thread.sleep(10)
        vm.discardIdleTime()
        meanwhile()
        while (vm.isIdleDialogShowing && System.nanoTime() < deadline) Thread.sleep(10)
        assertFalse(vm.isIdleDialogShowing)
        vm.cancel()
    }

    private fun ScriptedTimew.changes() =
        awaitCalls(1).filterNot { it.startsWith("export") }.map { it.substringBefore(" 20") }

    @Test
    fun `discarding idle time stops the timer that ran`() =
        assertEquals(listOf("stop", "modify end @1"), discardWhile(listOf(running)))

    @Test
    fun `discarding idle time leaves a timer alone that was started in the meantime`() =
        assertEquals(emptyList(), discardWhile(listOf(running.copy(start = running.start + 5.minutes, tags = listOf("b")))))

    @Test
    fun `discarding idle time leaves a later timer alone when the first one was stopped`() {
        val stopped = running.copy(id = 2, end = running.start + 5.minutes)
        val later = running.copy(start = running.start + 5.minutes, tags = listOf("b"))
        assertEquals(emptyList(), discardWhile(listOf(later, stopped)))
        assertEquals(emptyList(), discardWhile(listOf(stopped.copy(id = 1))))
    }

    @Test
    fun `the end is set before anything else can run`() = runBlocking {
        val queued = File(dir, "queued")
        val stopOnceQueued = "if [ \"$1\" = stop ]; then until [ -e '${queued.path}' ]; do sleep 0.01; done; fi"
        val timew = ScriptedTimew(dir, stopOnceQueued, intervals = listOf(running))
        val lockFile = File(dir, "timew.lock")
        val app = timew.cli(sharedLock = SharedLock(lockFile))
        val otherProgram = timew.cli(sharedLock = SharedLock(lockFile))

        val starts = mutableListOf<Job>()
        discardIdleTime(app) {
            val deadline = System.nanoTime() + 10_000_000_000
            while ("stop" !in timew.calls() && System.nanoTime() < deadline) Thread.sleep(10)
            // A command queued in the app itself is always next when the lock is let go between stop and modify.
            // The other program only asks now and then, so on its own it would get in between only sometimes
            starts += launch(Dispatchers.IO, CoroutineStart.UNDISPATCHED) { app.start(listOf("app")).getOrThrow() }
            starts += launch(Dispatchers.IO, CoroutineStart.UNDISPATCHED) { otherProgram.start(listOf("other")).getOrThrow() }
            queued.createNewFile()
        }
        starts.joinAll()

        val changes = timew.changes()
        assertEquals(listOf("stop", "modify end @1"), changes.take(2))
        assertEquals(setOf("start app", "start other"), changes.drop(2).toSet())
    }

    @Test
    fun `the duration grows until the user is back`() = runTest(UnconfinedTestDispatcher()) {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val timer = mockk<TimerViewModel> {
            every { isRunning } returns true
            every { activeInterval } returns null
        }
        val away = AtomicLong(300_000)
        val answers = AtomicInteger()
        val vm = IdleViewModel(StubTimewCli(), timer, appState, IdleDetector { away.get().also { answers.incrementAndGet() } })
        // The detector answers from another thread, so the test clock has to go on until the view model has handled it
        fun waitUntil(condition: () -> Boolean) {
            repeat(500) { if (!condition()) { Thread.sleep(10); testScheduler.advanceTimeBy(1_000) } }
            assertTrue(condition())
        }
        waitUntil { vm.idleDurationMinutes == 5L }
        away.set(900_000)
        waitUntil { vm.idleDurationMinutes == 15L }

        away.set(0)
        val before = answers.get()
        // The third answer is only asked for once the one before it was handled
        waitUntil { answers.get() >= before + 3 }
        assertEquals(15, vm.idleDurationMinutes)
        vm.cancel()
    }
}
