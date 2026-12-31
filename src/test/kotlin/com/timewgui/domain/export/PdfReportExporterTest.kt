package com.timewgui.domain.export

import com.timewgui.domain.model.ReportDocument
import com.timewgui.domain.model.ReportRow
import com.timewgui.domain.model.TagTotal
import com.timewgui.domain.text.English
import kotlinx.coroutines.test.runTest
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PdfReportExporterTest {
    @TempDir
    lateinit var dir: File

    private fun row(tags: List<String>, date: String = "2026-01-05", start: String = "09:00", duration: String = "1h 30m") =
        ReportRow(date, start, "10:30", tags, duration)

    private fun report(
        rows: List<ReportRow>,
        tagTotals: List<TagTotal> = emptyList(),
        overtimeLines: List<String> = emptyList()
    ) = ReportDocument("Report 2026-01-01 — 2026-12-31", rows, "123h 45m", tagTotals, overtimeLines)

    private suspend fun export(report: ReportDocument): File =
        PdfReportExporter().export(report, File(dir, "report.pdf"), English.pdf).getOrThrow()

    private fun pagesOf(file: File): List<String> = PDDocument.load(file).use { document ->
        (1..document.numberOfPages).map { page ->
            PDFTextStripper().apply {
                sortByPosition = true
                startPage = page
                endPage = page
            }.getText(document)
        }
    }

    private fun textOf(file: File) = pagesOf(file).joinToString("\n")

    @Test
    fun `every row, tag and overtime line survives page breaks`() = runTest {
        val rows = List(200) { row(listOf("tag$it."), date = "2026-01-%02d".format(1 + it / 10), duration = "${it}m") }
        val totals = List(120) { TagTotal("total$it", "${it}h") }
        val overtime = List(60) { "Overtime line $it." }

        val pages = pagesOf(export(report(rows, totals, overtime)))
        val lines = pages.flatMap { it.lines() }.map { it.trim() }

        rows.forEach { row ->
            assertTrue(lines.any { it.endsWith("09:00 10:30 ${row.tags.single()} ${row.duration}") }, "missing $row")
        }
        totals.forEach { assertContains(lines, "${it.tag}: ${it.duration}") }
        overtime.forEach { assertContains(lines, it) }
        assertContains(lines, "Total: 123h 45m")

        val tablePages = pages.filter { "09:00" in it }
        assertTrue(tablePages.size > 1)
        tablePages.forEach { page ->
            assertContains(page, "Date Start End Tags Duration")
            assertTrue(page.lines().first { "09:00" in it }.startsWith("2026-01-"), "first row of a page has no date")
        }
    }

    @Test
    fun `all text stays inside the page margins`() = runTest {
        for (rowCount in 40..60) {
            val file = export(report(List(rowCount) { row(listOf("a")) }, List(5) { TagTotal("t$it", "1h") }, listOf("x", "y")))
            forEachGlyph(file) { glyph ->
                assertTrue(glyph.yDirAdj in 35f..803f, "'$glyph' at y=${glyph.yDirAdj} with $rowCount rows")
            }
        }
    }

    @Test
    fun `non-Latin tags are written as text`() = runTest {
        val tags = listOf("księgowość", "iş", "работа", "δουλειά", "עבודה", "عمل", "a → b", "naïve—…")

        val text = textOf(export(report(tags.map { row(listOf(it)) }, tags.map { TagTotal(it, "5h") })))

        tags.forEach { tag ->
            assertEquals(2, text.windowed(tag.length).count { it == tag }, "'$tag' in $text")
        }
    }

    @Test
    fun `control characters and missing glyphs become placeholders`() = runTest {
        val tags = listOf("a\nb", "c\td", "仕事", "launch🚀", "\uD83D")

        val text = textOf(export(report(tags.map { row(listOf(it)) })))

        listOf("a□b", "c□d", "□□", "launch□").forEach { assertContains(text, it) }
    }

    @Test
    fun `long tags wrap inside their column`() = runTest {
        val tags = List(12) { "client-project-$it" } + "x".repeat(400) + "several words ".repeat(30).trim()

        val file = export(report(listOf(row(tags)), tags.map { TagTotal(it, "5h") }))

        val durationColumn = assertNotNull(positionOf(file, "Duration")).xDirAdj
        val page = PDDocument.load(file).use { it.getPage(0).mediaBox }
        var inTable = true
        forEachGlyph(file) { glyph ->
            val end = glyph.xDirAdj + glyph.widthDirAdj
            assertTrue(end <= page.width - 39f, "'$glyph' ends at $end")
            if (glyph.unicode == "T" && glyph.xDirAdj < 41f) inTable = false
            if (inTable && glyph.unicode == "x") assertTrue(end < durationColumn, "'$glyph' ends at $end")
        }
        val text = textOf(file)
        assertEquals(2 * 400, text.count { it == 'x' })
        assertEquals(2 * 30, Regex("several").findAll(text).count())
        List(12) { "client-project-$it," }.forEach { assertContains(text, it) }
    }

    @Test
    fun `annotations and the tag note are written`() = runTest {
        val annotated = row(listOf("a")).copy(annotation = "first line\nsecond line")
        val text = textOf(export(report(listOf(annotated), listOf(TagTotal("a", "1h"))).copy(tagNote = "Tags overlap.")))

        assertContains(text, "Note: first line second line")
        assertContains(text, "Tags overlap.")
    }

    @Test
    fun `creates missing folders and replaces an earlier export`() = runTest {
        val target = File(dir, "new/folder/report.pdf")
        val exporter = PdfReportExporter()

        exporter.export(report(listOf(row(listOf("first")))), target, English.pdf).getOrThrow()
        exporter.export(report(listOf(row(listOf("second")))), target, English.pdf).getOrThrow()

        assertContains(textOf(target), "second")
    }

    @Test
    fun `reports a folder that cannot be created or written`() = runTest {
        val file = File(dir, "file").apply { writeText("not a folder") }
        val exporter = PdfReportExporter()

        val noFolder = exporter.export(report(emptyList()), File(file, "report.pdf"), English.pdf)
        val notAFile = exporter.export(report(emptyList()), File(dir, "taken.pdf").apply { mkdir() }, English.pdf)

        assertContains(assertNotNull(noFolder.exceptionOrNull()?.message), "Cannot create folder")
        assertTrue(notAFile.isFailure)
    }

    private fun forEachGlyph(file: File, action: (TextPosition) -> Unit) {
        PDDocument.load(file).use { document ->
            object : PDFTextStripper() {
                override fun writeString(text: String, positions: List<TextPosition>) = positions.forEach(action)
            }.getText(document)
        }
    }

    private fun positionOf(file: File, word: String): TextPosition? {
        var found: TextPosition? = null
        PDDocument.load(file).use { document ->
            object : PDFTextStripper() {
                override fun writeString(text: String, positions: List<TextPosition>) {
                    if (text == word && found == null) found = positions.first()
                }
            }.getText(document)
        }
        return found
    }
}
