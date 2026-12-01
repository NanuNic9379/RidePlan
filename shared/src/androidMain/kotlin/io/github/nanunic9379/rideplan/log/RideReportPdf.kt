package io.github.nanunic9379.rideplan.log

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import io.github.nanunic9379.rideplan.log.RideReport.CURVE_H
import io.github.nanunic9379.rideplan.log.RideReport.FOOTER_H
import io.github.nanunic9379.rideplan.log.RideReport.HEADER_H
import io.github.nanunic9379.rideplan.log.RideReport.MARGIN
import io.github.nanunic9379.rideplan.log.RideReport.PAGE_H
import io.github.nanunic9379.rideplan.log.RideReport.PAGE_W
import io.github.nanunic9379.rideplan.profile.Sketch
import io.github.nanunic9379.rideplan.profile.Sketch.Pt
import java.io.OutputStream
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The ride report (#344) as a PDF, with Android's own [PdfDocument]: no library, nothing online.
 * It only places what [RideReport.build] prepared: a summary page, the road with numbered curves
 * (drawn from [TrackLayout], coloured with [LeanScale]'s light palette for paper) and one block
 * per curve with its figures by origin and a small lean / speed chart.
 */
object RideReportPdf {
    private const val INK = 0xFF1F1F1F.toInt()
    private const val MUTED = 0xFF5F6368.toInt()
    private const val LINE = 0xFFDADCE0.toInt()
    private const val TILE = 0xFFF1F3F4.toInt()
    private const val PLANNED = 0xFF9AA0A6.toInt()
    private const val PLAIN = 0xFF2A5DB0.toInt()
    private const val SPEED = 0xFF3C4043.toInt()

    private val width = PAGE_W - 2 * MARGIN

    fun write(doc: RideReportDoc, out: OutputStream) {
        val pdf = PdfDocument()
        try {
            val pages = RideReport.curvePages(doc.curves.size)
            val total = RideReport.pageCount(doc)
            var n = 0
            fun page(draw: (Canvas) -> Unit) {
                n++
                val p = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, n).create())
                p.canvas.drawColor(android.graphics.Color.WHITE)
                draw(p.canvas)
                footer(p.canvas, doc, n, total)
                pdf.finishPage(p)
            }
            page { summary(it, doc) }
            if (doc.real.size >= 2) page { track(it, doc) }
            if (pages.isEmpty()) page { c ->
                header(c, doc.curvesTitle)
                paragraph(c, doc.noCurves.orEmpty(), MARGIN, MARGIN + HEADER_H, width, text(10f, MUTED))
            }
            pages.forEachIndexed { i, range ->
                page { c ->
                    header(c, if (i == 0) doc.curvesTitle else "${doc.curvesTitle} (${range.first + 1}–${range.last + 1})")
                    var y = MARGIN + HEADER_H
                    for (k in range) {
                        curve(c, doc, doc.curves[k], MARGIN, y)
                        y += CURVE_H
                    }
                }
            }
            pdf.writeTo(out)
        } finally {
            pdf.close()
        }
    }

    // --- Pages ---

    private fun summary(c: Canvas, doc: RideReportDoc) {
        var y = MARGIN + 22f
        c.drawText(fit(doc.title, text(22f, INK, bold = true), width), MARGIN, y, text(22f, INK, bold = true))
        y += 20f
        c.drawText(fit(doc.subtitle, text(11f, MUTED), width), MARGIN, y, text(11f, MUTED))
        y += 34f
        y = section(c, doc.summaryTitle, y)
        y = tiles(c, doc.summary, y, columns = 3)
        if (doc.sides.isNotEmpty()) y = tiles(c, doc.sides, y + 8f, columns = 2)
        if (doc.distribution.isNotEmpty()) {
            y = section(c, doc.distributionTitle, y + 18f)
            val bar = text(10f, INK)
            for (b in doc.distribution) {
                c.drawText(b.label, MARGIN, y + 10f, bar)
                val x0 = MARGIN + 60f
                val full = width - 60f - 48f
                c.drawRoundRect(RectF(x0, y + 2f, x0 + full, y + 12f), 3f, 3f, fill(TILE))
                if (b.percent > 0) c.drawRoundRect(RectF(x0, y + 2f, x0 + full * b.percent / 100f, y + 12f), 3f, 3f, fill(LeanScale.argb(b.band, false).toInt()))
                val pct = "${b.percent}%"
                c.drawText(pct, MARGIN + width - bar.measureText(pct), y + 10f, bar)
                y += 18f
            }
        }
        y += 14f
        for (note in doc.notes) y = paragraph(c, note, MARGIN, y, width, text(9.5f, MUTED)) + 8f
    }

    private fun track(c: Canvas, doc: RideReportDoc) {
        header(c, doc.trackTitle)
        val legendH = 74f
        val top = MARGIN + HEADER_H
        val w = width
        val h = PAGE_H - 2 * MARGIN - HEADER_H - FOOTER_H - legendH
        val markerPts = doc.markers.map { it.second }
        val (real, planned, marks) = Sketch.project(listOf(doc.real, doc.planned, markerPts), w, h, 16f)
        c.save()
        c.translate(MARGIN, top)
        c.drawRoundRect(RectF(0f, 0f, w, h), 6f, 6f, stroke(LINE, 0.8f))
        if (planned.size >= 2) c.drawPath(path(planned), stroke(PLANNED, 1.6f, dash = floatArrayOf(5f, 4f)))
        val base = 2.8f
        for (run in TrackLayout.runs(real, doc.leanAt)) {
            val p = when (run.kind) {
                StrokeKind.LEAN -> stroke(LeanScale.argb(run.band, false).toInt(), base * LeanScale.widthFactor(run.band))
                StrokeKind.NO_LEAN -> stroke(PLANNED, base * 0.75f, dash = floatArrayOf(1.5f, 3f))
                StrokeKind.PLAIN -> stroke(PLAIN, base)
            }
            c.drawPath(path(run.points), p)
        }
        for (a in TrackLayout.arrows(real, TrackView(), w, h)) arrow(c, a)
        real.firstOrNull()?.let { s -> c.drawCircle(s.x, s.y, 5f, fill(INK)); c.drawCircle(s.x, s.y, 2.2f, fill(android.graphics.Color.WHITE)) }
        real.lastOrNull()?.let { e -> c.drawRect(e.x - 4.5f, e.y - 4.5f, e.x + 4.5f, e.y + 4.5f, fill(INK)) }
        val r = RideReport.markerRadius(doc.markers.size)
        val num = text(r * 1.05f, INK, bold = true).apply { textAlign = Paint.Align.CENTER }
        // The first curves on top where markers overlap.
        for (i in doc.markers.indices.reversed()) {
            val p = marks.getOrNull(i) ?: continue
            val band = doc.curves.getOrNull(i)?.band ?: 0
            c.drawCircle(p.x, p.y, r, fill(android.graphics.Color.WHITE))
            c.drawCircle(p.x, p.y, r, stroke(LeanScale.argb(band, false).toInt(), 1.6f))
            c.drawText("${doc.markers[i].first}", p.x, p.y + r * 0.38f, num)
        }
        c.restore()
        legend(c, doc, top + h + 14f)
    }

    private fun legend(c: Canvas, doc: RideReportDoc, top: Float) {
        val label = text(9f, INK)
        var x = MARGIN
        var y = top + 10f
        for (b in 0 until LeanScale.bands) {
            c.drawLine(x, y - 3f, x + 22f, y - 3f, stroke(LeanScale.argb(b, false).toInt(), 2.8f * LeanScale.widthFactor(b)))
            c.drawText(LeanScale.label(b), x + 27f, y, label)
            x += 27f + label.measureText(LeanScale.label(b)) + 16f
        }
        x = MARGIN
        y += 20f
        fun item(text: String, draw: (Float, Float) -> Unit) {
            draw(x, y - 3f)
            c.drawText(text, x + 27f, y, label)
            x += 27f + label.measureText(text) + 16f
        }
        item(doc.legendStart) { lx, ly -> c.drawCircle(lx + 11f, ly, 5f, fill(INK)); c.drawCircle(lx + 11f, ly, 2.2f, fill(android.graphics.Color.WHITE)) }
        item(doc.legendEnd) { lx, ly -> c.drawRect(lx + 6.5f, ly - 4.5f, lx + 15.5f, ly + 4.5f, fill(INK)) }
        if (doc.planned.size >= 2) item(doc.legendPlanned) { lx, ly -> c.drawLine(lx, ly, lx + 22f, ly, stroke(PLANNED, 1.6f, dash = floatArrayOf(5f, 4f))) }
        if (doc.leanAt?.any { it == null } == true) item(doc.legendNoLean) { lx, ly -> c.drawLine(lx, ly, lx + 22f, ly, stroke(PLANNED, 2.1f, dash = floatArrayOf(1.5f, 3f))) }
    }

    private fun curve(c: Canvas, doc: RideReportDoc, k: ReportCurve, x: Float, y: Float) {
        val color = LeanScale.argb(k.band, false).toInt()
        c.drawCircle(x + 6f, y + 9f, 6f, fill(color))
        val title = text(11.5f, INK, bold = true)
        val sub = text(9f, MUTED)
        c.drawText(fit(k.title, title, width - 150f), x + 18f, y + 13f, title)
        c.drawText(k.subtitle, x + width - sub.measureText(k.subtitle), y + 13f, sub)
        val head = text(8.5f, MUTED, bold = true)
        val label = text(8.5f, MUTED)
        val value = text(8.5f, INK)
        var ty = y + 32f
        val labelW = 150f
        val valueW = 165f
        for (g in k.groups) {
            c.drawText(fit(g.title, head, labelW + valueW), x, ty, head)
            ty += 11f
            for (f in g.facts) {
                c.drawText(fit(f.label, label, labelW - 12f), x + 8f, ty, label)
                c.drawText(fit(f.value, value, valueW), x + labelW, ty, value)
                ty += 11f
            }
        }
        chart(c, doc, k, x + 330f, y + 24f, width - 330f, CURVE_H - 36f)
        c.drawLine(x, y + CURVE_H - 6f, x + width, y + CURVE_H - 6f, stroke(LINE, 0.6f))
    }

    /** Lean above, speed below, on one time axis in seconds from the entry. */
    private fun chart(c: Canvas, doc: RideReportDoc, k: ReportCurve, x: Float, y: Float, w: Float, h: Float) {
        val n = maxOf(k.lean.size, k.speed.size)
        if (n < 2) return
        val small = text(7.5f, MUTED)
        val leanH = h * 0.46f
        val speedTop = y + leanH + 10f
        val speedH = h - leanH - 10f - 12f
        fun xi(i: Int) = x + w * i / (n - 1)
        // Lean: right above the zero line.
        val la = RideReport.axis(k.lean, 10, 20, symmetric = true)
        fun ly(v: Int) = y + leanH * (la.last - v) / (la.last - la.first).toFloat()
        c.drawRect(x, y, x + w, y + leanH, stroke(LINE, 0.6f))
        c.drawLine(x, ly(0), x + w, ly(0), stroke(LINE, 0.8f))
        c.drawText(doc.chartLean, x + 2f, y + 8f, small)
        val top = "${la.last}°"
        c.drawText(top, x + w - small.measureText(top) - 2f, y + 8f, small)
        val bottom = "${la.first}°"
        c.drawText(bottom, x + w - small.measureText(bottom) - 2f, y + leanH - 2f, small)
        for (i in 1 until k.lean.size) {
            val band = LeanScale.band(k.lean[i])
            c.drawLine(xi(i - 1), ly(k.lean[i - 1]), xi(i), ly(k.lean[i]), stroke(LeanScale.argb(band, false).toInt(), 1.4f))
        }
        // Speed.
        val sa = RideReport.axis(k.speed, 10, 20, symmetric = false)
        fun sy(v: Int) = speedTop + speedH * (sa.last - v) / (sa.last - sa.first).toFloat()
        c.drawRect(x, speedTop, x + w, speedTop + speedH, stroke(LINE, 0.6f))
        c.drawText(doc.chartSpeed, x + 2f, speedTop + 8f, small)
        val sTop = "${sa.last}"
        c.drawText(sTop, x + w - small.measureText(sTop) - 2f, speedTop + 8f, small)
        val sBottom = "${sa.first}"
        c.drawText(sBottom, x + w - small.measureText(sBottom) - 2f, speedTop + speedH - 2f, small)
        if (k.speed.size >= 2) {
            val p = Path()
            k.speed.forEachIndexed { i, v -> if (i == 0) p.moveTo(xi(i), sy(v)) else p.lineTo(xi(i), sy(v)) }
            c.drawPath(p, stroke(SPEED, 1.3f))
        }
        // Entry and exit as dashed lines through both panels, the slowest point as a dot.
        val m = k.marks
        if (m != null) {
            val dash = stroke(MUTED, 0.6f, dash = floatArrayOf(2f, 2f))
            for (i in listOf(m.entry, m.exit)) c.drawLine(xi(i), y, xi(i), speedTop + speedH, dash)
            k.speed.getOrNull(m.apex)?.let { c.drawCircle(xi(m.apex), sy(it), 2.2f, fill(SPEED)) }
            val entry = m.entry
            val axisY = speedTop + speedH + 9f
            val first = CurveSheet.secondsFromEntry(0, entry).roundToInt()
            val last = CurveSheet.secondsFromEntry(n - 1, entry).roundToInt()
            c.drawText(doc.seconds("$first"), x, axisY, small)
            val zero = doc.seconds("0")
            c.drawText(zero, xi(entry) - small.measureText(zero) / 2, axisY, small)
            val end = doc.seconds("$last")
            c.drawText(end, x + w - small.measureText(end), axisY, small)
        }
    }

    // --- Pieces ---

    private fun header(c: Canvas, title: String) {
        val p = text(15f, INK, bold = true)
        c.drawText(fit(title, p, width), MARGIN, MARGIN + 16f, p)
        c.drawLine(MARGIN, MARGIN + 26f, MARGIN + width, MARGIN + 26f, stroke(LINE, 0.8f))
    }

    private fun footer(c: Canvas, doc: RideReportDoc, n: Int, total: Int) {
        val p = text(8f, MUTED)
        val y = PAGE_H - MARGIN + 6f
        c.drawLine(MARGIN, y - 12f, MARGIN + width, y - 12f, stroke(LINE, 0.6f))
        val page = doc.page(n, total)
        c.drawText(fit(doc.footer, p, width - p.measureText(page) - 16f), MARGIN, y, p)
        c.drawText(page, MARGIN + width - p.measureText(page), y, p)
    }

    private fun section(c: Canvas, title: String, y: Float): Float {
        val p = text(12.5f, INK, bold = true)
        c.drawText(title, MARGIN, y, p)
        return y + 12f
    }

    /** Boxes with a label above a large value, [columns] per row. */
    private fun tiles(c: Canvas, facts: List<ReportFact>, top: Float, columns: Int): Float {
        val gap = 8f
        val w = (width - gap * (columns - 1)) / columns
        val h = 46f
        val label = text(9f, MUTED)
        val value = text(14f, INK, bold = true)
        facts.forEachIndexed { i, f ->
            val x = MARGIN + (i % columns) * (w + gap)
            val y = top + (i / columns) * (h + gap)
            c.drawRoundRect(RectF(x, y, x + w, y + h), 6f, 6f, fill(TILE))
            c.drawText(fit(f.label, label, w - 20f), x + 10f, y + 16f, label)
            c.drawText(fit(f.value, value, w - 20f), x + 10f, y + 36f, value)
        }
        val rows = (facts.size + columns - 1) / columns
        return top + rows * (h + gap)
    }

    private fun paragraph(c: Canvas, s: String, x: Float, y: Float, w: Float, paint: TextPaint): Float {
        val layout = StaticLayout.Builder.obtain(s, 0, s.length, paint, w.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(1.5f, 1f)
            .build()
        c.save()
        c.translate(x, y)
        layout.draw(c)
        c.restore()
        return y + layout.height
    }

    private fun arrow(c: Canvas, a: TrackArrow) {
        val len = 5f
        val p = Path()
        for (side in listOf(1, -1)) {
            val ang = a.angle + Math.PI.toFloat() + side * 0.5f
            p.moveTo(a.at.x, a.at.y)
            p.lineTo(a.at.x + len * cos(ang), a.at.y + len * sin(ang))
        }
        c.drawPath(p, stroke(INK, 1.2f))
    }

    private fun path(points: List<Pt>): Path = Path().apply {
        points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
    }

    private fun fit(s: String, p: TextPaint, w: Float): String =
        TextUtils.ellipsize(s, p, w, TextUtils.TruncateAt.END).toString()

    private fun text(size: Float, color: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }

    private fun stroke(color: Int, w: Float, dash: FloatArray? = null) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = w
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        if (dash != null) pathEffect = DashPathEffect(dash, 0f)
    }
}
