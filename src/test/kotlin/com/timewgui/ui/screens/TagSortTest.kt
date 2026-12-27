package com.timewgui.ui.screens

import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.tagUsage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class TagSortTest {

    private val start = Instant.parse("2026-02-27T08:00:00Z")
    private val usage = tagUsage(
        listOf(
            Interval(3, start, start + 5.hours, listOf("beta")),
            Interval(2, start + 6.hours, start + 7.hours, listOf("Alpha")),
            Interval(1, start + 8.hours, start + 10.hours, listOf("gamma")),
        )
    )

    private fun names(query: String, sort: TagSort) = usage.arranged(query, sort).map { it.name }

    @Test
    fun `sorts by time, last use and name`() {
        assertEquals(listOf("beta", "gamma", "Alpha"), names("", TagSort.TIME))
        assertEquals(listOf("gamma", "Alpha", "beta"), names("", TagSort.LAST_USED))
        assertEquals(listOf("Alpha", "beta", "gamma"), names("", TagSort.NAME))
    }

    @Test
    fun `search ignores case and surrounding spaces`() {
        assertEquals(listOf("Alpha"), names(" ALP ", TagSort.NAME))
    }
}
