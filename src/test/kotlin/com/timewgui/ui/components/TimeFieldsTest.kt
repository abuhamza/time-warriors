package com.timewgui.ui.components

import com.timewgui.domain.model.Interval
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class TimeFieldsTest {

    private fun at(time: String) = Instant.parse("2026-01-${time}Z")
    private fun interval(start: String, end: String?) = Interval(1, at(start), end?.let(::at), listOf("docs"))

    private fun read(
        start: String,
        end: String?,
        edited: Interval? = null,
        others: List<Interval> = emptyList(),
        now: Instant = at("20T12:00:00")
    ) = readTimes(start, end, edited?.start, edited?.end, LocalDate(2026, 1, 15), others, now, TimeZone.UTC)

    @Test
    fun `clock times have a colon and one or two digits for the hour`() {
        assertEquals(LocalTime(9, 5), parseClockTime(" 9:05 "))
        assertEquals(LocalTime(23, 59), parseClockTime("23:59"))
        listOf("", "9.30", "24:00", "9:5", "9:60", "930").forEach { assertNull(parseClockTime(it), it) }
    }

    @Test
    fun `unreadable times are reported on their own field`() {
        assertNotNull(read("9.30", "10:00").startError)
        assertNull(read("9.30", "10:00").endError)
        assertNotNull(read("9:30", "").endError)
        assertNull(read("9:30", "").startError)
    }

    @Test
    fun `24 00 is the end of the day the interval starts on`() {
        listOf("00:00", "09:00", "22:00").forEach { start ->
            val times = read(start, "24:00")
            assertTrue(times.isValid, start)
            assertEquals(at("16T00:00:00"), times.end, start)
        }
        assertNotNull(read("24:00", "09:00").startError)
        assertNotNull(read("22:00", "24:00", now = at("15T23:00:00")).endError)
    }

    @Test
    fun `unchanged times keep their seconds`() {
        val edited = interval("15T08:00:30", "15T09:00:45")
        val times = read("08:00", "09:00", edited)
        assertEquals(edited.start to edited.end, times.start to times.end)
        assertEquals(at("15T10:00:00"), read("08:00", "10:00", edited).end)
    }

    @Test
    fun `times that read like a neighbour's edge meet it exactly`() {
        val others = listOf(interval("15T08:00:00", "15T09:00:45"), interval("15T11:00:20", "15T12:00:00"))
        val times = read("09:00", "11:00", others = others)
        assertTrue(times.isValid)
        assertEquals(at("15T09:00:45") to at("15T11:00:20"), times.start to times.end)
    }

    @Test
    fun `the end of an interval past midnight stays on the next day`() {
        val overnight = interval("15T22:00:00", "16T01:00:00")
        assertEquals(at("16T02:00:00"), read("22:00", "02:00", overnight).end)
        assertEquals(at("15T23:30:00"), read("22:00", "23:30", overnight).end)
        assertTrue(read("22:00", "02:00", overnight).isValid)
    }

    @Test
    fun `an end shortly after midnight is on the next day, an earlier one by day is a mistake`() {
        val late = read("22:00", "00:30")
        assertEquals(at("16T00:30:00"), late.end)
        assertTrue(late.isValid)
        assertNotNull(read("09:00", "08:00").endError)
        assertNotNull(read("09:00", "09:00").endError)
    }

    @Test
    fun `an interval of several days keeps its last day`() {
        val long = interval("15T08:00:00", "18T09:00:00")
        assertEquals(at("18T10:00:00"), read("08:00", "10:00", long).end)
        assertTrue(read("08:00", "10:00", long).isValid)
    }

    @Test
    fun `new times can't be in the future`() {
        val now = at("15T10:00:00")
        assertNotNull(read("09:00", "10:30", now = now).endError)
        assertNotNull(read("10:30", null, interval("15T09:00:00", null), now = now).startError)
        val planned = interval("15T09:00:00", "15T11:00:00")
        assertTrue(read("08:30", "11:00", planned, now = now).isValid)
    }

    @Test
    fun `overlaps are reported where they are`() {
        val others = listOf(interval("15T10:00:00", "15T11:00:00"))
        assertNotNull(read("10:30", "12:00", others = others).startError)
        assertNotNull(read("09:00", "10:30", others = others).endError)
        assertNotNull(read("09:00", "12:00", others = others).endError)
        assertNotNull(read("09:00", null, interval("15T11:30:00", null), others).startError)
        assertTrue(read("09:00", "10:00", others = others).isValid)
        assertTrue(read("11:00", "12:00", others = others).isValid)
    }

    @Test
    fun `an overlap names the other interval`() {
        val docs = interval("15T10:00:00", "15T11:00:00")
        fun startError(other: Interval) = read("10:30", "12:00", others = listOf(other)).startError?.english
        // The test's time zone is the system's here, as the message shows local times
        val (start, end) = formatInstantToTime(docs.start) to formatInstantToTime(docs.end!!)
        assertEquals("Overlaps docs, $start – $end.", startError(docs))
        assertEquals("Overlaps an untagged interval, $start – $end.", startError(docs.copy(tags = emptyList())))
        assertEquals("Overlaps docs, $start – now.", startError(docs.copy(end = null)))
    }

    @Test
    fun `nothing can be added after the start of a running timer`() {
        assertNotNull(read("11:00", "12:00", others = listOf(interval("15T10:00:00", null))).startError)
    }
}
