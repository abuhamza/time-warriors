package com.timewgui.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.TargetRules
import com.timewgui.domain.model.emptyDay
import com.timewgui.ui.components.DatePickerPopup
import com.timewgui.ui.components.DayTimeline
import com.timewgui.ui.components.EmptyState
import com.timewgui.ui.components.FillGapDialog
import com.timewgui.ui.components.GapProposal
import com.timewgui.ui.components.GapRow
import com.timewgui.ui.components.IntervalDetailPanel
import com.timewgui.ui.components.IntervalRow
import com.timewgui.ui.components.SegmentedChoice
import com.timewgui.ui.components.StaleNotice
import com.timewgui.ui.components.TableSheet
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.components.TimewIconButton
import com.timewgui.ui.components.WeekTimeline
import com.timewgui.ui.components.capGap
import com.timewgui.ui.components.formatDay
import com.timewgui.ui.components.formatDayMonth
import com.timewgui.ui.components.formatDurationCompact
import com.timewgui.ui.components.rememberNow
import com.timewgui.ui.components.requestSoon
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewTypography
import com.timewgui.viewmodel.TagViewModel
import com.timewgui.viewmodel.TimelineViewModel
import com.timewgui.viewmodel.ViewMode
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn

/** From this width on the edit panel has its own column. Below, it covers part of the page. */
private val RoomForPanel = 860.dp

/** What the page shows. While another day or week loads this stays the previous one, so that the page doesn't jump. */
private class ShownPeriod(val date: LocalDate, val mode: ViewMode, val intervals: List<Interval>, val failed: Boolean)

@Composable
fun TimelineScreen(
    timelineViewModel: TimelineViewModel,
    tagViewModel: TagViewModel,
    rules: TargetRules,
    /** Day to open with, null for today. */
    initialDate: LocalDate? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalTimewColors.current
    var editing by remember { mutableStateOf<Interval?>(null) }
    // Counts the opened intervals: a refreshed version of the same one must not reset what was typed
    var editSession by remember { mutableStateOf(0) }
    var returnFocusTo by remember { mutableStateOf<Instant?>(null) }
    val rowFocus = remember { FocusRequester() }
    var pendingGap by remember { mutableStateOf<GapProposal?>(null) }
    // An interval was added that starts at [returnFocusTo]. Its row gets the focus, as the button that added it is gone.
    var added by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }

    // For when the control that was used is gone or disabled
    val dateFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { if (initialDate != null) dateFocus.requestSoon() }

    LaunchedEffect(Unit) {
        timelineViewModel.show(initialDate ?: Clock.System.todayIn(TimeZone.currentSystemDefault()), ViewMode.DAY)
        ready = true
    }

    val lastShown = remember { arrayOfNulls<ShownPeriod>(1) }
    if (ready && !timelineViewModel.isLoading) {
        lastShown[0] = ShownPeriod(
            timelineViewModel.selectedDate, timelineViewModel.viewMode, timelineViewModel.intervals, timelineViewModel.loadFailed
        )
    }
    val shown = lastShown[0]
    val isSlow by produceState(false, timelineViewModel.isLoading) {
        value = false
        if (timelineViewModel.isLoading) {
            delay(400)
            value = true
        }
    }

    fun edit(interval: Interval, fromList: Boolean) {
        editing = interval
        editSession++
        returnFocusTo = interval.start.takeIf { fromList }
    }

    fun closePanel() {
        editing = null
        // The row is gone if its interval was deleted or moved
        if (returnFocusTo != null) runCatching { rowFocus.requestFocus() }
    }

    LaunchedEffect(added, pendingGap, timelineViewModel.intervals) {
        if (added && pendingGap == null && rowFocus.requestSoon()) added = false
    }

    fun goTo(navigate: () -> Unit) {
        editing = null
        navigate()
    }

    fun offerGap(start: Instant, end: Instant, date: LocalDate) {
        val activeStart = shown?.intervals?.find { it.isActive }?.start
        // Adding an interval shifts the IDs, so an open edit panel would act on the wrong one
        capGap(start, end, activeStart, Clock.System.now())?.let { (from, to) ->
            editing = null
            pendingGap = GapProposal(date, from, to)
        }
    }

    // Movable, so that what was typed is kept when the panel changes its place with the width of the window
    val panel = remember { movableContentOf { panelModifier: Modifier ->
        editing?.let { interval ->
            key(editSession) {
                IntervalDetailPanel(
                    interval = interval,
                    others = timelineViewModel.intervals.filter { it.start != interval.start },
                    availableTags = tagViewModel.activeTags,
                    onSave = { start, end, tags, annotation ->
                        val session = editSession
                        val change = timelineViewModel.updateInterval(interval, start, end, tags, annotation)
                        timelineViewModel.awaitOrReport(change).also { result ->
                            if (session != editSession || editing == null) return@also
                            if (result.isSuccess) closePanel()
                            // Some of the changes may have been made before one was refused
                            else timelineViewModel.intervals.find { it.start == start || it.start == interval.start }?.let { editing = it }
                        }
                    },
                    onDelete = {
                        timelineViewModel.deleteInterval(interval)
                        closePanel()
                    },
                    onSplit = {
                        timelineViewModel.splitInterval(interval)
                        closePanel()
                    },
                    onDismiss = ::closePanel,
                    modifier = panelModifier
                )
            }
        }
    } }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(colors.bgPrimary)
            .onKeyEvent { event ->
                (editing != null && event.key == Key.Escape && event.type == KeyEventType.KeyDown).also { if (it) closePanel() }
            }
    ) {
        val pageHeight = maxHeight
        val panelBeside = maxWidth >= RoomForPanel
        Row(Modifier.fillMaxSize()) {
            Column(
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
                    // The panel covers it then
                    .focusProperties { canFocus = panelBeside || editing == null }
                    .padding(top = 16.dp, bottom = 20.dp)
            ) {
                val date = shown?.date ?: timelineViewModel.selectedDate
                val mode = shown?.mode ?: ViewMode.DAY
                val now = rememberNow(shown?.intervals)
                val tz = TimeZone.currentSystemDefault()
                PeriodNavigation(
                    date = date,
                    mode = mode,
                    today = now.toLocalDateTime(tz).date,
                    onPrevious = { goTo(timelineViewModel::navigatePrevious) },
                    onNext = { goTo(timelineViewModel::navigateNext) },
                    onPick = { goTo { timelineViewModel.jumpToDate(it) } },
                    dateFocus = dateFocus,
                    onToday = {
                        goTo(timelineViewModel::jumpToToday)
                        scope.launch { dateFocus.requestSoon() }
                    },
                    onMode = { goTo { timelineViewModel.switchViewMode(it) } }
                )

                if (timelineViewModel.refreshFailed && shown?.failed == false) {
                    StaleNotice(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) { timelineViewModel.refreshIntervals() }
                }

                val days = if (mode == ViewMode.DAY) listOf(date) else daysOfWeek(date)
                val periodStart = days.first().bounds(tz).first
                val periodEnd = days.last().bounds(tz).second
                val intervals = remember(shown?.intervals, now, periodStart) {
                    shown?.intervals.orEmpty().within(periodStart, periodEnd, now)
                }
                val hasData = shown != null && !shown.failed
                Summary(
                    total = if (hasData) days.fold(Duration.ZERO) { sum, day -> sum + intervals.minutesOn(day, tz, now) } else null,
                    title = if (mode == ViewMode.DAY) "Tracked on this day" else "Tracked in this week",
                    details = when {
                        isSlow || !hasData && shown?.failed != true -> "Loading…"
                        shown?.failed == true -> "Not loaded"
                        intervals.isEmpty() -> "No intervals"
                        else -> if (intervals.size == 1) "1 interval" else "${intervals.size} intervals"
                    },
                    canAdd = hasData && periodStart <= now,
                    onAdd = {
                        editing = null
                        pendingGap = proposeInterval(date, intervals, now, tz)
                    }.takeIf { mode == ViewMode.DAY }
                )

                val tagColors = remember(intervals, tagViewModel.tagColors) {
                    intervals.flatMap { it.tags }.distinct().associateWith { tagViewModel.getColorForTag(it) }
                }
                when {
                    shown == null -> Unit
                    shown.failed -> TableSheet(first = true, last = true) {
                        EmptyState(if (mode == ViewMode.DAY) "This day couldn't be loaded." else "This week couldn't be loaded.") {
                            TimewButton("Try again", onClick = { timelineViewModel.refreshIntervals() })
                        }
                    }
                    mode == ViewMode.DAY -> {
                        DayTimeline(
                            date = date,
                            intervals = shown.intervals,
                            tagColors = tagColors,
                            selected = editing,
                            onIntervalSelected = { edit(it, fromList = false) },
                            onGapClicked = { start, end -> offerGap(start, end, date) },
                            onIntervalDragged = { interval, newStart, newEnd ->
                                // An open edit panel for it would show the old times
                                if (editing?.start == interval.start) editing = null
                                timelineViewModel.changeTimes(interval, newStart, newEnd).join()
                            },
                            modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp)
                        )
                        DayTable(
                            intervals = intervals,
                            date = date,
                            now = now,
                            rules = rules,
                            getTagColor = tagViewModel::getColorForTag,
                            editing = editing,
                            focusRow = returnFocusTo,
                            rowFocus = rowFocus,
                            onEdit = { edit(it, fromList = true) },
                            onFill = { start, end -> offerGap(start, end, date) }
                        )
                    }
                    else -> WeekTimeline(
                        startDate = days.first(),
                        intervalsByDay = remember(intervals, days) {
                            days.associateWith { day -> day.bounds(tz).let { (start, end) -> intervals.within(start, end, now) } }
                        },
                        emptyDay = { rules.emptyDay(it, now.toLocalDateTime(tz).date) },
                        tagColors = tagColors,
                        dailyTotals = remember(intervals, now) {
                            days.associateWith { day -> intervals.minutesOn(day, tz, now) }
                        },
                        onDayClicked = { day ->
                            goTo { timelineViewModel.show(day, ViewMode.DAY) }
                            scope.launch { dateFocus.requestSoon() }
                        },
                        onIntervalSelected = { edit(it, fromList = false) },
                        selected = editing,
                        // The seven rows share the height left by the controls, the figure and the hours
                        rowHeight = ((pageHeight - 210.dp) / 7).coerceIn(48.dp, 84.dp),
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
            }
            if (panelBeside) panel(Modifier)
        }
        if (!panelBeside) Box(Modifier.align(Alignment.CenterEnd)) { panel(Modifier) }
    }

    pendingGap?.let { gap ->
        FillGapDialog(
            gap = gap,
            intervals = timelineViewModel.intervals,
            availableTags = tagViewModel.activeTags,
            onConfirm = { start, end, tags ->
                timelineViewModel.addInterval(start, end, tags).onSuccess {
                    returnFocusTo = start
                    added = true
                }
            },
            onDismiss = { pendingGap = null }
        )
    }
}

@Composable
private fun PeriodNavigation(
    date: LocalDate,
    mode: ViewMode,
    today: LocalDate,
    dateFocus: FocusRequester,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPick: (LocalDate) -> Unit,
    onToday: () -> Unit,
    onMode: (ViewMode) -> Unit
) {
    val isDay = mode == ViewMode.DAY
    var picking by remember { mutableStateOf(false) }
    val label = if (isDay) formatDay(date) else formatWeek(daysOfWeek(date).first(), today.year)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Before the date, whose width changes, so that they stay under the pointer
        TimewIconButton(
            Icons.AutoMirrored.Outlined.KeyboardArrowLeft, if (isDay) "Previous day" else "Previous week", onPrevious,
            tint = LocalTimewColors.current.textPrimary
        )
        TimewIconButton(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight, if (isDay) "Next day" else "Next week", onNext,
            tint = LocalTimewColors.current.textPrimary
        )
        Box {
            TimewButton(
                text = label,
                onClick = { picking = true },
                icon = Icons.Outlined.CalendarMonth,
                modifier = Modifier.focusRequester(dateFocus).semantics { contentDescription = "$label, pick another day" }
            )
            if (picking) {
                DatePickerPopup(
                    selected = date,
                    onPick = {
                        picking = false
                        onPick(it)
                    },
                    onDismiss = { picking = false }
                )
            }
        }
        TimewButton(
            text = if (isDay) "Today" else "This week",
            onClick = onToday,
            enabled = if (isDay) date != today else today !in daysOfWeek(date)
        )
        Spacer(Modifier.weight(1f))
        SegmentedChoice(
            options = ViewMode.entries,
            selected = mode,
            onSelect = onMode,
            label = { if (it == ViewMode.DAY) "Day" else "Week" }
        )
    }
}

/** The period's total as the leading figure. [total] is null while it isn't known. */
@Composable
private fun Summary(total: Duration?, title: String, details: String, canAdd: Boolean, onAdd: (() -> Unit)?) {
    val colors = LocalTimewColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Text(total?.let(::formatDurationCompact) ?: "–", style = TimewTypography.figure, color = colors.textPrimary, maxLines = 1)
        Column(Modifier.weight(1f).padding(bottom = 6.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            Text(details, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, maxLines = 1)
        }
        if (onAdd != null) {
            TimewButton(
                "Add interval",
                onClick = onAdd,
                enabled = canAdd,
                icon = Icons.Outlined.Add,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
    }
}

/** The day's intervals and the untracked time in between. Everything the drawn timeline offers works here by keyboard. */
@Composable
private fun DayTable(
    intervals: List<Interval>,
    date: LocalDate,
    now: Instant,
    rules: TargetRules,
    getTagColor: (String) -> Color,
    editing: Interval?,
    focusRow: Instant?,
    rowFocus: FocusRequester,
    onEdit: (Interval) -> Unit,
    onFill: (Instant, Instant) -> Unit
) {
    val tz = TimeZone.currentSystemDefault()
    val rows = remember(intervals, date, now) { dayRows(intervals, date, tz, now) }
    if (rows.isEmpty()) {
        TableSheet(first = true, last = true) {
            val empty = rules.emptyDay(date, now.toLocalDateTime(tz).date)
            EmptyState(
                when {
                    empty == null -> "This day is still to come."
                    empty.isMissing -> "Nothing tracked. The balance counts this workday as missing."
                    else -> "${empty.text}."
                }
            )
        }
    }
    val activeStart = intervals.find { it.isActive }?.start
    rows.forEachIndexed { index, row ->
        TableSheet(first = index == 0, last = index == rows.lastIndex) {
            when (row) {
                is DashboardRow.Day -> Unit
                is DashboardRow.Gap -> GapRow(
                    row.start,
                    row.end,
                    onFill = { onFill(row.start, row.end) }.takeIf { capGap(row.start, row.end, activeStart, now) != null }
                )
                is DashboardRow.Entry -> IntervalRow(
                    interval = row.interval,
                    dayStart = row.dayStart,
                    dayEnd = row.dayEnd,
                    now = now,
                    worked = row.worked,
                    getTagColor = getTagColor,
                    selected = editing?.start == row.interval.start,
                    onClick = { onEdit(row.interval) },
                    modifier = if (row.interval.start == focusRow) Modifier.focusRequester(rowFocus) else Modifier
                ) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = LocalTimewColors.current.textOnCardSecondary,
                        modifier = Modifier.padding(end = 7.dp).size(18.dp)
                    )
                }
            }
        }
    }
}

/** A week as "21 – 27 Dec" or "28 Dec – 3 Jan 2027", with the year only when it isn't [currentYear]. */
internal fun formatWeek(monday: LocalDate, currentYear: Int): String {
    val sunday = monday.plus(DatePeriod(days = 6))
    val from = if (monday.month == sunday.month) "${monday.day}" else formatDayMonth(monday)
    val year = if (monday.year == currentYear && sunday.year == currentYear) "" else " ${sunday.year}"
    return "$from – ${formatDayMonth(sunday)}$year"
}

/**
 * Times to start the "Add interval" form with: from the last interval of the day until now. A past day has no such end,
 * so there the user has to say it. [ofDay] are the intervals on [date].
 */
internal fun proposeInterval(date: LocalDate, ofDay: List<Interval>, now: Instant, tz: TimeZone): GapProposal {
    if (ofDay.any { it.isActive }) return GapProposal(date, null, null)
    val lastEnd = ofDay.mapNotNull { it.end }.maxOrNull()?.takeIf { it.toLocalDateTime(tz).date == date }
    val untilNow = date == now.toLocalDateTime(tz).date && lastEnd != null && now - lastEnd >= 1.minutes
    return GapProposal(date, lastEnd, now.takeIf { untilNow })
}
