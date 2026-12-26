package com.timewgui.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class TagUsageTest {

    private fun interval(id: Int, start: String, end: String, vararg tags: String) =
        Interval(id, Instant.parse(start), Instant.parse(end), tags.toList())

    @Test
    fun `an interval counts in full for each of its tags`() {
        val old = interval(2, "2026-02-26T08:00:00Z", "2026-02-26T09:00:00Z", "docs")
        val new = interval(1, "2026-02-27T08:00:00Z", "2026-02-27T10:00:00Z", "docs", "api")

        val usage = tagUsage(listOf(old, new))

        assertEquals(listOf("api", "docs"), usage.map { it.name })
        assertEquals(listOf(2.hours, 3.hours), usage.map { it.total })
        assertEquals(listOf(new, old), usage.last().intervals)
    }

    @Test
    fun `untagged time belongs to no tag`() {
        assertEquals(emptyList(), tagUsage(listOf(interval(1, "2026-02-27T08:00:00Z", "2026-02-27T10:00:00Z"))))
    }
}
