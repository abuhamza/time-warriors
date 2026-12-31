package com.timewgui.ui.screens

import com.timewgui.domain.model.DaySpan
import com.timewgui.domain.model.DayStatus
import com.timewgui.domain.model.PeriodKind
import com.timewgui.domain.model.Report
import com.timewgui.domain.model.ReportDay
import com.timewgui.domain.model.ReportPeriod
import com.timewgui.domain.model.WeekTarget
import com.timewgui.domain.text.English
import com.timewgui.ui.components.formatDay
import com.timewgui.ui.components.formatDurationCompact
import com.timewgui.ui.components.formatSignedDuration
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.time.Duration

internal const val UNTAGGED = "Untagged"

internal val PeriodKind.label: String
    get() = when (this) {
        PeriodKind.DAY -> "Day"
        PeriodKind.WEEK -> "Week"
        PeriodKind.MONTH -> "Month"
        PeriodKind.YEAR -> "Year"
    }

/** The period containing today, such as "This week". */
internal val PeriodKind.current: String
    get() = if (this == PeriodKind.DAY) "Today" else "This ${label.lowercase()}"

/** "This week", "Last week" or null for any other. */
internal fun relativeName(period: ReportPeriod, today: LocalDate): String? = when {
    today in period -> period.kind.current
    today in period.next -> if (period.kind == PeriodKind.DAY) "Yesterday" else "Last ${period.kind.label.lowercase()}"
    else -> null
}

/** The period's dates, such as "Mon 21 Dec – Sun 27 Dec" or "December 2026". */
internal fun periodDates(period: ReportPeriod, currentYear: Int): String = when (period.kind) {
    PeriodKind.DAY -> formatDay(period.start, currentYear)
    PeriodKind.WEEK -> "${formatDay(period.start, currentYear)} – ${formatDay(period.end, currentYear)}"
    PeriodKind.MONTH -> "${monthName(period.start)} ${period.start.year}"
    PeriodKind.YEAR -> period.start.year.toString()
}

private fun monthName(date: LocalDate) =
    date.toJavaLocalDate().month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

/** Name of a row in the overview. */
internal fun spanName(span: DaySpan, currentYear: Int): String =
    if (span.period.kind == PeriodKind.DAY) formatDay(span.period.start, currentYear) else monthName(span.period.start)

/** What the figures of a row don't say. */
internal fun spanNote(span: DaySpan): String? {
    if (span.period.kind == PeriodKind.DAY) return dayNote(span.days.single())
    return if (span.worked == Duration.ZERO) "Nothing tracked" else null
}

private fun dayNote(day: ReportDay): String? = when {
    day.dayOff != null -> day.dayOff.name(English)
    day.worked > Duration.ZERO -> null
    day.status == DayStatus.OPEN -> "Nothing tracked yet"
    day.isWorkday -> "Nothing tracked"
    else -> "Not a workday"
}

/** The difference to the target as the headline next to the total. */
internal fun differenceText(report: Report): String {
    val total = report.total
    val difference = total.difference
    return when {
        difference == null && total.open != null -> "${formatDurationCompact(total.open.target - total.open.worked)} left today"
        difference == null -> "Nothing to compare yet"
        total.target == Duration.ZERO -> if (report.weekTarget != null) "No daily targets in this week" else "No target in this period"
        difference == Duration.ZERO -> "Exactly on target"
        report.weekTarget != null && !isWeekTargetOnly(report) -> "${formatSignedDuration(difference)} against the daily targets"
        else -> "${formatSignedDuration(difference)} against the target"
    }
}

/** Whether the days' targets make up the weekly one, so that comparing with it says nothing new. */
private fun isWeekTargetOnly(report: Report): Boolean =
    report.weekTarget?.target == report.total.target && report.worked == report.total.countedWorked

/** How [differenceText] comes about, one statement per line. */
internal fun targetTexts(report: Report): List<String> = buildList {
    val total = report.total
    val open = total.open
    val week = report.weekTarget
    if (week != null && isWeekTargetOnly(report)) {
        add("${weekTargetName(week)} for ${count(total.targetDays, "workday")}")
        return@buildList
    }
    if (total.target > Duration.ZERO) {
        val target = "Target ${formatDurationCompact(total.target)} for ${count(total.targetDays, "workday")}"
        val uncounted = report.worked - total.countedWorked - (open?.worked ?: Duration.ZERO)
        add(
            when {
                report.balanceStart == null -> "$target with tracked time"
                report.balanceStart <= report.period.start -> target
                uncounted == Duration.ZERO -> "$target since ${formatDay(report.balanceStart, report.today.year)}"
                else -> "$target since ${formatDay(report.balanceStart, report.today.year)}, " +
                    "${formatDurationCompact(uncounted)} from before don't count"
            }
        )
    }
    if (open != null) {
        val left = formatDurationCompact(open.target - open.worked)
        val progress = "Today ${formatDurationCompact(open.worked)} of ${formatDurationCompact(open.target)}"
        add(if (total.difference == null) progress else "$progress, the missing $left don't count yet")
    }
    if (week != null) add(weekTargetText(week, report.worked, running = report.today in report.period))
}

private fun weekTargetName(week: WeekTarget) = "Weekly target ${formatDurationCompact(week.target)}" +
    if (week.daysOff > 0) " (${formatDurationCompact(week.full)} less ${count(week.daysOff, "day")} off)" else ""

private fun weekTargetText(week: WeekTarget, worked: Duration, running: Boolean): String {
    val difference = worked - week.target
    return weekTargetName(week) + when {
        difference >= Duration.ZERO -> ", reached" + if (difference > Duration.ZERO) " with ${formatSignedDuration(difference)}" else ""
        running -> ", ${formatDurationCompact(-difference)} to go"
        else -> ", missed by ${formatDurationCompact(-difference)}"
    }
}

/** Says why the tags add up to more than the total, null if they don't. */
internal fun tagNote(report: Report): String? =
    if (report.tagSum <= report.worked) null
    else "Entries with several tags count for each of them, so the tags add up to " +
        "${formatDurationCompact(report.tagSum)}, more than the ${formatDurationCompact(report.worked)} tracked."

internal fun count(number: Int, noun: String) = if (number == 1) "1 $noun" else "$number ${noun}s"
