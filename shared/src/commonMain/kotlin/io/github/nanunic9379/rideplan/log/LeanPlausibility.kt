package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tan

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
 *
 * The physics lean those outings stored is no help: it was the largest single sample of the raw
 * gyroscope rate, and a burst of engine vibration inflated it as much as the lean (a 52° curve
 * whose stored physics lean allowed it, where the GPS turned 29° in 9 s). At read time it is
 * worked out again from the GPS course of the saved track ([trackLean]) whenever the track can
 * tell.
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
     *
     * With the outing's saved [track], the physics lean is the one of its GPS course ([trackLean]),
     * and the curve shown carries it (and the sideways acceleration that goes with it), not the
     * stored one; without a track, or where the track cannot tell, it is the stored one.
     */
    fun check(c: CurveStat, track: List<TrackPoint>? = null): CurveStat? {
        val fromTrack = track?.let { trackLean(c, it) }
        val curve = if (fromTrack == null || fromTrack == c.physicsLean) c else c.copy(
            physicsLean = fromTrack,
            lateral = c.lateral?.let { (LeanAnalysis.G * tan(abs(fromTrack) * PI / 180) * 10).roundToInt() / 10.0 },
        )
        val p = curve.physicsLean
        if (p == 0 || (p > 0) != curve.right) return null
        val cap = maxLean(p)
        val max = abs(curve.maxLean)
        if (max <= cap) return curve
        if (cap < LeanAnalysis.MIN_CURVE_MAX) return null
        val sign = if (curve.right) 1 else -1
        val ratio = cap.toDouble() / max
        val chart = TrackCodec.decodeSeries(curve.leanSeries).map { it.coerceIn(-cap, cap) }
        return curve.copy(
            maxLean = sign * cap,
            meanLean = (curve.meanLean * ratio).roundToInt(),
            leanSeries = TrackCodec.encodeInts(chart),
        )
    }

    /**
     * The physics lean through the tightest part of a curve, from its per-sample [values] (degrees,
     * positive to the right): the 90th percentile on the curve's side ([right]), not the largest
     * sample, so a few samples thrown off by vibration or a bad fix do not set it. Negative for a
     * right curve (positive for a left one) when even that part turned the other way.
     */
    fun tightest(values: List<Double>, right: Boolean): Double {
        if (values.isEmpty()) return 0.0
        val side = if (right) 1.0 else -1.0
        val sorted = values.map { it * side }.sorted()
        return side * sorted[(ceil(TIGHTEST_SHARE * sorted.size).toInt() - 1).coerceIn(0, sorted.lastIndex)]
    }

    /**
     * The physics lean of [c], degrees, positive to the right, from the GPS course of the outing's
     * saved [track] (#455); null when the track cannot tell (it does not cover the curve, has fewer
     * than two pieces of road around it, or the curve had a wait between fixes longer than
     * [MAX_GPS_GAP_S]).
     *
     * The heading of each piece of the track is put at its middle and joined by straight lines;
     * the turn rate ω at a moment is how much that heading changes over [COURSE_WINDOW_S] around
     * it, and v the speed there. atan(v·ω/g) every [COURSE_STEP_S] through the curve gives its
     * values, and [tightest] picks one. A curve the GPS saw turning the other way comes out on the
     * other side; a stretch the simplified track keeps straight comes out near 0.
     */
    fun trackLean(c: CurveStat, track: List<TrackPoint>): Int? {
        if ((c.gpsGapS ?: 0.0) > MAX_GPS_GAP_S || track.size < 3) return null
        val start = c.t.toDouble()
        val end = c.t + c.durS
        if (track.first().t > start || track.last().t < end) return null
        val half = COURSE_WINDOW_S / 2
        // From the point before the last one ahead of the windows to the one after the first past them.
        val lo = (track.indexOfLast { it.t <= start - half }.coerceAtLeast(0) - 1).coerceAtLeast(0)
        val hi = (track.indexOfFirst { it.t >= end + half }.let { if (it < 0) track.lastIndex else it } + 1).coerceAtMost(track.lastIndex)
        val times = ArrayList<Double>()
        val headings = ArrayList<Double>()
        val speeds = ArrayList<Double>()
        for (i in lo + 1..hi) {
            val a = track[i - 1]
            val b = track[i]
            val metres = distanceKm(a.point, b.point) * 1000
            if (metres < MIN_PIECE_M || b.t < a.t) continue
            var h = atan2((b.lon - a.lon) * cos(a.lat * PI / 180), b.lat - a.lat)
            // Unwrapped: the heading goes on past 180° in a hairpin or a roundabout.
            headings.lastOrNull()?.let { last ->
                while (h - last > PI) h -= 2 * PI
                while (h - last < -PI) h += 2 * PI
            }
            times += (a.t + b.t) / 2.0
            headings += h
            speeds += if (a.kmh != null && b.kmh != null) (a.kmh + b.kmh) / 7.2 else if (b.t > a.t) metres / (b.t - a.t) else 0.0
        }
        if (headings.size < 2) return null
        val values = ArrayList<Double>()
        var t = start
        while (t <= end + 1e-9) {
            val w = (interpolate(times, headings, t + half) - interpolate(times, headings, t - half)) / COURSE_WINDOW_S
            val v = interpolate(times, speeds, t)
            values += atan(v * w / LeanAnalysis.G) * 180 / PI
            t += COURSE_STEP_S
        }
        return tightest(values, c.right).roundToInt()
    }

    /** [values] at [time], straight between the [times] they belong to, flat past the ends. */
    private fun interpolate(times: List<Double>, values: List<Double>, time: Double): Double {
        if (time <= times.first()) return values.first()
        if (time >= times.last()) return values.last()
        var k = 0
        while (times[k + 1] < time) k++
        val span = times[k + 1] - times[k]
        if (span <= 0) return values[k + 1]
        return values[k] + (values[k + 1] - values[k]) * (time - times[k]) / span
    }

    /** The share of a curve's physics lean values at or below the one [tightest] picks. */
    private const val TIGHTEST_SHARE = 0.9
    /** The turn rate from the GPS course is taken over this long, seconds ([trackLean]). */
    private const val COURSE_WINDOW_S = 3.0
    private const val COURSE_STEP_S = 0.5
    /** Pieces of the track shorter than this, metres, have no heading worth the name. */
    private const val MIN_PIECE_M = 1.0
    /** With a longer wait between fixes in a curve, the track does not tell its course, seconds. */
    private const val MAX_GPS_GAP_S = 3.0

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
     * (and the 2 s around it, as in its chart): at what that curve's physics lean allows, from the
     * GPS course of [points] where they tell it ([check]). Elsewhere
     * at riding speed: at [LeanAnalysis.MIN_CURVE_MAX], since a longer lean past it would have been
     * a curve. Elsewhere below it (a U-turn, a car park): at [rideMax], the largest lean of the
     * outing's curves.
     */
    fun points(values: List<Int?>, points: List<TrackPoint>, stored: List<CurveStat>, rideMax: Int): List<Int?> {
        if (points.size != values.size) return values
        val straight = LeanAnalysis.MIN_CURVE_MAX.toInt()
        val margin = LeanAnalysis.CHART_MARGIN_S.toDouble()
        // A curve that is not shown any more caps its points like the road outside curves.
        val spans = stored.map { c -> Triple(c.t - margin, c.t + c.durS + margin, check(c, points)?.absLean ?: straight) }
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
