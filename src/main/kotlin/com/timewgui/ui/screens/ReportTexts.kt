package com.timewgui.ui.screens

import com.timewgui.domain.model.DaySpan
import com.timewgui.domain.model.DayStatus
import com.timewgui.domain.model.PeriodKind
import com.timewgui.domain.model.Report
import com.timewgui.domain.model.ReportDay
import com.timewgui.domain.model.ReportPeriod
import com.timewgui.domain.model.WeekTarget
import com.timewgui.domain.text.Texts
import com.timewgui.ui.components.formatDay
import com.timewgui.ui.components.formatDurationCompact
import com.timewgui.ui.components.formatSignedDuration
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlin.time.Duration

internal fun PeriodKind.label(texts: Texts): String = when (this) {
    PeriodKind.DAY -> texts.common.day
    PeriodKind.WEEK -> texts.common.week
    PeriodKind.MONTH -> texts.reports.month
    PeriodKind.YEAR -> texts.reports.year
}

/** The period containing today, such as "This week". */
internal fun PeriodKind.current(texts: Texts): String = when (this) {
    PeriodKind.DAY -> texts.common.today
    PeriodKind.WEEK -> texts.common.thisWeek
    PeriodKind.MONTH -> texts.reports.thisMonth
    PeriodKind.YEAR -> texts.reports.thisYear
}

internal fun PeriodKind.previous(texts: Texts): String = when (this) {
    PeriodKind.DAY -> texts.timeline.previousDay
    PeriodKind.WEEK -> texts.timeline.previousWeek
    PeriodKind.MONTH -> texts.common.previousMonth
    PeriodKind.YEAR -> texts.reports.previousYear
}

internal fun PeriodKind.next(texts: Texts): String = when (this) {
    PeriodKind.DAY -> texts.timeline.nextDay
    PeriodKind.WEEK -> texts.timeline.nextWeek
    PeriodKind.MONTH -> texts.common.nextMonth
    PeriodKind.YEAR -> texts.reports.nextYear
}

private fun PeriodKind.last(texts: Texts): String = when (this) {
    PeriodKind.DAY -> texts.reports.yesterday
    PeriodKind.WEEK -> texts.reports.lastWeek
    PeriodKind.MONTH -> texts.reports.lastMonth
    PeriodKind.YEAR -> texts.reports.lastYear
}

/** "This week", "Last week" or null for any other. */
internal fun relativeName(period: ReportPeriod, today: LocalDate, texts: Texts): String? = when {
    today in period -> period.kind.current(texts)
    today in period.next -> period.kind.last(texts)
    else -> null
}

/** The period's dates, such as "Mon 21 Dec – Sun 27 Dec" or "December 2026". */
internal fun periodDates(period: ReportPeriod, currentYear: Int, texts: Texts): String = when (period.kind) {
    PeriodKind.DAY -> formatDay(period.start, texts, currentYear)
    PeriodKind.WEEK -> "${formatDay(period.start, texts, currentYear)} – ${formatDay(period.end, texts, currentYear)}"
    PeriodKind.MONTH -> texts.dates.monthYear(period.start)
    PeriodKind.YEAR -> period.start.year.toString()
}

/** Name of a row in the overview. */
internal fun spanName(span: DaySpan, currentYear: Int, texts: Texts): String =
    if (span.period.kind == PeriodKind.DAY) formatDay(span.period.start, texts, currentYear)
    else texts.dates.months[span.period.start.month.number - 1]

/** What the figures of a row don't say. */
internal fun spanNote(span: DaySpan, texts: Texts): String? {
    if (span.period.kind == PeriodKind.DAY) return dayNote(span.days.single(), texts)
    return if (span.worked == Duration.ZERO) texts.days.nothing else null
}

private fun dayNote(day: ReportDay, texts: Texts): String? = when {
    day.dayOff != null -> day.dayOff.name(texts)
    day.worked > Duration.ZERO -> null
    day.status == DayStatus.OPEN -> texts.days.nothingYet
    day.isWorkday -> texts.days.nothing
    else -> texts.days.notAWorkday
}

/** The difference to the target as the headline next to the total. */
internal fun differenceText(report: Report, texts: Texts): String {
    val total = report.total
    val difference = total.difference
    return when {
        difference == null && total.open != null -> texts.reports.leftToday(formatDurationCompact(total.open.target - total.open.worked))
        difference == null -> texts.reports.nothingToCompare
        total.target == Duration.ZERO -> if (report.weekTarget != null) texts.reports.noDailyTargets else texts.reports.noTarget
        difference == Duration.ZERO -> texts.reports.onTarget
        report.weekTarget != null && !isWeekTargetOnly(report) -> texts.reports.againstDailyTargets(formatSignedDuration(difference))
        else -> texts.reports.againstTarget(formatSignedDuration(difference))
    }
}

/** Whether the days' targets make up the weekly one, so that comparing with it says nothing new. */
private fun isWeekTargetOnly(report: Report): Boolean =
    report.weekTarget?.target == report.total.target && report.worked == report.total.countedWorked

/** How [differenceText] comes about, one statement per line. */
internal fun targetTexts(report: Report, texts: Texts): List<String> = buildList {
    val total = report.total
    val open = total.open
    val week = report.weekTarget
    if (week != null && isWeekTargetOnly(report)) {
        add(texts.reports.weekTargetFor(shownTarget(week, texts), total.targetDays))
        return@buildList
    }
    if (total.target > Duration.ZERO) {
        val target = formatDurationCompact(total.target)
        val days = total.targetDays
        val uncounted = report.worked - total.countedWorked - (open?.worked ?: Duration.ZERO)
        val since = report.balanceStart?.let { formatDay(it, texts, report.today.year) }
        add(
            when {
                since == null -> texts.reports.targetForTracked(target, days)
                report.balanceStart <= report.period.start -> texts.reports.targetFor(target, days)
                uncounted == Duration.ZERO -> texts.reports.targetSince(target, days, since)
                else -> texts.reports.targetSinceWithout(target, days, since, formatDurationCompact(uncounted))
            }
        )
    }
    if (open != null) {
        val worked = formatDurationCompact(open.worked)
        val target = formatDurationCompact(open.target)
        add(
            if (total.difference == null) texts.reports.progress(worked, target)
            else texts.reports.progressLeft(worked, target, formatDurationCompact(open.target - open.worked))
        )
    }
    if (week != null) add(weekTargetText(week, report.worked, running = report.today in report.period, texts))
}

private fun shownTarget(week: WeekTarget, texts: Texts): String {
    val target = formatDurationCompact(week.target)
    return if (week.daysOff > 0) texts.reports.reducedTarget(target, formatDurationCompact(week.full), week.daysOff) else target
}

private fun weekTargetText(week: WeekTarget, worked: Duration, running: Boolean, texts: Texts): String {
    val target = shownTarget(week, texts)
    val difference = worked - week.target
    return when {
        difference > Duration.ZERO -> texts.reports.weekTargetReachedWith(target, formatSignedDuration(difference))
        difference == Duration.ZERO -> texts.reports.weekTargetReached(target)
        running -> texts.reports.weekTargetLeft(target, formatDurationCompact(-difference))
        else -> texts.reports.weekTargetMissed(target, formatDurationCompact(-difference))
    }
}

/** Says why the tags add up to more than the total, null if they don't. */
internal fun tagNote(report: Report, texts: Texts): String? =
    if (report.tagSum <= report.worked) null
    else texts.reports.tagNote(formatDurationCompact(report.tagSum), formatDurationCompact(report.worked))
