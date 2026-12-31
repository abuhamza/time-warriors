package com.timewgui.ui.screens

import com.timewgui.domain.model.ExcludedDateRange
import com.timewgui.domain.text.English
import com.timewgui.domain.text.Language
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.Texts
import com.timewgui.ui.components.formatDay
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import java.text.Normalizer

/** What a text field holds: a value that can be saved, or the reason why it can't. */
internal sealed interface Parsed<out T> {
    data class Valid<T>(val value: T) : Parsed<T>
    data class Invalid(val reason: Phrase) : Parsed<Nothing>
}

internal fun formatHoursInput(hours: Double, texts: Texts): String =
    hours.toString().removeSuffix(".0").replace('.', texts.numbers.decimalSeparator)

/** Hours from 0 to [max], with a dot or a comma. */
internal fun parseHours(text: String, max: Int): Parsed<Double> {
    val trimmed = text.trim()
    val hours = trimmed.replace(',', '.').toDoubleOrNull()?.takeIf { trimmed.matches(Regex("[0-9.,]+")) }
        ?: return Parsed.Invalid(Phrase { it.input.notANumber })
    return if (hours <= max) Parsed.Valid(hours) else Parsed.Invalid(Phrase { it.input.hoursTo(max) })
}

internal val IdleMinutes = 1..120

internal fun parseIdleMinutes(text: String): Parsed<Int> =
    text.trim().toIntOrNull()?.takeIf { it in IdleMinutes }?.let { Parsed.Valid(it) }
        ?: Parsed.Invalid(Phrase { it.input.minutes(IdleMinutes.first, IdleMinutes.last) })

/** Day as "Tue 24 Nov 2026". Always with the year, so that [parseDay] reads it back. */
internal fun formatDayInput(date: LocalDate, texts: Texts): String = texts.dates.day(date, withYear = true)

private val DayHint = Phrase { it.input.day }
private val IsoDay = Regex("""(\d{4})-(\d{1,2})-(\d{1,2})""")
private val DottedDay = Regex("""(\d{1,2})\.\s*(\d{1,2})\.\s*(\d{4})""")
private val SlashedDay = Regex("""(\d{1,2})/(\d{1,2})/(\d{4})""")
/** With or without a weekday, and with the "er" of "1er janvier", the "º" of "1º de janeiro" and the "de" of "24 de nov. de 2026". */
private val NamedDay = Regex("""(?:[a-z-]{2,15}[.,]*\s+)?(\d{1,2})(?:\.|er|º)?\s+(?:de\s+)?([a-z]{3,10})\.?,?\s+(?:del?\s+)?(\d{4})""")

private val Accents = Regex("\\p{M}+")

private fun String.simplified(): String = Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD).replace(Accents, "")

/** The month's number under each name that a language of the app has for it, in full or shortened. */
private val MonthNames: Map<String, Int> by lazy {
    Language.entries.map { it.texts.dates }.flatMap { listOf(it.months, it.monthsShort) }
        .flatMap { names -> names.mapIndexed { i, name -> name.simplified().removeSuffix(".") to i + 1 } }
        .toMap()
}

/**
 * The number of the month with this [name] in any language of the app, with or without accents. Its beginning is enough
 * if at least three letters long and clear: "sept" is, "jui" could be juin or juillet.
 */
internal fun monthOf(name: String): Int? {
    val simple = name.simplified().removeSuffix(".")
    return MonthNames[simple]
        ?: MonthNames.filterKeys { simple.length >= 3 && it.startsWith(simple) }.values.distinct().singleOrNull()
}

/**
 * Reads "24 Nov 2026" with or without weekday and with the month names of all languages, "24.11.2026" and "2026-11-24".
 * With slashes the day comes first, except in English, where the order would be unclear.
 */
internal fun parseDay(text: String, texts: Texts): Parsed<LocalDate> {
    val input = text.simplified()
    val (year, month, day) = IsoDay.matchEntire(input)?.destructured?.let { (y, m, d) -> Triple(y, m.toInt(), d) }
        ?: DottedDay.matchEntire(input)?.destructured?.let { (d, m, y) -> Triple(y, m.toInt(), d) }
        ?: SlashedDay.takeIf { texts !== English }?.matchEntire(input)?.destructured?.let { (d, m, y) -> Triple(y, m.toInt(), d) }
        ?: NamedDay.matchEntire(input)?.destructured?.let { (d, name, y) -> monthOf(name)?.let { Triple(y, it, d) } }
        ?: return Parsed.Invalid(DayHint)
    val date = runCatching { LocalDate(year.toInt(), month, day.toInt()) }.getOrNull()
    return when {
        date == null -> Parsed.Invalid(Phrase { it.input.noSuchDay })
        date.year !in 2000..2099 -> Parsed.Invalid(Phrase { it.input.yearRange })
        else -> Parsed.Valid(date)
    }
}

/** [text] as the app writes that day in the language [new], if it is exactly what it wrote in [old]. Otherwise it stays. */
internal fun rewriteDay(text: String, old: Texts, new: Texts): String {
    val day = (parseDay(text, old) as? Parsed.Valid)?.value
    return if (day != null && text == formatDayInput(day, old)) formatDayInput(day, new) else text
}

internal fun parseStartDate(text: String, texts: Texts, today: LocalDate): Parsed<LocalDate> {
    val day = parseDay(text, texts)
    return if (day is Parsed.Valid && day.value > today) Parsed.Invalid(Phrase { it.input.startInFuture }) else day
}

/** The filled form for new days off: either a [range], or what is wrong with which field. */
internal data class DaysOffForm(val range: ExcludedDateRange?, val firstError: Phrase? = null, val lastError: Phrase? = null)

/** An empty [last] means a single day. */
internal fun parseDaysOff(first: String, last: String, label: String, existing: List<ExcludedDateRange>, texts: Texts): DaysOffForm {
    val start = parseDay(first, texts)
    val end = if (last.isBlank()) start else parseDay(last, texts)
    if (start !is Parsed.Valid || end !is Parsed.Valid) {
        return DaysOffForm(null, (start as? Parsed.Invalid)?.reason, (end as? Parsed.Invalid)?.reason.takeIf { last.isNotBlank() })
    }
    if (end.value < start.value) return DaysOffForm(null, lastError = Phrase { it.input.lastBeforeFirst })
    val alreadyOff = generateSequence(start.value) { it.plus(DatePeriod(days = 1)) }
        .takeWhile { it <= end.value }
        .all { day -> existing.any { day in it.start..it.end } }
    if (alreadyOff) return DaysOffForm(null, firstError = Phrase { it.input.alreadyOff })
    return DaysOffForm(ExcludedDateRange(start.value, end.value, label.trim()))
}

/** "Thu 24 Dec" or "Thu 24 Dec – Fri 25 Dec". */
internal fun formatDays(range: ExcludedDateRange, texts: Texts): String =
    if (range.start == range.end) formatDay(range.start, texts) else "${formatDay(range.start, texts)} \u2013 ${formatDay(range.end, texts)}"

/** "Sat 26 Dec, 14:05" from the stored "2026-12-26 14:05", or null before the first sync. */
internal fun formatLastSync(stored: String, texts: Texts): String? {
    val date = runCatching { LocalDate.parse(stored.take(10)) }.getOrNull() ?: return null
    return texts.common.dayAndTime(formatDay(date, texts), stored.drop(11))
}
