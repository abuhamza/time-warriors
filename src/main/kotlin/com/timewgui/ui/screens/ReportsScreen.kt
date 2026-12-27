package com.timewgui.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.timewgui.domain.export.PdfReportExporter
import com.timewgui.domain.model.DaySpan
import com.timewgui.domain.model.PeriodKind
import com.timewgui.domain.model.Report
import com.timewgui.domain.model.ReportEntry
import com.timewgui.domain.model.ReportPeriod
import com.timewgui.domain.model.TagShare
import com.timewgui.domain.model.buildReport
import com.timewgui.ui.components.ButtonKind
import com.timewgui.ui.components.EmptyState
import com.timewgui.ui.components.ScreenHeader
import com.timewgui.ui.components.SegmentedChoice
import com.timewgui.ui.components.TableSheet
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.components.TimewCard
import com.timewgui.ui.components.TimewIconButton
import com.timewgui.ui.components.focusRing
import com.timewgui.ui.components.formatDay
import com.timewgui.ui.components.formatDurationCompact
import com.timewgui.ui.components.formatSignedDuration
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import com.timewgui.ui.theme.TimewTypography
import com.timewgui.viewmodel.AppState
import com.timewgui.viewmodel.ReportViewModel
import com.timewgui.viewmodel.TagViewModel
import com.timewgui.viewmodel.TimelineViewModel
import com.timewgui.viewmodel.TimerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import java.io.File
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

private val PageMargin = 20.dp
private val NameColumn = 104.dp
private val FigureColumn = 84.dp
private val DifferenceColumn = 96.dp

/** Below this width an entry's note goes under its tags. */
private val WideEntries = 640.dp

private sealed interface ExportResult {
    data class Saved(val path: String) : ExportResult
    data class Failed(val path: String, val reason: String) : ExportResult
}

@Composable
fun ReportsScreen(
    appState: AppState,
    timelineViewModel: TimelineViewModel,
    timerViewModel: TimerViewModel,
    tagViewModel: TagViewModel,
    reportViewModel: ReportViewModel,
    modifier: Modifier = Modifier
) {
    val colors = LocalTimewColors.current
    val scope = rememberCoroutineScope()
    val exporter = remember { PdfReportExporter() }
    val minute by rememberMinute(timerViewModel)
    val tz = remember(minute) { TimeZone.currentSystemDefault() }
    val today = remember(minute) { Clock.System.todayIn(tz) }
    val period = reportViewModel.period(today)
    var attempt by remember { mutableStateOf(0) }
    var exporting by remember { mutableStateOf(false) }
    var exportResult by remember { mutableStateOf<ExportResult?>(null) }

    // The timer and the timeline's intervals change whenever something is tracked or edited, also from the tray. What
    // was changed in the terminal shows once the window gets the focus.
    val isFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(period, attempt, isFocused, timerViewModel.activeInterval, timelineViewModel.intervals) {
        reportViewModel.load(period)
    }

    val rules = appState.targetRules()
    // The last report stays until the next period is there, so that the page doesn't jump
    val loaded = reportViewModel.loaded
    val report = remember(loaded, rules, minute) {
        loaded?.let { buildReport(it.intervals, it.period, rules, today, Clock.System.now(), tz) }
    }
    val isCurrent = loaded?.period == period
    val error = reportViewModel.error
    val alpha by animateFloatAsState(if (isCurrent) 1f else 0.4f, tween(150, delayMillis = if (isCurrent) 0 else 150))

    fun export() {
        if (report == null || !isCurrent || exporting) return
        val target = File(resolveReportDir(appState.pdfReportDir), reportFileName(period))
        val document = reportDocument(report, tz, withOvertime = appState.overtimeEnabled)
        exporting = true
        exportResult = null
        scope.launch {
            exportResult = exporter.export(document, target).fold(
                onSuccess = { ExportResult.Saved(it.path) },
                onFailure = { ExportResult.Failed(target.path, it.message ?: it.toString()) }
            )
            exporting = false
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(colors.bgPrimary),
        contentPadding = PaddingValues(top = 16.dp, bottom = PageMargin)
    ) {
        item {
            Column(Modifier.padding(horizontal = PageMargin)) {
                ScreenHeader("Reports") {
                    TimewButton("Export PDF", onClick = ::export, kind = ButtonKind.PRIMARY, enabled = isCurrent)
                }
                exportResult?.let { ExportNotice(it, onDismiss = { exportResult = null }) }
                PeriodChoice(period, today, reportViewModel, Modifier.padding(top = 12.dp))
            }
        }
        if (error != null) {
            item {
                LoadError(error, stale = isCurrent, onRetry = { attempt++ })
            }
        }
        if (report == null || !isCurrent && error != null) {
            if (error == null) item { Loading() }
        } else {
            reportContent(
                report = report,
                tz = tz,
                tagViewModel = tagViewModel,
                alpha = { alpha },
                onOpen = { span ->
                    if (span.kind == PeriodKind.DAY) appState.openTimeline(span.start) else reportViewModel.show(span, today)
                }
            )
        }
    }
}

private fun LazyListScope.reportContent(
    report: Report,
    tz: TimeZone,
    tagViewModel: TagViewModel,
    alpha: () -> Float,
    onOpen: (ReportPeriod) -> Unit
) {
    item {
        Column(
            modifier = Modifier.alpha(alpha()).padding(horizontal = PageMargin).padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(TimewDimensions.sectionGap)
        ) {
            Summary(report)
            if (report.spans.isNotEmpty()) SpanCard(report, onOpen)
            TagCard(report, tagViewModel)
        }
    }
    if (report.entries.isEmpty()) return
    item {
        Column(Modifier.alpha(alpha()).padding(top = TimewDimensions.sectionGap)) {
            TableSheet(first = true, last = false) {
                Text(
                    "Entries",
                    style = MaterialTheme.typography.titleMedium,
                    color = LocalTimewColors.current.textOnCardPrimary,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 12.dp).semantics { heading() }
                )
            }
        }
    }
    itemsIndexed(report.entries) { index, entry ->
        Box(Modifier.alpha(alpha())) {
            TableSheet(first = false, last = index == report.entries.lastIndex) {
                EntryRow(
                    entry = entry,
                    date = if (entry.date == report.entries.getOrNull(index - 1)?.date) "" else formatDay(entry.date, report.today.year),
                    tz = tz,
                    tagViewModel = tagViewModel,
                    onClick = { onOpen(ReportPeriod(PeriodKind.DAY, entry.date)) }
                )
            }
        }
    }
}

/** Changes every minute, and whenever the running timer's minutes do, so that both show the same. */
@Composable
private fun rememberMinute(timerViewModel: TimerViewModel): State<Pair<Long, Long>> {
    val clock = produceState(0L) {
        while (true) {
            val millis = Clock.System.now().toEpochMilliseconds()
            value = millis / 60_000
            delay(60_000 - millis % 60_000)
        }
    }
    return remember { derivedStateOf { clock.value to timerViewModel.elapsedTime.inWholeMinutes } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeriodChoice(period: ReportPeriod, today: LocalDate, viewModel: ReportViewModel, modifier: Modifier = Modifier) {
    val colors = LocalTimewColors.current
    val unit = period.kind.label.lowercase()
    val name = relativeName(period, today)
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        SegmentedChoice(PeriodKind.entries, period.kind, onSelect = viewModel::show, label = { it.label })
        Row(verticalAlignment = Alignment.CenterVertically) {
            TimewIconButton(Icons.Outlined.ChevronLeft, "Previous $unit", onClick = { viewModel.show(period.previous, today) })
            Text(
                text = listOfNotNull(name, periodDates(period, today.year)).joinToString(", "),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(min = if (period.kind == PeriodKind.WEEK) 260.dp else 170.dp)
                    .padding(horizontal = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
            TimewIconButton(
                Icons.Outlined.ChevronRight,
                "Next $unit",
                onClick = { viewModel.show(period.next, today) },
                enabled = today !in period
            )
        }
        if (today !in period) {
            TimewButton(
                period.kind.current,
                onClick = { viewModel.show(ReportPeriod.containing(period.kind, today), today) },
                modifier = Modifier.height(TimewDimensions.controlHeight)
            )
        }
    }
}

/** The period's total as the leading figure, and how it compares to the target. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Summary(report: Report) {
    val colors = LocalTimewColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatDurationCompact(report.worked),
                style = TimewTypography.figure,
                color = colors.textPrimary,
                modifier = Modifier.semantics { contentDescription = "${formatDurationCompact(report.worked)} tracked" }
            )
            Column {
                Text(
                    text = differenceText(report),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    modifier = Modifier.semantics { heading() }
                )
                targetTexts(report).forEach {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                }
            }
        }
        val missing = report.total.missingDays
        if (missing > 0) {
            Notice(
                icon = Icons.Outlined.Warning,
                tint = colors.warning,
                text = if (missing == 1) "1 workday has no tracked time and counts as missing."
                else "$missing workdays have no tracked time and count as missing."
            )
        }
    }
}

/** The days, or the months of a year, on one scale. */
@Composable
private fun SpanCard(report: Report, onOpen: (ReportPeriod) -> Unit) {
    val colors = LocalTimewColors.current
    // Leaves room for a note after the bar
    val scale = maxOf(report.spans.maxOf { maxOf(if (spanNote(it) == null) it.worked else it.worked / 0.7, it.mark) }, 1.hours)
    val marks = report.spans.map { it.mark }.filter { it > Duration.ZERO }.distinct()
    TimewCard(padding = PaddingValues(vertical = 12.dp)) {
        SpanColumns(
            modifier = Modifier.padding(bottom = 4.dp),
            name = { HeaderText(if (report.period.kind == PeriodKind.YEAR) "Month" else "Day") },
            bar = {
                val start = report.balanceStart?.takeIf { report.total.workedBefore(it) > Duration.ZERO }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (marks.isNotEmpty()) {
                        Box(Modifier.size(2.dp, 14.dp).background(colors.textOnCardPrimary))
                        HeaderText("Target" + marks.singleOrNull()?.let { " ${formatDurationCompact(it)}" }.orEmpty())
                    }
                    if (start != null) {
                        Box(Modifier.padding(start = 10.dp).size(18.dp, 10.dp).border(1.dp, colors.balanceAbove))
                        HeaderText("Before ${formatDay(start, report.today.year)}, not counted")
                    }
                }
            },
            worked = { HeaderText("Tracked") },
            difference = { HeaderText("Difference") }
        )
        report.spans.forEach { span ->
            // So that the focus doesn't move on to a row of another period
            key(span.period) { SpanRow(span, scale, report, onClick = { onOpen(span.period) }) }
        }
    }
}

@Composable
private fun HeaderText(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = LocalTimewColors.current.textOnCardSecondary, maxLines = 1)
}

/** Where the target is marked: a day's own one also while it is open, a month's as far as it counts. */
/** Time from before the overtime balance starts, which isn't compared with a target. */
private fun DaySpan.workedBefore(balanceStart: LocalDate?): Duration =
    if (balanceStart == null) Duration.ZERO
    else days.filter { it.date < balanceStart }.fold(Duration.ZERO) { sum, day -> sum + day.worked }

private val DaySpan.mark: Duration get() = if (period.kind == PeriodKind.DAY) days.single().target else target

@Composable
private fun SpanRow(span: DaySpan, scale: Duration, report: Report, onClick: () -> Unit) {
    val currentYear = report.today.year
    val colors = LocalTimewColors.current
    val isDay = span.period.kind == PeriodKind.DAY
    val open = span.open?.takeIf { isDay }
    val difference = span.difference?.takeIf { span.target > Duration.ZERO || span.worked > Duration.ZERO }
    SpanColumns(
        modifier = Modifier.openable(if (isDay) "Open in timeline" else "Open month", onClick),
        name = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    spanName(span, currentYear),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textOnCardPrimary,
                    maxLines = 1
                )
                if (!isDay && span.missingDays > 0) {
                    Icon(
                        Icons.Outlined.Warning,
                        contentDescription = "${count(span.missingDays, "workday")} with nothing tracked",
                        tint = colors.warningOnCard,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        },
        bar = { SpanBar(span, scale, report.balanceStart) },
        worked = {
            Text(
                formatDurationCompact(span.worked),
                style = TimewTypography.monospace.copy(fontWeight = FontWeight.Bold),
                color = if (span.worked > Duration.ZERO || span.missingDays > 0) colors.textOnCardPrimary else colors.textOnCardTertiary,
                maxLines = 1
            )
        },
        difference = {
            Text(
                text = when {
                    open != null -> "${formatDurationCompact(open.target - open.worked)} left"
                    difference != null -> formatSignedDuration(difference)
                    else -> ""
                },
                style = if (open != null) MaterialTheme.typography.bodyMedium else TimewTypography.monospace,
                color = colors.textOnCardSecondary,
                maxLines = 1
            )
        }
    )
}

@Composable
private fun SpanColumns(
    name: @Composable () -> Unit,
    bar: @Composable () -> Unit,
    worked: @Composable () -> Unit,
    difference: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().height(30.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(NameColumn)) { name() }
        Box(Modifier.weight(1f)) { bar() }
        Box(Modifier.width(FigureColumn), contentAlignment = Alignment.CenterEnd) { worked() }
        Box(Modifier.width(DifferenceColumn), contentAlignment = Alignment.CenterEnd) { difference() }
    }
}

/** Tracked time as a bar with a line at the target, and as an outline what is from before the balance. A missing day is a dashed outline up to the target instead. */
@Composable
private fun SpanBar(span: DaySpan, scale: Duration, balanceStart: LocalDate?) {
    val colors = LocalTimewColors.current
    val fraction = (span.worked / scale).toFloat()
    val mark = (span.mark / scale).toFloat()
    val isMissing = span.period.kind == PeriodKind.DAY && span.missingDays > 0
    val note = spanNote(span)
    Box(Modifier.fillMaxWidth().fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
        Canvas(
            Modifier.fillMaxSize().semantics {
                if (span.mark > Duration.ZERO) contentDescription = "Target ${formatDurationCompact(span.mark)}"
            }
        ) {
            val barHeight = 14.dp.toPx()
            val markWidth = 2.dp.toPx()
            val markX = (size.width * mark - markWidth / 2).coerceIn(0f, size.width - markWidth)
            val top = (size.height - barHeight) / 2
            val end = size.width * fraction
            val countedEnd = size.width * ((span.worked - span.workedBefore(balanceStart)) / scale).toFloat()
            drawRect(colors.balanceAbove, Offset(0f, top), Size(countedEnd, barHeight))
            // The fill alone is too pale on a light card
            val line = 1.dp.toPx()
            fun outline(from: Float, to: Float) {
                if (to - from <= line) return
                drawRect(
                    colors.textOnCardTertiary, Offset(from + line / 2, top + line / 2), Size(to - from - line, barHeight - line),
                    style = Stroke(line)
                )
            }
            outline(0f, countedEnd)
            outline(countedEnd, end)
            if (isMissing) {
                val inset = 1.dp.toPx()
                drawRoundRect(
                    color = colors.warningOnCard,
                    topLeft = Offset(inset, 4.dp.toPx()),
                    size = Size(markX - inset, size.height - 8.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                    style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
                )
            }
            if (mark > 0f) {
                val top = 3.dp.toPx()
                drawRect(colors.textOnCardPrimary, Offset(markX, top), Size(markWidth, size.height - 2 * top))
            }
        }
        if (note != null) {
            Row(Modifier.fillMaxWidth()) {
                if (fraction > 0f) Box(Modifier.weight(fraction))
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isMissing) colors.warningOnCard else colors.textOnCardSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f - fraction).padding(horizontal = 8.dp)
                )
            }
        }
    }
}

/** Time per tag with its share of the total. */
@Composable
private fun TagCard(report: Report, tagViewModel: TagViewModel) {
    val colors = LocalTimewColors.current
    TimewCard(title = "Tags") {
        if (report.entries.isEmpty()) {
            EmptyState("Nothing tracked in this period.")
            return@TimewCard
        }
        BoxWithConstraints {
            val nameWidth = (maxWidth * 0.3f).coerceIn(120.dp, 260.dp)
            Column {
                report.tags.forEach { share ->
                    TagRow(share, share.tag?.let(tagViewModel::getColorForTag), nameWidth)
                }
            }
        }
        tagNote(report)?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textOnCardSecondary,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun TagRow(share: TagShare, color: Color?, nameWidth: Dp) {
    val colors = LocalTimewColors.current
    Row(
        modifier = Modifier.fillMaxWidth().height(30.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            share.tag ?: UNTAGGED,
            style = MaterialTheme.typography.bodyMedium,
            color = if (share.tag == null) colors.textOnCardSecondary else colors.textOnCardPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(nameWidth).padding(end = 12.dp)
        )
        Box(Modifier.weight(1f).height(14.dp).background(colors.borderOnCard.copy(alpha = 0.35f))) {
            Box(
                Modifier
                    .fillMaxWidth((share.percent / 100f).coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(color ?: colors.textOnCardTertiary)
            )
        }
        Text(
            text = if (share.percent == 0 && share.worked > Duration.ZERO) "<1%" else "${share.percent}%",
            style = TimewTypography.monospace,
            color = colors.textOnCardSecondary,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(56.dp)
        )
        Text(
            text = formatDurationCompact(share.worked),
            style = TimewTypography.monospace.copy(fontWeight = FontWeight.Bold),
            color = colors.textOnCardPrimary,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(FigureColumn)
        )
    }
}

@Composable
private fun EntryRow(entry: ReportEntry, date: String, tz: TimeZone, tagViewModel: TagViewModel, onClick: () -> Unit) {
    val colors = LocalTimewColors.current
    BoxWithConstraints(Modifier.openable("Open day in timeline", onClick)) {
        val wide: Boolean = maxWidth >= WideEntries
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp).padding(horizontal = 16.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(date, style = MaterialTheme.typography.bodyMedium, color = colors.textOnCardPrimary, maxLines = 1, modifier = Modifier.width(NameColumn))
            TimeText(timeOfDay(entry.start, tz))
            TimeText(entry.end?.let { timeOfDay(it, tz) } ?: "now")
            TagSwatch(entry.tags.firstOrNull()?.let(tagViewModel::getColorForTag))
            Column(Modifier.weight(1f).padding(start = 9.dp, end = 12.dp)) {
                OneLine(entry.tags.joinToString(", ").ifEmpty { UNTAGGED }, colors.textOnCardPrimary)
                if (!wide && entry.annotation != null) OneLine(entry.annotation, colors.textOnCardSecondary)
            }
            if (wide) OneLine(entry.annotation.orEmpty(), colors.textOnCardSecondary, Modifier.weight(1.2f).padding(end = 12.dp))
            Text(
                formatDurationCompact(entry.worked),
                style = TimewTypography.monospace.copy(fontWeight = FontWeight.Bold),
                color = colors.textOnCardPrimary,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(76.dp)
            )
        }
    }
}

@Composable
private fun OneLine(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

@Composable
private fun TimeText(text: String) {
    Text(text, style = TimewTypography.monospace, color = LocalTimewColors.current.textOnCardPrimary, maxLines = 1, modifier = Modifier.width(58.dp))
}

/** An outline without a tag. */
@Composable
private fun TagSwatch(color: Color?) {
    val shape = RoundedCornerShape(3.dp)
    val outline = LocalTimewColors.current.textOnCardTertiary
    Box(Modifier.size(12.dp).then(if (color != null) Modifier.background(color, shape) else Modifier.border(1.5.dp, outline, shape)))
}

/** A row on a card that opens something and shows when it has the focus. */
@Composable
private fun Modifier.openable(label: String, onClick: () -> Unit): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    return this
        .focusRing(focused, color = LocalTimewColors.current.textOnCardPrimary)
        .clickable(interactionSource, LocalIndication.current, onClickLabel = label, onClick = onClick)
}

@Composable
private fun ExportNotice(result: ExportResult, onDismiss: () -> Unit) {
    val colors = LocalTimewColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    // So that screen readers read the result out
    val focus = remember { FocusRequester() }
    LaunchedEffect(result) { focus.requestFocus() }
    Row(
        modifier = Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(TimewDimensions.borderRadiusCard))
            .background(colors.cardSurface)
            .focusRequester(focus)
            .focusRing(focused, color = colors.textOnCardPrimary)
            .focusable(interactionSource = interactionSource)
            .semantics(mergeDescendants = true) {}
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val (icon, tint) = when (result) {
            is ExportResult.Saved -> Icons.Outlined.CheckCircle to colors.successOnCard
            is ExportResult.Failed -> Icons.Outlined.Warning to colors.destructiveOnCard
        }
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        SelectionContainer(Modifier.weight(1f)) {
            Column {
                val (title, detail) = when (result) {
                    is ExportResult.Saved -> "Report saved" to result.path
                    is ExportResult.Failed -> "Couldn't save ${result.path}" to result.reason
                }
                Text(title, style = MaterialTheme.typography.labelLarge, color = colors.textOnCardPrimary)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.textOnCardSecondary)
            }
        }
        TimewIconButton(Icons.Outlined.Close, "Dismiss", onDismiss, tint = colors.textOnCardSecondary)
    }
}

@Composable
private fun LoadError(message: String, stale: Boolean, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = PageMargin).padding(top = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val text = if (stale) "Couldn't refresh the report. These figures may be out of date." else "Couldn't load this period."
        Notice(Icons.Outlined.Warning, LocalTimewColors.current.destructive, text) { TimewButton("Try again", onClick = onRetry) }
        Text(message, style = MaterialTheme.typography.bodyMedium, color = LocalTimewColors.current.textSecondary)
    }
}

@Composable
private fun Loading() {
    Text(
        "Loading…",
        style = MaterialTheme.typography.bodyLarge,
        color = LocalTimewColors.current.textSecondary,
        modifier = Modifier.padding(horizontal = PageMargin, vertical = 24.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Notice(icon: ImageVector, tint: Color, text: String, action: @Composable () -> Unit = {}) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalTimewColors.current.textPrimary)
        action()
    }
}
