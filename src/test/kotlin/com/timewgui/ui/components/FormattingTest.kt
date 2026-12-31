package com.timewgui.ui.components

import com.timewgui.domain.text.English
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
    fun `start time accepts one or two digit hours that have passed`() {
        val now = LocalTime.of(14, 30)
        assertEquals(LocalTime.of(9, 5), parseStartTime("9:05", now))
        assertEquals(LocalTime.of(9, 5), parseStartTime(" 09:05 ", now))
        assertEquals(LocalTime.of(14, 30), parseStartTime("14:30", now))
        listOf("14:31", "24:00", "9:5", "9", "now", "").forEach { assertNull(parseStartTime(it, now), it) }
    }
}
