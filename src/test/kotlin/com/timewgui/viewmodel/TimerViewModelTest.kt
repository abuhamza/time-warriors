package com.timewgui.viewmodel

import com.timewgui.domain.cli.ScriptedTimew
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

@OptIn(ExperimentalCoroutinesApi::class)
class TimerViewModelTest {

    @TempDir
    lateinit var dir: File

    private val errors = CopyOnWriteArrayList<String>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun stopWhenTimewRefuses(export: String) {
        val timew = ScriptedTimew(dir, "[ \"$1\" = stop ] && echo 'refused' && exit 255\necho '$export'")
        val vm = TimerViewModel(timew.cli()) { errors += it }
        timew.awaitCalls(1)
        vm.stopTimer()
        timew.awaitCalls(4) // initial export, stop, state check, refresh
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
        assertEquals(listOf("timew stop failed: refused"), errors)
    }
}
