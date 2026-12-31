package com.timewgui.ui.screens

import com.timewgui.domain.model.ExcludedDateRange
import com.timewgui.domain.text.English
import com.timewgui.domain.text.French
import com.timewgui.domain.text.Language
import com.timewgui.ui.components.calendarWeeks
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsInputTest {

    private val day = LocalDate(2026, 11, 24)

    private fun reason(parsed: Parsed<*>): String = assertIs<Parsed.Invalid>(parsed).reason.english

    @Test
    fun `whole hours are shown without a decimal part`() {
        assertEquals("8", formatHoursInput(8.0, English))
        assertEquals("38.5", formatHoursInput(38.5, English))
        (Language.entries - Language.ENGLISH).forEach { assertEquals("38,5", formatHoursInput(38.5, it.texts), it.name) }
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
        ).forEach { assertEquals(Parsed.Valid(day), parseDay(it, English), it) }
        assertEquals(Parsed.Valid(day), parseDay(formatDayInput(day, English), English))
    }

    @Test
    fun `impossible, unclear and far away days are refused`() {
        listOf("", "24 Nov", "24/11/2026", "24 Xyz 2026", "tomorrow", "2026-11").forEach {
            assertEquals("Write the day like 24 Nov 2026 or 24.11.2026.", reason(parseDay(it, English)), it)
        }
        listOf("31 Feb 2026", "2026-13-01", "0.1.2026").forEach { assertEquals("This day doesn\u2019t exist.", reason(parseDay(it, English)), it) }
        listOf("24.11.1026", "24.11.2126").forEach { assertEquals("Enter a day between 2000 and 2099.", reason(parseDay(it, English)), it) }
    }

    @Test
    fun `a day that the app wrote is read back in every language`() {
        val year = generateSequence(LocalDate(2026, 1, 1)) { it.plus(DatePeriod(days = 1)) }.takeWhile { it.year == 2026 }.toList()
        assertEquals(365, year.size)
        for (writer in Language.entries) for (reader in Language.entries) for (written in year) {
            val text = formatDayInput(written, writer.texts)
            assertEquals(Parsed.Valid(written), parseDay(text, reader.texts), "$text in $reader")
        }
    }

    @Test
    fun `days can be typed with the month names of every language`() {
        val typed = mapOf(
            "24 Nov 2026" to day, "24.11.2026" to day, "2026-11-24" to day, "24 de noviembre de 2026" to day, "24 de nov. de 2026" to day,
            "terça-feira, 24 de novembro de 2026" to day, "1er janvier 2027" to LocalDate(2027, 1, 1), "3 juin 2026" to LocalDate(2026, 6, 3),
            "3 juil. 2026" to LocalDate(2026, 7, 3), "24 aout 2026" to LocalDate(2026, 8, 24), "24 August 2026" to LocalDate(2026, 8, 24),
            "1º de janeiro de 2027" to LocalDate(2027, 1, 1), "24 de noviembre del 2026" to day,
            "Donnerstag, 24. September 2026" to LocalDate(2026, 9, 24), "2 M\u00e4rz 2026" to LocalDate(2026, 3, 2),
            "2 Ma\u0308rz 2026" to LocalDate(2026, 3, 2), "2 marz 2026" to LocalDate(2026, 3, 2)
        )
        for (language in Language.entries) for ((text, expected) in typed) {
            assertEquals(Parsed.Valid(expected), parseDay(text, language.texts), "$text in $language")
        }
        for (language in Language.entries) listOf("3 jui 2026", "24 Xyz 2026", "3 ju 2026", "3 novel 2026").forEach {
            assertEquals("Write the day like 24 Nov 2026 or 24.11.2026.", reason(parseDay(it, language.texts)), "$it in $language")
        }
    }

    @Test
    fun `slashes are only read where the day always comes first`() {
        for (language in Language.entries - Language.ENGLISH) {
            assertEquals(Parsed.Valid(day), parseDay("24/11/2026", language.texts), language.name)
            assertIs<Parsed.Invalid>(parseDay("11/24/2026", language.texts), language.name)
        }
        listOf("24/11/2026", "11/24/2026").forEach { assertIs<Parsed.Invalid>(parseDay(it, English), it) }
    }

    @Test
    fun `no month name means another month in another language`() {
        for (language in Language.entries) {
            val dates = language.texts.dates
            for (names in listOf(dates.months, dates.monthsShort)) names.forEachIndexed { i, name -> assertEquals(i + 1, monthOf(name), "$name in $language") }
        }
    }

    @Test
    fun `a change of language rewrites only days that the app wrote`() {
        assertEquals("mar. 24 nov. 2026", rewriteDay("Tue 24 Nov 2026", English, French))
        listOf("24 Nov 2026", "Tue 24 Nov 20", "abc", "").forEach { assertEquals(it, rewriteDay(it, English, French)) }
    }

    @Test
    fun `the start date is today or earlier`() {
        assertEquals(Parsed.Valid(day), parseStartDate("24.11.2026", English, today = day))
        assertEquals("The start date can\u2019t be in the future.", reason(parseStartDate("25.11.2026", English, today = day)))
        assertIs<Parsed.Invalid>(parseStartDate("25", English, today = day))
    }

    @Test
    fun `days off are a single day or a range`() {
        assertEquals(ExcludedDateRange(day, day, "Vacation"), parseDaysOff("24.11.2026", " ", " Vacation ", emptyList(), English).range)
        assertEquals(ExcludedDateRange(day, LocalDate(2026, 12, 1)), parseDaysOff("24.11.2026", "1.12.2026", "", emptyList(), English).range)
    }

    @Test
    fun `wrong days off say which field is wrong`() {
        parseDaysOff("x", "", "", emptyList(), English).let {
            assertNull(it.range)
            assertEquals("Write the day like 24 Nov 2026 or 24.11.2026.", it.firstError?.english)
            assertNull(it.lastError?.english)
        }
        assertEquals("The last day is before the first.", parseDaysOff("24.11.2026", "23.11.2026", "", emptyList(), English).lastError?.english)
        parseDaysOff("24.11.2026", "31.2.2027", "", emptyList(), English).let {
            assertNull(it.firstError?.english)
            assertEquals("This day doesn\u2019t exist.", it.lastError?.english)
        }
    }

    @Test
    fun `days that are all off already are not added again`() {
        val existing = listOf(ExcludedDateRange(day, LocalDate(2026, 11, 25)), ExcludedDateRange(LocalDate(2026, 11, 26), LocalDate(2026, 11, 26)))
        assertEquals("Already in the list of days off.", parseDaysOff("24.11.2026", "26.11.2026", "", existing, English).firstError?.english)
        assertEquals(LocalDate(2026, 11, 27), parseDaysOff("24.11.2026", "27.11.2026", "", existing, English).range?.end)
    }

    @Test
    fun `last sync is shown as a day and time`() {
        assertTrue(formatLastSync("2020-12-26 14:05", English) == "Sat 26 Dec 2020, 14:05")
        assertNull(formatLastSync("", English))
    }

    @Test
    fun `calendar starts on Monday and always has six weeks`() {
        val weeks = calendarWeeks(day)
        assertEquals(6, weeks.size)
        assertTrue(weeks.all { it.size == 7 && it.first().dayOfWeek == DayOfWeek.MONDAY })
        assertTrue(LocalDate(2026, 11, 1) in weeks.first() && LocalDate(2026, 11, 30) in weeks[5])
    }
}
