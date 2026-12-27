package com.timewgui.ui.screens

import com.timewgui.domain.model.ExcludedDateRange
import com.timewgui.ui.components.formatDay
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import java.io.File

/** What a text field holds: a value that can be saved, or the reason why it can't. */
internal sealed interface Parsed<out T> {
    data class Valid<T>(val value: T) : Parsed<T>
    data class Invalid(val reason: String) : Parsed<Nothing>
}

internal fun formatHoursInput(hours: Double): String = hours.toString().removeSuffix(".0")

/** Hours from 0 to [max], with a dot or a comma. */
internal fun parseHours(text: String, max: Int): Parsed<Double> {
    val trimmed = text.trim()
    val hours = trimmed.replace(',', '.').toDoubleOrNull()?.takeIf { trimmed.matches(Regex("[0-9.,]+")) }
        ?: return Parsed.Invalid("Enter a number such as 7.5.")
    return if (hours <= max) Parsed.Valid(hours) else Parsed.Invalid("Enter 0 to $max hours.")
}

internal val IdleMinutes = 1..120

internal fun parseIdleMinutes(text: String): Parsed<Int> =
    text.trim().toIntOrNull()?.takeIf { it in IdleMinutes }?.let { Parsed.Valid(it) }
        ?: Parsed.Invalid("Enter a whole number from ${IdleMinutes.first} to ${IdleMinutes.last}.")

/** Day as "Tue 24 Nov 2026". Always with the year, so that [parseDay] reads it back. */
internal fun formatDayInput(date: LocalDate): String {
    val day = formatDay(date, currentYear = date.year)
    return "$day ${date.year}"
}

private const val DAY_HINT = "Write the day like 24 Nov 2026 or 24.11.2026."
private val Months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
private val IsoDay = Regex("""(\d{4})-(\d{1,2})-(\d{1,2})""")
private val DottedDay = Regex("""(\d{1,2})\.\s*(\d{1,2})\.\s*(\d{4})""")
private val NamedDay = Regex("""(?:[a-z]{3,9},?\s+)?(\d{1,2})\.?\s+([a-z]{3,9})\.?,?\s+(\d{4})""")

/** Reads "24 Nov 2026" with or without weekday, "24.11.2026" and "2026-11-24". With slashes the order would be unclear. */
internal fun parseDay(text: String): Parsed<LocalDate> {
    val input = text.trim().lowercase()
    val (year, month, day) = IsoDay.matchEntire(input)?.destructured?.let { (y, m, d) -> Triple(y, m.toInt(), d) }
        ?: DottedDay.matchEntire(input)?.destructured?.let { (d, m, y) -> Triple(y, m.toInt(), d) }
        ?: NamedDay.matchEntire(input)?.destructured?.let { (d, name, y) -> Triple(y, Months.indexOf(name.take(3)) + 1, d) }
        ?: return Parsed.Invalid(DAY_HINT)
    val date = runCatching { LocalDate(year.toInt(), month, day.toInt()) }.getOrNull()
    return when {
        month == 0 -> Parsed.Invalid(DAY_HINT)
        date == null -> Parsed.Invalid("This day doesn\u2019t exist.")
        date.year !in 2000..2099 -> Parsed.Invalid("Enter a day between 2000 and 2099.")
        else -> Parsed.Valid(date)
    }
}

internal fun parseStartDate(text: String, today: LocalDate): Parsed<LocalDate> {
    val day = parseDay(text)
    return if (day is Parsed.Valid && day.value > today) Parsed.Invalid("The start date can\u2019t be in the future.") else day
}

/** The filled form for new days off: either a [range], or what is wrong with which field. */
internal data class DaysOffForm(val range: ExcludedDateRange?, val firstError: String? = null, val lastError: String? = null)

/** An empty [last] means a single day. */
internal fun parseDaysOff(first: String, last: String, label: String, existing: List<ExcludedDateRange>): DaysOffForm {
    val start = parseDay(first)
    val end = if (last.isBlank()) start else parseDay(last)
    if (start !is Parsed.Valid || end !is Parsed.Valid) {
        return DaysOffForm(null, (start as? Parsed.Invalid)?.reason, (end as? Parsed.Invalid)?.reason.takeIf { last.isNotBlank() })
    }
    if (end.value < start.value) return DaysOffForm(null, lastError = "The last day is before the first.")
    val alreadyOff = generateSequence(start.value) { it.plus(DatePeriod(days = 1)) }
        .takeWhile { it <= end.value }
        .all { day -> existing.any { day in it.start..it.end } }
    if (alreadyOff) return DaysOffForm(null, firstError = "Already in the list of days off.")
    return DaysOffForm(ExcludedDateRange(start.value, end.value, label.trim()))
}

/** "Thu 24 Dec" or "Thu 24 Dec – Fri 25 Dec". */
internal fun formatDays(range: ExcludedDateRange): String =
    if (range.start == range.end) formatDay(range.start) else "${formatDay(range.start)} \u2013 ${formatDay(range.end)}"

internal fun parseReportFolder(text: String): Parsed<String> {
    val path = text.trim()
    // An existing parent that is a file can't hold the folder either
    val blocked = generateSequence(resolveReportDir(path)) { it.parentFile }.firstOrNull(File::exists)?.isDirectory == false
    return if (blocked) Parsed.Invalid("This is a file, not a folder.") else Parsed.Valid(path)
}

/** "Sat 26 Dec, 14:05" from the stored "2026-12-26 14:05", or null before the first sync. */
internal fun formatLastSync(stored: String): String? {
    val date = runCatching { LocalDate.parse(stored.take(10)) }.getOrNull() ?: return null
    return "${formatDay(date)}, ${stored.drop(11)}"
}
