package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.log.CurveStat
import io.github.nanunic9379.rideplan.log.LeanStatus
import io.github.nanunic9379.rideplan.log.OutingFacts
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.QualityLevel
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * A figure of riding technique followed over outings (#296). Each one says how the riding was
 * done, never how fast or how far over: more lean and more speed are not "better" here.
 * [higherIsBetter] gives the direction that counts as improving; [tolerance] is the change over
 * the whole series too small to matter, in the metric's own unit.
 */
enum class TechniqueMetric(val higherIsBetter: Boolean, val tolerance: Double) {
    /** Median lean corrections per curve ([CurveStat.corrections]): lower is smoother. */
    SMOOTHNESS(false, 0.3),

    /**
     * On curves ridden on other outings too: the median distance, in degrees, between the greatest
     * lean of each curve and the usual one on that curve (the median of all its passages). Lower
     * is more consistent.
     */
    CONSISTENCY(false, 1.5),

    /**
     * The slowest speed in the curve as a share of the entry speed, median over the curves:
     * higher means the speed was set before the curve rather than scrubbed off inside it.
     */
    SPEED_SET_BEFORE(true, 0.03),

    /** Share of curves with no slowing down while leaned over ([CurveStat.trailBraking]): higher means braking was done before leaning in. */
    BRAKING_BEFORE_LEAN(true, 0.10),
}

enum class TrendVerdict { IMPROVING, STABLE, WORSENING, UNCLEAR }

/**
 * A Theil–Sen line through a series taken at x = 0, 1, 2…, with the Mann–Kendall test. [slope] is
 * per step (per outing), [slopeLow]..[slopeHigh] its 90% confidence interval (Sen's method), [p]
 * the two-sided p-value that there is no monotonic trend at all.
 */
data class TrendFit(
    val slope: Double,
    val intercept: Double,
    val slopeLow: Double,
    val slopeHigh: Double,
    val s: Int,
    val p: Double,
) {
    fun at(x: Int): Double = intercept + slope * x
}

/** Robust trend statistics, pure maths. */
object TrendStats {
    /** Two-sided 90% normal quantile. */
    const val Z90 = 1.6448536

    /** The middle value (mean of the two middle ones for an even count); null when empty. */
    fun median(values: List<Double>): Double? = RideStats.median(values)

    /** The line through [y] (at x = 0, 1, 2…) or null with fewer than 3 values. */
    fun fit(y: List<Double>): TrendFit? {
        val n = y.size
        if (n < 3) return null
        val slopes = ArrayList<Double>(n * (n - 1) / 2)
        var s = 0
        for (i in 0 until n) for (j in i + 1 until n) {
            slopes += (y[j] - y[i]) / (j - i)
            s += sign(y[j] - y[i])
        }
        slopes.sort()
        val slope = median(slopes)!!
        val intercept = median(y.mapIndexed { i, v -> v - slope * i })!!
        val v = mannKendallVariance(y)
        val z = when {
            v <= 0.0 -> 0.0
            s > 0 -> (s - 1) / sqrt(v)
            s < 0 -> (s + 1) / sqrt(v)
            else -> 0.0
        }
        val p = (2 * (1 - normalCdf(abs(z)))).coerceIn(0.0, 1.0)
        // Sen (1968): the slopes ranked M1 and M2 + 1 bound the interval.
        val c = Z90 * sqrt(v)
        val m = slopes.size
        val lowRank = ((m - c) / 2).roundHalfUp()
        val highRank = ((m + c) / 2).roundHalfUp() + 1
        return TrendFit(
            slope = slope,
            intercept = intercept,
            slopeLow = slopes[(lowRank - 1).coerceIn(0, m - 1)],
            slopeHigh = slopes[(highRank - 1).coerceIn(0, m - 1)],
            s = s,
            p = p,
        )
    }

    /** The variance of the Mann–Kendall S, corrected for tied values. */
    fun mannKendallVariance(y: List<Double>): Double {
        val n = y.size.toDouble()
        val ties = y.groupingBy { it }.eachCount().values.filter { it > 1 }
            .sumOf { t -> t.toDouble() * (t - 1) * (2 * t + 5) }
        return (n * (n - 1) * (2 * n + 5) - ties) / 18
    }

    /** Standard normal cumulative distribution (Abramowitz–Stegun 7.1.26, error under 1e-7). */
    fun normalCdf(z: Double): Double {
        val x = abs(z) / sqrt(2.0)
        val t = 1 / (1 + 0.3275911 * x)
        val erf = 1 - t * (0.254829592 + t * (-0.284496736 + t * (1.421413741 + t * (-1.453152027 + t * 1.061405429)))) * exp(-x * x)
        return if (z >= 0) 0.5 * (1 + erf) else 0.5 * (1 - erf)
    }

    /**
     * What the line says for a metric over [n] values. Improving or worsening only when the
     * Mann–Kendall p is under [TechniqueTrend.P_MAX] and the change is not within [tolerance];
     * stable when the whole confidence interval of the change over the series is within
     * [tolerance]; otherwise no clear trend.
     */
    fun verdict(fit: TrendFit, n: Int, tolerance: Double, higherIsBetter: Boolean): TrendVerdict {
        val span = (n - 1).coerceAtLeast(1)
        val small = abs(fit.slopeLow * span) <= tolerance && abs(fit.slopeHigh * span) <= tolerance
        return when {
            small -> TrendVerdict.STABLE
            fit.p < TechniqueTrend.P_MAX && fit.slope != 0.0 ->
                if ((fit.slope > 0) == higherIsBetter) TrendVerdict.IMPROVING else TrendVerdict.WORSENING
            else -> TrendVerdict.UNCLEAR
        }
    }

    private fun sign(d: Double) = if (d > 0) 1 else if (d < 0) -1 else 0
    private fun Double.roundHalfUp(): Int = floor(this + 0.5).toInt()
}

/** A value of a metric on one outing; [rideId] and [day] say which one, so a chart can open it. */
data class TrendPoint(val day: Long, val value: Double, val rideId: String? = null)

/** One metric over the outings: its values oldest first, the line and what it says. */
data class MetricTrend(val metric: TechniqueMetric, val points: List<TrendPoint>, val fit: TrendFit?, val verdict: TrendVerdict?) {
    /** Outings with this figure still needed before a trend is shown. */
    val missing: Int get() = (TechniqueTrend.MIN_OUTINGS - points.size).coerceAtLeast(0)
}

/**
 * The technique trend (#296): which outings it uses and, once there are enough, each metric.
 * [bike] and [surface] are the group of outings compared (like with like); [leftOut] counts the
 * outings good enough for the trend that were on another bike or road surface.
 */
data class TechniqueTrendResult(
    val qualifying: Int,
    val bike: String?,
    val surface: RoadSurface?,
    val leftOut: Int,
    val metrics: List<MetricTrend>,
) {
    /** Outings still needed before anything is shown. */
    val needed: Int get() = (TechniqueTrend.MIN_OUTINGS - qualifying).coerceAtLeast(0)
}

/**
 * How riding technique changes over the outings (#296), honestly: only outings with lean data
 * and a recording good enough to trust, only like with like (one bike, one road surface), robust
 * per-outing medians, a Theil–Sen line and a verdict only when it stands out from the noise.
 * It is an estimate from phone sensors, not a judgement of safety.
 */
object TechniqueTrend {
    /** Outings needed before any trend is shown. */
    const val MIN_OUTINGS = 5
    /** Curves an outing needs to count: a handful of curves says little about the riding. */
    const val MIN_CURVES = 5
    /** Curves needed for one outing's median of a metric. */
    const val MIN_METRIC_CURVES = 3
    /** Passages of the same curve on other outings needed before it counts for consistency. */
    const val MIN_OTHER_PASSAGES = 2
    /** Entry speed under which a curve says nothing about setting the speed (a junction, a hairpin crawl). */
    const val MIN_ENTRY_KMH = 20
    /** Mann–Kendall p under which a trend counts as beyond the noise. */
    const val P_MAX = 0.1

    /** Lean data, enough curves, and GPS and sensors both recorded at least fairly. */
    fun qualifies(track: OutingTrack?): Boolean {
        val t = track ?: return false
        val lean = t.lean ?: return false
        if (lean.status != LeanStatus.OK || lean.curves.size < MIN_CURVES) return false
        val q = t.quality ?: return false
        val sensors = q.sensorLevel(lean.status) ?: return false
        val gps = q.gpsLevel(t.summary.totalS) ?: return false
        return sensors != QualityLevel.LIMITED && gps != QualityLevel.LIMITED
    }

    /**
     * The trend over [outings] that pass [filter]. Without a bike or surface in the filter the
     * group (bike, surface) with the most qualifying outings is used, so wet outings are never
     * mixed with dry ones nor one bike with another.
     */
    fun of(outings: List<Outing>, filter: HistoryFilter): TechniqueTrendResult {
        val good = outings.filter { filter.matches(it) && qualifies(it.track) }
        val groups = good.groupBy { it.bike?.trim()?.lowercase()?.takeIf(String::isNotEmpty) to it.surface }
        val chosen = groups.values.maxWithOrNull(compareBy<List<Outing>> { it.size }.thenBy { g -> g.maxOf { it.day } })
            ?.sortedBy { it.day }
            ?: return TechniqueTrendResult(0, filter.bike, filter.surface.surface, 0, emptyList())
        val newest = chosen.last()
        val result = TechniqueTrendResult(
            qualifying = chosen.size,
            bike = newest.bike?.trim()?.takeIf(String::isNotEmpty),
            surface = newest.surface,
            leftOut = good.size - chosen.size,
            metrics = emptyList(),
        )
        if (chosen.size < MIN_OUTINGS) return result
        val tracks = chosen.map { it.track!! }
        val consistency = consistency(tracks)
        val metrics = TechniqueMetric.entries.map { m ->
            val points = tracks.mapIndexedNotNull { i, t ->
                val v = if (m == TechniqueMetric.CONSISTENCY) consistency[i] else value(m, t.lean!!.curves)
                v?.let { TrendPoint(chosen[i].day, it, chosen[i].ride.id) }
            }
            metric(m, points)
        }
        return result.copy(metrics = metrics)
    }

    /** The line and verdict of [points], or neither when there are too few. */
    fun metric(m: TechniqueMetric, points: List<TrendPoint>): MetricTrend {
        if (points.size < MIN_OUTINGS) return MetricTrend(m, points, null, null)
        val fit = TrendStats.fit(points.map { it.value })!!
        return MetricTrend(m, points, fit, TrendStats.verdict(fit, points.size, m.tolerance, m.higherIsBetter))
    }

    /** One outing's value of a metric that needs no other outing; null when its curves cannot tell. */
    fun value(m: TechniqueMetric, curves: List<CurveStat>): Double? = when (m) {
        TechniqueMetric.SMOOTHNESS ->
            curves.takeIf { it.size >= MIN_METRIC_CURVES }?.let { c -> TrendStats.median(c.map { it.corrections.toDouble() }) }
        TechniqueMetric.SPEED_SET_BEFORE ->
            curves.filter { it.entryKmh >= MIN_ENTRY_KMH }.takeIf { it.size >= MIN_METRIC_CURVES }
                ?.let { c -> TrendStats.median(c.map { (it.apexKmh.toDouble() / it.entryKmh).coerceIn(0.0, 1.0) }) }
        TechniqueMetric.BRAKING_BEFORE_LEAN ->
            curves.takeIf { it.size >= MIN_METRIC_CURVES }?.let { c -> c.count { !it.trailBraking }.toDouble() / c.size }
        TechniqueMetric.CONSISTENCY -> null
    }

    /**
     * For each of [tracks], the median distance in degrees between the greatest lean of its curves
     * and the usual lean of the same curve ([OutingFacts.sameCurve]) over all the passages in
     * [tracks]; only curves passed on at least [MIN_OTHER_PASSAGES] other outings count, and an
     * outing needs [MIN_METRIC_CURVES] of them, otherwise null.
     */
    fun consistency(tracks: List<OutingTrack>): List<Double?> {
        // A cheap box around each outing's curves so far-away outings are skipped.
        val boxes = tracks.map { t ->
            val c = t.lean?.curves.orEmpty().filter { it.hasPlace }
            if (c.isEmpty()) null else doubleArrayOf(c.minOf { it.lat }, c.maxOf { it.lat }, c.minOf { it.lon }, c.maxOf { it.lon })
        }
        val margin = 0.001
        return tracks.mapIndexed { i, t ->
            val deviations = t.lean?.curves.orEmpty().filter { it.hasPlace }.mapNotNull { curve ->
                val others = tracks.filterIndexed { j, _ ->
                    j != i && boxes[j]?.let { b ->
                        curve.lat in b[0] - margin..b[1] + margin && curve.lon in b[2] - margin..b[3] + margin
                    } == true
                }
                val passages = OutingFacts.sameCurve(curve, others)
                if (passages.size < MIN_OTHER_PASSAGES) return@mapNotNull null
                val usual = TrendStats.median(passages.map { it.second.absLean.toDouble() } + curve.absLean.toDouble())!!
                abs(curve.absLean - usual)
            }
            deviations.takeIf { it.size >= MIN_METRIC_CURVES }?.let { TrendStats.median(it) }
        }
    }
}
