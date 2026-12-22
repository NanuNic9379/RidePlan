package io.github.nanunic9379.rideplan.route

/**
 * The warning ahead for reported road conditions (#735), the same idea as [CameraWatch]: the
 * conditions matched to the route ([RoadConditionsAlong.match]) in order along the route, the
 * one that is next within the warning distance, and whether this is the first time it comes
 * within it (so the voice, if the rider turned it on, says it once). Positions are metres along
 * the navigated line, measured without scaling like [CameraOnRide.km].
 *
 * Only reports with a category warn: a one-tap report still "to complete" is not shown to the
 * rider who made it as a hazard, and nobody else has it.
 */
class ConditionWatch(conditions: List<ConditionOnRide>) {
    private val ahead = conditions
        .filter { it.condition.status != ConditionStatus.PENDING && it.condition.category != ConditionCategory.UNSPECIFIED }
        .sortedBy { it.m }
    private val announced = HashSet<Int>()

    /** The condition ahead and how far; [announce] true only the first time it comes within the warning distance. */
    data class Ahead(val condition: ConditionOnRide, val distanceM: Double, val announce: Boolean)

    /** [alongM]: metres from the start of the route; [speedMps] scales the warning distance (null = unknown, the minimum). */
    fun update(alongM: Double, speedMps: Double? = null): Ahead? {
        val warnM = warnDistanceM(speedMps)
        for ((i, c) in ahead.withIndex()) {
            val d = c.m - alongM
            // Just passed: still shown for a few metres, the GPS lags.
            if (d < -PASSED_M) continue
            if (d > warnM) return null
            val first = announced.add(i)
            return Ahead(c, d.coerceAtLeast(0.0), announce = first && d > 0)
        }
        return null
    }

    companion object {
        /** Warning distance at walking-to-town speed: about 300 m. */
        const val MIN_WARN_M = 300.0
        const val MAX_WARN_M = 700.0

        /** Seconds of riding the warning gives at speed: 300 m up to 72 km/h, then more. */
        const val LEAD_SECONDS = 15.0
        const val PASSED_M = 15.0

        /** About 300 m, more when faster so the warning always leaves [LEAD_SECONDS] of riding, at most 700 m. */
        fun warnDistanceM(speedMps: Double?): Double =
            ((speedMps ?: 0.0) * LEAD_SECONDS).coerceIn(MIN_WARN_M, MAX_WARN_M)
    }
}
