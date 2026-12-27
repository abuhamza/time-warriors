package com.timewgui.ui.components

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class TimelineAxisTest {

    private val berlin = TimeZone.of("Europe/Berlin")

    private fun axis(date: String) = TimelineAxis(LocalDate.parse(date), berlin)

    private fun at(time: String): Instant = LocalDateTime.parse(time).toInstant(berlin)

    @Test
    fun `maps pixels to times and back`() {
        val axis = axis("2026-01-15")
        assertEquals(at("2026-01-15T06:00"), axis.toInstant(240f, 960f))
        assertEquals(240f, axis.toX(at("2026-01-15T06:00"), 960f))
        assertEquals(1.hours, axis.toDuration(40f, 960f))
    }

    @Test
    fun `positions outside the axis map to its ends`() {
        val axis = axis("2026-01-15")
        assertEquals(axis.start, axis.toInstant(-5f, 960f))
        assertEquals(axis.end, axis.toInstant(970f, 960f))
    }

    @Test
    fun `day that loses an hour ends at midnight and has no mark for that hour`() {
        val axis = axis("2026-03-29")
        assertEquals(23.hours, axis.end - axis.start)
        assertEquals(at("2026-03-30T00:00"), axis.end)
        assertEquals((0..24) - 2, axis.hours.map { it.first })
        assertEquals(at("2026-03-29T10:00"), axis.toInstant(90f, 230f))
    }

    @Test
    fun `day that gains an hour ends at midnight`() {
        val axis = axis("2026-10-25")
        assertEquals(25.hours, axis.end - axis.start)
        assertEquals((0..24).toList(), axis.hours.map { it.first })
        assertEquals(at("2026-10-25T10:00"), axis.toInstant(110f, 250f))
    }
}
