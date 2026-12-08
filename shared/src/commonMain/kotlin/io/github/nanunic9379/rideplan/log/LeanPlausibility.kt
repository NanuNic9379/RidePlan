package io.github.nanunic9379.rideplan.log

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * What lean speed and turn rate allow (#455).
 *
 * A bike going round at speed v and turn rate ω leans by atan(v·ω/g): [CurveStat.physicsLean].
 * A real bike differs from that ideal by a few degrees: a wide tyre makes it lean a little further,
 * a rider hanging off lets it lean less, one sitting upright pushes it further down. [MARGIN_DEG]
 * plus [MARGIN_SHARE] of the value covers that (at 40° up to 51°, at 10° up to 16°). The phone's
 * lean is trusted within that margin; past it, it is drift of the sensors (a V7 Stone "at 55°" in
 * curves the GPS says were taken at 2–17°), and the lean shown stops at the edge of the margin.
 *
 * The same check runs on new analyses ([LeanAnalysis]) and, at read time, on outings saved before
 * it existed ([LeanSummary.curves], [LeanSummary.bucketsS], [LeanSummary.leanPoints]): their stored
 * data stays as it was, only what is shown is corrected. On a curve it already passed it changes
 * nothing.
 */
object LeanPlausibility {
    const val MARGIN_DEG = 5.0
    const val MARGIN_SHARE = 0.15

    /** The largest lean, degrees, to either side, that a physics lean of [physicsDeg] allows. */
    fun maxLean(physicsDeg: Int): Int = floor(abs(physicsDeg) * (1 + MARGIN_SHARE) + MARGIN_DEG).toInt()

    /** The top of the band around a physics lean [p] (degrees, positive to the right). */
    fun highest(p: Double): Double = p + MARGIN_SHARE * abs(p) + MARGIN_DEG

    /** The bottom of the band around a physics lean [p]. */
    fun lowest(p: Double): Double = p - MARGIN_SHARE * abs(p) - MARGIN_DEG

    /**
     * [c] as it can be shown, or null when it cannot be a curve:
     * - on the other side of the turn (or with no turn at all): the sensors drifted past zero;
     * - with a max lean over [maxLean] of its physics lean: capped there, its mean scaled down by
     *   the same ratio and its chart capped too; null when what is left is under
     *   [LeanAnalysis.MIN_CURVE_MAX], the least lean of a curve.
     */
    fun check(c: CurveStat): CurveStat? {
        val p = c.physicsLean
        if (p == 0 || (p > 0) != c.right) return null
        val cap = maxLean(p)
        val max = abs(c.maxLean)
        if (max <= cap) return c
        if (cap < LeanAnalysis.MIN_CURVE_MAX) return null
        val sign = if (c.right) 1 else -1
        val ratio = cap.toDouble() / max
        val chart = TrackCodec.decodeSeries(c.leanSeries).map { it.coerceIn(-cap, cap) }
        return c.copy(
            maxLean = sign * cap,
            meanLean = (c.meanLean * ratio).roundToInt(),
            leanSeries = TrackCodec.encodeInts(chart),
        )
    }

    /**
     * The seconds in each band of [LeanScale] with none above the band of [maxLean]: the time a
     * saved outing spent "past 40°" while no curve could have been past 20° goes to that band.
     */
    fun buckets(stored: List<Int>, maxLean: Int): List<Int> {
        if (stored.isEmpty()) return stored
        val top = min(LeanScale.band(maxLean), stored.lastIndex)
        val out = stored.toMutableList()
        for (b in top + 1..out.lastIndex) {
            out[top] += out[b]
            out[b] = 0
        }
        return out
    }

    /**
     * The lean of each of the track's [points] ([values], one per point), capped. Within a curve
     * (and the 2 s around it, as in its chart): at what that curve's physics lean allows. Elsewhere
     * at riding speed: at [LeanAnalysis.MIN_CURVE_MAX], since a longer lean past it would have been
     * a curve. Elsewhere below it (a U-turn, a car park): at [rideMax], the largest lean of the
     * outing's curves.
     */
    fun points(values: List<Int?>, points: List<TrackPoint>, stored: List<CurveStat>, rideMax: Int): List<Int?> {
        if (points.size != values.size) return values
        val straight = LeanAnalysis.MIN_CURVE_MAX.toInt()
        val margin = LeanAnalysis.CHART_MARGIN_S.toDouble()
        // A curve that is not shown any more caps its points like the road outside curves.
        val spans = stored.map { c -> Triple(c.t - margin, c.t + c.durS + margin, check(c)?.absLean ?: straight) }
        return values.mapIndexed { i, v ->
            if (v == null) return@mapIndexed null
            val p = points[i]
            val slow = p.kmh?.let { it < LeanAnalysis.CURVE_SPEED * 3.6 } ?: true
            var inCurve = false
            var cap = 0
            for ((from, to, c) in spans) if (p.t >= from && p.t <= to) { inCurve = true; cap = max(cap, c) }
            if (!inCurve) cap = if (slow) max(rideMax, straight) else straight
            v.coerceIn(-cap, cap)
        }
    }
}
