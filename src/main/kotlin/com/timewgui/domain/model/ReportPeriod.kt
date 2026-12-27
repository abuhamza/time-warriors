package com.timewgui.domain.model

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

enum class PeriodKind(val unit: DateTimeUnit.DateBased) {
    DAY(DateTimeUnit.DAY),
    WEEK(DateTimeUnit.WEEK),
    MONTH(DateTimeUnit.MONTH),
    YEAR(DateTimeUnit.YEAR),
}

/** A calendar day, week from Monday, month or year. Create it with [containing]. */
data class ReportPeriod(val kind: PeriodKind, val start: LocalDate) {
    val end: LocalDate get() = start.plus(1, kind.unit).minus(DatePeriod(days = 1))

    val previous: ReportPeriod get() = copy(start = start.minus(1, kind.unit))
    val next: ReportPeriod get() = copy(start = start.plus(1, kind.unit))

    operator fun contains(date: LocalDate) = date in start..end

    companion object {
        fun containing(kind: PeriodKind, date: LocalDate) = ReportPeriod(
            kind,
            when (kind) {
                PeriodKind.DAY -> date
                PeriodKind.WEEK -> date.minus(DatePeriod(days = date.dayOfWeek.ordinal))
                PeriodKind.MONTH -> LocalDate(date.year, date.month, 1)
                PeriodKind.YEAR -> LocalDate(date.year, 1, 1)
            }
        )
    }
}
