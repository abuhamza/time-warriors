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
import com.timewgui.domain.model.overtimeBalance
import com.timewgui.domain.text.ExplainedException
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.asPhrase
import kotlin.time.Clock
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn

class OvertimeViewModel(
    private val timewCli: TimewCli,
    private val appState: AppState,
    private val onError: (Phrase) -> Unit = {}
) {
    var netBalance: Duration by mutableStateOf(Duration.ZERO)
        private set

    var entries: List<DailyOvertimeEntry> by mutableStateOf(emptyList())
        private set

    /** True when the last load failed, so that the figures are missing or out of date. */
    var loadFailed: Boolean by mutableStateOf(false)
        private set

    var unreviewedDays: List<LocalDate> by mutableStateOf(emptyList())
        private set

    var isSyncing: Boolean by mutableStateOf(false)
        private set

    var syncError: Phrase? by mutableStateOf(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val refresher = Refresher(scope, ::load)

    fun refresh() {
        if (appState.overtimeEnabled) refresher.request()
    }

    private suspend fun load() {
        val tz = TimeZone.currentSystemDefault()
        val today = Clock.System.todayIn(tz)
        val startDate = appState.overtimeStartDate
        val tomorrow = today.plus(DatePeriod(days = 1))

        val result = timewCli.exportIntervals(range = "$startDate - $tomorrow")
        result
            .onSuccess { intervals ->
                val rules = appState.targetRules()
                // Years of days are too much for the thread that draws the window
                val balance = withContext(Dispatchers.Default) {
                    overtimeBalance(intervals, startDate, rules, Clock.System.now(), tz)
                }
                entries = balance.entries
                unreviewedDays = balance.missingDays
                netBalance = balance.net
            }
            // Once is enough when every refresh fails
            .onFailure { e -> if (!loadFailed) onError(e.asPhrase { it.errors.balanceNotLoaded }) }
        loadFailed = result.isFailure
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
                                    label = entry.reason?.name.orEmpty(),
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
                        onError(Phrase { it.errors.absencesNotSynced(reason.say(it)) })
                    }
            } finally {
                isSyncing = false
            }
        }
    }

    fun testAbsenceConnection(onResult: (Result<Unit>) -> Unit) {
        if (appState.absenceIoKeyId.isBlank() || appState.absenceIoKeySecret.isBlank()) {
            onResult(Result.failure(ExplainedException(Phrase { it.settings.keysMissing })))
            return
        }
        scope.launch {
            val client = AbsenceIoClient(appState.absenceIoKeyId, appState.absenceIoKeySecret)
            val result = client.testConnection()
            onResult(result)
        }
    }
}
