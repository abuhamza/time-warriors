package com.timewgui.domain.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** The part of this interval's duration between [from] and [to]. A running interval lasts until [now]. */
fun Interval.durationWithin(from: Instant, to: Instant, now: Instant): Duration =
    (minOf(end ?: now, to) - maxOf(start, from)).coerceAtLeast(Duration.ZERO)

/** Time tracked between [from] and [to], counting only what lies inside. */
fun List<Interval>.totalWithin(from: Instant, to: Instant, now: Instant): Duration =
    fold(Duration.ZERO) { sum, interval -> sum + interval.durationWithin(from, to, now) }

/** Rounds the durations of one day to minutes that add up to the day's total, itself rounded down. */
fun List<Duration>.toWholeMinutes(): List<Duration> =
    apportion(map { it.inWholeMilliseconds }, 1.minutes.inWholeMilliseconds).map { it.minutes }

/** Expresses [values] in whole [unit]s that add up to the sum rounded down. The largest remainders are rounded up. */
internal fun apportion(values: List<Long>, unit: Long): List<Long> {
    val shares = values.map { it / unit }.toMutableList()
    val left = (values.sum() / unit - shares.sum()).toInt()
    values.indices.sortedByDescending { values[it] % unit }.take(left).forEach { shares[it]++ }
    return shares
}
