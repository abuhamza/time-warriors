package com.timewgui.domain.model

import kotlinx.datetime.LocalDate
import kotlin.time.Duration

data class DailyOvertimeEntry(
    val date: LocalDate,
    val worked: Duration,
    val target: Duration,
    val isWorkday: Boolean,
    val overtime: Duration,
    val deficit: Duration,
    val isExcluded: Boolean = false,
) {
    /** A past day with a target but without any tracked time: either forgotten, or a day off that isn't excluded yet. */
    fun isMissing(today: LocalDate) = target > Duration.ZERO && worked == Duration.ZERO && date < today
}
