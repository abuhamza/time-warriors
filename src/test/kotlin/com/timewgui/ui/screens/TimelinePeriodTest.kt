package com.timewgui.ui.screens

import com.timewgui.domain.model.Interval
import com.timewgui.domain.text.English
import com.timewgui.ui.components.GapProposal
import com.timewgui.ui.components.shownHours
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class TimelinePeriodTest {

    private val day = LocalDate(2026, 1, 15)
    private fun at(time: String) = Instant.parse("2026-01-$time:00Z")
    private fun interval(start: String, end: String?) = Interval(1, at(start), end?.let(::at))

    @Test
    fun `a week names its first and last day`() {
        assertEquals("21 – 27 Dec", formatWeek(LocalDate(2026, 12, 21), English, 2026))
        assertEquals("30 Nov – 6 Dec", formatWeek(LocalDate(2026, 11, 30), English, 2026))
        assertEquals("28 Dec – 3 Jan 2027", formatWeek(LocalDate(2026, 12, 28), English, 2026))
        assertEquals("21 – 27 Dec 2026", formatWeek(LocalDate(2026, 12, 21), English, 2027))
    }

    @Test
    fun `today is offered from the last interval until now`() {
        val now = at("15T12:00")
        val morning = listOf(interval("15T08:00", "15T09:00"))
        assertEquals(GapProposal(day, at("15T09:00"), now), proposeInterval(day, morning, now, TimeZone.UTC))
        assertEquals(GapProposal(day, at("15T09:00"), null), proposeInterval(day, morning, at("16T12:00"), TimeZone.UTC))
        assertEquals(GapProposal(day, null, null), proposeInterval(day, emptyList(), now, TimeZone.UTC))
        assertEquals(
            GapProposal(day, null, null),
            proposeInterval(day, morning + interval("15T10:00", null), now, TimeZone.UTC)
        )
    }

    @Test
    fun `hours grow with what was tracked outside the working day`() {
        val nextDay = LocalDate(2026, 1, 16)
        assertEquals(7..19, shownHours(mapOf(day to listOf(interval("15T08:00", "15T09:00"))), TimeZone.UTC))
        assertEquals(5..19, shownHours(mapOf(day to listOf(interval("15T05:30", "15T09:00"))), TimeZone.UTC))
        val overnight = interval("15T22:00", "16T01:30")
        assertEquals(7..24, shownHours(mapOf(day to listOf(overnight)), TimeZone.UTC))
        assertEquals(0..24, shownHours(mapOf(day to listOf(overnight), nextDay to listOf(overnight)), TimeZone.UTC))
    }
}
