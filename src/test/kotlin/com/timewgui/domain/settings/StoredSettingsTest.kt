package com.timewgui.domain.settings

import com.timewgui.InMemoryPreferences
import com.timewgui.domain.model.ExcludedDateRange
import com.timewgui.domain.model.ExclusionSource
import com.timewgui.domain.model.TargetRules
import com.timewgui.viewmodel.AppState
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.util.prefs.BackingStoreException
import java.util.prefs.Preferences
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

class StoredSettingsTest {

    private val prefs = Preferences.userNodeForPackage(AppState::class.java)
    private val monday = LocalDate(2025, 1, 6)
    private val weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)

    /** Every second day, so that nothing can be merged. */
    private val daysOff = (0 until 300).map { monday.plus(DatePeriod(days = it * 2)) }
        .map { ExcludedDateRange(it, it, "Vacation", ExclusionSource.ABSENCE_IO) }

    @BeforeTest
    fun setUp() = prefs.clear()

    @Test
    fun `AI access is off by default`() {
        assertFalse(StoredSettings.ofApp().aiAccess)
        assertFalse(AppState().aiAccess)
    }

    @Test
    fun `what AppState stores is read back`() {
        val settings = StoredSettings.ofApp()
        AppState().apply {
            updateAiAccess(true)
            updateDailyTargetHours(6.5)
            updateWeeklyTargetHours(32.0)
            updateWorkdays(setOf(DayOfWeek.MONDAY, DayOfWeek.SATURDAY))
            updateExcludedDateRanges(daysOff)
            updateDefaultContextTags(listOf("Meier, Schmidt", "docs"))
            updateOvertimeEnabled(true)
            updateOvertimeStartDate(monday)
            updateAbsenceIoEnabled(true)
            updateAbsenceIoLastSync("2025-01-06T09:00:00Z")
        }

        assertTrue(prefs.get("excluded_date_ranges_1", null) != null)
        assertTrue(settings.refresh())
        assertTrue(settings.aiAccess)
        assertEquals(6.5, settings.dailyTargetHours)
        assertEquals(32.0, settings.weeklyTargetHours)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.SATURDAY), settings.workdays)
        assertEquals(daysOff, settings.excludedDateRanges)
        assertEquals(listOf("Meier, Schmidt", "docs"), settings.defaultContextTags)
        assertTrue(settings.overtimeEnabled)
        assertEquals(monday, settings.overtimeStartDate)
        assertTrue(settings.absenceIoEnabled)
        assertEquals("2025-01-06T09:00:00Z", settings.absenceIoLastSync)
        assertTrue(AppState().aiAccess)
    }

    @Test
    fun `target rules are the same in both`() {
        val state = AppState().apply {
            updateDailyTargetHours(7.0)
            updateWeeklyTargetHours(35.0)
            updateExcludedDateRanges(daysOff.take(2))
            updateOvertimeStartDate(monday)
        }
        val settings = StoredSettings.ofApp()
        // Overtime is off, so the stored start date doesn't count
        assertEquals(monday, settings.overtimeStartDate)
        assertEquals(TargetRules(7.hours, 35.hours, weekdays, daysOff.take(2), balanceStart = null), settings.targetRules())
        assertEquals(state.targetRules(), settings.targetRules())

        state.updateOvertimeEnabled(true)
        assertEquals(monday, settings.targetRules().balanceStart)
        assertEquals(state.targetRules(), settings.targetRules())

        // Older versions turned overtime on without storing a start date
        prefs.remove("overtime_start_date")
        assertNull(settings.overtimeStartDate)
        assertEquals(Clock.System.todayIn(TimeZone.currentSystemDefault()), settings.targetRules().balanceStart)
        assertEquals(AppState().targetRules(), settings.targetRules())
    }

    @Test
    fun `without a stored node defaults apply and none is created`() {
        val path = prefs.absolutePath()
        prefs.removeNode()
        Preferences.userRoot().flush()

        val settings = StoredSettings.ofApp()
        assertTrue(settings.refresh())
        assertFalse(settings.aiAccess)
        assertEquals(8.0, settings.dailyTargetHours)
        assertEquals(40.0, settings.weeklyTargetHours)
        assertEquals(weekdays, settings.workdays)
        assertEquals(emptyList(), settings.excludedDateRanges)
        assertEquals(emptyList(), settings.defaultContextTags)
        assertFalse(settings.overtimeEnabled)
        assertNull(settings.overtimeStartDate)
        assertFalse(settings.absenceIoEnabled)
        assertEquals("", settings.absenceIoLastSync)
        assertFalse(Preferences.userRoot().nodeExists(path))

        // The app may run for the first time while the other program is already running
        AppState().updateAiAccess(true)
        assertTrue(settings.aiAccess)
    }

    @Test
    fun `the node is the one the app has always used`() {
        // A different node would lose the settings of every user
        assertEquals("/com/timewgui/viewmodel", prefs.absolutePath())
        prefs.putBoolean("ai_access", true)
        assertTrue(StoredSettings.ofApp().aiAccess)
    }

    /** As they are on the disk of users: a changed name or form would lose their settings. */
    @Test
    fun `stored names and forms are still read`() {
        fun stored(vararg values: Pair<String, String>): StoredSettings {
            prefs.clear()
            values.forEach { (key, value) -> prefs.put(key, value) }
            return StoredSettings.ofApp()
        }

        val settings = stored(
            "ai_access" to "true",
            "daily_target_hours" to "6.5",
            "weekly_target_hours" to "32.0",
            "workdays" to "1,2,3",
            "default_context_tags" to """["Meier, Schmidt","docs"]""",
            "excluded_date_ranges" to """[{"start":"2025-01-06","end":"2025-01-07","label":"Holiday"}]""",
            "overtime_enabled" to "true",
            "overtime_start_date" to "2025-01-06",
            "absence_io_enabled" to "true",
            "absence_io_last_sync" to "2025-01-06T09:00:00Z"
        )
        val holiday = ExcludedDateRange(monday, monday.plus(DatePeriod(days = 1)), "Holiday")
        assertTrue(settings.aiAccess)
        assertEquals(6.5, settings.dailyTargetHours)
        assertEquals(32.0, settings.weeklyTargetHours)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY), settings.workdays)
        assertEquals(listOf("Meier, Schmidt", "docs"), settings.defaultContextTags)
        assertEquals(listOf(holiday), settings.excludedDateRanges)
        assertTrue(settings.overtimeEnabled)
        assertEquals(monday, settings.overtimeStartDate)
        assertTrue(settings.absenceIoEnabled)
        assertEquals("2025-01-06T09:00:00Z", settings.absenceIoLastSync)

        val older = stored(
            // No fixed workdays
            "workdays" to "",
            "default_context_tags" to "docs,design system",
            "excluded_date_ranges" to """[{"start":"2025-01-06","end":"2025-01-07",""",
            "excluded_date_ranges_1" to """"label":"Holiday","source":"ABSENCE_IO"}]"""
        )
        assertEquals(emptySet(), older.workdays)
        assertEquals(listOf("docs", "design system"), older.defaultContextTags)
        assertEquals(listOf(holiday.copy(source = ExclusionSource.ABSENCE_IO)), older.excludedDateRanges)
    }

    @Test
    fun `values that can't be parsed fall back to the defaults`() {
        listOf("ai_access", "daily_target_hours", "overtime_start_date", "excluded_date_ranges").forEach { prefs.put(it, "?") }
        val settings = StoredSettings.ofApp()
        assertFalse(settings.aiAccess)
        assertEquals(8.0, settings.dailyTargetHours)
        assertNull(settings.overtimeStartDate)
        assertEquals(emptyList(), settings.excludedDateRanges)
    }

    @Test
    fun `refresh sees every change that another process makes`() {
        assumeTrue(
            System.getProperty("os.name") == "Linux" && Preferences.userRoot() !is InMemoryPreferences,
            "needs preferences in files that another process can change"
        )
        prefs.putBoolean("ai_access", false)
        prefs.flush()
        val settings = StoredSettings.ofApp()
        assertFalse(settings.aiAccess)

        for (enabled in listOf(true, false, true, false)) {
            storeInAnotherProcess(enabled)
            assertTrue(settings.refresh())
            assertEquals(enabled, settings.aiAccess)
        }
    }

    private fun storeInAnotherProcess(aiAccess: Boolean) {
        val userRoot = System.getProperty("java.util.prefs.userRoot")
        val process = ProcessBuilder(
            File(System.getProperty("java.home"), "bin/java").path,
            "-Djava.util.prefs.userRoot=$userRoot", "-cp", System.getProperty("java.class.path"),
            WritingProcess::class.java.name, prefs.absolutePath(), aiAccess.toString()
        ).inheritIO().start()
        assertEquals(0, process.waitFor())
    }

    @Test
    fun `refresh tells when the settings can't be read`() {
        assertFalse(StoredSettings { throw BackingStoreException("locked") }.refresh())

        val removed = Preferences.userRoot().node("/com/timewgui/removed")
        removed.removeNode()
        assertFalse(StoredSettings { removed }.refresh())
    }
}

/** Stores a value for AI access, as the app does while another program reads the settings. */
object WritingProcess {
    @JvmStatic
    fun main(args: Array<String>) {
        val node = Preferences.userRoot().node(args[0])
        node.put("ai_access", args[1])
        node.flush()
    }
}
