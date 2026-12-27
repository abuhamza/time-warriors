package com.timewgui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.timewgui.domain.api.AbsenceIoClient
import com.timewgui.domain.api.absenceErrorText
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.model.DailyOvertimeEntry
import com.timewgui.domain.model.ExcludedDateRange
import com.timewgui.domain.model.ExclusionSource
import com.timewgui.domain.model.overtimeEntries
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

class OvertimeViewModel(
    private val timewCli: TimewCli,
    private val appState: AppState,
    private val onError: (String) -> Unit = {}
) {
    var netBalance: Duration by mutableStateOf(Duration.ZERO)
        private set

    var entries: List<DailyOvertimeEntry> by mutableStateOf(emptyList())
        private set

    var isLoading: Boolean by mutableStateOf(false)
        private set

    var unreviewedDays: List<LocalDate> by mutableStateOf(emptyList())
        private set

    var isSyncing: Boolean by mutableStateOf(false)
        private set

    var syncError: String? by mutableStateOf(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun buildExcludedDatesSet(): Set<LocalDate> {
        val set = mutableSetOf<LocalDate>()
        for (range in appState.excludedDateRanges) {
            var d = range.start
            while (d <= range.end) {
                set.add(d)
                d = d.plus(DatePeriod(days = 1))
            }
        }
        return set
    }

    fun refresh() {
        if (!appState.overtimeEnabled) return
        scope.launch {
            isLoading = true
            val tz = TimeZone.currentSystemDefault()
            val today = Clock.System.todayIn(tz)
            val startDate = appState.overtimeStartDate
            val tomorrow = today.plus(DatePeriod(days = 1))

            timewCli.exportIntervals(range = "$startDate - $tomorrow")
                .onSuccess { intervals ->
                    entries = overtimeEntries(
                        intervals, startDate, appState.dailyTargetHours.hours, appState.workdays,
                        buildExcludedDatesSet(), Clock.System.now(), tz
                    )
                    unreviewedDays = entries
                        .filter { it.isWorkday && it.worked == Duration.ZERO && it.date < today }
                        .map { it.date }
                    netBalance = entries.fold(Duration.ZERO) { sum, entry -> sum + entry.overtime - entry.deficit }
                }
                .onFailure { e -> onError(e.message ?: "Failed to calculate overtime") }

            isLoading = false
        }
    }

    fun syncAbsences() {
        if (!appState.absenceIoEnabled || isSyncing) return
        if (appState.absenceIoKeyId.isBlank() || appState.absenceIoKeySecret.isBlank()) return
        scope.launch {
            isSyncing = true
            syncError = null
            try {
                val client = AbsenceIoClient(appState.absenceIoKeyId, appState.absenceIoKeySecret)
                val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
                client.fetchAbsences(appState.overtimeStartDate, today)
                    .onSuccess { absences ->
                        val importedRanges = absences.mapNotNull { entry ->
                            val start = runCatching { LocalDate.parse(entry.start.take(10)) }.getOrNull()
                            val end = runCatching { LocalDate.parse(entry.end.take(10)) }.getOrNull()
                            if (start != null && end != null) {
                                ExcludedDateRange(
                                    start = start,
                                    end = end,
                                    label = entry.reason?.name ?: "Absence",
                                    source = ExclusionSource.ABSENCE_IO
                                )
                            } else null
                        }
                        val manualRanges = appState.excludedDateRanges.filter {
                            it.source == ExclusionSource.MANUAL
                        }
                        appState.updateExcludedDateRanges(manualRanges + importedRanges)
                        appState.updateAbsenceIoLastSync(
                            java.time.LocalDateTime.now().toString().take(16).replace('T', ' ')
                        )
                        refresh()
                    }
                    .onFailure { e ->
                        val reason = absenceErrorText(e)
                        syncError = reason
                        onError("Absences weren\u2019t synced. $reason")
                    }
            } finally {
                isSyncing = false
            }
        }
    }

    fun testAbsenceConnection(onResult: (Result<Unit>) -> Unit) {
        if (appState.absenceIoKeyId.isBlank() || appState.absenceIoKeySecret.isBlank()) {
            onResult(Result.failure(Exception("API credentials are empty")))
            return
        }
        scope.launch {
            val client = AbsenceIoClient(appState.absenceIoKeyId, appState.absenceIoKeySecret)
            val result = client.testConnection()
            onResult(result)
        }
    }
}
