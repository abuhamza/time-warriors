package com.timewgui.ui.screens

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HoursInputTest {

    @Test
    fun `whole hours are shown without a decimal part`() {
        assertEquals("8", formatHoursInput(8.0))
        assertEquals("38.5", formatHoursInput(38.5))
    }

    @Test
    fun `every step of typing a decimal is kept as typed`() {
        listOf("3", "38", "38.", "38.5").forEach { assertEquals(it, sanitizeHoursInput(it)) }
    }

    @Test
    fun `comma is accepted as decimal separator`() {
        assertEquals("38.5", sanitizeHoursInput("38,5"))
    }

    @Test
    fun `second separator is rejected`() {
        assertNull(sanitizeHoursInput("38.5."))
        assertNull(sanitizeHoursInput("1.2,3"))
    }

    @Test
    fun `other characters are dropped`() {
        assertEquals("75", sanitizeHoursInput("7h5"))
    }
}
