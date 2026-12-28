package com.timewgui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.model.ExcludedDateRange
import com.timewgui.domain.model.ExclusionSource
import com.timewgui.domain.model.TargetRules
import com.timewgui.domain.model.mergedPerLabel
import com.timewgui.domain.system.SharedLock
import com.timewgui.domain.system.configFile
import com.timewgui.ui.navigation.Screen
import com.timewgui.ui.theme.AppTheme
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlinx.serialization.json.Json
import java.util.prefs.Preferences
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/** Something that went wrong. A message that [answersAction] stays until it is dismissed. */
data class Message(val text: String, val answersAction: Boolean)

class AppState {
    private val prefs = Preferences.userNodeForPackage(AppState::class.java)
    private val json = Json { ignoreUnknownKeys = true }

    init {
        // Settings of the removed AI features; the token is a credential, so don't leave it behind
        listOf("api_base_url", "api_token").forEach(prefs::remove)
    }

    var currentScreen: Screen by mutableStateOf(Screen.DASHBOARD)
        private set

    var sidebarExpanded: Boolean by mutableStateOf(prefs.getBoolean(PREF_SIDEBAR_EXPANDED, true))
        private set

    var theme: AppTheme by mutableStateOf(AppTheme.fromId(prefs.get(PREF_THEME, null)))
        private set

    /** Null follows the system. */
    var isDarkTheme: Boolean? by mutableStateOf(prefs.get(PREF_DARK_MODE, null)?.toBooleanStrictOrNull())
        private set

    /** Whether the savanna landscape matches the time of day or always shows the sunset. */
    var landscapeFollowsClock: Boolean by mutableStateOf(prefs.getBoolean(PREF_LANDSCAPE_FOLLOWS_CLOCK, true))
        private set

    /** Whether the desktop is dark, or null if it doesn't tell. */
    var systemIsDark: Boolean? by mutableStateOf(null)

    val isDark: Boolean get() = isDarkTheme ?: systemIsDark ?: false

    /** Shown one after the other. */
    private var messages: List<Message> by mutableStateOf(emptyList())
    val message: Message? get() = messages.firstOrNull()

    var idleDetectionEnabled: Boolean by mutableStateOf(prefs.getBoolean(PREF_IDLE_ENABLED, true))

    var idleThresholdMinutes: Int by mutableStateOf(prefs.getInt(PREF_IDLE_THRESHOLD, 5))

    var pdfReportDir: String by mutableStateOf(prefs.get(PREF_PDF_REPORT_DIR, ""))

    var dailyTargetHours: Double by mutableStateOf(prefs.getDouble(PREF_DAILY_TARGET, 8.0))

    var weeklyTargetHours: Double by mutableStateOf(prefs.getDouble(PREF_WEEKLY_TARGET, 40.0))

    var overtimeEnabled: Boolean by mutableStateOf(prefs.getBoolean(PREF_OVERTIME_ENABLED, false))

    /** Today as long as none is stored, so the balance would start over every day; see [overtimeStartDateMissing]. */
    var overtimeStartDate: LocalDate by mutableStateOf(loadOvertimeStartDate() ?: Clock.System.todayIn(TimeZone.currentSystemDefault()))

    /** Overtime was turned on by a version that didn't store the start date. The user has to say which day it should be. */
    var overtimeStartDateMissing: Boolean by mutableStateOf(overtimeEnabled && loadOvertimeStartDate() == null)
        private set

    var workdays: Set<DayOfWeek> by mutableStateOf(loadWorkdays())

    var defaultContextTags: List<String> by mutableStateOf(loadDefaultContextTags())

    var excludedDateRanges: List<ExcludedDateRange> by mutableStateOf(loadExcludedDateRanges())

    var absenceIoEnabled: Boolean by mutableStateOf(prefs.getBoolean(PREF_ABSENCE_IO_ENABLED, false))
    var absenceIoKeyId: String by mutableStateOf(prefs.get(PREF_ABSENCE_IO_KEY_ID, ""))
    var absenceIoKeySecret: String by mutableStateOf(prefs.get(PREF_ABSENCE_IO_KEY_SECRET, ""))
    var absenceIoLastSync: String by mutableStateOf(prefs.get(PREF_ABSENCE_IO_LAST_SYNC, ""))

    val timewCli: TimewCli = TimewCli(sharedLock = SharedLock(configFile("timew.lock"), 30.seconds))

    /** Day the timeline opens with, null for today. */
    var timelineDate: LocalDate? = null
        private set

    /** Whether the settings were opened to set up the overtime balance. */
    var settingUpOvertime: Boolean = false
        private set

    fun navigateTo(screen: Screen) {
        timelineDate = null
        settingUpOvertime = false
        currentScreen = screen
    }

    fun setUpOvertime() {
        navigateTo(Screen.SETTINGS)
        settingUpOvertime = true
    }

    fun openTimeline(date: LocalDate) {
        navigateTo(Screen.TIMELINE)
        timelineDate = date
    }

    fun updateLandscapeFollowsClock(follows: Boolean) {
        landscapeFollowsClock = follows
        prefs.putBoolean(PREF_LANDSCAPE_FOLLOWS_CLOCK, follows)
    }

    fun toggleSidebar() {
        sidebarExpanded = !sidebarExpanded
        prefs.putBoolean(PREF_SIDEBAR_EXPANDED, sidebarExpanded)
    }

    /** Width and height the window had last. */
    val windowSize: Pair<Int, Int>
        get() = prefs.getInt(PREF_WINDOW_WIDTH, 1200) to prefs.getInt(PREF_WINDOW_HEIGHT, 800)

    fun saveWindowSize(width: Int, height: Int) {
        prefs.putInt(PREF_WINDOW_WIDTH, width)
        prefs.putInt(PREF_WINDOW_HEIGHT, height)
    }

    fun updateTheme(newTheme: AppTheme) {
        theme = newTheme
        prefs.put(PREF_THEME, newTheme.id)
    }

    /** Null follows the system. */
    fun updateDarkTheme(dark: Boolean?) {
        isDarkTheme = dark
        if (dark == null) prefs.remove(PREF_DARK_MODE) else prefs.put(PREF_DARK_MODE, dark.toString())
    }

    fun updatePdfReportDir(path: String) {
        pdfReportDir = path.trim()
        prefs.put(PREF_PDF_REPORT_DIR, pdfReportDir)
    }

    fun updateIdleDetectionEnabled(enabled: Boolean) {
        idleDetectionEnabled = enabled
        prefs.putBoolean(PREF_IDLE_ENABLED, enabled)
    }

    fun updateIdleThresholdMinutes(minutes: Int) {
        idleThresholdMinutes = minutes.coerceIn(1, 120)
        prefs.putInt(PREF_IDLE_THRESHOLD, idleThresholdMinutes)
    }

    fun updateDailyTargetHours(hours: Double) {
        dailyTargetHours = hours.coerceIn(0.0, 24.0)
        prefs.putDouble(PREF_DAILY_TARGET, dailyTargetHours)
    }

    fun updateWeeklyTargetHours(hours: Double) {
        weeklyTargetHours = hours.coerceIn(0.0, 168.0)
        prefs.putDouble(PREF_WEEKLY_TARGET, weeklyTargetHours)
    }

    fun updateOvertimeEnabled(enabled: Boolean) {
        overtimeEnabled = enabled
        prefs.putBoolean(PREF_OVERTIME_ENABLED, enabled)
        if (enabled && loadOvertimeStartDate() == null) {
            updateOvertimeStartDate(Clock.System.todayIn(TimeZone.currentSystemDefault()))
        }
    }

    fun updateOvertimeStartDate(date: LocalDate) {
        overtimeStartDate = date
        overtimeStartDateMissing = false
        prefs.put(PREF_OVERTIME_START_DATE, date.toString())
    }

    fun updateWorkdays(days: Set<DayOfWeek>) {
        workdays = days
        prefs.put(PREF_WORKDAYS, days.joinToString(",") { (it.ordinal + 1).toString() })
    }

    fun updateDefaultContextTags(tags: List<String>) {
        defaultContextTags = tags
        prefs.put(PREF_DEFAULT_CONTEXT_TAGS, encodeTags(tags))
        runCatching { prefs.flush() } // Java tries again later
    }

    fun addExcludedDateRange(range: ExcludedDateRange) {
        excludedDateRanges = excludedDateRanges + range
        persistExcludedDateRanges()
    }

    /** Adds many days off at once. Neighbouring days with the same label become one range. */
    fun addExcludedDates(dates: List<LocalDate>, label: String) {
        updateExcludedDateRanges((excludedDateRanges + dates.map { ExcludedDateRange(it, it, label) }).mergedPerLabel())
    }

    fun removeExcludedDateRange(range: ExcludedDateRange) {
        excludedDateRanges = excludedDateRanges - range
        persistExcludedDateRanges()
    }

    fun updateExcludedDateRanges(ranges: List<ExcludedDateRange>) {
        excludedDateRanges = ranges
        persistExcludedDateRanges()
    }

    fun updateAbsenceIoEnabled(enabled: Boolean) {
        absenceIoEnabled = enabled
        prefs.putBoolean(PREF_ABSENCE_IO_ENABLED, enabled)
    }

    fun updateAbsenceIoKeyId(id: String) {
        absenceIoKeyId = id
        prefs.put(PREF_ABSENCE_IO_KEY_ID, id)
    }

    fun updateAbsenceIoKeySecret(secret: String) {
        absenceIoKeySecret = secret
        prefs.put(PREF_ABSENCE_IO_KEY_SECRET, secret)
    }

    fun updateAbsenceIoLastSync(timestamp: String) {
        absenceIoLastSync = timestamp
        prefs.put(PREF_ABSENCE_IO_LAST_SYNC, timestamp)
    }

    private fun loadOvertimeStartDate(): LocalDate? =
        runCatching { LocalDate.parse(prefs.get(PREF_OVERTIME_START_DATE, "")) }.getOrNull()

    private fun loadWorkdays(): Set<DayOfWeek> {
        val raw = prefs.get(PREF_WORKDAYS, null)
        // Empty means that the user has no fixed workdays
        return if (raw == null) {
            setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        } else {
            raw.split(",").mapNotNull { s ->
                val isoDay = s.trim().toIntOrNull() ?: return@mapNotNull null
                DayOfWeek.entries.getOrNull(isoDay - 1)
            }.toSet()
        }
    }

    private fun loadDefaultContextTags(): List<String> = decodeTags(prefs.get(PREF_DEFAULT_CONTEXT_TAGS, ""))

    private fun loadExcludedDateRanges(): List<ExcludedDateRange> {
        val raw = prefs.getLongText(PREF_EXCLUDED_DATE_RANGES)
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<ExcludedDateRange>>(raw)
        }.getOrElse { emptyList() }
    }

    private fun persistExcludedDateRanges() {
        val encoded = json.encodeToString(kotlinx.serialization.builtins.ListSerializer(ExcludedDateRange.serializer()), excludedDateRanges)
        prefs.putLongText(PREF_EXCLUDED_DATE_RANGES, encoded)
    }

    /** The hours to reach, and since when. */
    fun targetRules() = TargetRules(
        daily = dailyTargetHours.hours,
        weekly = weeklyTargetHours.hours,
        workdays = workdays,
        daysOff = excludedDateRanges,
        balanceStart = overtimeStartDate.takeIf { overtimeEnabled }
    )

    /** [answersAction] if something failed that the user has just asked for. That doesn't wait for other messages. */
    fun showError(text: String, answersAction: Boolean = true) {
        val (same, others) = messages.partition { it.text == text }
        val answers = answersAction || same.any { it.answersAction }
        messages = (others + Message(text, answers)).sortedByDescending { it.answersAction }
    }

    fun clear(message: Message) {
        messages = messages - message
    }

    companion object {
        private const val PREF_THEME = "theme"
        private const val PREF_DARK_MODE = "dark_mode"
        private const val PREF_SIDEBAR_EXPANDED = "sidebar_expanded"
        private const val PREF_WINDOW_WIDTH = "window_width"
        private const val PREF_WINDOW_HEIGHT = "window_height"
        private const val PREF_LANDSCAPE_FOLLOWS_CLOCK = "landscape_follows_clock"
        private const val PREF_IDLE_ENABLED = "idle_detection_enabled"
        private const val PREF_IDLE_THRESHOLD = "idle_threshold_minutes"
        private const val PREF_DAILY_TARGET = "daily_target_hours"
        private const val PREF_WEEKLY_TARGET = "weekly_target_hours"
        private const val PREF_DEFAULT_CONTEXT_TAGS = "default_context_tags"
        private const val PREF_OVERTIME_ENABLED = "overtime_enabled"
        private const val PREF_OVERTIME_START_DATE = "overtime_start_date"
        private const val PREF_PDF_REPORT_DIR = "pdf_report_dir"
        private const val PREF_WORKDAYS = "workdays"
        private const val PREF_EXCLUDED_DATE_RANGES = "excluded_date_ranges"
        private const val PREF_ABSENCE_IO_ENABLED = "absence_io_enabled"
        private const val PREF_ABSENCE_IO_KEY_ID = "absence_io_key_id"
        private const val PREF_ABSENCE_IO_KEY_SECRET = "absence_io_key_secret"
        private const val PREF_ABSENCE_IO_LAST_SYNC = "absence_io_last_sync"
    }
}

/** Reads a text of any length. Older versions stored it in [key] alone, which is the same as a single part. */
private fun Preferences.getLongText(key: String): String =
    generateSequence(0) { it + 1 }.map { get(partKey(key, it), null) }.takeWhile { it != null }.joinToString("")

/** Splits [text], because one preference value may only have 8,192 characters. */
private fun Preferences.putLongText(key: String, text: String) {
    val parts = mutableListOf<String>()
    var start = 0
    while (start < text.length || parts.isEmpty()) {
        var end = minOf(start + Preferences.MAX_VALUE_LENGTH, text.length)
        // Half of a surrogate pair can't be stored
        if (end < text.length && text[end - 1].isHighSurrogate()) end--
        parts += text.substring(start, end)
        start = end
    }
    parts.forEachIndexed { index, part -> put(partKey(key, index), part) }
    generateSequence(parts.size) { it + 1 }.takeWhile { get(partKey(key, it), null) != null }.forEach { remove(partKey(key, it)) }
}

private fun partKey(key: String, index: Int) = if (index == 0) key else "${key}_$index"
