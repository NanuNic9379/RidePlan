package io.github.nanunic9379.rideplan.log

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Picture
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import io.github.nanunic9379.rideplan.log.RideReport.COORDINATES_PER_CURVE
import io.github.nanunic9379.rideplan.log.RideReport.CURVES_PER_PAGE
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
 * per curve: lean, speed and deceleration charts side by side ([ChartPalette]), its figures by
 * origin right below them. The reading guide follows the summary, on its page when it fits.
 */
object RideReportPdf {
    private const val INK = 0xFF1F1F1F.toInt()
    private const val MUTED = 0xFF5F6368.toInt()
    private const val LINE = 0xFFDADCE0.toInt()
    private const val TILE = 0xFFF1F3F4.toInt()
    private const val PLANNED = 0xFF9AA0A6.toInt()
    private const val PLAIN = 0xFF2A5DB0.toInt()

    private val width = PAGE_W - 2 * MARGIN
    /** Lowest point the content of a page may reach, above the footer. */
    private val bottom = PAGE_H - MARGIN - FOOTER_H

    fun write(doc: RideReportDoc, out: OutputStream) {
        val pdf = PdfDocument()
        try {
            // The reading guide goes under the summary when there is room, else on its own page.
            val measure = Picture()
            val summaryEnd = summary(measure.beginRecording(PAGE_W, PAGE_H), doc)
            measure.endRecording()
            val guideOwnPage = summaryEnd + 18f + guideHeight(doc) > bottom
            val total = RideReport.pageCount(doc, legendPage = guideOwnPage)
            var n = 0
            fun page(draw: (Canvas) -> Unit) {
                n++
                val p = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, n).create())
                p.canvas.drawColor(android.graphics.Color.WHITE)
                draw(p.canvas)
                footer(p.canvas, doc, n, total)
                pdf.finishPage(p)
            }
            page { c ->
                val end = summary(c, doc)
                if (!guideOwnPage) guide(c, doc, end + 18f)
            }
            if (guideOwnPage) page { c -> guide(c, doc, MARGIN + 16f) }
            if (doc.real.size >= 2) page { track(it, doc) }
            if (doc.curves.isEmpty()) page { c ->
                header(c, doc.curvesTitle)
                paragraph(c, doc.noCurves.orEmpty(), MARGIN, MARGIN + HEADER_H, width, text(10f, MUTED))
            }
            doc.curves.chunked(CURVES_PER_PAGE).forEach { group ->
                page { c ->
                    header(c, if (group.size == 1) "${group[0].title} · ${group[0].subtitle}" else "${doc.curvesTitle} ${group.first().number}–${group.last().number}")
                    group.forEachIndexed { i, k -> curve(c, doc, k, MARGIN, MARGIN + HEADER_H + 8f + i * BLOCK_H) }
                }
            }
            pdf.writeTo(out)
        } finally {
            pdf.close()
        }
    }

    // --- Pages ---

    /** Draws the summary and returns where it ends. */
    private fun summary(c: Canvas, doc: RideReportDoc): Float {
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
        return y
    }

    // --- Reading guide ---

    private const val GUIDE_INDENT = 30f
    private const val GUIDE_GAP = 5f
    private fun guideText() = text(8.5f, INK)

    /** Height of the reading guide: its title and every entry. */
    private fun guideHeight(doc: RideReportDoc): Float =
        14f + doc.legend.sumOf { layout(it.text, width - GUIDE_INDENT, guideText()).height.toDouble() + GUIDE_GAP }.toFloat()

    /** How to read the report (#344): each chart with its line style, units, signs, estimates, missing data. */
    private fun guide(c: Canvas, doc: RideReportDoc, top: Float) {
        var y = section(c, doc.legendTitle, top) + 2f
        val p = guideText()
        for (item in doc.legend) {
            val line = item.line
            if (line != null) {
                val ly = y + p.textSize * 0.6f
                c.drawLine(MARGIN, ly, MARGIN + 22f, ly, chartStroke(line))
            } else {
                c.drawCircle(MARGIN + 11f, y + p.textSize * 0.6f, 1.6f, fill(MUTED))
            }
            y = paragraph(c, item.text, MARGIN + GUIDE_INDENT, y, width - GUIDE_INDENT, p) + GUIDE_GAP
        }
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
        real.firstOrNull()?.takeUnless { doc.startHidden }?.let { s -> c.drawCircle(s.x, s.y, 5f, fill(INK)); c.drawCircle(s.x, s.y, 2.2f, fill(android.graphics.Color.WHITE)) }
        real.lastOrNull()?.takeUnless { doc.endHidden }?.let { e -> c.drawRect(e.x - 4.5f, e.y - 4.5f, e.x + 4.5f, e.y + 4.5f, fill(INK)) }
        val r = RideReport.markerRadius(doc.markers.size)
        val num = text(r * 1.05f, INK, bold = true).apply { textAlign = Paint.Align.CENTER }
        // The first curves on top where markers overlap.
        // Labels that would sit on top of one already placed are skipped (the track keeps its colour).
        val shown = RideReport.visibleMarkers(marks, doc.curves.map { it.band }, r)
        for (i in shown.reversed()) {
            val p = marks.getOrNull(i) ?: continue
            val band = doc.curves.getOrNull(i)?.band ?: 0
            c.drawCircle(p.x, p.y, r, fill(android.graphics.Color.WHITE))
            c.drawCircle(p.x, p.y, r, stroke(LeanScale.argb(band, false).toInt(), 1.6f))
            c.drawText("${doc.markers[i].first}", p.x, p.y + r * 0.38f, num)
        }
        c.restore()
        legend(c, doc, top + h + 14f)
        // The planned road is computed from OpenStreetMap data (ODbL): credit it when it is drawn.
        // The ridden track is the rider's own GPS and needs no credit.
        if (planned.size >= 2) {
            val p = text(7.5f, MUTED)
            val credit = "\u00A9 OpenStreetMap contributors"
            c.drawText(credit, MARGIN + width - p.measureText(credit), PAGE_H - MARGIN - FOOTER_H + 12f, p)
        }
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
        if (!doc.startHidden) item(doc.legendStart) { lx, ly -> c.drawCircle(lx + 11f, ly, 5f, fill(INK)); c.drawCircle(lx + 11f, ly, 2.2f, fill(android.graphics.Color.WHITE)) }
        if (!doc.endHidden) item(doc.legendEnd) { lx, ly -> c.drawRect(lx + 6.5f, ly - 4.5f, lx + 15.5f, ly + 4.5f, fill(INK)) }
        if (doc.planned.size >= 2) item(doc.legendPlanned) { lx, ly -> c.drawLine(lx, ly, lx + 22f, ly, stroke(PLANNED, 1.6f, dash = floatArrayOf(5f, 4f))) }
        if (doc.leanAt?.any { it == null } == true) item(doc.legendNoLean) { lx, ly -> c.drawLine(lx, ly, lx + 22f, ly, stroke(PLANNED, 2.1f, dash = floatArrayOf(1.5f, 3f))) }
    }

    private const val COL_GAP = 12f
    private const val PLOT_H = 140f
    /** Height of one curve block: two fit under the page title. */
    private const val BLOCK_H = 335f
    private const val ROW_H = 10.5f

    /**
     * One curve: title, then its trace (with a scale bar), lean, speed and deceleration side by
     * side, then its figures right under the charts and, under them, its GPX fixes in a few lines.
     */
    private fun curve(c: Canvas, doc: RideReportDoc, k: ReportCurve, x: Float, y: Float) {
        val color = LeanScale.argb(k.band, false).toInt()
        c.drawCircle(x + 6f, y + 9f, 6f, fill(color))
        val title = text(11.5f, INK, bold = true)
        val sub = text(9f, MUTED)
        c.drawText(fit(k.title, title, width - 150f), x + 18f, y + 13f, title)
        c.drawText(k.subtitle, x + width - sub.measureText(k.subtitle), y + 13f, sub)
        val colW = (width - 3 * COL_GAP) / 4
        fun colX(j: Int) = x + j * (colW + COL_GAP)
        val plotTop = y + 36f
        trace(c, doc, k, RectF(colX(0), plotTop, colX(0) + colW, plotTop + PLOT_H))
        val charts = listOf(ChartLine.LEAN to doc.chartLean, ChartLine.SPEED to doc.chartSpeed, ChartLine.DECEL to doc.chartDecel)
        charts.forEachIndexed { j, (line, label) -> chart(c, doc, k, line, label, colX(j + 1), plotTop, colW, PLOT_H) }
        val head = text(8f, MUTED, bold = true)
        val labelP = text(8f, MUTED)
        val valueP = text(8.5f, INK, bold = true)
        val factsTop = plotTop + PLOT_H + 24f
        var factsEnd = factsTop
        k.groups.take(3).forEachIndexed { j, g ->
            val cx = colX(j + 1)
            var ty = factsTop
            for (ln in RideReport.wrap(g.title, colW) { head.measureText(it) }) {
                c.drawText(ln, cx, ty, head)
                ty += ROW_H
            }
            ty += 1f
            for (f in g.facts) {
                val vw = valueP.measureText(f.value)
                val fits = vw <= colW * 0.6f && labelP.measureText(f.label) <= colW - vw - 6f
                if (fits) {
                    // Label and value on one row, the value right-aligned.
                    c.drawText(f.label, cx, ty, labelP)
                    c.drawText(f.value, cx + colW - vw, ty, valueP)
                } else {
                    // A long label wraps on as many lines as it needs, the value goes under it.
                    for (ln in RideReport.wrap(f.label, colW) { labelP.measureText(it) }) {
                        c.drawText(ln, cx, ty, labelP)
                        ty += ROW_H
                    }
                    for (ln in RideReport.wrap(f.value, colW) { valueP.measureText(it) }) {
                        c.drawText(ln, cx, ty, valueP)
                        ty += ROW_H
                    }
                    ty -= ROW_H
                }
                ty += ROW_H
            }
            factsEnd = maxOf(factsEnd, ty)
        }
        // The recorded fixes, compact, on the same page right under the figures.
        val pts = k.coordinates
        if (pts.isNotEmpty()) {
            val shown = if (pts.size <= COORDINATES_PER_CURVE) pts.map { fix(it) } else pts.take(COORDINATES_PER_CURVE / 2).map { fix(it) } + "…" + pts.takeLast(COORDINATES_PER_CURVE / 2).map { fix(it) }
            val line = "${doc.curveCoordinatesTitle}: ${shown.joinToString("  ·  ")}"
            paragraph(c, line, x, factsEnd + 4f, width, text(6.5f, INK))
        }
    }

    /** Three decimals (about 100 m): enough to find the bend, too coarse to pin a home or a doorstep. */
    private fun fix(p: io.github.nanunic9379.rideplan.ride.LatLon) =
        "${"%.3f".format(java.util.Locale.US, p.lat)}, ${"%.3f".format(java.util.Locale.US, p.lon)}"

    /** A curve's trace on a grey box, to scale (same metres per point both ways) with a scale bar. */
    private fun trace(c: Canvas, doc: RideReportDoc, k: ReportCurve, map: RectF) {
        c.drawRoundRect(map, 6f, 6f, fill(TILE))
        val points = k.coordinates
        if (points.size < 2) {
            paragraph(c, doc.curveCoordinatesNone, map.left + 8f, map.top + 10f, map.width() - 16f, text(8f, MUTED))
            return
        }
        val lat0 = points.minOf { it.lat }
        val lat1 = points.maxOf { it.lat }
        val lon0 = points.minOf { it.lon }
        val lon1 = points.maxOf { it.lon }
        val cosLat = cos(Math.toRadians((lat0 + lat1) / 2.0))
        val dx = ((lon1 - lon0) * cosLat).coerceAtLeast(1e-9)
        val dy = (lat1 - lat0).coerceAtLeast(1e-9)
        val pad = 14f
        val scale = minOf((map.width() - 2 * pad) / dx.toFloat(), (map.height() - 2 * pad - 10f) / dy.toFloat())
        val left = map.centerX() - dx.toFloat() * scale / 2f
        val top = map.top + (map.height() - 10f - dy.toFloat() * scale) / 2f
        fun xy(p: io.github.nanunic9379.rideplan.ride.LatLon) = android.graphics.PointF(
            left + (((p.lon - lon0) * cosLat).toFloat() * scale),
            top + ((lat1 - p.lat).toFloat() * scale),
        )
        c.drawPath(Path().apply { points.forEachIndexed { i, p -> xy(p).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }, stroke(PLAIN, 2f))
        xy(points.first()).let { c.drawCircle(it.x, it.y, 3.5f, fill(0xFF188038.toInt())) }
        xy(points.last()).let { c.drawRect(it.x - 3.5f, it.y - 3.5f, it.x + 3.5f, it.y + 3.5f, fill(0xFFB3261E.toInt())) }
        // Scale bar: a round length (1, 2, 5, 10 ... m) that fits in half the box.
        val metersPerPoint = 111_320.0 / scale
        val maxM = metersPerPoint * map.width() / 2.0
        val nice = listOf(1.0, 10.0, 100.0, 1000.0).flatMap { d -> listOf(d, 2 * d, 5 * d) }.filter { it <= maxM }.maxOrNull()
        if (nice != null) {
            val len = (nice / metersPerPoint).toFloat()
            val by = map.bottom - 8f
            val bar = stroke(INK, 1f)
            c.drawLine(map.left + 8f, by, map.left + 8f + len, by, bar)
            c.drawLine(map.left + 8f, by - 2.5f, map.left + 8f, by + 2.5f, bar)
            c.drawLine(map.left + 8f + len, by - 2.5f, map.left + 8f + len, by + 2.5f, bar)
            val label = if (nice >= 1000) "${(nice / 1000).toInt()} km" else "${nice.toInt()} m"
            c.drawText(label, map.left + 8f + len + 4f, by + 3f, text(7f, MUTED))
        }
    }

    private fun chart(c: Canvas, doc: RideReportDoc, k: ReportCurve, line: ChartLine, label: String, x: Float, y: Float, w: Float, h: Float) {
        val small = text(7.5f, MUTED)
        val titleP = text(8f, INK, bold = true)
        c.drawLine(x, y - 9f, x + 14f, y - 9f, chartStroke(line))
        c.drawText(fit(label, titleP, w - 18f), x + 18f, y - 6f, titleP)
        c.drawRect(x, y, x + w, y + h, stroke(LINE, 0.6f))
        val values: List<Double?> = when (line) {
            ChartLine.LEAN -> k.lean.map { it.toDouble() }
            ChartLine.SPEED -> k.speed.map { it.toDouble() }
            ChartLine.DECEL -> k.decel
        }
        val n = values.size
        if (n < 2 || values.all { it == null }) {
            val dash = "–"
            c.drawText(dash, x + (w - small.measureText(dash)) / 2, y + h / 2 + 3f, small)
            return
        }
        val (lo, hi) = when (line) {
            ChartLine.LEAN -> RideReport.axis(k.lean, 10, 20, symmetric = true).let { it.first to it.last }
            ChartLine.SPEED -> RideReport.axis(k.speed, 10, 20, symmetric = false).let { it.first to it.last }
            ChartLine.DECEL -> RideReport.decelAxis(k.decel).let { -it to it }
        }
        val unit = if (line == ChartLine.LEAN) "°" else ""
        fun xi(i: Int) = x + w * i / (n - 1)
        fun vy(v: Double) = y + h * ((hi - v) / (hi - lo).toFloat()).toFloat()
        // Zero line where the sign matters: lean right / left, slowing down / speeding up.
        if (line != ChartLine.SPEED) c.drawLine(x, vy(0.0), x + w, vy(0.0), stroke(MUTED, 0.5f))
        val m = k.marks
        if (m != null) {
            val dash = stroke(MUTED, 0.6f, dash = floatArrayOf(2f, 2f))
            for (i in listOf(m.entry, m.exit)) if (i < n) c.drawLine(xi(i), y, xi(i), y + h, dash)
        }
        val paint = chartStroke(line)
        for (run in CurveSheet.runs(values)) {
            if (run.count() < 2) continue
            val p = Path()
            for (i in run) {
                val v = values[i] ?: continue
                if (i == run.first) p.moveTo(xi(i), vy(v)) else p.lineTo(xi(i), vy(v))
            }
            c.drawPath(p, paint)
        }
        // Axis bounds inside the plot, on the left over a small white backing: the right end of
        // the line and the time labels under the plot stay clear.
        val backing = fill(0xE6FFFFFF.toInt())
        for ((txt, base) in listOf("$hi$unit" to y + 8f, "$lo$unit" to y + h - 2f)) {
            val tw = small.measureText(txt)
            c.drawRect(x + 1f, base - 7f, x + tw + 4f, base + 2f, backing)
            c.drawText(txt, x + 2.5f, base, small)
        }
        val mark = fill(ChartPalette.argb(line).toInt())
        if (m != null) {
            if (line == ChartLine.SPEED) values.getOrNull(m.apex)?.let { c.drawCircle(xi(m.apex), vy(it), 2.4f, mark) }
            if (line == ChartLine.DECEL) m.brake?.let { b -> values.getOrNull(b)?.let { v -> c.drawRect(xi(b) - 2.4f, vy(v) - 2.4f, xi(b) + 2.4f, vy(v) + 2.4f, mark) } }
            // Time axis: the first sample, the entry (0 s) and the last, in seconds from the entry.
            val axisY = y + h + 9f
            val first = doc.seconds("${CurveSheet.secondsFromEntry(0, m.entry).roundToInt()}")
            val zero = doc.seconds("0")
            val last = doc.seconds("${CurveSheet.secondsFromEntry(n - 1, m.entry).roundToInt()}")
            c.drawText(first, x, axisY, small)
            val zx = xi(m.entry) - small.measureText(zero) / 2
            val lastX = x + w - small.measureText(last)
            if (zx > x + small.measureText(first) + 3f && zx + small.measureText(zero) < lastX - 3f) c.drawText(zero, zx, axisY, small)
            c.drawText(last, lastX, axisY, small)
        }
    }

    private fun chartStroke(line: ChartLine): Paint {
        val dash = ChartPalette.dash(line)
        return stroke(ChartPalette.argb(line).toInt(), ChartPalette.width(line), dash = if (dash.isEmpty()) null else dash.toFloatArray()).apply {
            // Round caps would close short dashes into a solid line.
            if (dash.isNotEmpty()) strokeCap = Paint.Cap.BUTT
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

    private fun layout(s: String, w: Float, paint: TextPaint): StaticLayout =
        StaticLayout.Builder.obtain(s, 0, s.length, paint, w.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(1.5f, 1f)
            .build()

    private fun paragraph(c: Canvas, s: String, x: Float, y: Float, w: Float, paint: TextPaint): Float {
        val layout = layout(s, w, paint)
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
