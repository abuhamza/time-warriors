package com.timewgui.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class TimelineGapTest {

    private val nine = Instant.parse("2026-01-15T09:00:00Z")
    private val ten = Instant.parse("2026-01-15T10:00:00Z")
    private val eleven = Instant.parse("2026-01-15T11:00:00Z")

    @Test
    fun `gap in the past is unchanged`() = assertEquals(nine to ten, capGap(nine, ten, null, now = eleven))

    @Test
    fun `gap reaching into the future ends now`() = assertEquals(nine to ten, capGap(nine, eleven, null, now = ten))

    @Test
    fun `gap entirely in the future is dropped`() = assertNull(capGap(ten, eleven, null, now = nine))

    @Test
    fun `gap starting now is dropped`() = assertNull(capGap(ten, eleven, null, now = ten))

    @Test
    fun `empty gap is dropped`() = assertNull(capGap(nine, nine, null, now = ten))

    @Test
    fun `gap before a running timer is unchanged`() = assertEquals(nine to ten, capGap(nine, ten, ten, now = eleven))

    @Test
    fun `gap after a running timer is dropped`() = assertNull(capGap(ten, eleven, nine, now = eleven))
}
