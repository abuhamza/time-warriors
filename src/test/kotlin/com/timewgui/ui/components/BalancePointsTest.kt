package com.timewgui.ui.components

import com.timewgui.domain.model.DailyOvertimeEntry
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class BalancePointsTest {

    private fun day(day: Int, worked: Duration, workday: Boolean = true) = DailyOvertimeEntry(
        date = LocalDate(2026, 3, day),
        worked = worked,
        target = if (workday) 8.hours else Duration.ZERO,
        isWorkday = workday,
        overtime = (worked - if (workday) 8.hours else Duration.ZERO).coerceAtLeast(Duration.ZERO),
        deficit = if (workday) (8.hours - worked).coerceAtLeast(Duration.ZERO) else Duration.ZERO,
    )

    @Test
    fun `balance adds up day by day`() {
        val points = balancePoints(listOf(day(2, 9.hours), day(3, 7.hours + 30.minutes), day(7, 1.hours, workday = false)))
        assertEquals(listOf(1.hours, 30.minutes, 90.minutes), points.map { it.balance })
    }

    @Test
    fun `days before the shown range still count`() {
        val points = balancePoints(listOf(day(2, 10.hours), day(3, 8.hours), day(4, 7.hours)), maxDays = 2)
        assertEquals(listOf(2.hours, 1.hours), points.map { it.balance })
    }

    @Test
    fun `only past workdays without time are doubtful`() {
        val today = LocalDate(2026, 3, 4)
        val points = balancePoints(listOf(day(2, Duration.ZERO), day(3, 1.minutes), day(4, Duration.ZERO)))
        assertEquals(listOf(true, false, false), points.map { it.isDoubtful(today) })
        assertFalse(balancePoints(listOf(day(1, Duration.ZERO, workday = false))).single().isDoubtful(today))
        assertTrue(balancePoints(emptyList()).isEmpty())
    }

    @Test
    fun `without a target nothing can be missing`() {
        assertFalse(day(2, Duration.ZERO).copy(target = Duration.ZERO, deficit = Duration.ZERO).isMissing(LocalDate(2026, 3, 4)))
    }
}
