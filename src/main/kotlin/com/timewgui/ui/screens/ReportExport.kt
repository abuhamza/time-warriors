package com.timewgui.ui.screens

import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.datetime.toJavaLocalDate
import java.io.File
import java.time.temporal.IsoFields

/** Names an export after the period it covers, so the same period always gets the same name. */
internal fun reportFileName(range: ReportRange, startDate: LocalDate): String {
    val year = startDate.year
    val month = "%02d".format(startDate.month.number)
    val period = when (range) {
        ReportRange.Today -> "$year-$month-${"%02d".format(startDate.day)}"
        ReportRange.Week, ReportRange.LastWeek -> {
            val date = startDate.toJavaLocalDate()
            "%d-WK%02d".format(date.get(IsoFields.WEEK_BASED_YEAR), date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
        }
        ReportRange.Month, ReportRange.LastMonth -> "$year-$month"
        ReportRange.Year, ReportRange.LastYear -> "$year"
    }
    return "timew_summary_$period.pdf"
}

/** Resolves the directory setting: blank means [home], and `~` and relative paths start there. */
internal fun resolveReportDir(setting: String, home: File = File(System.getProperty("user.home"))): File {
    val path = if (setting == "~") "" else setting.removePrefix("~/").removePrefix("~\\")
    if (path.isEmpty()) return home
    return File(path).takeIf { it.isAbsolute } ?: File(home, path)
}
