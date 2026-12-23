package io.github.nanunic9379.rideplan.profile

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import io.github.nanunic9379.rideplan.profile.PdfLayout.CELL
import io.github.nanunic9379.rideplan.profile.PdfLayout.CELL_HEAD
import io.github.nanunic9379.rideplan.profile.PdfLayout.CELL_PAD_X
import io.github.nanunic9379.rideplan.profile.PdfLayout.CELL_PAD_Y
import io.github.nanunic9379.rideplan.profile.PdfLayout.CHIP
import io.github.nanunic9379.rideplan.profile.PdfLayout.CHIP_GAP
import io.github.nanunic9379.rideplan.profile.PdfLayout.CHIP_PAD_X
import io.github.nanunic9379.rideplan.profile.PdfLayout.CONTENT_W
import io.github.nanunic9379.rideplan.profile.PdfLayout.GAP
import io.github.nanunic9379.rideplan.profile.PdfLayout.MARGIN_TOP
import io.github.nanunic9379.rideplan.profile.PdfLayout.MARGIN_X
import io.github.nanunic9379.rideplan.profile.PdfLayout.PAGE_H
import io.github.nanunic9379.rideplan.profile.PdfLayout.PAGE_W
import java.io.OutputStream

/**
 * The bike history as an A4 PDF with Android's own [PdfDocument]: no library, nothing online. It only
 * draws what [BikeHistoryPdfPages.paginate] laid out, with the same text measurement for both.
 */
object BikeHistoryPdfWriter {
    private const val INK = 0xFF241A12.toInt()
    private const val MUTED = 0xFF6B5848.toInt()
    private const val HEAD = 0xFF5F5246.toInt()
    private const val ACCENT = 0xFF9C4400.toInt()
    private const val TILE = 0xFFFFF1E4.toInt()
    private const val RULE_HEAD = 0xFFD8C6B4.toInt()
    private const val RULE = 0xFFEFE3D7.toInt()

    private fun paint(size: Float, color: Int = INK, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }

    /** A text layout whose lines are exactly [PdfLayout.lineH] apart, so heights agree with the pagination. */
    private fun layout(text: String, width: Float, paint: TextPaint): StaticLayout {
        val fm = paint.fontMetrics
        val extra = PdfLayout.lineH(paint.textSize) - (fm.descent - fm.ascent)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(extra, 1f)
            .setIncludePad(false)
            .build()
    }

    private val metrics = object : PdfMetrics {
        override fun lines(text: String, width: Float, size: Float, bold: Boolean) = layout(text, width, paint(size, bold = bold)).lineCount
        override fun width(text: String, size: Float, bold: Boolean) = paint(size, bold = bold).measureText(text)
    }

    fun write(doc: BikeHistoryPdfDoc, out: OutputStream) {
        val pages = BikeHistoryPdfPages.paginate(doc, metrics)
        val pdf = PdfDocument()
        try {
            pages.forEachIndexed { index, blocks ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, index + 1).create())
                val c = page.canvas
                c.drawColor(android.graphics.Color.WHITE)
                var y = MARGIN_TOP
                for (block in blocks) y = draw(c, block, y)
                val label = doc.pageOf(index + 1, pages.size)
                val p = paint(PdfLayout.SMALL, MUTED)
                c.drawText(label, PAGE_W - MARGIN_X - p.measureText(label), PAGE_H - PdfLayout.MARGIN_BOTTOM, p)
                pdf.finishPage(page)
            }
            pdf.writeTo(out)
        } finally {
            pdf.close()
        }
    }

    /** Draws [block] with its top at [y] (plus the gap a block of its kind has above it) and returns where the next one starts. */
    private fun draw(c: Canvas, block: PdfBlock, y: Float): Float {
        val gap = if (y > MARGIN_TOP && (block is PdfBlock.Tiles || block is PdfBlock.Heading || (block is PdfBlock.Paragraph && block.small))) GAP else 0f
        // The disclaimer sits at the foot of the last page.
        val top = if (block is PdfBlock.Paragraph && block.small) maxOf(y + gap, PdfLayout.BOTTOM - block.height) else y + gap
        when (block) {
            is PdfBlock.Header -> header(c, block, top)
            is PdfBlock.Tiles -> tiles(c, block, top)
            is PdfBlock.Heading -> c.drawText(block.text, MARGIN_X, top + PdfLayout.HEADING, paint(PdfLayout.HEADING, INK, bold = true))
            is PdfBlock.Paragraph -> text(c, block.text, MARGIN_X, top, CONTENT_W, paint(if (block.small) PdfLayout.DISCLAIMER else PdfLayout.BODY, if (block.small) MUTED else INK))
            is PdfBlock.TableHead -> tableHead(c, block, top)
            is PdfBlock.Row -> row(c, block, top)
        }
        return top + block.height + if (block is PdfBlock.Paragraph && !block.small) 3f else 0f
    }

    private fun text(c: Canvas, s: String, x: Float, y: Float, w: Float, paint: TextPaint) {
        if (s.isEmpty()) return
        c.save()
        c.translate(x, y)
        layout(s, w, paint).draw(c)
        c.restore()
    }

    private fun header(c: Canvas, h: PdfBlock.Header, top: Float) {
        c.drawText(h.title, MARGIN_X, top + PdfLayout.TITLE, paint(PdfLayout.TITLE, INK, bold = true))
        val made = paint(PdfLayout.SMALL, MUTED)
        val madeWidth = h.madeLines.maxOfOrNull { made.measureText(it) } ?: 0f
        h.madeLines.forEachIndexed { i, line ->
            c.drawText(line, PAGE_W - MARGIN_X - made.measureText(line), top + 12f + i * PdfLayout.lineH(PdfLayout.SMALL), made)
        }
        val sub = paint(PdfLayout.SUBTITLE, INK)
        val room = CONTENT_W - madeWidth - 12f
        c.drawText(TextUtils.ellipsize(h.subtitle, sub, room, TextUtils.TruncateAt.END).toString(), MARGIN_X, top + PdfLayout.TITLE + 18f, sub)
        c.drawRect(MARGIN_X, top + h.height - 4f, MARGIN_X + CONTENT_W, top + h.height - 2.5f, fill(ACCENT))
    }

    private fun tiles(c: Canvas, t: PdfBlock.Tiles, top: Float) {
        val gap = 7.5f
        val w = (CONTENT_W - gap * (t.tiles.size - 1)) / t.tiles.size
        t.tiles.forEachIndexed { i, (label, value) ->
            val x = MARGIN_X + i * (w + gap)
            c.drawRoundRect(RectF(x, top, x + w, top + t.height), 7.5f, 7.5f, fill(TILE))
            val l = paint(PdfLayout.TILE_LABEL, MUTED)
            val v = paint(PdfLayout.TILE_VALUE, INK, bold = true)
            c.drawText(TextUtils.ellipsize(label, l, w - 15f, TextUtils.TruncateAt.END).toString(), x + 7.5f, top + 15f, l)
            c.drawText(TextUtils.ellipsize(value, v, w - 15f, TextUtils.TruncateAt.END).toString(), x + 7.5f, top + 33f, v)
        }
    }

    private fun columnX(table: PdfTable, column: Int) = MARGIN_X + table.widths.take(column).sum() * CONTENT_W

    private fun tableHead(c: Canvas, h: PdfBlock.TableHead, top: Float) {
        val p = paint(CELL_HEAD, HEAD, bold = true)
        h.table.headers.forEachIndexed { i, title ->
            text(c, title, columnX(h.table, i) + CELL_PAD_X, top + CELL_PAD_Y, h.table.widths[i] * CONTENT_W - 2 * CELL_PAD_X, p)
        }
        c.drawRect(MARGIN_X, top + h.height - 1.1f, MARGIN_X + CONTENT_W, top + h.height, fill(RULE_HEAD))
    }

    private fun row(c: Canvas, r: PdfBlock.Row, top: Float) {
        val body = paint(CELL, INK)
        r.cells.forEachIndexed { i, cell ->
            val x = columnX(r.table, i) + CELL_PAD_X
            val w = r.table.widths[i] * CONTENT_W - 2 * CELL_PAD_X
            text(c, cell.text, x, top + CELL_PAD_Y, w, body)
            var cy = top + CELL_PAD_Y + r.textLines[i] * PdfLayout.lineH(CELL) + if (r.textLines[i] > 0) 2f else 0f
            for (chipRow in r.chipRows[i]) {
                var cx = x
                for (chip in chipRow) {
                    cx += chip(c, chip, cx, cy)
                    cx += CHIP_GAP
                }
                cy += PdfLayout.chipH() + 2f
            }
        }
        c.drawRect(MARGIN_X, top + r.height - 0.75f, MARGIN_X + CONTENT_W, top + r.height, fill(RULE))
    }

    /** Draws one label and returns its width. */
    private fun chip(c: Canvas, chip: PdfChip, x: Float, y: Float): Float {
        val (bg, fg) = when (chip.kind) {
            PdfChipKind.APP -> 0xFFE3EEDC.toInt() to 0xFF2D5A1E.toInt()
            PdfChipKind.HAND -> 0xFFEFE3D7.toInt() to 0xFF5F5246.toInt()
            PdfChipKind.SHOP -> 0xFFDDE7F3.toInt() to 0xFF1F4A7A.toInt()
            PdfChipKind.OFFICIAL -> 0xFFFCE3CC.toInt() to 0xFF8A3A00.toInt()
        }
        val p = paint(CHIP, fg, bold = true)
        val w = p.measureText(chip.text) + 2 * CHIP_PAD_X
        c.drawRoundRect(RectF(x, y, x + w, y + PdfLayout.chipH()), 4.5f, 4.5f, fill(bg))
        c.drawText(chip.text, x + CHIP_PAD_X, y + PdfLayout.chipH() - PdfLayout.CHIP_PAD_Y - 2.2f, p)
        return w
    }
}
