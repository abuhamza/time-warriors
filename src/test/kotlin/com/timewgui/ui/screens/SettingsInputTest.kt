package com.timewgui.ui.screens

import com.timewgui.domain.model.ExcludedDateRange
import com.timewgui.ui.components.calendarWeeks
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsInputTest {

    private val day = LocalDate(2026, 11, 24)

    private fun reason(parsed: Parsed<*>): String = assertIs<Parsed.Invalid>(parsed).reason

    @Test
    fun `whole hours are shown without a decimal part`() {
        assertEquals("8", formatHoursInput(8.0))
        assertEquals("38.5", formatHoursInput(38.5))
    }

    @Test
    fun `hours take a dot or a comma`() {
        listOf("38.5", "38,5", " 38.5 ").forEach { assertEquals(Parsed.Valid(38.5), parseHours(it, 168)) }
        assertEquals(Parsed.Valid(0.0), parseHours("0", 24))
        assertEquals(Parsed.Valid(24.0), parseHours("24", 24))
    }

    @Test
    fun `hours that no day has or that are no number are refused`() {
        assertEquals("Enter 0 to 24 hours.", reason(parseHours("99", 24)))
        listOf("", ".", "1.2,3", "7h5", "-1", "NaN", "1e1").forEach {
            assertEquals("Enter a number such as 7.5.", reason(parseHours(it, 24)), it)
        }
    }

    @Test
    fun `idle minutes stay between 1 and 120`() {
        assertEquals(Parsed.Valid(1), parseIdleMinutes("1"))
        assertEquals(Parsed.Valid(120), parseIdleMinutes("120"))
        listOf("0", "121", "", "5.5", "-3", "99999999999").forEach { assertIs<Parsed.Invalid>(parseIdleMinutes(it), it) }
    }

    @Test
    fun `days can be typed in several ways`() {
        listOf(
            "24 Nov 2026", "24 november 2026", "Tue 24 Nov 2026", "Tue, 24. Nov. 2026", "24.11.2026", "24. 11. 2026", "2026-11-24", " 2026-11-24 "
        ).forEach { assertEquals(Parsed.Valid(day), parseDay(it), it) }
        assertEquals(Parsed.Valid(day), parseDay(formatDayInput(day)))
    }

    @Test
    fun `impossible, unclear and far away days are refused`() {
        listOf("", "24 Nov", "24/11/2026", "24 Xyz 2026", "tomorrow", "2026-11").forEach {
            assertEquals("Write the day like 24 Nov 2026 or 24.11.2026.", reason(parseDay(it)), it)
        }
        listOf("31 Feb 2026", "2026-13-01", "0.1.2026").forEach { assertEquals("This day doesn\u2019t exist.", reason(parseDay(it)), it) }
        listOf("24.11.1026", "24.11.2126").forEach { assertEquals("Enter a day between 2000 and 2099.", reason(parseDay(it)), it) }
    }

    @Test
    fun `the start date is today or earlier`() {
        assertEquals(Parsed.Valid(day), parseStartDate("24.11.2026", today = day))
        assertEquals("The start date can\u2019t be in the future.", reason(parseStartDate("25.11.2026", today = day)))
        assertIs<Parsed.Invalid>(parseStartDate("25", today = day))
    }

    @Test
    fun `days off are a single day or a range`() {
        assertEquals(ExcludedDateRange(day, day, "Vacation"), parseDaysOff("24.11.2026", " ", " Vacation ", emptyList()).range)
        assertEquals(ExcludedDateRange(day, LocalDate(2026, 12, 1)), parseDaysOff("24.11.2026", "1.12.2026", "", emptyList()).range)
    }

    @Test
    fun `wrong days off say which field is wrong`() {
        parseDaysOff("x", "", "", emptyList()).let {
            assertNull(it.range)
            assertEquals("Write the day like 24 Nov 2026 or 24.11.2026.", it.firstError)
            assertNull(it.lastError)
        }
        assertEquals("The last day is before the first.", parseDaysOff("24.11.2026", "23.11.2026", "", emptyList()).lastError)
        parseDaysOff("24.11.2026", "31.2.2027", "", emptyList()).let {
            assertNull(it.firstError)
            assertEquals("This day doesn\u2019t exist.", it.lastError)
        }
    }

    @Test
    fun `days that are all off already are not added again`() {
        val existing = listOf(ExcludedDateRange(day, LocalDate(2026, 11, 25)), ExcludedDateRange(LocalDate(2026, 11, 26), LocalDate(2026, 11, 26)))
        assertEquals("Already in the list of days off.", parseDaysOff("24.11.2026", "26.11.2026", "", existing).firstError)
        assertEquals(LocalDate(2026, 11, 27), parseDaysOff("24.11.2026", "27.11.2026", "", existing).range?.end)
    }

    @Test
    fun `report folder can't be a file`() {
        val file = File.createTempFile("settings", ".txt").apply { deleteOnExit() }
        assertIs<Parsed.Invalid>(parseReportFolder(file.path))
        assertIs<Parsed.Invalid>(parseReportFolder("${file.path}/reports"))
        assertEquals(Parsed.Valid(file.parent), parseReportFolder(" ${file.parent} "))
        assertEquals(Parsed.Valid("${file.parent}/not/there/yet"), parseReportFolder("${file.parent}/not/there/yet"))
        assertEquals(Parsed.Valid(""), parseReportFolder(" "))
    }

    @Test
    fun `last sync is shown as a day and time`() {
        assertTrue(formatLastSync("2020-12-26 14:05") == "Sat 26 Dec 2020, 14:05")
        assertNull(formatLastSync(""))
    }

    @Test
    fun `calendar starts on Monday and always has six weeks`() {
        val weeks = calendarWeeks(day)
        assertEquals(6, weeks.size)
        assertTrue(weeks.all { it.size == 7 && it.first().dayOfWeek == DayOfWeek.MONDAY })
        assertTrue(LocalDate(2026, 11, 1) in weeks.first() && LocalDate(2026, 11, 30) in weeks[5])
    }
}
