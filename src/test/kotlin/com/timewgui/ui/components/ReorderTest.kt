package com.timewgui.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReorderTest {

    private val order = listOf("a", "b", "c", "d")

    /** Rows of 40 pixels each, below each other. */
    private val rows = order.mapIndexed { index, key -> RowBounds(key, index * 40f, index * 40f + 40f) }

    private fun drop(dragged: String, center: Float, visible: List<RowBounds> = rows) = dropTarget(order, visible, dragged, center)

    @Test
    fun `a row lands after the last one whose middle it has passed`() {
        assertEquals(Drop("c", after = true), drop("a", center = 101f))
        assertEquals(Drop("d", after = true), drop("a", center = 500f))
        assertEquals(Drop("a", after = true), drop("d", center = 59f))
        assertEquals(Drop("a", after = false), drop("d", center = 19f))
        assertEquals(Drop("a", after = false), drop("b", center = -50f))
    }

    @Test
    fun `a row that stays between its neighbours isn't moved`() {
        assertNull(drop("b", center = 60f))
        assertNull(drop("b", center = 99f))
        assertNull(drop("a", center = -20f))
        assertNull(drop("d", center = 400f))
        assertNull(dropTarget(listOf("a"), rows.take(1), "a", center = 200f))
    }

    @Test
    fun `a row can be dragged beyond what was visible at first`() {
        val scrolled = listOf(RowBounds("c", 0f, 40f), RowBounds("d", 40f, 80f))

        assertEquals(Drop("d", after = true), drop("a", center = 75f, visible = scrolled))
        // The place before the first visible row is that of the one after "b"
        assertEquals(Drop("c", after = false), drop("a", center = 5f, visible = scrolled))
        assertNull(drop("b", center = 5f, visible = scrolled))
    }

    @Test
    fun `the rows in between make room for the dragged one`() {
        fun steps(dragged: String, drop: Drop?) = order.map { stepOf(order, it, dragged, drop) }

        assertEquals(listOf(0, -1, -1, 0), steps("a", Drop("c", after = true)))
        assertEquals(listOf(0, 1, 1, 0), steps("d", Drop("a", after = true)))
        assertEquals(listOf(1, 1, 0, 0), steps("c", Drop("a", after = false)))
        assertEquals(listOf(0, 0, 0, 0), steps("b", null))
        assertEquals(listOf(0, 0, 0, 0), steps("gone", Drop("a", after = true)))
    }

    @Test
    fun `nothing is moved once the row is gone`() {
        assertNull(dropTarget(listOf("b", "c"), rows.drop(1).take(2), "a", center = 100f))
    }
}
