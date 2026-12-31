package com.timewgui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.model.ExcludedDateRange
import com.timewgui.domain.model.ExclusionSource
import com.timewgui.domain.model.TargetRules
import com.timewgui.domain.model.mergedPerLabel
import com.timewgui.domain.settings.SettingKeys
import com.timewgui.domain.settings.StoredSettings
import com.timewgui.domain.settings.encodeTags
import com.timewgui.domain.settings.orToday
import com.timewgui.domain.settings.putLongText
import com.timewgui.domain.system.SharedLock
import com.timewgui.domain.system.configFile
import com.timewgui.domain.text.Language
import com.timewgui.domain.text.Phrase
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
data class Message(val text: Phrase, val answersAction: Boolean)

class AppState(val systemLanguage: Language = Language.ofSystem()) {
    private val prefs = Preferences.userNodeForPackage(AppState::class.java)
    private val stored = StoredSettings { prefs }

    /** Whether the app has been started before. Known only until something is stored, so nothing may come before it. */
    private val usedBefore = runCatching { prefs.keys().isNotEmpty() }.getOrDefault(false)

    init {
        if (!usedBefore) prefs.putBoolean(PREF_LANGUAGE_NOTE_SEEN, true)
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
    var chosenLanguage: Language? by mutableStateOf(Language.ofCode(prefs.get(PREF_LANGUAGE, null)))
        private set

    val language: Language get() = chosenLanguage ?: systemLanguage

    private var languageNoteSeen: Boolean by mutableStateOf(prefs.getBoolean(PREF_LANGUAGE_NOTE_SEEN, false))

    /** After an update the app may suddenly speak another language. Says so once, and where to change it. */
    val showLanguageNote: Boolean get() = !languageNoteSeen && chosenLanguage == null && systemLanguage != Language.ENGLISH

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

    /** Whether AI apps may use the time records. */
    var aiAccess: Boolean by mutableStateOf(stored.aiAccess)
        private set

    var dailyTargetHours: Double by mutableStateOf(stored.dailyTargetHours)

    var weeklyTargetHours: Double by mutableStateOf(stored.weeklyTargetHours)

    var overtimeEnabled: Boolean by mutableStateOf(stored.overtimeEnabled)

    /** Today as long as none is stored, so the balance would start over every day; see [overtimeStartDateMissing]. */
    var overtimeStartDate: LocalDate by mutableStateOf(stored.overtimeStartDate.orToday())

    /** Overtime was turned on by a version that didn't store the start date. The user has to say which day it should be. */
    var overtimeStartDateMissing: Boolean by mutableStateOf(overtimeEnabled && stored.overtimeStartDate == null)
        private set

    var workdays: Set<DayOfWeek> by mutableStateOf(stored.workdays)

    var defaultContextTags: List<String> by mutableStateOf(stored.defaultContextTags)

    var excludedDateRanges: List<ExcludedDateRange> by mutableStateOf(stored.excludedDateRanges)

    var absenceIoEnabled: Boolean by mutableStateOf(stored.absenceIoEnabled)
    var absenceIoKeyId: String by mutableStateOf(prefs.get(PREF_ABSENCE_IO_KEY_ID, ""))
    var absenceIoKeySecret: String by mutableStateOf(prefs.get(PREF_ABSENCE_IO_KEY_SECRET, ""))
    var absenceIoLastSync: String by mutableStateOf(stored.absenceIoLastSync)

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

    fun updateLanguage(language: Language?) {
        chosenLanguage = language
        if (language == null) prefs.remove(PREF_LANGUAGE) else prefs.put(PREF_LANGUAGE, language.code)
        dismissLanguageNote()
    }

    fun dismissLanguageNote() {
        languageNoteSeen = true
        prefs.putBoolean(PREF_LANGUAGE_NOTE_SEEN, true)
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
        pdfReportDir = path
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

    fun updateAiAccess(enabled: Boolean) {
        aiAccess = enabled
        prefs.putBoolean(SettingKeys.AI_ACCESS, enabled)
        flush()
    }

    fun updateDailyTargetHours(hours: Double) {
        dailyTargetHours = hours.coerceIn(0.0, 24.0)
        prefs.putDouble(SettingKeys.DAILY_TARGET, dailyTargetHours)
        flush()
    }

    fun updateWeeklyTargetHours(hours: Double) {
        weeklyTargetHours = hours.coerceIn(0.0, 168.0)
        prefs.putDouble(SettingKeys.WEEKLY_TARGET, weeklyTargetHours)
        flush()
    }

    fun updateOvertimeEnabled(enabled: Boolean) {
        overtimeEnabled = enabled
        prefs.putBoolean(SettingKeys.OVERTIME_ENABLED, enabled)
        if (enabled && stored.overtimeStartDate == null) {
            updateOvertimeStartDate(Clock.System.todayIn(TimeZone.currentSystemDefault()))
        }
        flush()
    }

    fun updateOvertimeStartDate(date: LocalDate) {
        overtimeStartDate = date
        overtimeStartDateMissing = false
        prefs.put(SettingKeys.OVERTIME_START_DATE, date.toString())
        flush()
    }

    fun updateWorkdays(days: Set<DayOfWeek>) {
        workdays = days
        prefs.put(SettingKeys.WORKDAYS, days.joinToString(",") { (it.ordinal + 1).toString() })
        flush()
    }

    fun updateDefaultContextTags(tags: List<String>) {
        defaultContextTags = tags
        prefs.put(SettingKeys.DEFAULT_CONTEXT_TAGS, encodeTags(tags))
        flush()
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
        prefs.putBoolean(SettingKeys.ABSENCE_IO_ENABLED, enabled)
        flush()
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
        prefs.put(SettingKeys.ABSENCE_IO_LAST_SYNC, timestamp)
        flush()
    }

    private fun persistExcludedDateRanges() {
        val encoded = Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(ExcludedDateRange.serializer()), excludedDateRanges)
        prefs.putLongText(SettingKeys.EXCLUDED_DATE_RANGES, encoded)
        flush()
    }

    /** Other programs read these settings, so they are written at once. */
    private fun flush() {
        runCatching { prefs.flush() } // Java tries again later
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
    fun showError(text: Phrase, answersAction: Boolean = true) {
        val (same, others) = messages.partition { it.text == text }
        val answers = answersAction || same.any { it.answersAction }
        messages = (others + Message(text, answers)).sortedByDescending { it.answersAction }
    }

    fun clear(message: Message) {
        messages = messages - message
    }

    companion object {
        private const val PREF_LANGUAGE = "language"
        private const val PREF_LANGUAGE_NOTE_SEEN = "language_note_seen"
        private const val PREF_THEME = "theme"
        private const val PREF_DARK_MODE = "dark_mode"
        private const val PREF_SIDEBAR_EXPANDED = "sidebar_expanded"
        private const val PREF_WINDOW_WIDTH = "window_width"
        private const val PREF_WINDOW_HEIGHT = "window_height"
        private const val PREF_LANDSCAPE_FOLLOWS_CLOCK = "landscape_follows_clock"
        private const val PREF_IDLE_ENABLED = "idle_detection_enabled"
        private const val PREF_IDLE_THRESHOLD = "idle_threshold_minutes"
        private const val PREF_PDF_REPORT_DIR = "pdf_report_dir"
        private const val PREF_ABSENCE_IO_KEY_ID = "absence_io_key_id"
        private const val PREF_ABSENCE_IO_KEY_SECRET = "absence_io_key_secret"
    }
}
