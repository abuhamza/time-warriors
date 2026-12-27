package com.timewgui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.TimewarriorDateFormat
import com.timewgui.domain.model.totalWithin
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn

enum class ViewMode { DAY, WEEK }

class TimelineViewModel(
    private val timewCli: TimewCli,
    /** For what goes wrong while something is loaded that the user didn't ask for. */
    private val onLoadError: ((String) -> Unit)? = null,
    private val onError: (String) -> Unit = {}
) {
    var selectedDate: LocalDate by mutableStateOf(Clock.System.todayIn(TimeZone.currentSystemDefault()))
        private set

    var viewMode: ViewMode by mutableStateOf(ViewMode.DAY)
        private set

    var intervals: List<Interval> by mutableStateOf(emptyList())
        private set

    /** True while another range is being loaded. A refresh of the shown range keeps it on screen. */
    var isLoading: Boolean by mutableStateOf(true)
        private set

    /** True when the range to show couldn't be loaded, so that [intervals] belongs to another one. */
    var loadFailed: Boolean by mutableStateOf(false)
        private set

    /** True when the last load failed. Without [loadFailed] the [intervals] are the right ones, but maybe out of date. */
    var refreshFailed: Boolean by mutableStateOf(false)
        private set

    /** Counts how often a refresh brought other intervals for the same range, so something was changed. */
    var changes: Int by mutableStateOf(0)
        private set

    /** Range that [intervals] was loaded for. */
    private var loadedRange: String? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val refresher = Refresher(scope, ::load)

    fun navigateNext() {
        selectedDate = when (viewMode) {
            ViewMode.DAY -> selectedDate.plus(DatePeriod(days = 1))
            ViewMode.WEEK -> selectedDate.plus(DatePeriod(days = 7))
        }
        refreshIntervals()
    }

    fun navigatePrevious() {
        selectedDate = when (viewMode) {
            ViewMode.DAY -> selectedDate.minus(DatePeriod(days = 1))
            ViewMode.WEEK -> selectedDate.minus(DatePeriod(days = 7))
        }
        refreshIntervals()
    }

    fun jumpToDate(date: LocalDate) {
        selectedDate = date
        refreshIntervals()
    }

    fun jumpToToday() {
        selectedDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
        refreshIntervals()
    }

    /** Shows [date] in [mode] with a single load. */
    fun show(date: LocalDate, mode: ViewMode) {
        selectedDate = date
        viewMode = mode
        refreshIntervals()
    }

    fun switchViewMode(mode: ViewMode) {
        viewMode = mode
        refreshIntervals()
    }

    fun refreshIntervals(): Job {
        if (computeExportRange() != loadedRange) isLoading = true
        return refresher.request()
    }

    private suspend fun load() {
        val range = computeExportRange()
        val result = timewCli.exportIntervals(range = range, tags = emptyList())
        // Another range was chosen while this one was loading
        if (range != computeExportRange()) return
        result
            .onSuccess { intervalList ->
                if (range == loadedRange && intervalList != intervals) changes++
                intervals = intervalList
                loadedRange = range
            }
            // Once is enough when every refresh fails
            .onFailure { e -> if (!refreshFailed) (onLoadError ?: onError)(e.message ?: "Failed to load intervals") }
        refreshFailed = result.isFailure
        loadFailed = range != loadedRange
        isLoading = false
    }

    fun deleteInterval(interval: Interval) {
        scope.launch {
            timewCli.onInterval(interval) { timewCli.deleteInterval(it) }
                .onFailure { e -> onError("The interval wasn't deleted: ${e.message}") }
            refreshIntervals()
        }
    }

    /**
     * Saves an edited interval, sending only the fields that changed. [end] is null for a running timer.
     * Steps run one at a time and stop at the first failure. The result comes once the intervals are loaded again. The
     * caller tells the user about a failure, see [awaitOrReport].
     */
    fun updateInterval(
        interval: Interval,
        start: Instant,
        end: Instant?,
        tags: List<String>,
        annotation: String?
    ): Deferred<Result<Unit>> {
        val oldEnd = interval.end
        val steps = mutableListOf<suspend (id: Int) -> Result<Unit>>()
        if (start != interval.start) steps += { id -> timewCli.modifyStart(id, TimewarriorDateFormat.format(start)) }
        if (end != null && end != oldEnd) steps += { id -> timewCli.modifyEnd(id, TimewarriorDateFormat.format(end)) }
        // timew rejects a start past the current end, so when moving later the end goes first
        if (oldEnd != null && start >= oldEnd) steps.reverse()
        if (tags != interval.tags) {
            // `timew retag` refuses an empty tag list
            steps += { id -> if (tags.isEmpty()) timewCli.removeTags(id, interval.tags) else timewCli.replaceTags(id, tags) }
        }
        if (annotation.orEmpty() != interval.annotation.orEmpty()) {
            steps += { id -> timewCli.annotate(id, annotation.orEmpty()) }
        }

        return scope.async {
            val result = timewCli.onInterval(interval) { id ->
                steps.firstNotNullOfOrNull { step -> step(id).takeIf { it.isFailure } } ?: Result.success(Unit)
            }
            refreshIntervals().join()
            result
        }
    }

    /** Waits for a change whose failure the caller shows. If the caller is gone by then, it is reported here. */
    suspend fun awaitOrReport(change: Deferred<Result<Unit>>): Result<Unit> = try {
        change.await()
    } catch (e: CancellationException) {
        scope.launch { change.await().onFailure { onError("The interval wasn't saved: ${it.message}") } }
        throw e
    }

    /**
     * Saves a drag on the timeline: a new start, a new end or, if both changed, the whole interval moved to [newStart].
     * It is always a single command, so if timew refuses it nothing has changed. The job ends once the result is loaded.
     */
    fun changeTimes(interval: Interval, newStart: Instant, newEnd: Instant?): Job {
        val start = TimewarriorDateFormat.format(newStart)
        return scope.launch {
            timewCli.onInterval(interval) { id ->
                when {
                    newEnd == null || newEnd == interval.end -> timewCli.modifyStart(id, start)
                    newStart == interval.start -> timewCli.modifyEnd(id, TimewarriorDateFormat.format(newEnd))
                    else -> timewCli.moveInterval(id, start)
                }
            }.onFailure { e -> onError("The interval's times weren't changed: ${e.message}") }
            refreshIntervals().join()
        }
    }

    fun splitInterval(interval: Interval) {
        scope.launch {
            timewCli.onInterval(interval) { timewCli.splitInterval(it) }
                .onFailure { e -> onError("The interval wasn't split: ${e.message}") }
            refreshIntervals()
        }
    }

    /** Tracks the time from [start] to [end]. The caller tells the user about a failure. */
    suspend fun addInterval(start: Instant, end: Instant, tags: List<String>): Result<Unit> = awaitOrReport(
        scope.async {
            timewCli.track(TimewarriorDateFormat.format(start), TimewarriorDateFormat.format(end), tags)
                .also { refreshIntervals() }
        }
    )

    fun getIntervalsForDate(date: LocalDate): List<Interval> {
        val tz = TimeZone.currentSystemDefault()
        val dayStart = date.atStartOfDayIn(tz)
        val dayEnd = date.plus(DatePeriod(days = 1)).atStartOfDayIn(tz)

        return intervals.filter { interval ->
            val intervalEnd = interval.end ?: Clock.System.now()
            interval.start < dayEnd && intervalEnd > dayStart
        }
    }

    fun getDailyTotal(date: LocalDate): Duration {
        val tz = TimeZone.currentSystemDefault()
        return intervals.totalWithin(
            date.atStartOfDayIn(tz), date.plus(DatePeriod(days = 1)).atStartOfDayIn(tz), Clock.System.now()
        )
    }

    private fun computeExportRange(): String {
        return when (viewMode) {
            ViewMode.DAY -> selectedDate.toString()
            ViewMode.WEEK -> {
                val (weekStart, weekEnd) = getWeekRange(selectedDate)
                "$weekStart - $weekEnd"
            }
        }
    }

    private fun getWeekRange(date: LocalDate): Pair<LocalDate, LocalDate> {
        val daysSinceMonday = date.dayOfWeek.ordinal
        val weekStart = date.minus(DatePeriod(days = daysSinceMonday))
        val weekEnd = weekStart.plus(DatePeriod(days = 7))
        return weekStart to weekEnd
    }
}

