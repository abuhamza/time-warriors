package com.timewgui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.PeriodKind
import com.timewgui.domain.model.ReportPeriod
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.asPhrase
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** Which period the report shows, and the intervals for it. */
class ReportViewModel(private val timewCli: TimewCli) {

    data class Loaded(val period: ReportPeriod, val intervals: List<Interval>)

    private var kind: PeriodKind by mutableStateOf(PeriodKind.WEEK)

    /** Null follows today, also past midnight. */
    private var date: LocalDate? by mutableStateOf(null)

    /** The last period that could be loaded. Stays until another one is there. */
    var loaded: Loaded? by mutableStateOf(null)
        private set

    /** Why the last load failed. */
    var error: Phrase? by mutableStateOf(null)
        private set

    /** What [error] is about. */
    private var failed: ReportPeriod? = null

    fun period(today: LocalDate) = ReportPeriod.containing(kind, date ?: today)

    fun show(period: ReportPeriod, today: LocalDate) {
        kind = period.kind
        date = period.start.takeIf { today !in period }
    }

    /** Switches to the day, week, month or year around the shown period. */
    fun show(kind: PeriodKind) {
        this.kind = kind
    }

    suspend fun load(period: ReportPeriod) {
        // The same period keeps its error until it is loaded, or the notice would flicker with every refresh
        if (period != failed) error = null
        timewCli.exportIntervals("${period.start} - ${period.end.plus(DatePeriod(days = 1))}")
            .onSuccess {
                loaded = Loaded(period, it)
                error = null
            }
            .onFailure {
                error = it.asPhrase { texts -> texts.errors.noReason }
                failed = period
            }
    }
}
