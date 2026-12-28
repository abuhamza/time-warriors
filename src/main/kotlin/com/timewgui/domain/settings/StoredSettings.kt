package com.timewgui.domain.settings

import com.timewgui.domain.model.ExcludedDateRange
import com.timewgui.domain.model.TargetRules
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.prefs.Preferences
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

/** The names of the settings that the app writes and [StoredSettings] reads. */
internal object SettingKeys {
    const val AI_ACCESS = "ai_access"
    const val DAILY_TARGET = "daily_target_hours"
    const val WEEKLY_TARGET = "weekly_target_hours"
    const val WORKDAYS = "workdays"
    const val EXCLUDED_DATE_RANGES = "excluded_date_ranges"
    const val DEFAULT_CONTEXT_TAGS = "default_context_tags"
    const val OVERTIME_ENABLED = "overtime_enabled"
    const val OVERTIME_START_DATE = "overtime_start_date"
    const val ABSENCE_IO_ENABLED = "absence_io_enabled"
    const val ABSENCE_IO_LAST_SYNC = "absence_io_last_sync"
}

/**
 * The stored settings that are also needed without the UI. Only reads, and keeps no copy: after [refresh] every value
 * is the one the app has stored last.
 */
class StoredSettings(
    /** Null as long as nothing is stored. */
    private val node: () -> Preferences?
) {
    /** Fetches what another process has changed. False if that failed, so the values can't be relied on. */
    fun refresh(): Boolean = runCatching {
        node()?.run {
            // On Linux, the first call may only notice that another process has written, and the next one reads it
            sync()
            sync()
        }
    }.isSuccess

    /** Whether AI apps may use the time records. */
    val aiAccess: Boolean get() = boolean(SettingKeys.AI_ACCESS)

    val dailyTargetHours: Double get() = node()?.getDouble(SettingKeys.DAILY_TARGET, 8.0) ?: 8.0

    val weeklyTargetHours: Double get() = node()?.getDouble(SettingKeys.WEEKLY_TARGET, 40.0) ?: 40.0

    val workdays: Set<DayOfWeek>
        get() {
            val raw = text(SettingKeys.WORKDAYS)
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

    val excludedDateRanges: List<ExcludedDateRange>
        get() {
            val raw = node()?.getLongText(SettingKeys.EXCLUDED_DATE_RANGES).orEmpty()
            if (raw.isBlank()) return emptyList()
            return runCatching { json.decodeFromString<List<ExcludedDateRange>>(raw) }.getOrElse { emptyList() }
        }

    val defaultContextTags: List<String> get() = decodeTags(text(SettingKeys.DEFAULT_CONTEXT_TAGS).orEmpty())

    val overtimeEnabled: Boolean get() = boolean(SettingKeys.OVERTIME_ENABLED)

    val overtimeStartDate: LocalDate?
        get() = text(SettingKeys.OVERTIME_START_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    val absenceIoEnabled: Boolean get() = boolean(SettingKeys.ABSENCE_IO_ENABLED)

    val absenceIoLastSync: String get() = text(SettingKeys.ABSENCE_IO_LAST_SYNC).orEmpty()

    /** The hours to reach, and since when. */
    fun targetRules() = TargetRules(
        daily = dailyTargetHours.hours,
        weekly = weeklyTargetHours.hours,
        workdays = workdays,
        daysOff = excludedDateRanges,
        balanceStart = overtimeStartDate.orToday().takeIf { overtimeEnabled }
    )

    private fun text(key: String): String? = node()?.get(key, null)

    private fun boolean(key: String): Boolean = node()?.getBoolean(key, false) ?: false

    companion object {
        /** Where the app has always stored its settings. Another node would lose them. */
        private const val APP_NODE = "/com/timewgui/viewmodel"

        private val json = Json { ignoreUnknownKeys = true }

        /** The settings of the app. Creating their node would write, so it is only used once the app has done that. */
        fun ofApp() = StoredSettings {
            Preferences.userRoot().let { root -> if (root.nodeExists(APP_NODE)) root.node(APP_NODE) else null }
        }
    }
}

/** The day the overtime balance starts. Without a stored one it starts today. */
internal fun LocalDate?.orToday(): LocalDate = this ?: Clock.System.todayIn(TimeZone.currentSystemDefault())

/** Tags may contain any character, so they are stored as JSON. */
internal fun encodeTags(tags: Collection<String>): String = Json.encodeToString(tags)

/** Also reads the comma-separated list that versions up to 1.3 stored. */
internal fun decodeTags(stored: String): List<String> =
    runCatching { Json.decodeFromString<List<String>>(stored) }
        .getOrElse { stored.split(",").filter { it.isNotBlank() } }

/** Reads a text of any length. Older versions stored it in [key] alone, which is the same as a single part. */
internal fun Preferences.getLongText(key: String): String =
    generateSequence(0) { it + 1 }.map { get(partKey(key, it), null) }.takeWhile { it != null }.joinToString("")

/** Splits [text], because one preference value may only have 8,192 characters. */
internal fun Preferences.putLongText(key: String, text: String) {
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
