package com.timewgui.domain.export

import com.timewgui.domain.model.ReportDocument
import com.timewgui.domain.model.ReportRow
import com.timewgui.domain.model.TagTotal
import com.timewgui.domain.text.ExplainedException
import com.timewgui.domain.text.PdfTexts
import com.timewgui.domain.text.Phrase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.fontbox.ttf.TTFParser
import org.apache.fontbox.ttf.TrueTypeFont
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType0Font
import java.io.Closeable
import java.io.File

class PdfReportExporter {

    /** Writes [report] to [target], creating its folder and replacing an earlier export. */
    suspend fun export(report: ReportDocument, target: File, texts: PdfTexts): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val folder = target.absoluteFile.parentFile
            if (!folder.isDirectory && !folder.mkdirs()) throw ExplainedException(Phrase { it.errors.pdfFolderNotCreated("$folder") })

            PDDocument().use { document ->
                loadFont().use { font ->
                    ReportWriter(document, font, texts).use { it.write(report) }
                    document.save(target)
                }
            }
            target
        }
    }

    private fun loadFont(): TrueTypeFont {
        val stream = checkNotNull(javaClass.getResourceAsStream(FONT_RESOURCE)) { "Missing $FONT_RESOURCE" }
        return stream.use { TTFParser().parse(it) }
    }

    private companion object {
        const val FONT_RESOURCE = "/fonts/DejaVuSans.ttf"
    }
}

private const val MARGIN = 40f
private const val LEADING = 14f
private const val TITLE_SIZE = 14f
private const val HEADING_SIZE = 11f
private const val TEXT_SIZE = 9f
private const val INDENT = 20f
private const val COLUMN_GAP = 8f

private val PAGE = PDRectangle.A4
private const val X_DATE = MARGIN
private const val X_START = X_DATE + 70f
private const val X_END = X_START + 50f
private const val X_TAGS = X_END + 50f
private val X_DURATION = PAGE.width - MARGIN - 60f

private class ReportWriter(private val document: PDDocument, trueType: TrueTypeFont, private val texts: PdfTexts) : Closeable {
    private val font = PDType0Font.load(document, trueType, true)
    private val glyphs = trueType.unicodeCmapLookup

    private var content = startPage()
    private var y = PAGE.height - MARGIN

    fun write(report: ReportDocument) {
        draw(MARGIN, visual(report.title), TITLE_SIZE)
        y -= 2 * LEADING

        writeTable(report.rows)

        y -= LEADING
        heading(visual(texts.total(report.total)))
        y -= LEADING
        heading(visual(texts.timeByTag), linesBelow = 1)
        report.tagTotals.forEach(::writeTagTotal)
        wrap(listOfNotNull(report.tagNote), PAGE.width - 2 * MARGIN - INDENT).forEach { line ->
            ensureRoom()
            draw(MARGIN + INDENT, line)
            y -= LEADING
        }

        if (report.overtimeLines.isNotEmpty()) {
            y -= LEADING
            heading(visual(texts.overtime), linesBelow = 1)
            for (line in report.overtimeLines) {
                ensureRoom()
                draw(MARGIN + INDENT, visual(line))
                y -= LEADING
            }
        }
    }

    private fun writeTable(rows: List<ReportRow>) {
        writeTableHeader()
        var lastDate: String? = null
        for (row in rows) {
            val columnWidth = X_DURATION - X_TAGS - COLUMN_GAP
            val lines = wrap(row.tags, columnWidth).ifEmpty { listOf("—") } +
                wrap(listOfNotNull(row.annotation?.let { texts.note(it.replace(Regex("\\s+"), " ")) }), columnWidth)
            lines.forEachIndexed { index, line ->
                if (ensureRoom()) {
                    writeTableHeader()
                    lastDate = null
                }
                if (index == 0) {
                    if (row.date != lastDate) draw(X_DATE, row.date)
                    draw(X_START, row.start)
                    draw(X_END, row.end)
                    draw(X_DURATION, row.duration)
                    lastDate = row.date
                }
                draw(X_TAGS, line)
                y -= LEADING
            }
        }
    }

    private fun writeTableHeader() {
        draw(X_DATE, visual(texts.date))
        draw(X_START, visual(texts.start))
        draw(X_END, visual(texts.end))
        draw(X_TAGS, visual(texts.tags))
        draw(X_DURATION, visual(texts.duration))
        content.setLineWidth(0.5f)
        content.moveTo(MARGIN, y - 4f)
        content.lineTo(PAGE.width - MARGIN, y - 4f)
        content.stroke()
        y -= LEADING + 2f
    }

    private fun writeTagTotal(total: TagTotal) {
        val suffix = ": ${total.duration}"
        val lines = wrap(listOf(total.tag), PAGE.width - 2 * MARGIN - INDENT - width(suffix))
        lines.forEachIndexed { index, line ->
            ensureRoom()
            draw(MARGIN + INDENT, if (index == lines.lastIndex) line + suffix else line)
            y -= LEADING
        }
    }

    private fun heading(text: String, linesBelow: Int = 0) {
        ensureRoom(linesBelow)
        draw(MARGIN, text, HEADING_SIZE)
        y -= LEADING
    }

    /** Lays out tags as comma-separated lines no wider than [maxWidth], splitting a tag only if it needs to. */
    private fun wrap(tags: List<String>, maxWidth: Float): List<String> {
        val lines = mutableListOf<String>()
        var line = ""
        tags.forEachIndexed { index, tag ->
            val separator = if (index < tags.lastIndex) "," else ""
            val pieces = split(tag, maxWidth - width(","))
            pieces.forEachIndexed { pieceIndex, piece ->
                val word = visual(piece) + if (pieceIndex == pieces.lastIndex) separator else ""
                val extended = if (line.isEmpty()) word else "$line $word"
                if (line.isNotEmpty() && (pieceIndex > 0 || width(extended) > maxWidth)) {
                    lines += line
                    line = word
                } else {
                    line = extended
                }
            }
        }
        if (line.isNotEmpty()) lines += line
        return lines
    }

    /** Cuts [text] into pieces that fit, at a space where there is one. */
    private fun split(text: String, maxWidth: Float): List<String> {
        val pieces = mutableListOf<String>()
        var rest = text
        while (width(visual(rest)) > maxWidth) {
            var end = 0
            while (true) {
                val next = rest.offsetByCodePoints(end, 1)
                if (end > 0 && width(visual(rest.take(next))) > maxWidth) break
                end = next
            }
            val space = rest.lastIndexOf(' ', end)
            val cut = if (space > 0) space else end
            pieces += rest.take(cut)
            rest = rest.drop(cut).trimStart(' ')
        }
        return pieces + rest
    }

    /** Starts a new page if [linesBelow] further lines do not fit under this one. Returns whether it did. */
    private fun ensureRoom(linesBelow: Int = 0): Boolean {
        if (y - linesBelow * LEADING >= MARGIN) return false
        content.close()
        content = startPage()
        y = PAGE.height - MARGIN
        return true
    }

    private fun startPage(): PDPageContentStream {
        val page = PDPage(PAGE)
        document.addPage(page)
        return PDPageContentStream(document, page)
    }

    private fun visual(text: String) = toVisualText(text) { glyphs.getGlyphId(it) != 0 }

    private fun width(text: String, size: Float = TEXT_SIZE) = font.getStringWidth(text) / 1000 * size

    private fun draw(x: Float, text: String, size: Float = TEXT_SIZE) {
        content.beginText()
        content.setFont(font, size)
        content.newLineAtOffset(x, y)
        content.showText(text)
        content.endText()
    }

    override fun close() = content.close()
}
