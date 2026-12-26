package com.timewgui.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.timewgui.domain.model.ExportPDF
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import com.timewgui.ui.theme.TimewTypography
import com.timewgui.viewmodel.AppState
import com.timewgui.viewmodel.TimelineViewModel
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.time.Duration

sealed class ReportRange {
    data object Today : ReportRange()
    data object Week : ReportRange()

    data object LastWeek : ReportRange()
    data object Month : ReportRange()

    data object LastMonth: ReportRange()
    data object Year : ReportRange()

    data object LastYear: ReportRange()
}

@Composable
fun ReportsScreen(
    appState: AppState,
    timelineViewModel: TimelineViewModel,
    timerViewModel: com.timewgui.viewmodel.TimerViewModel,
    tagViewModel: com.timewgui.viewmodel.TagViewModel,
    overtimeViewModel: com.timewgui.viewmodel.OvertimeViewModel,
    modifier: Modifier = Modifier
) {
    val colors = LocalTimewColors.current
    var range by remember { mutableStateOf<ReportRange>(ReportRange.Week) }
    val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
    val tz = TimeZone.currentSystemDefault()
    var lastExportPath by remember { mutableStateOf<String?>(null) }
    var exportHighlight by remember { mutableStateOf(false) }

    LaunchedEffect(appState.overtimeEnabled) {
        if (appState.overtimeEnabled) {
            overtimeViewModel.refresh()
        }
    }

    // Button turns green for a short time
    LaunchedEffect(exportHighlight) {
        if (exportHighlight) {
            delay(2_000) // 2 seconds
            exportHighlight = false
        }
    }

    // Banner auto-dismiss after 10 seconds
    LaunchedEffect(lastExportPath) {
        if (lastExportPath != null) {
            delay(10_000)
            lastExportPath = null
        }
    }

    val (startDate, endDate) = remember(range, today) {
        when (range) {
            is ReportRange.Today -> today to today
            is ReportRange.Week -> {
                val daysSinceMonday = today.dayOfWeek.ordinal
                val start = today.minus(DatePeriod(days = daysSinceMonday))
                start to start.plus(DatePeriod(days = 6))
            }
            is ReportRange.LastWeek -> {
                val daysSinceMonday = today.dayOfWeek.ordinal
                val start = today.minus(DatePeriod(days = daysSinceMonday)).minus(DatePeriod(days = 7))
                start to start.plus(DatePeriod(days = 6))
            }
            is ReportRange.Month -> {
                val start = LocalDate(today.year, today.month, 1)
                val end = start.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1))
                start to end
            }
            is ReportRange.LastMonth -> {
                val start = LocalDate(today.year, today.month, 1).minus(DatePeriod(months = 1))
                val end = start.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1))
                start to end
            }
            is ReportRange.Year -> {
                val start = LocalDate(today.year, 1, 1)
                val end = start.plus(DatePeriod(years = 1)).minus(DatePeriod(days = 1))
                start to end
            }
            is ReportRange.LastYear -> {
                val start = LocalDate(today.year, 1, 1).minus(DatePeriod(years = 1))
                val end = start.plus(DatePeriod(years = 1)).minus(DatePeriod(days = 1))
                start to end
            }
        }
    }

    val reportIntervals = remember(timelineViewModel.intervals, startDate, endDate) {
        timelineViewModel.intervals.filter { interval ->
            val intervalStart = interval.start.toLocalDateTime(tz).date
            intervalStart >= startDate && intervalStart <= endDate
        }
    }

    val totalDuration = remember(reportIntervals, timerViewModel.elapsedTime) {
        reportIntervals.fold(Duration.ZERO) { acc, i -> acc + i.duration }
    }

    // Tag durations (used both for UI and PDF export)
    val tagDurations = remember(reportIntervals) {
        val tagMap = mutableMapOf<String, Duration>()
        reportIntervals.forEach { interval ->
            interval.tags.forEach { tag ->
                tagMap[tag] = (tagMap[tag] ?: Duration.ZERO) + interval.duration
            }
        }
        tagMap.entries.sortedByDescending { it.value }
    }

    val reportLines = remember(reportIntervals) {
        reportIntervals.map { interval ->
            val localStart = interval.start.toLocalDateTime(tz)
            val localEnd = interval.end?.toLocalDateTime(tz)

            val dateStr = localStart.date.toString()
            val startStr = localStart.time.toString().take(5) // "HH:MM"
            val endStr = localEnd?.time?.toString()?.take(5) ?: "…"

            val tagsStr = interval.tags.joinToString(", ").ifEmpty { "—" }
            val durationStr = interval.durationFormatted

            ExportPDF.ReportRow(
                date = dateStr,
                start = startStr,
                end = endStr,
                tags = tagsStr,
                duration = durationStr
            )
        }
    }

    val tagLines = remember(tagDurations) {
        tagDurations.map { (tag, duration) ->
            "$tag: ${formatReportDuration(duration)}"
        }
    }

    val overtimeLines = remember(
        appState.overtimeEnabled,
        overtimeViewModel.entries,
        startDate,
        endDate
    ) {
        if (!appState.overtimeEnabled) {
            emptyList()
        } else {
            val inRange = overtimeViewModel.entries
                .filter { it.date >= startDate && it.date <= endDate }

            if (inRange.isEmpty()) {
                emptyList()
            } else {
                val worked = inRange.fold(Duration.ZERO) { acc, e -> acc + e.worked }
                val target = inRange.fold(Duration.ZERO) { acc, e -> acc + e.target }
                val net = inRange.fold(Duration.ZERO) { acc, e -> acc + e.overtime - e.deficit }

                listOf(
                    "Target time: ${formatReportDuration(target)}",
                    "Worked time: ${formatReportDuration(worked)}",
                    "Overtime balance: ${formatSignedDuration(net)}"
                )
            }
        }
    }

    LaunchedEffect(range) {
        timelineViewModel.fetchForRange(startDate, endDate)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bgPrimary)
            .verticalScroll(rememberScrollState())
            .padding(TimewDimensions.sectionGap),
        verticalArrangement = Arrangement.spacedBy(TimewDimensions.sectionGap)
    ) {
        // Header row: title on left, export button on right
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Reports",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )

            Button(
                onClick = {
                    val file = ExportPDF.exportReportToPdf(
                        appState = appState,
                        range = range,
                        startDate = startDate,
                        endDate = endDate,
                        rows = reportLines,
                        totalLine = formatReportDuration(totalDuration),
                        tagLines = tagLines,
                        overtimeLines = overtimeLines
                    )

                    if (file != null) {
                        lastExportPath = file.absolutePath
                        exportHighlight = true
                    } else {

                        lastExportPath = null
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (exportHighlight) colors.success else colors.accent
                ),
                shape = RoundedCornerShape(8.dp),
                elevation = null
            ) {
                Text(
                    text = "Export PDF",
                    color = Color.White
                )
            }
        }

        // Feedback "Popup" (small Banner)
        lastExportPath?.let { path ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.cardSurface)
                    .padding(8.dp)
            ) {
                Text(
                    text = "PDF exported to:",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textOnCardSecondary
                )
                Text(
                    text = path,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textOnCardPrimary
                )
            }
        }


        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                ":today" to ReportRange.Today,
                ":week" to ReportRange.Week,
                ":lastweek" to ReportRange.LastWeek,
                ":month" to ReportRange.Month,
                ":lastmonth" to ReportRange.LastMonth,
                ":year" to ReportRange.Year,
                ":lastyear" to ReportRange.LastYear
            ).forEach { (label, r) ->
                Button(
                    onClick = { range = r },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (range == r) colors.accent else colors.bgTertiary
                    ),
                    shape = RoundedCornerShape(8.dp),
                    elevation = null
                ) {
                    Text(
                        label,
                        color = if (range == r) Color.White else colors.textPrimary
                    )
                }
            }
        }

        Text(
            text = "$startDate — $endDate",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(TimewDimensions.borderRadiusCard))
                .background(colors.cardSurface)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Date",
                    modifier = Modifier.weight(1.2f),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textOnCardPrimary
                )
                Text(
                    text = "Start",
                    modifier = Modifier.weight(0.8f),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textOnCardPrimary
                )
                Text(
                    text = "End",
                    modifier = Modifier.weight(0.8f),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textOnCardPrimary
                )
                Text(
                    text = "Tags",
                    modifier = Modifier.weight(1.5f),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textOnCardPrimary
                )
                Text(
                    text = "Duration",
                    modifier = Modifier.weight(0.9f),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textOnCardPrimary,
                    textAlign = TextAlign.End
                )
            }
            reportIntervals.forEach { interval ->
                val startLdt = interval.start.toLocalDateTime(tz)
                val endLdt = interval.end?.toLocalDateTime(tz)

                val dateStr = startLdt.date.toString()
                val startStr = "%02d:%02d".format(startLdt.hour, startLdt.minute)
                val endStr = endLdt?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "—"

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            val strokeWidth = 1.dp.toPx()
                            drawLine(
                                color = colors.borderOnCard.copy(alpha = 0.3f),
                                start = Offset(0f, size.height - strokeWidth / 2),
                                end = Offset(size.width, size.height - strokeWidth / 2),
                                strokeWidth = strokeWidth
                            )
                        }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = dateStr,
                        modifier = Modifier.weight(1.2f),
                        style = TimewTypography.monospace,
                        color = colors.textOnCardSecondary
                    )
                    Text(
                        text = startStr,
                        modifier = Modifier.weight(0.8f),
                        style = TimewTypography.monospace,
                        color = colors.textOnCardSecondary
                    )
                    Text(
                        text = endStr,
                        modifier = Modifier.weight(0.8f),
                        style = TimewTypography.monospace,
                        color = colors.textOnCardSecondary
                    )
                    Text(
                        text = interval.tags.joinToString(", ").ifEmpty { "—" },
                        modifier = Modifier.weight(1.5f),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textOnCardSecondary
                    )
                    Text(
                        text = interval.durationFormatted,
                        modifier = Modifier.weight(0.9f),
                        style = TimewTypography.monospace,
                        color = colors.textOnCardPrimary,
                        textAlign = TextAlign.End
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Total",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textOnCardPrimary
                )
                Text(
                    text = formatReportDuration(totalDuration),
                    style = TimewTypography.monospace,
                    color = colors.accent
                )
            }
        }

        val tagDurations = remember(reportIntervals) {
            val tagMap = mutableMapOf<String, Duration>()
            reportIntervals.forEach { interval ->
                interval.tags.forEach { tag ->
                    tagMap[tag] = (tagMap[tag] ?: Duration.ZERO) + interval.duration
                }
            }
            tagMap.entries.sortedByDescending { it.value }
        }

        if (tagDurations.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(TimewDimensions.borderRadiusCard))
                    .background(colors.cardSurface)
                    .padding(16.dp)
            ) {
                Text(
                    text = "Time by Tag",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textOnCardPrimary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                val maxDuration = tagDurations.firstOrNull()?.value ?: Duration.ZERO
                tagDurations.forEach { (tag, duration) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textOnCardPrimary,
                            modifier = Modifier.width(120.dp)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.borderOnCard.copy(alpha = 0.2f))
                        ) {
                            val fraction = if (maxDuration > Duration.ZERO) {
                                (duration.inWholeSeconds.toFloat() / maxDuration.inWholeSeconds.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(tagViewModel.getColorForTag(tag))
                            )
                        }
                        Text(
                            text = formatReportDuration(duration),
                            style = TimewTypography.monospace,
                            color = colors.textOnCardSecondary
                        )
                    }
                }
            }
        }
    }
}

private fun formatReportDuration(d: Duration): String {
    val totalMinutes = d.inWholeMinutes
    if (totalMinutes < 60) return "${totalMinutes}m"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (minutes == 0L) "${hours}h" else "${hours}h ${minutes}m"
}

private fun formatSignedDuration(d: Duration): String {
    if (d == Duration.ZERO) return "0m"
    val positive = if (d.isNegative()) -d else d
    val base = formatReportDuration(positive)
    val sign = if (d.isNegative()) "-" else "+"
    return "$sign$base"
}
