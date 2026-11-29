package com.geoshua.childsafety.report

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import com.geoshua.childsafety.core.report.DocLine
import java.io.ByteArrayOutputStream

/**
 * Draws the lines of [com.geoshua.childsafety.core.report.ReportDocument] onto A4 pages with
 * the platform's PdfDocument: black text on white, no pictures. (Ported from First10's Exporter.)
 */
object ReportPdf {
    fun bytes(lines: List<DocLine>): ByteArray {
        val doc = PdfDocument()
        try {
            val writer = PageWriter(doc)
            for (line in lines) writer.draw(line)
            writer.finish()
            return ByteArrayOutputStream().also(doc::writeTo).toByteArray()
        } finally {
            doc.close()
        }
    }

    /** Minimal top-to-bottom text flow over A4 pages (595 x 842 pt). */
    private class PageWriter(private val doc: PdfDocument) {
        private val width = 595
        private val height = 842
        private val margin = 48
        private var pageNo = 0
        private var page: PdfDocument.Page? = null
        private var y = 0f

        private val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f }
        private val strong = TextPaint(body).apply { typeface = Typeface.DEFAULT_BOLD }
        private val head = TextPaint(strong).apply { textSize = 14f }
        private val mono = TextPaint(body).apply { typeface = Typeface.MONOSPACE; textSize = 7.5f }

        fun draw(line: DocLine) = when (line.style) {
            DocLine.Style.HEADING -> draw(line.text, head, 16f)
            DocLine.Style.TEXT -> draw(line.text, body, 5f)
            DocLine.Style.STRONG -> draw(line.text, strong, 5f)
            DocLine.Style.MONO -> draw(line.text, mono, 2f)
        }

        fun finish() {
            // A PDF needs at least one page, also for an empty document.
            if (pageNo == 0) newPage()
            page?.let(doc::finishPage)
            page = null
        }

        private fun newPage() {
            page?.let(doc::finishPage)
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(width, height, pageNo).create())
            y = margin.toFloat()
        }

        private fun draw(text: String, paint: TextPaint, gapBefore: Float) {
            text.split('\n').forEachIndexed { p, paragraph ->
                val layout = StaticLayout.Builder.obtain(paragraph, 0, paragraph.length, paint, width - 2 * margin).build()
                for (line in 0 until layout.lineCount) {
                    val lineHeight = (layout.getLineBottom(line) - layout.getLineTop(line)).toFloat()
                    val gap = if (p == 0 && line == 0) gapBefore else 0f
                    if (page == null || y + gap + lineHeight > height - margin) newPage()
                    // No gap at the top of a page.
                    if (y > margin) y += gap
                    page!!.canvas.drawText(
                        paragraph, layout.getLineStart(line), layout.getLineEnd(line),
                        margin.toFloat(), y - paint.ascent(), paint,
                    )
                    y += lineHeight
                }
            }
        }
    }
}
