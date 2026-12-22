package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.Sketch
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PrivateZone
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** A label and its value, both ready to print. */
data class ReportFact(val label: String, val value: String)

/** Figures of one origin (#296 C1): its title says where they come from. */
data class ReportGroup(val title: String, val facts: List<ReportFact>)

/** One band of the lean distribution: its label, the share of the riding time and the band. */
data class ReportBar(val label: String, val percent: Int, val band: Int)

/** The three traces of a curve's charts (#344). */
enum class ChartLine { LEAN, SPEED, DECEL }

/** One entry of the legend: its text and, when it explains a chart, the line it draws. */
data class ReportLegend(val text: String, val line: ChartLine? = null)

/**
 * Colours and line styles of the curve charts (#344), for paper and for the light theme of the
 * curve sheet: lean in the brand's burnt orange (the light primary), speed in blue, deceleration
 * in violet. No red: a line says what it shows, never "good" or "bad". Each reaches 4.5:1 on
 * white, and each has its own dash pattern, so the three stay apart printed in grey too.
 */
object ChartPalette {
    const val LEAN = 0xFF9C4400
    const val SPEED = 0xFF1F6FA8
    const val DECEL = 0xFF6A4FB0

    fun argb(line: ChartLine): Long = when (line) {
        ChartLine.LEAN -> LEAN
        ChartLine.SPEED -> SPEED
        ChartLine.DECEL -> DECEL
    }

    /** On / off lengths of the dashes, points; empty for a solid line. */
    fun dash(line: ChartLine): List<Float> = when (line) {
        ChartLine.LEAN -> emptyList()
        ChartLine.SPEED -> listOf(5f, 2.5f)
        ChartLine.DECEL -> listOf(1.6f, 2f)
    }

    /** Line width, points: lean is the main figure of a curve. */
    fun width(line: ChartLine): Float = when (line) {
        ChartLine.LEAN -> 1.6f
        ChartLine.SPEED -> 1.4f
        ChartLine.DECEL -> 1.5f
    }

    /** WCAG contrast ratio of [argb] on [background]. */
    fun contrast(argb: Long, background: Long = 0xFFFFFFFF): Double {
        fun lum(c: Long): Double {
            fun ch(shift: Int): Double {
                val v = ((c shr shift) and 0xFF) / 255.0
                return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * ch(16) + 0.7152 * ch(8) + 0.0722 * ch(0)
        }
        val a = lum(argb)
        val b = lum(background)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }
}

/** One numbered curve of the report: the same values as its curve sheet in the app. */
data class ReportCurve(
    val number: Int,
    /** "Curve 3 · Right · 38°". */
    val title: String,
    /** "after 1 h 05 min". */
    val subtitle: String,
    /** [LeanScale] band of its greatest lean: the colour of its marker. */
    val band: Int,
    val groups: List<ReportGroup>,
    /** Lean, degrees (right positive), and speed in the rider's unit, at [LeanAnalysis.CHART_HZ]. */
    val lean: List<Int>,
    val speed: List<Int>,
    /** Deceleration from the GPS speed, m/s², slowing down positive; null where it cannot be worked out. */
    val decel: List<Double?>,
    /** Entry, slowest point, exit and, when there was a clear one, the strongest slowing down. */
    val marks: ChartMarks?,
    /** Recorded GPX fixes from the curve entry to its exit, including adjacent fixes. */
    val coordinates: List<LatLon> = emptyList(),
)

/**
 * Everything printed in the ride report PDF (#344), already in the rider's language and units:
 * the renderer only places it. Built by [RideReport.build], so it is the same on every platform
 * and testable without a PDF.
 */
data class RideReportDoc(
    val title: String,
    val subtitle: String,
    val summaryTitle: String,
    val summary: List<ReportFact>,
    /** Left and right: most lean, average and how many curves. */
    val sides: List<ReportFact>,
    val distributionTitle: String,
    val distribution: List<ReportBar>,
    /** Plain notes under the summary: what the figures are worth. */
    val notes: List<String>,
    /** How to read the report: what each chart shows, units, signs, estimates, missing data. */
    val legendTitle: String,
    val legend: List<ReportLegend>,
    val trackTitle: String,
    val planned: List<LatLon>,
    val real: List<LatLon>,
    /** Lean at each point of [real]; null when the ride has none. */
    val leanAt: List<Int?>?,
    /** The first (last) recorded point is inside a private zone: its marker is not drawn, it would show the zone's edge. */
    val startHidden: Boolean = false,
    val endHidden: Boolean = false,
    /** Curve number and where its marker goes. */
    val markers: List<Pair<Int, LatLon>>,
    val legendStart: String,
    val legendEnd: String,
    val legendPlanned: String,
    val legendNoLean: String,
    val curvesTitle: String,
    val curves: List<ReportCurve>,
    /** Shown instead of the curve pages when there are none. */
    val noCurves: String?,
    val chartLean: String,
    val chartSpeed: String,
    val chartDecel: String,
    /** "%1$s s" for the time axis of the charts. */
    val seconds: (String) -> String,
    /** "Page 2 of 7". */
    val page: (Int, Int) -> String,
    val footer: String,
    val curveCoordinatesTitle: String = "GPX coordinates",
    val curveCoordinatesNone: String = "No GPX fixes were recorded for this curve.",
) {
    /**
     * Every text the PDF prints, its templates filled with sample numbers: the renderer adds only
     * numbers and symbols, so this is the whole report as words (used to check its language).
     */
    fun texts(): List<String> = buildList {
        addAll(listOf(title, subtitle, summaryTitle, distributionTitle, trackTitle, legendTitle))
        summary.forEach { add(it.label); add(it.value) }
        sides.forEach { add(it.label); add(it.value) }
        distribution.forEach { add(it.label) }
        addAll(notes)
        legend.forEach { add(it.text) }
        addAll(listOf(legendStart, legendEnd, legendPlanned, legendNoLean, curvesTitle))
        curves.forEach { c ->
            add(c.title); add(c.subtitle)
            c.groups.forEach { g -> add(g.title); g.facts.forEach { add(it.label); add(it.value) } }
        }
        noCurves?.let { add(it) }
        addAll(listOf(chartLean, chartSpeed, chartDecel, seconds("2"), page(1, 2), footer))
        add(curveCoordinatesTitle); add(curveCoordinatesNone)
    }
}

/**
 * The words of the report in the rider's language (#344). The UI fills it from the string
 * resources; tests fill it with plain English.
 */
data class ReportWords(
    val title: String,
    val summary: String,
    val distance: String,
    val moving: String,
    val total: String,
    val average: String,
    val top: String,
    val curves: String,
    val left: String,
    val right: String,
    val sideValue: (most: Int, mean: Int, count: Int) -> String,
    val sideNone: String,
    val distribution: String,
    val disclaimer: String,
    val origins: String,
    val track: String,
    val start: String,
    val end: String,
    val planned: String,
    val noLean: String,
    val curvesTitle: String,
    val noCurves: String,
    val curve: (Int) -> String,
    val after: (String) -> String,
    val estimated: String,
    val measured: String,
    val calculated: String,
    val maxLean: String,
    val meanLean: String,
    val corrections: String,
    val duration: String,
    val entry: String,
    val slowest: String,
    val exit: String,
    val brake: String,
    val brakeValue: (value: String, whenText: String) -> String,
    val brakeBefore: (String) -> String,
    val brakeInside: (String) -> String,
    val brakeNone: (String) -> String,
    val trail: String,
    val yes: String,
    val no: String,
    val seconds: (String) -> String,
    /** "%1$s h %2$s min" and "%1$s min". */
    val hours: (String, String) -> String,
    val minutes: (String) -> String,
    val chartLean: String,
    val chartSpeed: String,
    val chartDecel: String,
    /** "%1$s m/s²": a deceleration without its moment. */
    val decel: (String) -> String,
    val legendTitle: String,
    val legendLean: String,
    /** "%1$s" is the speed unit. */
    val legendSpeed: (String) -> String,
    val legendDecel: String,
    val legendTime: String,
    val legendEstimates: String,
    val legendMissing: String,
    val page: (Int, Int) -> String,
    val footer: String,
    val curveCoordinatesTitle: String = "GPX coordinates",
    val curveCoordinatesNone: String = "No GPX fixes were recorded for this curve.",
)

/** The pure part of the ride report (#344): its content, numbers and page layout. */
object RideReport {
    /** A4 in PDF points (1/72 inch). */
    const val PAGE_W = 595
    const val PAGE_H = 842
    const val MARGIN = 40f
    /** Title of a page, and the page number at the bottom. */
    const val HEADER_H = 44f
    const val FOOTER_H = 28f
    /** Curves drawn on one page: two blocks of map, charts, figures and coordinates. */
    const val CURVES_PER_PAGE = 2
    /** Most GPX fixes printed under a curve's map; a longer trace shows its first and last ones. */
    const val COORDINATES_PER_CURVE = 8

    /** Summary, guide, track, then [CURVES_PER_PAGE] curves per page. */
    fun pageCount(doc: RideReportDoc, legendPage: Boolean = false): Int =
        1 + (if (legendPage) 1 else 0) + (if (doc.real.size >= 2) 1 else 0) +
            (if (doc.curves.isEmpty()) 1 else (doc.curves.size + CURVES_PER_PAGE - 1) / CURVES_PER_PAGE)

    /**
     * Which of the numbered markers [at] (their positions on the page) get a label: the ones with
     * the highest [band] first, then the lowest number, and none that would overlap one already
     * kept, so the numbers stay readable where curves bunch up. Returns the indices, ascending.
     */
    fun visibleMarkers(at: List<Sketch.Pt>, bands: List<Int>, radius: Float): List<Int> {
        val order = at.indices.sortedWith(compareByDescending<Int> { bands.getOrElse(it) { 0 } }.thenBy { it })
        val kept = ArrayList<Int>()
        val limit = (2 * radius + 1f).let { it * it }
        for (i in order) {
            val p = at[i]
            if (kept.none { val q = at[it]; (p.x - q.x) * (p.x - q.x) + (p.y - q.y) * (p.y - q.y) < limit }) kept += i
        }
        return kept.sorted()
    }

    /**
     * Wraps [s] on spaces into lines no wider than [maxWidth] as given by [measure]; a single word
     * wider than that is split by characters. Never truncates and never returns an empty list.
     */
    fun wrap(s: String, maxWidth: Float, measure: (String) -> Float): List<String> {
        val lines = mutableListOf<String>()
        var cur = ""
        fun push(word: String) {
            var w = word
            while (w.isNotEmpty() && measure(w) > maxWidth && w.length > 1) {
                var k = w.length - 1
                while (k > 1 && measure(w.substring(0, k)) > maxWidth) k--
                lines += w.substring(0, k)
                w = w.substring(k)
            }
            cur = w
        }
        for (word in s.split(' ').filter { it.isNotEmpty() }) {
            val tryLine = if (cur.isEmpty()) word else "$cur $word"
            if (measure(tryLine) <= maxWidth) cur = tryLine
            else {
                if (cur.isNotEmpty()) lines += cur
                push(word)
            }
        }
        if (cur.isNotEmpty() || lines.isEmpty()) lines += cur
        return lines
    }

    /** Top of the symmetric deceleration axis, whole m/s², at least 1: it holds every value of [values]. */
    fun decelAxis(values: List<Double?>): Int =
        max(1, ceil(values.filterNotNull().maxOfOrNull { abs(it) } ?: 0.0).toInt())

    /**
     * Radius of a numbered marker on the track, points: smaller when there are many, so the
     * numbers stay readable where curves are close together.
     */
    fun markerRadius(count: Int): Float = when {
        count <= 20 -> 8f
        count <= 60 -> 6.5f
        else -> 5.5f
    }

    /**
     * Bounds of a chart axis that hold [values] with round [step]s; at least [minSpan] wide.
     * With [symmetric] the axis is centred on zero (lean: right above, left below).
     */
    fun axis(values: List<Int>, step: Int, minSpan: Int, symmetric: Boolean): IntRange {
        if (values.isEmpty()) return if (symmetric) -minSpan / 2..minSpan / 2 else 0..minSpan
        if (symmetric) {
            val top = max(minSpan / 2, ceil(values.maxOf { abs(it) }.toDouble() / step).toInt() * step)
            return -top..top
        }
        val lo = max(0, floor(values.min().toDouble() / step).toInt() * step)
        val hi = ceil(values.max().toDouble() / step).toInt() * step
        return lo..max(hi, lo + minSpan)
    }

    /**
     * Shares of the riding time in each band, whole percent adding up to 100 (largest remainder):
     * a printed table that adds up to 99 or 101 looks wrong.
     */
    fun percents(seconds: List<Int>): List<Int> {
        val total = seconds.sum()
        if (total <= 0) return seconds.map { 0 }
        val exact = seconds.map { it * 100.0 / total }
        val out = exact.map { floor(it).toInt() }.toMutableList()
        var left = 100 - out.sum()
        exact.indices.sortedByDescending { exact[it] - floor(exact[it]) }.forEach { i -> if (left > 0) { out[i]++; left-- } }
        return out
    }

    /** "RidePlan 2026-12-01 Lake loop.pdf" without the characters file systems refuse. */
    fun fileName(title: String, isoDate: String): String {
        val clean = title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ").replace(Regex("""\s+"""), " ").trim().take(60)
        return listOf("RidePlan", isoDate, clean).filter { it.isNotEmpty() }.joinToString(" ") + ".pdf"
    }

    /**
     * What of [track] goes in the profile (#344): the curves and lean only when the rider keeps
     * the summary. A ride without lean figures (sensors off, phone not fixed) keeps its note.
     */
    fun stored(track: OutingTrack, keepSummary: Boolean): OutingTrack =
        if (keepSummary || track.lean?.status != LeanStatus.OK) track else track.copy(storedLean = null)

    /** Hours and minutes, or minutes alone under an hour. */
    fun duration(seconds: Int, w: ReportWords): String {
        val total = (seconds / 60.0).roundToInt()
        return if (total < 60) w.minutes("$total") else w.hours("${total / 60}", (total % 60).toString().padStart(2, '0'))
    }

    /**
     * The content of the report of [track]: [title] of the ride and [subtitle] (date, bike), in
     * [units], with a decimal comma when [comma]. [planned] is the planned road, if any.
     *
     * The PDF is a file that leaves the phone, so nothing inside a private zone of [zones] is
     * printed: track and planned points there are dropped, so are the curves that touch a zone
     * (their marker and coordinates), and the start or finish marker is hidden when it was cut.
     */
    fun build(
        track: OutingTrack,
        title: String,
        subtitle: String,
        planned: List<LatLon>,
        units: Units,
        comma: Boolean,
        w: ReportWords,
        zones: List<PrivateZone>,
    ): RideReportDoc {
        val s = track.summary
        val lean = track.lean?.takeIf { it.status == LeanStatus.OK }
        fun hidden(p: LatLon) = zones.any { it.contains(p) }
        val points = track.decoded()
        val visible = points.map { !hidden(it.point) }
        val allCurves = TrackLayout.numbered(lean?.curves.orEmpty())
        // A curve that starts, ends or passes in a zone would print where the zone is.
        val curves = allCurves.filterNot { c ->
            (c.hasPlace && hidden(LatLon(c.lat, c.lon))) ||
                TrackLayout.curveRange(points, c)?.any { !visible[it] } == true
        }
        fun speed(kmh: Double) = Measures.speedText(kmh, units)
        fun number(x: Double) = Measures.number(x, 1, comma)
        val speedUnit = if (units == Units.MILES) "mph" else "km/h"
        val summary = listOf(
            ReportFact(w.distance, Measures.distance(s.km, units, comma)),
            ReportFact(w.moving, duration(s.movingS, w)),
            ReportFact(w.total, duration(s.totalS, w)),
            ReportFact(w.average, speed(s.averageKmh)),
            ReportFact(w.top, speed(s.maxKmh)),
            ReportFact(w.curves, "${allCurves.size}"),
        )
        fun side(label: String, list: List<CurveStat>): ReportFact {
            val st = CurveSheet.side(list)
            return ReportFact(label, if (st.maxLean != null && st.meanLean != null) w.sideValue(st.maxLean, st.meanLean, st.count) else w.sideNone)
        }
        val sides = if (lean == null) emptyList() else listOf(side(w.left, lean.left), side(w.right, lean.right))
        val buckets = lean?.bucketsS.orEmpty()
        val shares = percents(buckets)
        val bars = buckets.indices.map { ReportBar(LeanScale.label(it), shares[it], it) }
        val reportCurves = curves.mapIndexed { i, c ->
            val n = i + 1
            val showBrake = c.brake >= CurveSheet.MIN_BRAKE
            // A moment that was not saved stays unsaid rather than printed as "0 s".
            val brake = if (showBrake) {
                when (val at = c.brakeAt) {
                    null -> w.decel(number(c.brake))
                    else -> w.brakeValue(number(c.brake), if (at < 0) w.brakeBefore(number(-at)) else w.brakeInside(number(at)))
                }
            } else w.brakeNone(number(CurveSheet.MIN_BRAKE))
            val kmh = TrackCodec.decodeSeries(c.kmhSeries)
            val leanSeries = TrackCodec.decodeSeries(c.leanSeries)
            val size = minOf(leanSeries.size, kmh.size)
            val marks = CurveSheet.marks(c, kmh, size)?.let { if (showBrake) it else it.copy(brake = null) }
            ReportCurve(
                number = n,
                title = listOf(w.curve(n), if (c.right) w.right else w.left, "${c.absLean}°").joinToString(" · "),
                subtitle = w.after(duration(c.t, w)),
                band = LeanScale.band(c.absLean),
                groups = listOf(
                    ReportGroup(w.estimated, listOf(
                        ReportFact(w.maxLean, "${c.absLean}°"),
                        ReportFact(w.meanLean, "${abs(c.meanLean)}°"),
                        ReportFact(w.corrections, "${c.corrections}"),
                        ReportFact(w.duration, w.seconds(number(c.durS))),
                    )),
                    ReportGroup(w.measured, listOf(
                        ReportFact(w.entry, speed(c.entryKmh.toDouble())),
                        ReportFact(w.slowest, speed(c.apexKmh.toDouble())),
                        ReportFact(w.exit, speed(c.exitKmh.toDouble())),
                    )),
                    ReportGroup(w.calculated, listOf(
                        ReportFact(w.brake, brake),
                        ReportFact(w.trail, if (c.trailBraking) w.yes else w.no),
                    )),
                ),
                lean = leanSeries.take(size),
                speed = kmh.take(size).map { Measures.speed(it.toDouble(), units) },
                decel = CurveSheet.deceleration(kmh.take(size)),
                marks = marks,
                coordinates = TrackLayout.curveRange(points, c)?.let { range -> range.map { points[it].point } }.orEmpty(),
            )
        }
        return RideReportDoc(
            title = title,
            subtitle = subtitle,
            summaryTitle = w.summary,
            summary = summary,
            sides = sides,
            distributionTitle = w.distribution,
            distribution = if (buckets.sum() > 0) bars else emptyList(),
            notes = if (lean == null) emptyList() else listOf(w.disclaimer, w.origins),
            legendTitle = w.legendTitle,
            legend = listOf(
                ReportLegend(w.legendLean, ChartLine.LEAN),
                ReportLegend(w.legendSpeed(speedUnit), ChartLine.SPEED),
                ReportLegend(w.legendDecel, ChartLine.DECEL),
                ReportLegend(w.legendTime),
                ReportLegend(w.legendEstimates),
                ReportLegend(w.legendMissing),
            ),
            trackTitle = w.track,
            planned = planned.filterNot(::hidden),
            real = points.filterIndexed { i, _ -> visible[i] }.map { it.point },
            leanAt = track.lean?.leanPoints(points)?.takeIf { it.size == points.size }?.filterIndexed { i, _ -> visible[i] },
            startHidden = visible.firstOrNull() == false,
            endHidden = visible.lastOrNull() == false,
            markers = curves.mapIndexedNotNull { i, c -> if (c.hasPlace) (i + 1) to LatLon(c.lat, c.lon) else null },
            legendStart = w.start,
            legendEnd = w.end,
            legendPlanned = w.planned,
            legendNoLean = w.noLean,
            curvesTitle = w.curvesTitle,
            curves = reportCurves,
            noCurves = if (reportCurves.isEmpty()) w.noCurves else null,
            chartLean = "${w.chartLean} (°)",
            chartSpeed = "${w.chartSpeed} ($speedUnit)",
            chartDecel = w.chartDecel,
            seconds = w.seconds,
            page = w.page,
            footer = w.footer,
            curveCoordinatesTitle = w.curveCoordinatesTitle,
            curveCoordinatesNone = w.curveCoordinatesNone,
        )
    }
}
