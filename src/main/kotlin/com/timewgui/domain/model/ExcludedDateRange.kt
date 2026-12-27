package com.timewgui.domain.model

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.serialization.Serializable

@Serializable
data class ExcludedDateRange(
    val start: LocalDate,
    val end: LocalDate,
    val label: String = "",
    val source: ExclusionSource = ExclusionSource.MANUAL
)

@Serializable
enum class ExclusionSource { MANUAL, ABSENCE_IO }

/** Joins ranges that touch or overlap and have the same label and source. Sorted by date. */
fun List<ExcludedDateRange>.mergedPerLabel(): List<ExcludedDateRange> =
    groupBy { it.label to it.source }.values.flatMap { ranges ->
        val merged = mutableListOf<ExcludedDateRange>()
        ranges.sortedBy { it.start }.forEach { range ->
            val last = merged.lastOrNull()
            if (last != null && range.start <= last.end.plus(DatePeriod(days = 1))) {
                merged[merged.lastIndex] = last.copy(end = maxOf(last.end, range.end))
            } else {
                merged += range
            }
        }
        merged
    }.sortedBy { it.start }
