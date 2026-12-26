package com.timewgui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.TimewarriorDateFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

enum class ViewMode { DAY, WEEK }

class TimelineViewModel(
    private val timewCli: TimewCli,
    private val onError: (String) -> Unit = {}
) {
    var selectedDate: LocalDate by mutableStateOf(Clock.System.todayIn(TimeZone.currentSystemDefault()))
        private set

    var viewMode: ViewMode by mutableStateOf(ViewMode.DAY)
        private set

    var intervals: List<Interval> by mutableStateOf(emptyList())
        private set

    /** True while another range is being loaded. A refresh of the shown range keeps it on screen. */
    var isLoading: Boolean by mutableStateOf(false)
        private set

    /** Range that [intervals] was loaded for. */
    private var loadedRange: String? = null

    /** Range last requested by a report. Refreshes keep using it until the timeline's own range is shown again. */
    private var reportRange: String? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        scope.launch { refreshIntervals() }
    }

    fun navigateNext() {
        reportRange = null
        selectedDate = when (viewMode) {
            ViewMode.DAY -> selectedDate.plus(DatePeriod(days = 1))
            ViewMode.WEEK -> selectedDate.plus(DatePeriod(days = 7))
        }
        scope.launch { refreshIntervals() }
    }

    fun navigatePrevious() {
        reportRange = null
        selectedDate = when (viewMode) {
            ViewMode.DAY -> selectedDate.minus(DatePeriod(days = 1))
            ViewMode.WEEK -> selectedDate.minus(DatePeriod(days = 7))
        }
        scope.launch { refreshIntervals() }
    }

    fun jumpToDate(date: LocalDate) {
        reportRange = null
        selectedDate = date
        scope.launch { refreshIntervals() }
    }

    fun jumpToToday() {
        reportRange = null
        selectedDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
        scope.launch { refreshIntervals() }
    }

    fun switchViewMode(mode: ViewMode) {
        reportRange = null
        viewMode = mode
        scope.launch { refreshIntervals() }
    }

    fun fetchForRange(start: LocalDate, end: LocalDate) {
        reportRange = "$start - ${end.plus(DatePeriod(days = 1))}"
        refreshIntervals()
    }

    fun refreshIntervals(): Job =
        scope.launch {
            val range = reportRange ?: computeExportRange()
            if (range != loadedRange) isLoading = true
            timewCli.exportIntervals(range = range, tags = emptyList())
                .onSuccess { intervalList ->
                    intervals = intervalList
                    loadedRange = range
                }
                .onFailure { e -> onError(e.message ?: "Failed to load intervals") }
            isLoading = false
        }

    fun deleteInterval(interval: Interval) {
        scope.launch {
            timewCli.onInterval(interval) { timewCli.deleteInterval(it) }
                .onFailure { e -> onError(e.message ?: "Failed to delete interval") }
            refreshIntervals()
        }
    }

    /**
     * Saves an edited interval, sending only the fields that changed. Times are local "HH:mm" on the start's date.
     * Steps run one at a time and stop at the first failure.
     */
    fun updateInterval(
        interval: Interval,
        startTime: String,
        endTime: String?,
        tags: List<String>,
        annotation: String?
    ) {
        val tz = TimeZone.currentSystemDefault()
        val oldStart = interval.start.toLocalDateTime(tz)
        val oldEnd = interval.end?.toLocalDateTime(tz)
        fun timewTime(date: LocalDate, time: String) =
            "${date.toString().replace("-", "")}T${time.replace(":", "")}00"

        val newStart = timewTime(oldStart.date, startTime)
            .takeIf { startTime != oldStart.time.toString().take(5) }
        val newEnd = endTime?.let { timewTime(oldStart.date, it) }
            .takeIf { endTime != oldEnd?.time?.toString()?.take(5) }

        val steps = mutableListOf<suspend (id: Int) -> Result<Unit>>()
        newStart?.let { steps += { id -> timewCli.modifyStart(id, it) } }
        newEnd?.let { steps += { id -> timewCli.modifyEnd(id, it) } }
        // timew rejects a start past the current end, so when moving later the end goes first
        if (newStart != null && oldEnd != null &&
            newStart >= timewTime(oldEnd.date, oldEnd.time.toString().take(5))
        ) {
            steps.reverse()
        }
        if (tags != interval.tags) {
            // `timew retag` refuses an empty tag list
            steps += { id -> if (tags.isEmpty()) timewCli.removeTags(id, interval.tags) else timewCli.replaceTags(id, tags) }
        }
        if (annotation.orEmpty() != interval.annotation.orEmpty()) {
            steps += { id -> timewCli.annotate(id, annotation.orEmpty()) }
        }

        scope.launch {
            timewCli.onInterval(interval) { id ->
                steps.firstNotNullOfOrNull { step -> step(id).takeIf { it.isFailure } } ?: Result.success(Unit)
            }.onFailure { e -> onError(e.message ?: "Failed to update interval") }
            refreshIntervals()
        }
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
            }.onFailure { e -> onError(e.message ?: "Failed to change the interval's times") }
            refreshIntervals().join()
        }
    }

    fun modifyStart(id: Int, newTime: String) {
        scope.launch {
            timewCli.modifyStart(id, newTime)
                .onSuccess { refreshIntervals() }
                .onFailure { e -> onError(e.message ?: "Failed to modify start") }
        }
    }

    fun modifyEnd(id: Int, newTime: String) {
        scope.launch {
            timewCli.modifyEnd(id, newTime)
                .onSuccess { refreshIntervals() }
                .onFailure { e -> onError(e.message ?: "Failed to modify end") }
        }
    }

    fun moveInterval(id: Int, newStart: String) {
        scope.launch {
            timewCli.moveInterval(id, newStart)
                .onSuccess { refreshIntervals() }
                .onFailure { e -> onError(e.message ?: "Failed to move interval") }
        }
    }

    fun lengthen(id: Int, duration: String) {
        scope.launch {
            timewCli.lengthen(id, duration)
                .onSuccess { refreshIntervals() }
                .onFailure { e -> onError(e.message ?: "Failed to lengthen interval") }
        }
    }

    fun shorten(id: Int, duration: String) {
        scope.launch {
            timewCli.shorten(id, duration)
                .onSuccess { refreshIntervals() }
                .onFailure { e -> onError(e.message ?: "Failed to shorten interval") }
        }
    }

    fun splitInterval(interval: Interval) {
        scope.launch {
            timewCli.onInterval(interval) { timewCli.splitInterval(it) }
                .onFailure { e -> onError(e.message ?: "Failed to split interval") }
            refreshIntervals()
        }
    }

    fun joinIntervals(id1: Int, id2: Int) {
        scope.launch {
            timewCli.joinIntervals(id1, id2)
                .onSuccess { refreshIntervals() }
                .onFailure { e -> onError(e.message ?: "Failed to join intervals") }
        }
    }

    fun replaceTags(id: Int, tags: List<String>) {
        scope.launch {
            timewCli.replaceTags(id, tags)
                .onSuccess { refreshIntervals() }
                .onFailure { e -> onError(e.message ?: "Failed to update tags") }
        }
    }

    fun annotate(id: Int, annotation: String) {
        scope.launch {
            timewCli.annotate(id, annotation)
                .onSuccess { refreshIntervals() }
                .onFailure { e -> onError(e.message ?: "Failed to annotate") }
        }
    }

    /**
     * Create a new interval in the given free gap.
     * Uses the whole gap as [start, end).
     */
    fun createIntervalForGap(start: String, end: String, tags: List<String>) {
        scope.launch {
            timewCli.track(start, end, tags)
                .onFailure { e -> onError(e.message ?: "Failed to create interval") }
            refreshIntervals()
        }
    }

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
        val dayStart = date.atStartOfDayIn(tz)
        val dayEnd = date.plus(DatePeriod(days = 1)).atStartOfDayIn(tz)
        val now = Clock.System.now()

        return getIntervalsForDate(date).fold(Duration.ZERO) { acc, interval ->
            val effectiveStart = maxOf(interval.start, dayStart)
            val effectiveEnd = interval.end?.let { minOf(it, dayEnd) }
                ?: minOf(now, dayEnd)
            val overlapMs = (effectiveEnd.toEpochMilliseconds() - effectiveStart.toEpochMilliseconds())
                .coerceAtLeast(0)
            acc + overlapMs.milliseconds
        }
    }

    fun getWeeklyTotal(): Duration {
        val (weekStart, weekEnd) = getWeekRange(selectedDate)
        val tz = TimeZone.currentSystemDefault()
        var total = 0L
        var d = weekStart
        while (d < weekEnd) {
            total += getDailyTotal(d).inWholeMilliseconds
            d = d.plus(DatePeriod(days = 1))
        }
        return total.milliseconds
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

