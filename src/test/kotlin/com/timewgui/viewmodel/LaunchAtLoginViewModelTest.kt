package com.timewgui.viewmodel

import com.timewgui.domain.system.LaunchAtLogin
import com.timewgui.domain.system.autostartEntry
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
import kotlin.test.assertContains
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LaunchAtLoginViewModelTest {

    @TempDir
    lateinit var dir: File

    private val errors = CopyOnWriteArrayList<String>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(DirectDispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(autostart: File) =
        LaunchAtLoginViewModel(LaunchAtLogin(autostartEntry(autostart), "/opt/timewgui/bin/TimewGUI")) { errors += it.english }

    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 10_000_000_000
        while (!condition() && System.nanoTime() < deadline) Thread.sleep(10)
        assertTrue(condition())
    }

    @Test
    fun `the switch follows the file on disk`() {
        val vm = viewModel(dir)
        assertFalse(vm.isEnabled)
        vm.updateEnabled(true)
        await { vm.isEnabled }
        File(dir, "com.timewgui.desktop").delete()
        vm.refresh()
        await { !vm.isEnabled }
        assertTrue(errors.isEmpty())
    }

    @Test
    fun `a failure reaches the user and leaves the switch off`() {
        val vm = viewModel(File(dir, "autostart").apply { writeText("") })
        vm.updateEnabled(true)
        await { errors.isNotEmpty() }
        assertContains(errors.first(), "Failed to change launch at login")
        assertFalse(vm.isEnabled)
    }
}
