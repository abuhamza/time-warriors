package com.timewgui.domain.model

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import com.timewgui.domain.text.Texts

/** What tracked time is measured against. */
data class TargetRules(
    val daily: Duration,
    val weekly: Duration,
    val workdays: Set<DayOfWeek>,
    val daysOff: List<ExcludedDateRange>,
    /**
     * First day of the overtime balance. Null without one: nothing says since when an empty workday is a missing one,
     * so only days with tracked time are compared.
     */
    val balanceStart: LocalDate?
)

/** The part of an interval that lies on one day. [end] is null while it is running. */
data class ReportEntry(
    val date: LocalDate,
    val start: Instant,
    val end: Instant?,
    val tags: List<String>,
    val annotation: String?,
    val worked: Duration
)

enum class DayStatus {
    /** Compared with its target. */
    COUNTED,

    /** Today, with its target not reached yet. Its missing time counts once the day is over. */
    OPEN,

    NOT_COUNTED
}

data class ReportDay(
    val date: LocalDate,
    val worked: Duration,
    val target: Duration,
    val status: DayStatus,
    val isWorkday: Boolean,
    /** Null if it isn't a day off. */
    val dayOff: DayOff? = null
) {
    val isMissing get() = status == DayStatus.COUNTED && target > Duration.ZERO && worked == Duration.ZERO
}

/** Totals of [days], with the rules of the reports. */
class DayTotals(val days: List<ReportDay>) {
    private val counted = days.filter { it.status == DayStatus.COUNTED }

    val worked = days.sumDurations { it.worked }
    val countedWorked = counted.sumDurations { it.worked }
    val target = counted.sumDurations { it.target }
    val targetDays = counted.count { it.target > Duration.ZERO }
    val missingDays = days.count { it.isMissing }

    /** Null if no day is compared with a target. */
    val difference: Duration? = if (counted.isEmpty()) null else countedWorked - target
    val countedFrom: LocalDate? = counted.firstOrNull()?.date
    val countedTo: LocalDate? = counted.lastOrNull()?.date
    val open: ReportDay? = days.find { it.status == DayStatus.OPEN }
}

/** The days of a period taken together. */
data class DaySpan(val period: ReportPeriod, val days: List<ReportDay>) {
    private val totals = DayTotals(days)

    val worked = totals.worked
    val countedWorked = totals.countedWorked
    val target = totals.target
    val targetDays = totals.targetDays
    val missingDays = totals.missingDays
    val difference = totals.difference
    val countedFrom = totals.countedFrom
    val countedTo = totals.countedTo
    val open = totals.open
}

/** Time of one tag, or of the entries without any if [tag] is null. */
data class TagShare(val tag: String?, val worked: Duration, val percent: Int)

/** Weekly target of a week, with the workdays that are off taken out. */
data class WeekTarget(val target: Duration, val full: Duration, val daysOff: Int)

/** The figures of any range of days. */
data class RangeFigures(
    /** The days up to today, and later ones with tracked time. */
    val totals: DayTotals,
    val entries: List<ReportEntry>,
    /** Longest first. */
    val tags: List<TagShare>,
    /** Null unless the range is a week from Monday to Sunday. */
    val weekTarget: WeekTarget?
)

/**
 * All figures of a report. They are whole minutes: a day is rounded down like everywhere else in the app, and
 * everything else is made of the days, so that the figures add up.
 */
data class Report(
    val period: ReportPeriod,
    val today: LocalDate,
    /** First day of the overtime balance, null without one. */
    val balanceStart: LocalDate?,
    /** The days up to today, and later ones with tracked time. */
    val total: DaySpan,
    /** Rows of the overview: the days, or the months of a year. */
    val spans: List<DaySpan>,
    val entries: List<ReportEntry>,
    /** Longest first. */
    val tags: List<TagShare>,
    val weekTarget: WeekTarget?
) {
    val worked get() = total.worked

    /** Sum of [tags]. More than [worked] if entries with several tags count for each of them. */
    val tagSum = tags.sumDurations { it.worked }
}

fun buildReport(
    intervals: List<Interval>,
    period: ReportPeriod,
    rules: TargetRules,
    today: LocalDate,
    now: Instant,
    tz: TimeZone
): Report {
    val figures = rangeFigures(intervals, period.start, period.end, rules, today, now, tz)
    val days = figures.totals.days
    val spans = days
        .groupBy { ReportPeriod.containing(if (period.kind == PeriodKind.YEAR) PeriodKind.MONTH else PeriodKind.DAY, it.date) }
        .map { (part, ofPart) -> DaySpan(part, ofPart) }

    return Report(period, today, rules.balanceStart, DaySpan(period, days), spans, figures.entries, figures.tags, figures.weekTarget)
}

/** The figures from [first] to [last], both included. */
fun rangeFigures(
    intervals: List<Interval>,
    first: LocalDate,
    last: LocalDate,
    rules: TargetRules,
    today: LocalDate,
    now: Instant,
    tz: TimeZone
): RangeFigures {
    val entries = intervals.entriesPerDay(first, last, now, tz)
    val totals = DayTotals(rules.days(entries, first, last, today))
    return RangeFigures(totals, entries, tagShares(entries, totals.worked), rules.weekTarget(first, last))
}

/** The days from [first] to [last] with what [entries] have on them. Days after [today] only if there is something. */
internal fun TargetRules.days(entries: List<ReportEntry>, first: LocalDate, last: LocalDate, today: LocalDate): List<ReportDay> {
    val workedOn = entries.groupBy { it.date }.mapValues { (_, ofDay) -> ofDay.sumDurations { it.worked } }
    return generateSequence(first) { it.nextDay() }
        .takeWhile { it <= last }
        .filter { it <= today || it in workedOn }
        .map { day(it, workedOn[it] ?: Duration.ZERO, today) }
        .toList()
}

/** What was tracked from [first] to [lastDay], cut at midnight, in whole minutes that add up to each day's total. */
internal fun List<Interval>.entriesPerDay(first: LocalDate, lastDay: LocalDate, now: Instant, tz: TimeZone): List<ReportEntry> =
    piecesPerDay(first, lastDay, now, tz).map { it.second }

/** The same for all days that have something. */
internal fun List<Interval>.entriesPerDay(now: Instant, tz: TimeZone): List<ReportEntry> = piecesPerDay(now, tz).map { it.second }

/** The time of each of these intervals, which is the sum of its [entriesPerDay]. */
internal fun List<Interval>.wholeMinutes(now: Instant, tz: TimeZone): Map<Interval, Duration> =
    piecesPerDay(now, tz).groupBy({ it.first }, { it.second }).mapValues { (_, pieces) -> pieces.sumDurations { it.worked } }

private fun List<Interval>.piecesPerDay(now: Instant, tz: TimeZone): List<Pair<Interval, ReportEntry>> {
    if (isEmpty()) return emptyList()
    val first = minOf { it.start }.toLocalDateTime(tz).date
    val last = maxOf { maxOf(it.start, it.end ?: now) }.toLocalDateTime(tz).date
    return piecesPerDay(first, last, now, tz)
}

/** The [entriesPerDay], each with the interval that it is a part of. */
private fun List<Interval>.piecesPerDay(
    first: LocalDate, lastDay: LocalDate, now: Instant, tz: TimeZone
): List<Pair<Interval, ReportEntry>> =
    sortedBy { it.start }
        .flatMap { interval -> interval.pieces(first, lastDay, now, tz).map { interval to it } }
        .groupBy { (_, piece) -> piece.date }
        .toSortedMap()
        .flatMap { (_, ofDay) -> ofDay.map { it.first }.zip(ofDay.map { it.second }.withWholeMinutes()) }

/** The parts of this interval on each day from [first] to [lastDay], with their exact duration. */
private fun Interval.pieces(first: LocalDate, lastDay: LocalDate, now: Instant, tz: TimeZone): List<ReportEntry> {
    val last = end ?: maxOf(now, start)
    val pieces = mutableListOf<ReportEntry>()
    var date = maxOf(start.toLocalDateTime(tz).date, first)
    while (date <= lastDay) {
        val dayStart = date.atStartOfDayIn(tz)
        val dayEnd = date.nextDay().atStartOfDayIn(tz)
        val startsHere = start >= dayStart
        // An interval that ends at midnight has no part on the next day, but an empty one still shows up
        if (last <= dayStart && !startsHere) break
        pieces += ReportEntry(
            date = date,
            start = maxOf(start, dayStart),
            end = if (end == null && last < dayEnd) null else minOf(last, dayEnd),
            tags = tags.distinct(),
            annotation = annotation?.takeIf { it.isNotBlank() },
            worked = durationWithin(dayStart, dayEnd, now)
        )
        date = date.nextDay()
    }
    return pieces
}

private fun List<ReportEntry>.withWholeMinutes(): List<ReportEntry> =
    zip(map { it.worked }.toWholeMinutes()) { entry, worked -> entry.copy(worked = worked) }

private fun tagShares(entries: List<ReportEntry>, total: Duration): List<TagShare> {
    val times = mutableMapOf<String?, Duration>()
    for (entry in entries) {
        for (tag in entry.tags.ifEmpty { listOf(null) }) times[tag] = (times[tag] ?: Duration.ZERO) + entry.worked
    }
    val sorted = times.entries.sortedWith(compareByDescending<Map.Entry<String?, Duration>> { it.value }.thenBy { it.key ?: "" })
    val percents = apportion(sorted.map { it.value.inWholeMinutes * 100 }, total.inWholeMinutes.coerceAtLeast(1))
    return sorted.zip(percents) { (tag, worked), percent -> TagShare(tag, worked, percent.toInt()) }
}

private fun TargetRules.dayOff(date: LocalDate): DayOff? = daysOff.find { date in it.start..it.end }?.dayOff

/** Why nothing is tracked on a day. */
sealed interface EmptyDay {
    /** Whether its hours are missing in the balance. */
    val isMissing: Boolean get() = false

    data class Off(val dayOff: DayOff) : EmptyDay
    data object NotAWorkday : EmptyDay

    /** Today, which isn't over. */
    data object NothingYet : EmptyDay
    data class Nothing(override val isMissing: Boolean) : EmptyDay

    fun name(texts: Texts): String = when (this) {
        is Off -> dayOff.name(texts)
        NotAWorkday -> texts.days.notAWorkday
        NothingYet -> texts.days.nothingYet
        is Nothing -> texts.days.nothing
    }
}

/** What to say about [date], on which nothing is tracked. Null if it is still to come. */
fun TargetRules.emptyDay(date: LocalDate, today: LocalDate): EmptyDay? {
    val dayOff = dayOff(date)
    return when {
        dayOff != null -> EmptyDay.Off(dayOff)
        date > today -> null
        date.dayOfWeek !in workdays -> EmptyDay.NotAWorkday
        date == today -> EmptyDay.NothingYet
        else -> EmptyDay.Nothing(daily > Duration.ZERO && balanceStart != null && date >= balanceStart)
    }
}

private fun TargetRules.day(date: LocalDate, worked: Duration, today: LocalDate): ReportDay {
    val dayOff = dayOff(date)
    val isWorkday = date.dayOfWeek in workdays && dayOff == null
    val target = if (isWorkday) daily.inWholeMinutes.minutes else Duration.ZERO
    val status = when {
        date > today || balanceStart != null && date < balanceStart -> DayStatus.NOT_COUNTED
        date == today && worked < target -> DayStatus.OPEN
        balanceStart == null && (worked == Duration.ZERO || daily <= Duration.ZERO) -> DayStatus.NOT_COUNTED
        else -> DayStatus.COUNTED
    }
    return ReportDay(date, worked, if (status == DayStatus.NOT_COUNTED) Duration.ZERO else target, status, isWorkday, dayOff)
}

private fun TargetRules.weekTarget(first: LocalDate, last: LocalDate): WeekTarget? {
    val week = ReportPeriod.containing(PeriodKind.WEEK, first)
    if (first != week.start || last != week.end || weekly <= Duration.ZERO || workdays.isEmpty()) return null
    val off = generateSequence(first) { it.nextDay() }.take(7).count { it.dayOfWeek in workdays && dayOff(it) != null }
    val target = weekly * (workdays.size - off) / workdays.size
    return WeekTarget(target.inWholeMinutes.minutes, weekly.inWholeMinutes.minutes, off)
}

private fun LocalDate.nextDay() = plus(DatePeriod(days = 1))

internal inline fun <T> Iterable<T>.sumDurations(duration: (T) -> Duration): Duration =
    fold(Duration.ZERO) { sum, element -> sum + duration(element) }
