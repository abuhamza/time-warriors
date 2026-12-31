package com.timewgui.ui.screens

import com.timewgui.domain.model.PeriodKind
import com.timewgui.domain.model.Report
import com.timewgui.domain.model.ReportDocument
import com.timewgui.domain.model.ReportPeriod
import com.timewgui.domain.model.ReportRow
import com.timewgui.domain.model.TagTotal
import com.timewgui.domain.text.PdfTexts
import com.timewgui.domain.text.Texts
import com.timewgui.ui.components.endOfDay
import com.timewgui.ui.components.formatDurationCompact
import com.timewgui.ui.components.formatSignedDuration
import com.timewgui.ui.components.timeOfDay
import java.io.File
import java.time.temporal.IsoFields
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toLocalDateTime

/** The report as it is exported. [withOvertime] adds what the overtime balance says about the period. */
internal fun reportDocument(report: Report, tz: TimeZone, withOvertime: Boolean, texts: Texts) = ReportDocument(
    title = texts.pdf.title("${report.period.start}", "${report.period.end}"),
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
    tagTotals = report.tags.map { TagTotal(it.tag ?: texts.reports.untagged, formatDurationCompact(it.worked)) },
    tagNote = tagNote(report, texts),
    overtimeLines = if (withOvertime) overtimeLines(report, texts.pdf) else emptyList()
)

private fun overtimeLines(report: Report, texts: PdfTexts): List<String> = buildList {
    val total = report.total
    total.difference?.let { balance ->
        add(texts.daysCounted("${total.countedFrom}", "${total.countedTo}"))
        add(texts.targetTime(formatDurationCompact(total.target)))
        add(texts.workedTime(formatDurationCompact(total.countedWorked)))
        add(texts.balance(formatSignedDuration(balance)))
    }
    total.open?.let {
        add(texts.notCountedYet("${it.date}", formatDurationCompact(it.worked), formatDurationCompact(it.target)))
    }
}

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

/** Where reports go until the user chooses a folder, below the home directory. */
private const val DEFAULT_REPORT_DIR = "TimewGUI/Exports"

/** Resolves the directory setting: blank means the default, and `~` and relative paths start in [home]. */
internal fun resolveReportDir(setting: String, home: File = File(System.getProperty("user.home"))): File {
    if (setting.isBlank()) return File(home, DEFAULT_REPORT_DIR)
    val path = if (setting == "~") "" else setting.removePrefix("~/").removePrefix("~\\")
    if (path.isEmpty()) return home
    return File(path).takeIf { it.isAbsolute } ?: File(home, path)
}
