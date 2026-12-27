package com.timewgui.viewmodel

import com.timewgui.domain.model.ExcludedDateRange
import com.timewgui.domain.model.ExclusionSource
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import java.util.prefs.Preferences
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock

class OvertimeSettingsTest {

    private val prefs = Preferences.userNodeForPackage(AppState::class.java)
    private val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
    private val monday = LocalDate(2025, 1, 6)

    @BeforeTest
    fun setUp() = prefs.clear()

    @Test
    fun `turning overtime on stores the start date`() {
        AppState().updateOvertimeEnabled(true)
        assertEquals(today.toString(), prefs.get("overtime_start_date", null))
        assertFalse(AppState().overtimeStartDateMissing)
    }

    @Test
    fun `turning overtime off and on again keeps the start date`() {
        AppState().apply {
            updateOvertimeStartDate(monday)
            updateOvertimeEnabled(false)
            updateOvertimeEnabled(true)
        }
        assertEquals(monday, AppState().overtimeStartDate)
    }

    @Test
    fun `a missing start date is reported until the user sets one`() {
        prefs.putBoolean("overtime_enabled", true)
        val state = AppState()
        assertTrue(state.overtimeStartDateMissing)
        assertEquals(null, prefs.get("overtime_start_date", null))
        state.updateOvertimeStartDate(monday)
        assertFalse(state.overtimeStartDateMissing)
    }

    @Test
    fun `no workdays at all is remembered`() {
        assertEquals(5, AppState().workdays.size)
        AppState().updateWorkdays(emptySet())
        assertEquals(emptySet(), AppState().workdays)
        AppState().updateWorkdays(setOf(DayOfWeek.SUNDAY))
        assertEquals(setOf(DayOfWeek.SUNDAY), AppState().workdays)
    }

    @Test
    fun `neighbouring days off become one range per reason and source`() {
        val synced = ExcludedDateRange(monday.plus(DatePeriod(days = 5)), monday.plus(DatePeriod(days = 6)), "Vacation", ExclusionSource.ABSENCE_IO)
        AppState().apply {
            addExcludedDateRange(synced)
            addExcludedDates((0..4).map { monday.plus(DatePeriod(days = it)) }.reversed(), "Vacation")
            addExcludedDates(listOf(monday.plus(DatePeriod(days = 7))), "Vacation")
            addExcludedDates(listOf(monday.plus(DatePeriod(days = 8))), "Sick")
        }
        val stored = AppState().excludedDateRanges
        assertEquals(listOf(5, 2, 1, 1), stored.map { (it.end.toEpochDays() - it.start.toEpochDays()).toInt() + 1 })
        assertEquals(synced, stored[1])
        assertEquals(listOf("Vacation", "Vacation", "Vacation", "Sick"), stored.map { it.label })
    }

    @Test
    fun `any number of days off can be stored, also with characters outside the basic plane`() {
        // Every second day, so that nothing can be merged
        val days = (0 until 600).map { monday.plus(DatePeriod(days = it * 2)) }
        for (padding in 0..3) {
            val label = "x".repeat(padding) + "\uD83C\uDFD6\uD83C\uDFD6\uD83C\uDFD6"
            AppState().apply {
                updateExcludedDateRanges(emptyList())
                addExcludedDates(days, label)
            }
            assertEquals(days.map { ExcludedDateRange(it, it, label) }, AppState().excludedDateRanges)
            assertTrue(prefs.keys().filter { it.startsWith("excluded_date_ranges") }.none { prefs.get(it, "").last().isHighSurrogate() })
        }
        AppState().updateExcludedDateRanges(emptyList())
        assertEquals(listOf("excluded_date_ranges"), prefs.keys().filter { it.startsWith("excluded_date_ranges") })
        assertEquals(emptyList(), AppState().excludedDateRanges)
    }

    @Test
    fun `days off of older versions are still read`() {
        prefs.put("excluded_date_ranges", """[{"start":"2025-01-06","end":"2025-01-07","label":"Holiday"}]""")
        assertEquals(listOf(ExcludedDateRange(monday, monday.plus(DatePeriod(days = 1)), "Holiday")), AppState().excludedDateRanges)
    }
}
