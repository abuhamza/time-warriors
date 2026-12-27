package com.timewgui.domain.model

import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Everything tracked with one tag. [intervals] are the latest first and never empty. */
data class TagUsage(val name: String, val total: Duration, val intervals: List<Interval>) {
    val latest: Interval get() = intervals.first()
}

/**
 * Usage of every tag in [intervals], by name. An interval with several tags counts in full for each of them. Minutes are
 * rounded per day as in the reports, so that both show the same total.
 */
fun tagUsage(
    intervals: List<Interval>,
    now: Instant = Clock.System.now(),
    tz: TimeZone = TimeZone.currentSystemDefault()
): List<TagUsage> {
    if (intervals.isEmpty()) return emptyList()
    val first = intervals.minOf { it.start }.toLocalDateTime(tz).date
    val last = intervals.maxOf { maxOf(it.start, it.end ?: now) }.toLocalDateTime(tz).date
    val totals = HashMap<String, Duration>()
    intervals.entriesPerDay(first, last, now, tz).forEach { entry ->
        entry.tags.forEach { totals[it] = (totals[it] ?: Duration.ZERO) + entry.worked }
    }
    return intervals.sortedByDescending { it.start }
        .flatMap { interval -> interval.tags.distinct().map { it to interval } }
        .groupBy({ it.first }, { it.second })
        .map { (tag, tagged) -> TagUsage(tag, totals[tag] ?: Duration.ZERO, tagged) }
        .sortedBy { it.name }
}
