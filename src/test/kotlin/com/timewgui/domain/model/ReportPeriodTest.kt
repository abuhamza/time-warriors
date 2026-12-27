package com.timewgui.domain.model

import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReportPeriodTest {
    private fun period(kind: PeriodKind) = ReportPeriod.containing(kind, LocalDate(2024, 12, 31))

    @Test
    fun `covers whole calendar periods`() {
        assertEquals(LocalDate(2024, 12, 31) to LocalDate(2024, 12, 31), period(PeriodKind.DAY).let { it.start to it.end })
        assertEquals(LocalDate(2024, 12, 30) to LocalDate(2025, 1, 5), period(PeriodKind.WEEK).let { it.start to it.end })
        assertEquals(LocalDate(2024, 12, 1) to LocalDate(2024, 12, 31), period(PeriodKind.MONTH).let { it.start to it.end })
        assertEquals(LocalDate(2024, 1, 1) to LocalDate(2024, 12, 31), period(PeriodKind.YEAR).let { it.start to it.end })
    }

    @Test
    fun `neighbours follow each other without a gap`() {
        val february = ReportPeriod.containing(PeriodKind.MONTH, LocalDate(2025, 3, 15)).previous
        assertEquals(LocalDate(2025, 2, 28), february.end)
        for (kind in PeriodKind.entries) {
            assertEquals(period(kind), period(kind).next.previous)
            assertTrue(LocalDate(2025, 1, 6) !in period(kind))
        }
    }
}
