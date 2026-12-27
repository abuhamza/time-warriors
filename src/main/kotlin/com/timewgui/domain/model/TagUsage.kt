package com.timewgui.domain.model

import kotlin.time.Duration

/** Everything tracked with one tag. [intervals] are the latest first and never empty. */
data class TagUsage(val name: String, val total: Duration, val intervals: List<Interval>) {
    val latest: Interval get() = intervals.first()
}

/** Usage of every tag in [intervals], by name. An interval with several tags counts in full for each of them. */
fun tagUsage(intervals: List<Interval>): List<TagUsage> =
    intervals.sortedByDescending { it.start }
        .flatMap { interval -> interval.tags.distinct().map { it to interval } }
        .groupBy({ it.first }, { it.second })
        .map { (tag, tagged) -> TagUsage(tag, tagged.fold(Duration.ZERO) { sum, it -> sum + it.duration }, tagged) }
        .sortedBy { it.name }
