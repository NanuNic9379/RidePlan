package io.github.nanunic9379.rideplan.log

/**
 * Corners in town (#508). The navigation route knows the speed limit of the road ([CurveStat.limitKmh]);
 * a limit of [URBAN_MAX_KMH] or less is taken as built-up. Curves ridden without a route have no
 * limit and are never marked: nothing is guessed from the rider's own speed.
 */
object UrbanCorners {
    const val URBAN_MAX_KMH = 50

    /** A limit in force at [timeMs] (wall clock); [kmh] null where the limit is unknown. */
    data class Limit(val timeMs: Long, val kmh: Int?)

    fun isUrban(limitKmh: Int?): Boolean = limitKmh != null && limitKmh <= URBAN_MAX_KMH

    /** The limit in force at [timeMs]: the last one noted at or before it; [limits] in time order. */
    fun limitAt(limits: List<Limit>, timeMs: Long): Int? = limits.lastOrNull { it.timeMs <= timeMs }?.kmh

    /**
     * [curves] with the limit in force in the middle of each one. [startMs]: wall clock of the
     * first position, from which a curve's [CurveStat.t] counts.
     */
    fun tag(curves: List<CurveStat>, limits: List<Limit>, startMs: Long): List<CurveStat> {
        if (limits.isEmpty()) return curves
        return curves.map { c -> c.copy(limitKmh = limitAt(limits, startMs + ((c.t + c.durS / 2) * 1000).toLong())) }
    }

    /** The curves to count: all of them, or without those in town. */
    fun counted(curves: List<CurveStat>, countTown: Boolean): List<CurveStat> =
        if (countTown) curves else curves.filterNot { it.urban }

    /** The result with its curves tagged, or as it is when there is nothing to tag. */
    internal fun tag(result: LeanResult?, limits: List<Limit>, startMs: Long): LeanResult? {
        if (result == null || limits.isEmpty() || result.summary.storedCurves.isEmpty()) return result
        val summary = result.summary.copy(storedCurves = tag(result.summary.storedCurves, limits, startMs))
        return LeanResult(summary, result.series, result.sensor)
    }
}
