package com.timewgui.viewmodel

import com.timewgui.domain.cli.ScriptedTimew
import com.timewgui.domain.model.PeriodKind
import com.timewgui.domain.model.ReportPeriod
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReportViewModelTest {
    @TempDir
    lateinit var dir: File

    private val today = LocalDate(2026, 12, 26)

    @Test
    fun `loads the whole period including its last day`() = runTest {
        val timew = ScriptedTimew(dir, intervals = emptyList())
        val vm = ReportViewModel(timew.cli())

        vm.load(vm.period(today))

        assertEquals(listOf("export 2026-12-21 - 2026-12-28"), timew.calls())
        assertEquals(vm.period(today), vm.loaded?.period)
    }

    @Test
    fun `a failed load keeps the last report and says why`() = runTest {
        val stub = StubTimewCli()
        val vm = ReportViewModel(stub)
        val week = vm.period(today)
        vm.load(week)

        stub.exportResult = Result.failure(Exception("broken"))
        vm.load(week.previous)
        assertEquals("broken", vm.error?.english)
        assertEquals(week, vm.loaded?.period)

        vm.load(week.previous)
        assertEquals("broken", vm.error?.english)

        stub.exportResult = Result.success(emptyList())
        vm.load(week.previous)
        assertNull(vm.error)
        assertEquals(week.previous, vm.loaded?.period)
    }

    @Test
    fun `the current period follows today and a past one stays`() {
        val vm = ReportViewModel(StubTimewCli())
        val nextWeek = LocalDate(2026, 12, 28)
        vm.show(vm.period(today), today)
        assertEquals(nextWeek, vm.period(nextWeek).start)

        vm.show(vm.period(today).previous, today)
        assertEquals(LocalDate(2026, 12, 14), vm.period(nextWeek).start)

        vm.show(PeriodKind.MONTH)
        assertEquals(ReportPeriod(PeriodKind.MONTH, LocalDate(2026, 12, 1)), vm.period(today))
    }
}
