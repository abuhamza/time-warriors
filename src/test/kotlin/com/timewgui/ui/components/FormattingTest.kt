package com.timewgui.ui.components

import com.timewgui.domain.text.English
import com.timewgui.domain.text.French
import com.timewgui.domain.text.German
import com.timewgui.domain.text.Language
import com.timewgui.domain.text.Portuguese
import com.timewgui.domain.text.Spanish
import com.timewgui.domain.text.Texts
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class FormattingTest {

    @Test
    fun `signed durations`() {
        assertEquals("+1h 20m", formatSignedDuration(80.minutes))
        assertEquals("\u221245m", formatSignedDuration((-45).minutes))
        assertEquals("0m", formatSignedDuration(Duration.ZERO))
        assertEquals("0m", formatSignedDuration((-30).seconds))
    }

    @Test
    fun `days name the year only when it differs`() {
        assertEquals("Sat 26 Dec", formatDay(LocalDate(2026, 12, 26), English, currentYear = 2026))
        assertEquals("Fri 26 Dec 2025", formatDay(LocalDate(2025, 12, 26), English, currentYear = 2026))
    }

    @Test
    fun `each language writes dates in its own way`() {
        fun written(texts: Texts) = listOf(
            formatDay(LocalDate(2026, 12, 26), texts, 2026), formatDay(LocalDate(2025, 12, 26), texts, 2026),
            formatDay(LocalDate(2027, 1, 1), texts, 2026), texts.dates.monthYear(LocalDate(2026, 12, 1))
        )
        assertEquals(listOf("sam. 26 déc.", "ven. 26 déc. 2025", "ven. 1er janv. 2027", "décembre 2026"), written(French))
        assertEquals(listOf("Sa. 26. Dez.", "Fr. 26. Dez. 2025", "Fr. 1. Jan. 2027", "Dezember 2026"), written(German))
        assertEquals(listOf("sáb 26 dic", "vie 26 dic 2025", "vie 1 ene 2027", "diciembre de 2026"), written(Spanish))
        assertEquals(
            listOf("sáb., 26 de dez.", "sex., 26 de dez. de 2025", "sex., 1 de jan. de 2027", "dezembro de 2026"), written(Portuguese)
        )
    }

    @Test
    fun `a week is written once per month and with the year only on request`() {
        val (monday, sunday) = LocalDate(2026, 12, 21) to LocalDate(2026, 12, 27)
        assertEquals(
            listOf("21 – 27 Dec", "21. – 27. Dez.", "21 – 27 dic", "21 – 27 déc.", "21 – 27 de dez."),
            Language.entries.map { it.texts.dates.week(monday, sunday, withYear = false) }
        )
        assertEquals(
            listOf("28 Dec – 3 Jan 2027", "28. Dez. – 3. Jan. 2027", "28 dic – 3 ene 2027", "28 déc. – 3 janv. 2027", "28 de dez. – 3 de jan. de 2027"),
            Language.entries.map { it.texts.dates.week(LocalDate(2026, 12, 28), LocalDate(2027, 1, 3), withYear = true) }
        )
    }

    @Test
    fun `start time accepts one or two digit hours that have passed`() {
        val now = LocalTime.of(14, 30)
        assertEquals(LocalTime.of(9, 5), parseStartTime("9:05", now))
        assertEquals(LocalTime.of(9, 5), parseStartTime(" 09:05 ", now))
        assertEquals(LocalTime.of(14, 30), parseStartTime("14:30", now))
        listOf("14:31", "24:00", "9:5", "9", "now", "").forEach { assertNull(parseStartTime(it, now), it) }
    }
}
