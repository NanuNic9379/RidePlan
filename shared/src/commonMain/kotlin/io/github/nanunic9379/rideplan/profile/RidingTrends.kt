package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.log.CurveStat
import io.github.nanunic9379.rideplan.log.LeanStatus
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.QualityLevel
import kotlin.math.ceil
import kotlin.math.roundToInt

/** How the riding trends (#296) group the outings: by calendar week (Monday first) or by month. */
enum class TrendSpan { WEEK, MONTH }

/**
 * One side (left or right) in a week or month: how many curves, the high lean and the typical
 * one in degrees. [high] and [typical] are null with fewer than [RidingTrends.MIN_SIDE_CURVES]
 * curves on that side: two curves say nothing about a side.
 */
data class SideTrend(val curves: Int, val high: Int?, val typical: Int?)

/**
 * The figures of one week or month of outings (#296). [start] is its first day (00:00 UTC, the
 * same calendar as the rest of the log). A figure the curves cannot tell is null, never 0.
 */
data class TrendBucket(
    val start: Long,
    val outings: Int,
    val curves: Int,
    val left: SideTrend,
    val right: SideTrend,
    /** Share (0–1) of the curves with slowing down while leaned over ([CurveStat.trailBraking]). */
    val leanedSlowing: Double?,
    /** Median of the lean changes inside a curve ([CurveStat.corrections]): lower is smoother. */
    val corrections: Double?,
)

/**
 * The riding trends over weeks or months. [buckets] are oldest first and hold only the periods
 * with analysed curves, at most [RidingTrends.MAX_BUCKETS]. [leftOut] counts the outings with
 * lean data whose recording was too poor to trust; [setAside] the curves with an implausible
 * lean (a knock on the phone, not riding) that no figure uses.
 */
data class RidingTrendsResult(
    val span: TrendSpan,
    val buckets: List<TrendBucket>,
    val outings: Int,
    val leftOut: Int,
    val setAside: Int,
) {
    /** At least two periods: something to compare. */
    val enough: Boolean get() = buckets.size >= RidingTrends.MIN_BUCKETS
}

/**
 * Riding trends across many outings (#296): curves analysed, high and typical lean on each
 * side, slowing down while leaned and lean changes, per week or month. Plain robust figures,
 * no score, no verdict: things to look back on, computed on the phone from the outings' lean
 * summaries and never shared. They are phone-sensor estimates, not measurements.
 */
object RidingTrends {
    /** Periods shown at most: about three months of weeks, a year of months. */
    const val MAX_BUCKETS = 12
    /** Periods needed before a chart means anything. */
    const val MIN_BUCKETS = 2
    /** Curves a side needs in a period for its high and typical lean. */
    const val MIN_SIDE_CURVES = 3
    /** Curves a period needs for its shares and medians. */
    const val MIN_CURVES = 5
    /**
     * A greatest lean over this, in degrees, is not a road lean a phone can tell apart from a knock
     * or a phone moving in its holder: such a curve is set aside.
     */
    const val MAX_PLAUSIBLE_LEAN = 60
    /**
     * The "high" lean of a side is this percentile (nearest rank) rather than the single greatest
     * curve, so one odd value does not draw the line. With fewer than 20 curves it is the greatest.
     */
    const val HIGH_PERCENTILE = 0.95

    private const val DAY_MS = 86_400_000L

    /** Lean data that says something, and a recording not judged too poor where it was judged. */
    fun usable(track: OutingTrack?): Boolean {
        val t = track ?: return false
        val lean = t.lean ?: return false
        if (lean.status != LeanStatus.OK || lean.curves.isEmpty()) return false
        val q = t.quality ?: return true
        return q.sensorLevel(lean.status) != QualityLevel.LIMITED && q.gpsLevel(t.summary.totalS) != QualityLevel.LIMITED
    }

    /** Whether the outing has lean data at all, good or not (to count what was left out). */
    private fun hasLean(track: OutingTrack?): Boolean = track?.lean?.let { it.status == LeanStatus.OK && it.curves.isNotEmpty() } == true

    /** The trends of the [outings] that pass [filter], grouped by [span]. */
    fun of(outings: List<Outing>, filter: HistoryFilter, span: TrendSpan): RidingTrendsResult {
        val matching = outings.filter(filter::matches)
        val good = matching.filter { usable(it.track) }
        val leftOut = matching.count { hasLean(it.track) } - good.size
        // Each period with how many of its curves were set aside, counted only for the periods shown.
        val periods = good.groupBy { periodStart(it.day, span) }
            .toList()
            .sortedBy { it.first }
            .map { (start, list) ->
                val all = list.flatMap { it.track!!.lean!!.curves }
                val curves = all.filter(::plausible)
                bucket(start, list.size, curves) to all.size - curves.size
            }
            .filter { it.first.curves > 0 }
            .takeLast(MAX_BUCKETS)
        val buckets = periods.map { it.first }
        return RidingTrendsResult(span, buckets, buckets.sumOf { it.outings }, leftOut, periods.sumOf { it.second })
    }

    /** The figures of one period from its [curves] (plausible ones only). */
    fun bucket(start: Long, outings: Int, curves: List<CurveStat>): TrendBucket {
        val enough = curves.size >= MIN_CURVES
        return TrendBucket(
            start = start,
            outings = outings,
            curves = curves.size,
            left = side(curves.filter { !it.right }),
            right = side(curves.filter { it.right }),
            leanedSlowing = if (enough) curves.count { it.trailBraking }.toDouble() / curves.size else null,
            corrections = if (enough) RideStats.median(curves.map { it.corrections.toDouble() }) else null,
        )
    }

    /** One side's count, high and typical lean. */
    fun side(curves: List<CurveStat>): SideTrend {
        if (curves.size < MIN_SIDE_CURVES) return SideTrend(curves.size, null, null)
        val leans = curves.map { it.absLean }
        return SideTrend(curves.size, high(leans), RideStats.median(leans.map(Int::toDouble))!!.roundToInt())
    }

    /** The [HIGH_PERCENTILE] of [leans] by nearest rank; null when empty. */
    fun high(leans: List<Int>): Int? {
        if (leans.isEmpty()) return null
        val sorted = leans.sorted()
        val rank = ceil(HIGH_PERCENTILE * sorted.size).toInt().coerceIn(1, sorted.size)
        return sorted[rank - 1]
    }

    /** A curve whose lean a phone can plausibly have measured. */
    fun plausible(c: CurveStat): Boolean = c.absLean <= MAX_PLAUSIBLE_LEAN

    /** The first day (00:00 UTC) of the week (from Monday) or month that [day] falls in. */
    fun periodStart(day: Long, span: TrendSpan): Long {
        val local = localDay(day)
        val days = local.floorDiv(DAY_MS)
        return when (span) {
            // Day 0 (1 January 1970) was a Thursday: three days after a Monday.
            TrendSpan.WEEK -> (days - (days + 3).mod(7L)) * DAY_MS
            TrendSpan.MONTH -> (days - (civilDate(local).first - 1)) * DAY_MS
        }
    }
}
