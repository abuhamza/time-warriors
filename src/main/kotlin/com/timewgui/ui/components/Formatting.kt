package com.timewgui.ui.components

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlin.time.Duration
import com.timewgui.domain.text.English
import com.timewgui.domain.text.Texts

/** Compact duration such as "7h 16m", "45m" or "3h". */
fun formatDurationCompact(duration: Duration): String {
    val totalMinutes = duration.inWholeMinutes
    if (totalMinutes < 60) return "${totalMinutes}m"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (minutes == 0L) "${hours}h" else "${hours}h ${minutes}m"
}

/** Duration with its sign, such as "+1h 20m" or "−45m". Less than a minute has none. */
fun formatSignedDuration(duration: Duration): String {
    val sign = when {
        duration.absoluteValue.inWholeMinutes == 0L -> ""
        duration < Duration.ZERO -> "\u2212"
        else -> "+"
    }
    return sign + formatDurationCompact(duration.absoluteValue)
}

/** Day as "Sat 26 Dec", with the year only when it isn't [currentYear]. */
fun formatDay(date: LocalDate, texts: Texts, currentYear: Int = java.time.LocalDate.now().year): String =
    texts.dates.day(date, withYear = date.year != currentYear)

/** Day as "26 Dec". */
fun formatDayMonth(date: LocalDate, texts: Texts): String = texts.dates.dayMonth(date)

/** Such as "Mon". */
fun DayOfWeek.shortName(texts: Texts): String = texts.dates.weekdaysShort[isoDayNumber - 1]

/** Such as "Monday". */
fun DayOfWeek.fullName(texts: Texts): String = texts.dates.weekdays[isoDayNumber - 1]

// Until every screen has its texts from [Texts]
fun formatDay(date: LocalDate, currentYear: Int = java.time.LocalDate.now().year) = formatDay(date, English, currentYear)
fun formatDayMonth(date: LocalDate) = formatDayMonth(date, English)
val DayOfWeek.shortName: String get() = shortName(English)
