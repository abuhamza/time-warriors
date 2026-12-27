package com.timewgui.ui.components

import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.time.Duration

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

/** Day as "Sat 26 Dec", with the year only when it isn't [currentYear]. The app's texts are English, so this is too. */
fun formatDay(date: LocalDate, currentYear: Int = java.time.LocalDate.now().year): String {
    val weekday = date.toJavaLocalDate().dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    val year = if (date.year == currentYear) "" else " ${date.year}"
    return "$weekday ${formatDayMonth(date)}$year"
}

/** Day as "26 Dec". */
fun formatDayMonth(date: LocalDate): String =
    "${date.day} ${date.toJavaLocalDate().month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}"
