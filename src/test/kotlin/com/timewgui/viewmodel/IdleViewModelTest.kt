package com.timewgui.viewmodel

import com.timewgui.domain.idle.IdleDetector
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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

@OptIn(ExperimentalCoroutinesApi::class)
class IdleViewModelTest {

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
