package com.timewgui.ui.screens

import com.timewgui.domain.model.PeriodKind
import com.timewgui.domain.model.Report
import com.timewgui.domain.model.ReportDocument
import com.timewgui.domain.model.ReportPeriod
import com.timewgui.domain.model.ReportRow
import com.timewgui.domain.model.TagTotal
import com.timewgui.ui.components.formatDurationCompact
import com.timewgui.ui.components.formatSignedDuration
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toLocalDateTime
import java.io.File
import java.time.temporal.IsoFields
import kotlin.time.Instant

/** The report as it is exported. [withOvertime] adds what the overtime balance says about the period. */
internal fun reportDocument(report: Report, tz: TimeZone, withOvertime: Boolean) = ReportDocument(
    title = "Report ${report.period.start} — ${report.period.end}",
    rows = report.entries.map { entry ->
        ReportRow(
            date = entry.date.toString(),
            start = timeOfDay(entry.start, tz),
            end = entry.end?.let { endOfDay(it, entry.start, tz) } ?: "—",
            tags = entry.tags,
            duration = formatDurationCompact(entry.worked),
            annotation = entry.annotation
        )
    },
    total = formatDurationCompact(report.worked),
    tagTotals = report.tags.map { TagTotal(it.tag ?: UNTAGGED, formatDurationCompact(it.worked)) },
    tagNote = tagNote(report),
    overtimeLines = if (withOvertime) overtimeLines(report) else emptyList()
)

private fun overtimeLines(report: Report): List<String> = buildList {
    val total = report.total
    total.difference?.let { balance ->
        add("Days counted: ${total.countedFrom} — ${total.countedTo}")
        add("Target time: ${formatDurationCompact(total.target)}")
        add("Worked time: ${formatDurationCompact(total.countedWorked)}")
        add("Overtime balance: ${formatSignedDuration(balance)}")
    }
    total.open?.let {
        add("Not counted yet: ${it.date} with ${formatDurationCompact(it.worked)} of ${formatDurationCompact(it.target)}")
    }
}

/** Time at which something that began at [start] ended. Midnight is the end of that day, so "24:00". */
internal fun endOfDay(end: Instant, start: Instant, tz: TimeZone): String =
    timeOfDay(end, tz).let { if (it == "00:00" && end > start) "24:00" else it }

internal fun timeOfDay(instant: Instant, tz: TimeZone): String =
    instant.toLocalDateTime(tz).let { "%02d:%02d".format(it.hour, it.minute) }

/** Names an export after the period it covers, so the same period always gets the same name. */
internal fun reportFileName(period: ReportPeriod): String {
    val start = period.start
    val month = "%d-%02d".format(start.year, start.month.number)
    val name = when (period.kind) {
        PeriodKind.DAY -> "$month-${"%02d".format(start.day)}"
        PeriodKind.WEEK -> {
            val date = start.toJavaLocalDate()
            "%d-WK%02d".format(date.get(IsoFields.WEEK_BASED_YEAR), date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
        }
        PeriodKind.MONTH -> month
        PeriodKind.YEAR -> "${start.year}"
    }
    return "timew_summary_$name.pdf"
}

/** Resolves the directory setting: blank means [home], and `~` and relative paths start there. */
internal fun resolveReportDir(setting: String, home: File = File(System.getProperty("user.home"))): File {
    val path = if (setting == "~") "" else setting.removePrefix("~/").removePrefix("~\\")
    if (path.isEmpty()) return home
    return File(path).takeIf { it.isAbsolute } ?: File(home, path)
}
