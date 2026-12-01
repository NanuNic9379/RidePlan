package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/** A label and its value, both ready to print. */
data class ReportFact(val label: String, val value: String)

/** Figures of one origin (#296 C1): its title says where they come from. */
data class ReportGroup(val title: String, val facts: List<ReportFact>)

/** One band of the lean distribution: its label, the share of the riding time and the band. */
data class ReportBar(val label: String, val percent: Int, val band: Int)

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
    val marks: ChartMarks?,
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
    val trackTitle: String,
    val planned: List<LatLon>,
    val real: List<LatLon>,
    /** Lean at each point of [real]; null when the ride has none. */
    val leanAt: List<Int?>?,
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
    /** "%1$s s" for the time axis of the charts. */
    val seconds: (String) -> String,
    /** "Page 2 of 7". */
    val page: (Int, Int) -> String,
    val footer: String,
)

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
    val chartNote: String,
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
    val page: (Int, Int) -> String,
    val footer: String,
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
    /** One curve: its title, the figures by origin and the chart. */
    const val CURVE_H = 170f

    /** Curves on one page of [height] points. */
    fun curvesPerPage(height: Float = PAGE_H.toFloat(), block: Float = CURVE_H): Int =
        max(1, floor((height - 2 * MARGIN - HEADER_H - FOOTER_H) / block).toInt())

    /** The curves of each page, by index: every page full except the last. */
    fun curvePages(count: Int, perPage: Int = curvesPerPage()): List<IntRange> =
        (0 until count step perPage.coerceAtLeast(1)).map { it until minOf(count, it + perPage) }

    /** Summary, track (when there is a road to draw) and the curve pages; at least one curve page says there are none. */
    fun pageCount(doc: RideReportDoc, perPage: Int = curvesPerPage()): Int =
        1 + (if (doc.real.size >= 2) 1 else 0) + max(1, curvePages(doc.curves.size, perPage).size)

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
        if (keepSummary || track.lean?.status != LeanStatus.OK) track else track.copy(lean = null)

    /** Hours and minutes, or minutes alone under an hour. */
    fun duration(seconds: Int, w: ReportWords): String {
        val total = (seconds / 60.0).roundToInt()
        return if (total < 60) w.minutes("$total") else w.hours("${total / 60}", (total % 60).toString().padStart(2, '0'))
    }

    /**
     * The content of the report of [track]: [title] of the ride and [subtitle] (date, bike), in
     * [units], with a decimal comma when [comma]. [planned] is the planned road, if any.
     */
    fun build(
        track: OutingTrack,
        title: String,
        subtitle: String,
        planned: List<LatLon>,
        units: Units,
        comma: Boolean,
        w: ReportWords,
    ): RideReportDoc {
        val s = track.summary
        val lean = track.lean?.takeIf { it.status == LeanStatus.OK }
        val curves = TrackLayout.numbered(lean?.curves.orEmpty())
        fun speed(kmh: Double) = Measures.speedText(kmh, units)
        fun number(x: Double) = Measures.number(x, 1, comma)
        val summary = listOf(
            ReportFact(w.distance, Measures.distance(s.km, units, comma)),
            ReportFact(w.moving, duration(s.movingS, w)),
            ReportFact(w.total, duration(s.totalS, w)),
            ReportFact(w.average, speed(s.averageKmh)),
            ReportFact(w.top, speed(s.maxKmh)),
            ReportFact(w.curves, "${curves.size}"),
        )
        fun side(label: String, list: List<CurveStat>): ReportFact {
            val st = CurveSheet.side(list)
            return ReportFact(label, if (st.maxLean != null && st.meanLean != null) w.sideValue(st.maxLean, st.meanLean, st.count) else w.sideNone)
        }
        val sides = if (lean == null) emptyList() else listOf(side(w.left, lean.left), side(w.right, lean.right))
        val buckets = lean?.bucketsS.orEmpty()
        val shares = percents(buckets)
        val bars = buckets.indices.map { ReportBar(LeanScale.label(it), shares[it], it) }
        val points = track.decoded()
        val reportCurves = curves.mapIndexed { i, c ->
            val n = i + 1
            val brake = if (c.brake >= CurveSheet.MIN_BRAKE) {
                val at = c.brakeAt ?: 0.0
                w.brakeValue(number(c.brake), if (at < 0) w.brakeBefore(number(-at)) else w.brakeInside(number(at)))
            } else w.brakeNone(number(CurveSheet.MIN_BRAKE))
            val kmh = TrackCodec.decodeSeries(c.kmhSeries)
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
                lean = TrackCodec.decodeSeries(c.leanSeries),
                speed = kmh.map { Measures.speed(it.toDouble(), units) },
                marks = CurveSheet.marks(c, kmh),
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
            notes = if (lean == null) emptyList() else listOf(w.disclaimer, w.origins, w.chartNote),
            trackTitle = w.track,
            planned = planned,
            real = points.map { it.point },
            leanAt = track.lean?.leanPoints()?.takeIf { it.size == points.size },
            markers = curves.mapIndexed { i, c -> (i + 1) to LatLon(c.lat, c.lon) },
            legendStart = w.start,
            legendEnd = w.end,
            legendPlanned = w.planned,
            legendNoLean = w.noLean,
            curvesTitle = w.curvesTitle,
            curves = reportCurves,
            noCurves = if (reportCurves.isEmpty()) w.noCurves else null,
            chartLean = w.chartLean,
            chartSpeed = "${w.chartSpeed} (${if (units == Units.MILES) "mph" else "km/h"})",
            seconds = w.seconds,
            page = w.page,
            footer = w.footer,
        )
    }
}
