package io.github.nanunic9379.rideplan.log

/**
 * Where the replay cursor is on the saved track (#296 E1): between point [index] and the next one,
 * [fraction] of the way (0 at [index]). [kmh] and [lean] are null where the recording has no value
 * there: a missing value is never shown as 0. [gap] is true between two saved points so far apart
 * in time that nothing between them is known (a long straight simplified away, a stop, no signal).
 */
data class ReplayFix(
    val index: Int,
    val fraction: Float,
    val t: Double,
    val kmh: Double?,
    val lean: Double?,
    val gap: Boolean,
)

/**
 * The replay of an outing, as plain arithmetic on the saved points: the resolution is that of the
 * saved track (at most [TrackRecorder.MAX_POINTS] points, simplified), not of every GPS fix.
 * Position moves in a straight line between two points, in proportion to time; speed and lean are
 * blended only between two points that both have a value and are at most [BLEND_S] apart.
 */
object TrackReplay {
    /** Longest step between two saved points where speed and lean are still blended. */
    const val BLEND_S = 10

    /** The replay speeds offered: real time, 4 and 16 times faster. */
    val speeds = listOf(1, 4, 16)

    /**
     * The cursor at [t] seconds from the start of the track (clamped to the first and last point).
     * [lean] is the lean of each point, as [LeanSummary.leanPoints]; null when there is none.
     */
    fun at(points: List<TrackPoint>, lean: List<Int?>?, t: Double): ReplayFix? {
        if (points.isEmpty()) return null
        val first = points.first()
        if (points.size == 1 || t <= first.t) return fixAt(points, lean, 0)
        if (t >= points.last().t) return fixAt(points, lean, points.lastIndex)
        // The last point at or before t: binary search, the times only grow.
        var lo = 0
        var hi = points.lastIndex
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (points[mid].t <= t) lo = mid else hi = mid
        }
        val a = points[lo]
        val b = points[hi]
        val dt = b.t - a.t
        if (dt <= 0) return fixAt(points, lean, hi)
        // Right on a saved point: its own figures, even at the edge of a gap.
        if (t == a.t.toDouble()) return fixAt(points, lean, lo)
        val f = ((t - a.t) / dt).coerceIn(0.0, 1.0)
        val gap = dt > BLEND_S
        return ReplayFix(
            index = lo,
            fraction = f.toFloat(),
            t = t,
            kmh = if (gap) null else blend(a.kmh, b.kmh, f),
            lean = if (gap) null else blend(lean?.getOrNull(lo), lean?.getOrNull(hi), f),
            gap = gap,
        )
    }

    /** Time of the first and of the last point (the times the cursor can take); null with no points. */
    fun span(points: List<TrackPoint>): IntRange? =
        if (points.isEmpty()) null else points.first().t..maxOf(points.first().t, points.last().t)

    /**
     * The cursor time after [frameS] seconds of real time at [speed]×, from [t]; it stops at [end],
     * the time of the last point.
     */
    fun advance(t: Double, frameS: Double, speed: Int, end: Int): Double =
        minOf(t + frameS.coerceAtLeast(0.0) * speed, end.toDouble())

    private fun fixAt(points: List<TrackPoint>, lean: List<Int?>?, i: Int): ReplayFix {
        val p = points[i]
        return ReplayFix(i, 0f, p.t.toDouble(), p.kmh?.toDouble(), lean?.getOrNull(i)?.toDouble(), gap = false)
    }

    private fun blend(a: Int?, b: Int?, f: Double): Double? =
        if (a == null || b == null) null else a + (b - a) * f
}
