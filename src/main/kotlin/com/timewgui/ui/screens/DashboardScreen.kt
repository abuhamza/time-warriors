package com.timewgui.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.timewgui.domain.isOpen
import com.timewgui.domain.leftFromEarlier
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.todaysTasks
import com.timewgui.ui.components.BalanceCurve
import com.timewgui.ui.components.DayTimeline
import com.timewgui.ui.components.EmptyState
import com.timewgui.ui.components.FillGapDialog
import com.timewgui.ui.components.GapProposal
import com.timewgui.ui.components.GapRow
import com.timewgui.ui.components.IntervalRow
import com.timewgui.ui.components.Notice
import com.timewgui.ui.components.SavannaBanner
import com.timewgui.ui.components.SegmentedChoice
import com.timewgui.ui.components.StaleNotice
import com.timewgui.ui.components.TableSheet
import com.timewgui.ui.components.TargetBar
import com.timewgui.ui.components.TimerToggle
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.components.TimewIcons
import com.timewgui.ui.components.UnreviewedDaysDialog
import com.timewgui.ui.components.capGap
import com.timewgui.ui.components.formatDay
import com.timewgui.ui.components.formatDurationCompact
import com.timewgui.ui.components.formatSignedDuration
import com.timewgui.ui.components.isRunningIn
import com.timewgui.ui.components.rememberIsSlow
import com.timewgui.ui.components.rememberMinute
import com.timewgui.ui.components.rememberToday
import com.timewgui.ui.components.requestSoon
import com.timewgui.ui.components.rowButton
import com.timewgui.ui.components.shownHours
import com.timewgui.ui.navigation.Screen
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import com.timewgui.ui.theme.TimewTypography
import com.timewgui.viewmodel.AppState
import com.timewgui.viewmodel.OvertimeViewModel
import com.timewgui.viewmodel.TagViewModel
import com.timewgui.viewmodel.TaskViewModel
import com.timewgui.viewmodel.TimelineViewModel
import com.timewgui.viewmodel.TimerViewModel
import com.timewgui.viewmodel.ViewMode
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private enum class Period { TODAY, WEEK }

@Composable
fun DashboardScreen(
    timerViewModel: TimerViewModel,
    timelineViewModel: TimelineViewModel,
    tagViewModel: TagViewModel,
    overtimeViewModel: OvertimeViewModel,
    taskViewModel: TaskViewModel,
    appState: AppState,
    onStartTimer: () -> Unit,
    onContinueInterval: (Interval) -> Unit,
    onStopTimer: (Interval) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    val tz = remember { TimeZone.currentSystemDefault() }
    // The figures show minutes, so they only need to change once a minute while the timer runs
    val runningMinutes by remember { derivedStateOf { timerViewModel.elapsedTime.inWholeMinutes } }
    val today = rememberToday()
    var period by remember { mutableStateOf(Period.TODAY) }
    var showUnreviewedDialog by remember { mutableStateOf(false) }
    var pendingGap by remember { mutableStateOf<GapProposal?>(null) }
    // Start of the interval that was just added. Its row gets the focus, as the button that added it is gone.
    var added by remember { mutableStateOf<Instant?>(null) }
    val addedFocus = remember { FocusRequester() }

    LaunchedEffect(today) {
        timelineViewModel.show(today, ViewMode.WEEK)
    }
    // Also when the window gets the focus: days before this week may have been changed in the terminal
    val isFocused = LocalWindowInfo.current.isWindowFocused
    val minute by rememberMinute(timerViewModel)
    val ready = timerViewModel.hasAnswered && !timelineViewModel.isLoading // else it would load several times at the start
    LaunchedEffect(ready, today, isFocused, minute, timelineViewModel.intervals) { if (ready) overtimeViewModel.refresh() }

    val todayIntervals = remember(timelineViewModel.intervals, today) { timelineViewModel.getIntervalsForDate(today) }
    val loaded = !timelineViewModel.loadFailed && !(timelineViewModel.isLoading && timelineViewModel.intervals.isEmpty())
    val isSlow = rememberIsSlow(timelineViewModel.isLoading)
    val isWorkday = today.dayOfWeek in appState.workdays && appState.excludedDateRanges.none { today in it.start..it.end }
    // Whole minutes, so that the shown figures add up
    val trackedToday = remember(timelineViewModel.intervals, today, runningMinutes) {
        timelineViewModel.getDailyTotal(today).inWholeMinutes.minutes
    }
    val todayTotal = trackedToday.takeIf { loaded }
    val now = remember(timelineViewModel.intervals, today, runningMinutes) { Clock.System.now() }
    val rows = remember(timelineViewModel.intervals, today, period, now) {
        when (period) {
            Period.TODAY -> dayRows(timelineViewModel.intervals, today, tz, now)
            Period.WEEK -> weekRows(timelineViewModel.intervals, daysOfWeek(today), tz, now)
        }
    }

    fun offerGap(start: Instant, end: Instant) {
        val activeStart = timelineViewModel.intervals.find { it.isActive }?.start
        pendingGap = capGap(start, end, activeStart, Clock.System.now())?.let { (from, to) ->
            GapProposal(from.toLocalDateTime(tz).date, from, to)
        }
    }

    LaunchedEffect(added, pendingGap, rows) {
        // Not there when the row is scrolled out of view, or not loaded yet
        if (added != null && pendingGap == null && addedFocus.requestSoon()) added = null
    }

    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    val quickAdd = remember(taskViewModel) { QuickAdd(taskViewModel, scope) }
    val taskHost = rememberTaskListHost(taskViewModel, timerViewModel, list, quickAdd.focus)
    var showLeftDialog by remember { mutableStateOf(false) }
    val runningTaskId = taskViewModel.runningTask(timerViewModel.activeInterval)?.id
    val todaysTasks = remember(taskViewModel.tasks, today, runningTaskId) { todaysTasks(taskViewModel.tasks, today, runningTaskId) }
    val leftTasks = remember(taskViewModel.tasks, today, runningTaskId) { leftFromEarlier(taskViewModel.tasks, today, runningTaskId) }
    val leftIds = leftTasks.map { it.id }.toSet()

    /** Plans the [chosen] ones for today and the others for no day. The button for it is gone then, so the field gets the focus. */
    fun chooseLeft(chosen: Set<String>) {
        taskViewModel.chooseLeft(chosen, leftIds - chosen, today)
        quickAdd.takeFocus()
    }
    taskHost.Update(
        rows = todaysTasks,
        groups = remember(todaysTasks) { listOf(todaysTasks.filter { it.isOpen }) },
        today = today,
        runningId = runningTaskId,
        leavesOnUnplan = true,
        leavesOnMove = { it == TaskStatus.ARCHIVED }
    )

    BoxWithConstraints(modifier.fillMaxSize().background(colors.bgPrimary)) {
        // In a low window the landscape must not push today out of view
        val bannerHeight = if (maxHeight < 620.dp) TimewDimensions.bannerHeightCompact else TimewDimensions.bannerHeight
        LazyColumn(
            modifier = Modifier.fillMaxSize().onGloballyPositioned(taskHost.reorder::placeList),
            state = list,
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            if (appState.theme.hasBanner) {
                item {
                    SavannaBanner(
                        followsClock = appState.landscapeFollowsClock,
                        modifier = Modifier.fillMaxWidth().height(bannerHeight)
                    )
                }
            }
            item {
                Column(Modifier.padding(horizontal = 20.dp).padding(top = 16.dp)) {
                    if (timelineViewModel.refreshFailed || appState.overtimeEnabled && overtimeViewModel.loadFailed) {
                        val nothing = !loaded && (!appState.overtimeEnabled || overtimeViewModel.entries.isEmpty())
                        StaleNotice(
                            Modifier.padding(bottom = 12.dp),
                            if (nothing) texts.home.nothingLoaded else texts.common.outdated
                        ) {
                            timerViewModel.refreshActiveState()
                            timelineViewModel.refreshIntervals()
                            overtimeViewModel.refresh()
                        }
                    }
                    UnreadableTasksNotice(taskViewModel, Modifier.padding(bottom = 12.dp))
                    if (appState.showLanguageNote) LanguageNote(appState, Modifier.padding(bottom = 12.dp))
                    if (appState.overtimeEnabled) {
                        BalanceSection(
                            overtimeViewModel = overtimeViewModel,
                            since = appState.overtimeStartDate,
                            today = today,
                            todayTotal = todayTotal,
                            dailyTarget = if (isWorkday) appState.dailyTargetHours.hours else Duration.ZERO,
                            onReview = { showUnreviewedDialog = true },
                            onOpenDay = appState::openTimeline
                        )
                    } else {
                        TodaySection(
                            total = todayTotal,
                            target = appState.dailyTargetHours.hours.takeIf { isWorkday },
                            onSetUpOvertime = appState::setUpOvertime
                        )
                    }
                    val hours = shownHours(mapOf(today to todayIntervals), tz)
                    if (loaded) DayTimeline(
                        date = today,
                        intervals = todayIntervals,
                        tagColors = tagViewModel.tagColors,
                        onIntervalSelected = { appState.openTimeline(today) },
                        onGapClicked = ::offerGap,
                        startHour = hours.first,
                        endHour = hours.last,
                        modifier = Modifier.padding(top = 16.dp)
                    )
                    Spacer(Modifier.height(20.dp))
                }
            }
            todayList(
                host = taskHost,
                tasks = todaysTasks,
                left = leftTasks,
                quickAdd = quickAdd,
                defaultTags = appState.defaultContextTags,
                tagColor = tagViewModel::getColorForTag,
                onAddLeft = { chooseLeft(leftIds) },
                onChooseLeft = { showLeftDialog = true },
                onDismissLeft = { chooseLeft(emptySet()) }
            )
            item {
                SegmentedChoice(
                    options = Period.entries,
                    selected = period,
                    onSelect = { period = it },
                    label = { if (it == Period.TODAY) texts.common.today else texts.common.thisWeek },
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp)
                )
            }
            if (rows.isEmpty() || !loaded) {
                item {
                    TableSheet(first = true, last = true) {
                        if (timelineViewModel.loadFailed) {
                            EmptyState(if (period == Period.TODAY) texts.home.todayNotLoaded else texts.timeline.weekNotLoaded)
                        } else if (timelineViewModel.isLoading) {
                            if (isSlow) EmptyState(texts.common.loading)
                        } else {
                            EmptyState(if (period == Period.TODAY) texts.home.nothingToday else texts.home.nothingThisWeek) {
                                if (!timerViewModel.isRunning) {
                                    TimewButton(texts.common.startTimer, onClick = onStartTimer, icon = TimewIcons.PlayArrow)
                                }
                            }
                        }
                    }
                }
            }
            if (loaded) itemsIndexed(rows) { index, row ->
                TableSheet(first = index == 0, last = index == rows.lastIndex) {
                    when (row) {
                        is DashboardRow.Day -> DayRow(row, onClick = { appState.openTimeline(row.date) })
                        is DashboardRow.Gap -> GapRow(row.start, row.end, onFill = { offerGap(row.start, row.end) })
                        is DashboardRow.Entry -> IntervalRow(row.interval, row.dayStart, row.dayEnd, now, row.worked, tagViewModel::getColorForTag) {
                            val running = row.interval.isRunningIn(row.dayEnd, now)
                            // The part of an earlier day has no button while its interval goes on today
                            if (running || !row.interval.isActive) {
                                val tags = row.interval.tags.joinToString(", ").ifEmpty { texts.common.noTags }
                                TimerToggle(
                                    running = running,
                                    label = if (running) texts.home.stopTimerOf(tags) else texts.home.continueTimerOf(tags),
                                    onStart = { onContinueInterval(row.interval) },
                                    onStop = { onStopTimer(row.interval) },
                                    modifier = if (row.interval.start == added) Modifier.focusRequester(addedFocus) else Modifier
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    taskHost.Dialogs(appState.defaultContextTags, tagViewModel.activeTags)

    if (showLeftDialog) {
        LeftTasksDialog(
            tasks = leftTasks,
            onConfirm = { chosen ->
                showLeftDialog = false
                chooseLeft(chosen)
            },
            onDismiss = { showLeftDialog = false }
        )
    }

    if (showUnreviewedDialog && overtimeViewModel.unreviewedDays.isNotEmpty()) {
        UnreviewedDaysDialog(
            unreviewedDays = overtimeViewModel.unreviewedDays,
            onExcludeSelected = { dates, label ->
                appState.addExcludedDates(dates, label)
                overtimeViewModel.refresh()
                showUnreviewedDialog = false
            },
            onOpenDay = { appState.openTimeline(it) },
            onDismiss = { showUnreviewedDialog = false }
        )
    }

    pendingGap?.let { gap ->
        FillGapDialog(
            gap = gap,
            intervals = timelineViewModel.intervals,
            availableTags = tagViewModel.activeTags,
            onConfirm = { start, end, tags ->
                timelineViewModel.addInterval(start, end, tags).onSuccess { added = start }
            },
            onDismiss = { pendingGap = null }
        )
    }
}

/** The balance as the leading figure, what it is made of, and how it got there. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BalanceSection(
    overtimeViewModel: OvertimeViewModel,
    since: LocalDate,
    today: LocalDate,
    /** Null while it isn't known. */
    todayTotal: Duration?,
    /** Zero on a day without a target. */
    dailyTarget: Duration,
    onReview: () -> Unit,
    onOpenDay: (LocalDate) -> Unit
) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    val entry = overtimeViewModel.entries.lastOrNull()
    BoxWithConstraints {
        // In a narrow window today moves below the balance, to the left edge
        val wide = maxWidth >= 680.dp
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = if (entry == null) "–" else formatSignedDuration(overtimeViewModel.netBalance),
                style = TimewTypography.figure,
                color = colors.textPrimary
            )
            Column(Modifier.padding(bottom = 6.dp)) {
                Text(
                    texts.home.balance,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    modifier = Modifier.semantics { heading() }
                )
                Text(texts.home.since(formatDay(since, texts)), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            }
            Spacer(Modifier.weight(1f))
            Column(Modifier.padding(bottom = 6.dp), horizontalAlignment = if (wide) Alignment.End else Alignment.Start) {
                val hasTarget = dailyTarget > Duration.ZERO
                val tracked = todayTotal?.let(::formatDurationCompact) ?: "–"
                Text(
                    text = if (hasTarget) texts.home.todayOf(tracked, formatDurationCompact(dailyTarget)) else texts.home.today(tracked),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Text(
                    text = when {
                        todayTotal == null -> ""
                        !hasTarget -> texts.home.allCounts
                        todayTotal < dailyTarget -> texts.home.leftToday(formatDurationCompact(dailyTarget - todayTotal))
                        else -> texts.home.reachedWith(formatSignedDuration(todayTotal - dailyTarget))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }
    }
    if (overtimeViewModel.unreviewedDays.isNotEmpty()) {
        UnreviewedNotice(overtimeViewModel.unreviewedDays, onReview)
    }
    BalanceCurve(
        entries = overtimeViewModel.entries,
        today = today,
        onDayClick = onOpenDay,
        modifier = Modifier.padding(top = 12.dp)
    )
}

@Composable
private fun LanguageNote(appState: AppState, modifier: Modifier) {
    val texts = LocalTexts.current
    Column(modifier) {
        Notice(TimewIcons.Globe, LocalTimewColors.current.textSecondary, texts.language.note) {
            TimewButton(texts.language.openSettings, onClick = {
                appState.dismissLanguageNote()
                appState.navigateTo(Screen.SETTINGS)
            })
            TimewButton(texts.common.dismiss, onClick = appState::dismissLanguageNote)
        }
    }
}

@Composable
private fun UnreviewedNotice(days: List<LocalDate>, onReview: () -> Unit) {
    val texts = LocalTexts.current
    val text = if (days.size == 1) texts.home.missingDay(formatDay(days.single(), texts))
    else texts.home.missingDays(days.size)
    Column(Modifier.padding(top = 8.dp)) {
        Notice(TimewIcons.Warning, LocalTimewColors.current.warning, text) { TimewButton(texts.home.reviewDays, onClick = onReview) }
    }
}

/** Shown instead of the balance while overtime tracking is off. Without a [target] today is not a workday. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodaySection(total: Duration?, target: Duration?, onSetUpOvertime: () -> Unit) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        itemVerticalAlignment = Alignment.Bottom
    ) {
        Text(total?.let(::formatDurationCompact) ?: "–", style = TimewTypography.figure, color = colors.textPrimary)
        Column(Modifier.padding(bottom = 6.dp)) {
            Text(
                texts.common.today,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = when {
                    target == null -> texts.home.noTargetToday
                    target <= Duration.ZERO -> texts.home.noDailyTarget
                    total == null -> texts.home.target(formatDurationCompact(target))
                    total < target -> texts.home.leftOf(formatDurationCompact(target - total), formatDurationCompact(target))
                    else -> texts.home.targetReached(formatDurationCompact(target))
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
        Spacer(Modifier.weight(1f))
        TimewButton(texts.home.setUpBalance, onClick = onSetUpOvertime, modifier = Modifier.padding(bottom = 6.dp))
    }
    if (target != null && total != null) TargetBar(total, target, Modifier.padding(top = 12.dp))
}

@Composable
private fun DayRow(row: DashboardRow.Day, onClick: () -> Unit) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    Row(
        modifier = Modifier.fillMaxWidth().rowButton(colors.textOnCardPrimary, texts.common.openInTimeline, onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            formatDay(row.date, texts, row.date.year),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textOnCardPrimary,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        Text(
            formatDurationCompact(row.total),
            style = TimewTypography.monospace.copy(fontWeight = FontWeight.Bold),
            color = colors.textOnCardPrimary,
            modifier = Modifier.padding(end = 76.dp)
        )
    }
}
