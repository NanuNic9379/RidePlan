package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.DRAW_TOLERANCE_M
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.simplifyLine
import kotlin.math.roundToInt

/**
 * A ride routed from one stop to the next (#989): each leg is a request of its own, so that it can be shown as soon as
 * it is found and kept for the next time ([RoadCache]). The points only passed through stay inside their leg.
 */
object StopLegs {
    /** The legs of [stops]: the positions of the stop each starts at and of the one it ends at. */
    fun of(stops: List<Stop>): List<IntRange> = ValhallaRoute.breaks(stops).zipWithNext { a, b -> a..b }

    /**
     * How many minutes after the start of the ride a leg begins, after [seconds] of riding: near enough for the closures
     * by day and hour, in steps of [STEP_MIN] so that a small change before it does not make it another leg.
     */
    fun minutesOn(seconds: Double): Int = (seconds / 60 / STEP_MIN).roundToInt().coerceAtLeast(0) * STEP_MIN

    private const val STEP_MIN = 15

    /** The road of the whole ride from the one of each leg. */
    fun join(parts: List<ValhallaRoute.Result>, legs: List<IntRange>): ValhallaRoute.Result =
        if (parts.size == 1) parts[0] else CrossArea.join(parts, legs.map { AreaLeg("stops", it.first, it.last) })
}

/** All that the road of one leg depends on (#989). [data]: the build of the road data. The names of the stops do not count. */
data class LegKey(
    val data: String,
    val points: List<LatLon>,
    val kinds: List<Stop.Kind>,
    val options: RouteOptions,
    val language: String?,
    val avoid: List<List<LatLon>>,
    val day: Int?,
    val minutesOn: Int,
    val heading: Double?,
    val alternatives: Boolean,
    /**
     * Asked with several motorway preferences to find the quickest road ([FastestRoute]): how many legs share the time
     * a shorter road may take more. 0: not asked.
     */
    val fastest: Int,
)

/** What the walk along [road] depends on (#989): the build of the road data and the preferences, with the road itself. */
data class WalkKey(val data: String, val options: RouteOptions, val road: ValhallaRoute.Result)

/**
 * The roads found last (#989), by what they depend on: after a stop is moved, added or taken away only the legs next to
 * it are routed again. Kept in memory only, at most [maxPoints] points of road in all: more than the longest rides
 * have, with the legs of the comparison with the fastest road. Not thread-safe: the caller has the lock of the engine.
 */
class RoadCache<K : Any>(private val maxPoints: Int = 400_000) {
    private val entries = LinkedHashMap<K, ValhallaRoute.Result>()
    private var points = 0

    /** The road, which becomes the last to be dropped. */
    fun get(key: K): ValhallaRoute.Result? = entries.remove(key)?.also { entries[key] = it }

    fun put(key: K, road: ValhallaRoute.Result) {
        entries.remove(key)?.let { points -= size(it) }
        entries[key] = road
        points += size(road)
        val oldest = entries.entries.iterator()
        while (points > maxPoints && oldest.hasNext()) {
            points -= size(oldest.next().value)
            oldest.remove()
        }
    }

    /** The road data changed: nothing of what was found with it may be used. */
    fun clear() {
        entries.clear()
        points = 0
    }

    private fun size(road: ValhallaRoute.Result): Int = road.shape.size + road.alternatives.sumOf { it.shape.size }
}

/**
 * The road found so far while a ride is being routed (#989): the pieces in ride order. A piece found again (a junction
 * between two areas was moved) takes the place of the old one and of all those after it. Simplified for the map here, once, off the main thread.
 */
class RoadSoFar(private val show: (List<List<LatLon>>) -> Unit) {
    private val pieces = ArrayList<Pair<Int, List<LatLon>>>()

    /** The leg [leg] of the part of the ride in the area [area] is [shape]. */
    fun found(area: Int, leg: Int, shape: List<LatLon>) {
        val at = area * MAX_LEGS + leg
        while (pieces.isNotEmpty() && pieces.last().first >= at) pieces.removeAt(pieces.lastIndex)
        pieces += at to simplifyLine(shape, DRAW_TOLERANCE_M)
        show(pieces.map { it.second })
    }

    private companion object {
        const val MAX_LEGS = 100_000
    }
}
