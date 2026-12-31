package com.timewgui.ui.screens

import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.PeriodKind
import com.timewgui.domain.model.ReportPeriod
import com.timewgui.domain.model.ReportRow
import com.timewgui.domain.model.TagTotal
import com.timewgui.domain.model.TargetRules
import com.timewgui.domain.model.buildReport
import com.timewgui.domain.text.English
import com.timewgui.ui.components.endOfDay
import com.timewgui.ui.components.formatDay
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class ReportExportTest {
    private val home = File("home").absoluteFile

    private fun fileName(kind: PeriodKind, date: LocalDate) = reportFileName(ReportPeriod.containing(kind, date))

    @Test
    fun `names each kind of period`() {
        val date = LocalDate(2026, 3, 11)
        assertEquals("timew_summary_2026-03-11.pdf", fileName(PeriodKind.DAY, date))
        assertEquals("timew_summary_2026-WK11.pdf", fileName(PeriodKind.WEEK, date))
        assertEquals("timew_summary_2026-03.pdf", fileName(PeriodKind.MONTH, date))
        assertEquals("timew_summary_2026.pdf", fileName(PeriodKind.YEAR, date))
    }

    @Test
    fun `weeks around New Year use the year the week belongs to`() {
        assertEquals("timew_summary_2024-WK01.pdf", fileName(PeriodKind.WEEK, LocalDate(2024, 1, 1)))
        assertEquals("timew_summary_2025-WK01.pdf", fileName(PeriodKind.WEEK, LocalDate(2024, 12, 30)))
        assertEquals("timew_summary_2026-WK53.pdf", fileName(PeriodKind.WEEK, LocalDate(2026, 12, 28)))
    }

    private val week = ReportPeriod.containing(PeriodKind.WEEK, LocalDate(2026, 3, 2))
    private val rules = TargetRules(8.hours, 40.hours, DayOfWeek.entries.take(5).toSet(), emptyList(), LocalDate(2026, 1, 1))

    private fun report(vararg intervals: Interval) =
        buildReport(intervals.toList(), week, rules, LocalDate(2026, 3, 3), Instant.parse("2026-03-03T10:00:00Z"), TimeZone.UTC)

    private val tracked = report(
        Interval(1, Instant.parse("2026-03-01T23:00:00Z"), Instant.parse("2026-03-02T09:00:00Z"), listOf("a", "b"), "note"),
        Interval(2, Instant.parse("2026-03-03T08:00:00Z"), null)
    )

    @Test
    fun `exports the figures of the screen`() {
        val document = reportDocument(tracked, TimeZone.UTC, withOvertime = true, English)

        assertEquals("Report 2026-03-02 — 2026-03-08", document.title)
        assertEquals(
            listOf(
                ReportRow("2026-03-02", "00:00", "09:00", listOf("a", "b"), "9h", "note"),
                ReportRow("2026-03-03", "08:00", "—", emptyList(), "2h")
            ),
            document.rows
        )
        assertEquals("11h", document.total)
        assertEquals(listOf(TagTotal("a", "9h"), TagTotal("b", "9h"), TagTotal("Untagged", "2h")), document.tagTotals)
        assertEquals(
            listOf(
                "Days counted: 2026-03-02 — 2026-03-02",
                "Target time: 8h",
                "Worked time: 9h",
                "Overtime balance: +1h",
                "Not counted yet: 2026-03-03 with 2h of 8h"
            ),
            document.overtimeLines
        )
        assertEquals(emptyList(), reportDocument(tracked, TimeZone.UTC, withOvertime = false, English).overtimeLines)
    }

    @Test
    fun `explains the difference and the tags`() {
        assertEquals("+1h against the daily targets", differenceText(tracked, English))
        assertEquals(
            listOf(
                "Target 8h for 1 workday",
                "Today 2h of 8h, the missing 6h don't count yet",
                "Weekly target 40h, 29h to go"
            ),
            targetTexts(tracked, English)
        )
        val done = buildReport(emptyList(), week, rules, LocalDate(2026, 3, 8), Instant.parse("2026-03-08T10:00:00Z"), TimeZone.UTC)
        assertEquals("\u221240h against the target", differenceText(done, English))
        assertEquals(listOf("Weekly target 40h for 5 workdays"), targetTexts(done, English))
        assertEquals(
            "Entries with several tags count for each of them, so the tags add up to 20h, more than the 11h tracked.",
            tagNote(tracked, English)
        )
        assertNull(tagNote(report(), English))
    }

    @Test
    fun `says which days are compared`() {
        val monday = Interval(1, Instant.parse("2026-03-02T08:00:00Z"), Instant.parse("2026-03-02T10:00:00Z"))
        val thursday = Interval(2, Instant.parse("2026-03-05T08:00:00Z"), Instant.parse("2026-03-05T17:00:00Z"))
        fun firstLine(balanceStart: LocalDate?) = targetTexts(
            buildReport(
                listOf(monday, thursday), week, rules.copy(balanceStart = balanceStart),
                LocalDate(2026, 3, 8), Instant.parse("2026-03-08T10:00:00Z"), TimeZone.UTC
            ),
            English
        ).first()

        assertEquals("Target 16h for 2 workdays since ${formatDay(LocalDate(2026, 3, 5), English, 2026)}, 2h from before don't count", firstLine(LocalDate(2026, 3, 5)))
        assertEquals("Target 16h for 2 workdays with tracked time", firstLine(null))
    }

    @Test
    fun `an entry until midnight ends at 24 o'clock`() {
        val start = Instant.parse("2026-03-02T22:00:00Z")
        assertEquals("24:00", endOfDay(Instant.parse("2026-03-03T00:00:00Z"), start, TimeZone.UTC))
        assertEquals("23:59", endOfDay(Instant.parse("2026-03-02T23:59:00Z"), start, TimeZone.UTC))
        val midnight = Instant.parse("2026-03-03T00:00:00Z")
        assertEquals("00:00", endOfDay(Instant.parse("2026-03-03T00:00:30Z"), midnight, TimeZone.UTC))
    }

    @Test
    fun `resolves the directory setting against the home directory`() {
        val absolute = File("elsewhere").absoluteFile

        assertEquals(File(home, "TimewGUI/Exports"), resolveReportDir("", home))
        assertEquals(home, resolveReportDir("~", home))
        assertEquals(File(home, "Reports/time"), resolveReportDir("~/Reports/time", home))
        assertEquals(File(home, "Reports"), resolveReportDir("Reports", home))
        assertEquals(absolute, resolveReportDir(absolute.path, home))
    }
}
