package com.timewgui.ui.screens

import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class ReportExportTest {
    private val home = File("home").absoluteFile

    @Test
    fun `names each kind of period`() {
        assertEquals("timew_summary_2026-03-09.pdf", reportFileName(ReportRange.Today, LocalDate(2026, 3, 9)))
        assertEquals("timew_summary_2026-WK11.pdf", reportFileName(ReportRange.Week, LocalDate(2026, 3, 9)))
        assertEquals("timew_summary_2026-03.pdf", reportFileName(ReportRange.Month, LocalDate(2026, 3, 1)))
        assertEquals("timew_summary_2026.pdf", reportFileName(ReportRange.Year, LocalDate(2026, 1, 1)))
    }

    @Test
    fun `weeks around New Year use the year the week belongs to`() {
        assertEquals("timew_summary_2024-WK01.pdf", reportFileName(ReportRange.Week, LocalDate(2024, 1, 1)))
        assertEquals("timew_summary_2025-WK01.pdf", reportFileName(ReportRange.Week, LocalDate(2024, 12, 30)))
        assertEquals("timew_summary_2026-WK53.pdf", reportFileName(ReportRange.Week, LocalDate(2026, 12, 28)))
    }

    @Test
    fun `a past period keeps the name it had while it was current`() {
        val week = LocalDate(2024, 12, 30)
        val month = LocalDate(2026, 11, 1)
        val year = LocalDate(2025, 1, 1)
        assertEquals(reportFileName(ReportRange.Week, week), reportFileName(ReportRange.LastWeek, week))
        assertEquals(reportFileName(ReportRange.Month, month), reportFileName(ReportRange.LastMonth, month))
        assertEquals(reportFileName(ReportRange.Year, year), reportFileName(ReportRange.LastYear, year))
    }

    @Test
    fun `resolves the directory setting against the home directory`() {
        val absolute = File("elsewhere").absoluteFile

        assertEquals(home, resolveReportDir("", home))
        assertEquals(home, resolveReportDir("~", home))
        assertEquals(File(home, "Reports/time"), resolveReportDir("~/Reports/time", home))
        assertEquals(File(home, "Reports"), resolveReportDir("Reports", home))
        assertEquals(absolute, resolveReportDir(absolute.path, home))
    }
}
