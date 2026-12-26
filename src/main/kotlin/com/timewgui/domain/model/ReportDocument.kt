package com.timewgui.domain.model

/** One interval of a report, already formatted for display. */
data class ReportRow(
    val date: String,
    val start: String,
    val end: String,
    val tags: List<String>,
    val duration: String
)

data class TagTotal(val tag: String, val duration: String)

/** Everything that appears in an exported report. */
data class ReportDocument(
    val title: String,
    val rows: List<ReportRow>,
    val total: String,
    val tagTotals: List<TagTotal>,
    val overtimeLines: List<String> = emptyList()
)
