package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.profile.Sketch.Pt
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * How far the drawing of a track is zoomed and moved (#296 B2, B4): a point of the whole-track
 * drawing at (x, y) is shown at (x · [scale] + [dx], y · [scale] + [dy]). [scale] 1 with no shift is
 * the whole track.
 */
data class TrackView(val scale: Float = 1f, val dx: Float = 0f, val dy: Float = 0f) {
    fun apply(p: Pt): Pt = Pt(p.x * scale + dx, p.y * scale + dy)

    val whole: Boolean get() = scale <= 1.001f

    /**
     * Zoomed by [factor] around ([fx], [fy]), which stays where it is, then [panned]. The scale
     * stays between 1 and [MAX_SCALE]. A factor or a focus that is not a number (a gesture that
     * ended reports no centroid) leaves the view as it is: one NaN would wipe the whole drawing.
     */
    fun zoomed(factor: Float, fx: Float, fy: Float, width: Float, height: Float): TrackView {
        if (!factor.isFinite() || !fx.isFinite() || !fy.isFinite() || factor <= 0f) return panned(0f, 0f, width, height)
        val s = (scale * factor).coerceIn(1f, MAX_SCALE)
        val k = s / scale
        return TrackView(s, fx - (fx - dx) * k, fy - (fy - dy) * k).panned(0f, 0f, width, height)
    }

    /**
     * Moved by ([x], [y]) pixels, never past the edges of the whole-track drawing. A move that is
     * not a number is ignored, and a view that is broken already goes back to the whole track.
     */
    fun panned(x: Float, y: Float, width: Float, height: Float): TrackView {
        if (!scale.isFinite() || !dx.isFinite() || !dy.isFinite()) return TrackView()
        return copy(
            dx = (dx + x.takeIf { it.isFinite() }.orZero()).coerceIn(min(0f, width - width * scale), 0f),
            dy = (dy + y.takeIf { it.isFinite() }.orZero()).coerceIn(min(0f, height - height * scale), 0f),
        )
    }

    private fun Float?.orZero(): Float = this ?: 0f

    companion object {
        const val MAX_SCALE = 40f

        /**
         * The view that shows [points] of the whole-track drawing as large as fits in
         * [width] × [height] with [margin] pixels around them (B4: "Show on the track").
         */
        fun framing(points: List<Pt>, width: Float, height: Float, margin: Float): TrackView {
            if (points.isEmpty() || width <= 2 * margin || height <= 2 * margin) return TrackView()
            val minX = points.minOf { it.x }
            val maxX = points.maxOf { it.x }
            val minY = points.minOf { it.y }
            val maxY = points.maxOf { it.y }
            val s = min((width - 2 * margin) / max(maxX - minX, 1e-3f), (height - 2 * margin) / max(maxY - minY, 1e-3f))
                .coerceIn(1f, MAX_SCALE)
            val cx = (minX + maxX) / 2
            val cy = (minY + maxY) / 2
            return TrackView(s, width / 2 - cx * s, height / 2 - cy * s).panned(0f, 0f, width, height)
        }
    }
}

/** How a stretch of the ridden line is drawn. */
enum class StrokeKind {
    /** Coloured by the [LeanScale] band of its lean. */
    LEAN,
    /** Lean was recorded on this outing but this stretch has none: dotted grey, not 0°. */
    NO_LEAN,
    /** No lean on this outing at all: one plain colour. */
    PLAIN,
}

/**
 * Consecutive points drawn the same way; neighbouring runs share their end point. [from] is how
 * many pixels of the run come before [points] when the run was cut at the edge of the view: the
 * dash phase, so dashes do not slide along the line while it is moved.
 */
data class TrackRun(val kind: StrokeKind, val band: Int, val points: List<Pt>, val from: Float = 0f)

/** A piece of a line inside the view; [from] as in [TrackRun]. */
data class TrackLine(val points: List<Pt>, val from: Float = 0f)

/** An arrow along the ridden line pointing the way it was ridden; [angle] in radians, 0 = to the right. */
data class TrackArrow(val at: Pt, val angle: Float)

/** A numbered curve on the drawing (in time order, from 1). */
data class TrackMarker(val number: Int, val at: Pt)

/**
 * Everything to draw for one view of a track, in pixels, ready for any canvas: the Compose sketch
 * of the outing page, or the PDF of the ride report (#344). Colours are left to the renderer: it
 * takes [LeanScale] for the runs and its own theme for the rest.
 */
class TrackDrawing(
    /** The planned line, in pieces: only what falls in the view. */
    val planned: List<TrackLine>,
    /** The ridden line, cut to the view like [planned]. */
    val runs: List<TrackRun>,
    val arrows: List<TrackArrow>,
    val start: Pt?,
    val end: Pt?,
    /** The stretch of a selected curve, drawn under the line as a halo; cut to the view. */
    val highlight: List<TrackLine>,
    val markers: List<TrackMarker>,
    /** The ridden points in this view, for [TrackLayout.nearest]. */
    val real: List<Pt>,
)

/** Pure layout of the track sketch (#296 B1-B4): no Compose, so a PDF canvas can draw it too. */
object TrackLayout {
    /** Arrows every 10% of the track's length (B3); zooming in adds arrows in between. */
    const val ARROWS = 10

    /**
     * The drawing of [real] (and [planned]) in [view]. Both lines are already projected for the
     * whole track ([io.github.nanunic9379.rideplan.profile.Sketch.project]). [lean] is the lean at
     * each ridden point (null where there is none), or null when the outing has no lean at all.
     * [highlight] is a range of ridden points; [markers] pairs a curve number with the projected
     * point where it goes. Arrows closer than [arrowGap] pixels are not added when zooming.
     *
     * Lines, start, end and markers are cut to the [width] × [height] view grown by [margin]
     * pixels on every side (at least half the widest stroke, so nothing is cut short at the edge).
     * Zoomed in, the whole line would reach tens of thousands of pixels: the canvas then spends
     * most of each frame on what is not shown, and a PDF page would hold all of it.
     */
    fun draw(
        planned: List<Pt>,
        real: List<Pt>,
        lean: List<Int?>?,
        view: TrackView,
        width: Float,
        height: Float,
        showPlanned: Boolean = true,
        highlight: IntRange? = null,
        markers: List<Pair<Int, Pt>> = emptyList(),
        arrowGap: Float = 0f,
        margin: Float = 0f,
    ): TrackDrawing {
        val r = real.map(view::apply)
        val p = if (showPlanned) planned.map(view::apply) else emptyList()
        val ends = r.ifEmpty { p }
        val box = Box(-margin, -margin, width + margin, height + margin)
        return TrackDrawing(
            planned = clip(p, box),
            runs = runs(r, lean).flatMap { run ->
                clip(run.points, box).map { TrackRun(run.kind, run.band, it.points, run.from + it.from) }
            },
            arrows = arrows(real, view, width, height, arrowGap),
            start = ends.firstOrNull()?.takeIf { ends.size >= 2 && box.contains(it) },
            end = ends.lastOrNull()?.takeIf { ends.size >= 2 && box.contains(it) },
            highlight = highlight?.let { h -> clip(r.subList(h.first.coerceIn(0, r.size), (h.last + 1).coerceIn(0, r.size)), box) }.orEmpty(),
            markers = markers.map { (n, at) -> TrackMarker(n, view.apply(at)) }.filter { box.contains(it.at) },
            real = r,
        )
    }

    /** A rectangle in pixels, edges included. */
    data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun contains(p: Pt): Boolean = p.x >= left && p.x <= right && p.y >= top && p.y <= bottom
    }

    /**
     * The pieces of the line [points] inside [box]. A stretch that crosses an edge is cut there
     * (Liang–Barsky), so the line leaves the view and comes back in as separate pieces, and a long
     * stretch that only passes through keeps just the part inside. Each piece says how far along
     * the line it starts ([TrackLine.from]). Points that are not numbers break the line.
     */
    fun clip(points: List<Pt>, box: Box): List<TrackLine> {
        if (points.size < 2) return emptyList()
        val out = ArrayList<TrackLine>()
        var piece: ArrayList<Pt>? = null
        var pieceFrom = 0f
        var along = 0f
        fun flush() {
            piece?.let { if (it.size >= 2) out += TrackLine(it, pieceFrom) }
            piece = null
        }
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            if (!a.x.isFinite() || !a.y.isFinite() || !b.x.isFinite() || !b.y.isFinite()) {
                flush()
                continue
            }
            val len = hypot(b.x - a.x, b.y - a.y)
            val cut = segment(a, b, box)
            if (cut == null) {
                flush()
            } else {
                val (t0, t1) = cut
                val p0 = if (t0 > 0f) Pt(a.x + (b.x - a.x) * t0, a.y + (b.y - a.y) * t0) else a
                val p1 = if (t1 < 1f) Pt(a.x + (b.x - a.x) * t1, a.y + (b.y - a.y) * t1) else b
                if (piece == null || t0 > 0f) {
                    flush()
                    piece = arrayListOf(p0)
                    pieceFrom = along + len * t0
                }
                piece!!.add(p1)
                if (t1 < 1f) flush()
            }
            along += len
        }
        flush()
        return out
    }

    /** The part of the stretch [a]-[b] inside [box] as (from, to) fractions of it, or null. */
    private fun segment(a: Pt, b: Pt, box: Box): Pair<Float, Float>? {
        val vx = b.x - a.x
        val vy = b.y - a.y
        var t0 = 0f
        var t1 = 1f
        // For each edge: p · t <= q keeps the point inside.
        val ps = floatArrayOf(-vx, vx, -vy, vy)
        val qs = floatArrayOf(a.x - box.left, box.right - a.x, a.y - box.top, box.bottom - a.y)
        for (k in 0 until 4) {
            val p = ps[k]
            val q = qs[k]
            if (p == 0f) {
                if (q < 0f) return null
            } else {
                val t = q / p
                if (p < 0f) {
                    if (t > t1) return null
                    if (t > t0) t0 = t
                } else {
                    if (t < t0) return null
                    if (t < t1) t1 = t
                }
            }
        }
        return t0 to t1
    }

    /**
     * Splits the ridden line into runs of one style. The stretch from point i-1 to point i takes the
     * lean of point i, as the line always did.
     */
    fun runs(points: List<Pt>, lean: List<Int?>?): List<TrackRun> {
        if (points.size < 2) return emptyList()
        fun style(i: Int): Pair<StrokeKind, Int> {
            if (lean == null) return StrokeKind.PLAIN to 0
            val deg = lean.getOrNull(i) ?: return StrokeKind.NO_LEAN to 0
            return StrokeKind.LEAN to LeanScale.band(deg)
        }
        val out = ArrayList<TrackRun>()
        var current = style(1)
        var from = 0
        for (i in 2 until points.size) {
            val s = style(i)
            if (s != current) {
                out += TrackRun(current.first, current.second, points.subList(from, i))
                current = s
                from = i - 1
            }
        }
        out += TrackRun(current.first, current.second, points.subList(from, points.size))
        return out
    }

    /**
     * Direction arrows (B3) at every [ARROWS]th of the length of the whole-track line [real], then,
     * while zoomed, at halves of that spacing as long as they stay at least [minGap] pixels apart
     * on screen: the arrows of a wider view stay where they were. Only those inside the
     * [width] × [height] view are returned.
     */
    fun arrows(real: List<Pt>, view: TrackView, width: Float, height: Float, minGap: Float = 0f): List<TrackArrow> {
        if (real.size < 2) return emptyList()
        val cumulative = FloatArray(real.size)
        for (i in 1 until real.size) cumulative[i] = cumulative[i - 1] + hypot(real[i].x - real[i - 1].x, real[i].y - real[i - 1].y)
        val length = cumulative.last()
        if (length <= 0f) return emptyList()
        var count = ARROWS
        while (count < 4096 && length * view.scale / (2 * count) >= minGap && minGap > 0f && !view.whole) count *= 2
        val out = ArrayList<TrackArrow>()
        var seg = 1
        for (k in 1 until count) {
            val at = length * k / count
            while (seg < real.size - 1 && cumulative[seg] < at) seg++
            val a = real[seg - 1]
            val b = real[seg]
            val span = cumulative[seg] - cumulative[seg - 1]
            val f = if (span > 0f) (at - cumulative[seg - 1]) / span else 0f
            val p = view.apply(Pt(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f))
            if (p.x < 0f || p.y < 0f || p.x > width || p.y > height) continue
            out += TrackArrow(p, atan2(b.y - a.y, b.x - a.x))
        }
        return out
    }

    /**
     * The ridden point nearest to a tap at ([x], [y]) (B2): the closer end of the nearest stretch,
     * or null when the line is farther than [radius] pixels.
     */
    fun nearest(points: List<Pt>, x: Float, y: Float, radius: Float): Int? {
        if (points.isEmpty()) return null
        if (points.size == 1) return 0.takeIf { hypot(points[0].x - x, points[0].y - y) <= radius }
        var best = -1
        var bestD = Float.MAX_VALUE
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            val vx = b.x - a.x
            val vy = b.y - a.y
            val len2 = vx * vx + vy * vy
            val t = if (len2 > 0f) (((x - a.x) * vx + (y - a.y) * vy) / len2).coerceIn(0f, 1f) else 0f
            val d = hypot(a.x + vx * t - x, a.y + vy * t - y)
            if (d < bestD) {
                bestD = d
                best = if (t <= 0.5f) i - 1 else i
            }
        }
        return best.takeIf { bestD <= radius }
    }

    /**
     * The ridden points of [curve] (B4), from its entry to its exit, with the point before and the
     * one after so that a short curve between two recorded points still shows. Null when the track
     * does not reach it.
     */
    fun curveRange(points: List<TrackPoint>, curve: CurveStat): IntRange? {
        if (points.isEmpty()) return null
        val end = curve.t + curve.durS
        val first = points.indexOfFirst { it.t >= curve.t }
        if (first < 0) return null
        val last = points.indexOfLast { it.t <= end }
        if (last < 0) return null
        // No point inside the curve: the two recorded around it.
        if (last < first) return (first - 1).coerceAtLeast(0)..first
        return (first - 1).coerceAtLeast(0)..(last + 1).coerceAtMost(points.size - 1)
    }

    /** The curve (index in [curves]) that a ridden point at [t] seconds belongs to, if any. */
    fun curveAt(t: Int, curves: List<CurveStat>): Int? =
        curves.indexOfFirst { t >= it.t && t <= it.t + it.durS }.takeIf { it >= 0 }

    /** The curves in the order they were ridden: their number is the position here plus one. */
    fun numbered(curves: List<CurveStat>): List<CurveStat> = curves.sortedBy { it.t }
}
