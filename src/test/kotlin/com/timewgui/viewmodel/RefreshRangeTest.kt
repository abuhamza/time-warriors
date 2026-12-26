package com.timewgui.viewmodel

import com.timewgui.domain.cli.ScriptedTimew
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class RefreshRangeTest {

    @TempDir
    lateinit var dir: File

    @BeforeTest
    fun setUp() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `refresh keeps a report's range until the timeline is shown again`() {
        val timew = ScriptedTimew(dir)
        val vm = TimelineViewModel(timew.cli())
        val day = "export ${vm.selectedDate}"
        val year = "export 2025-01-01 - 2026-01-01"

        timew.awaitCalls(1)
        vm.fetchForRange(LocalDate(2025, 1, 1), LocalDate(2025, 12, 31))
        timew.awaitCalls(2)
        vm.refreshIntervals()
        timew.awaitCalls(3)
        vm.switchViewMode(ViewMode.DAY)

        assertEquals(listOf(day, year, year, day), timew.awaitCalls(4))
    }
}
