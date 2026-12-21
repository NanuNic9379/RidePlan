package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.Stop

/**
 * Rides with many stops (#631). The routing engine refuses a request with more than 50 locations
 * (`service_limits.motorcycle.max_locations`, error 150), so a ride with more stops than that
 * failed to route. Such a ride is routed in consecutive windows that share their boundary stop,
 * and the pieces are joined into one route. A ride that fits in one window is routed as before.
 */
object StopWindows {
    /** Stops per request: under the engine's 50, leaving room for hidden seams of long routes. */
    const val MAX_STOPS = 40

    /** The windows [first]..[last] (inclusive positions) covering [count] stops, each sharing its last stop with the next. */
    fun windows(count: Int, max: Int = MAX_STOPS): List<IntRange> {
        require(max >= 2) { "A window needs two stops" }
        if (count <= max) return listOf(0 until count)
        val out = ArrayList<IntRange>()
        var first = 0
        while (first < count - 1) {
            val last = minOf(first + max - 1, count - 1)
            out += first..last
            first = last
        }
        return out
    }

    /**
     * Routes [stops] with [route], one window at a time when there are more than [max] of them.
     * [route] gets the stops of a window and whether it is the first (the start heading only
     * applies there).
     */
    fun compute(
        stops: List<Stop>,
        max: Int = MAX_STOPS,
        route: (List<Stop>, Boolean) -> ValhallaRoute.Result,
    ): ValhallaRoute.Result {
        val windows = windows(stops.size, max)
        if (windows.size <= 1) return route(stops, true)
        val parts = windows.mapIndexed { i, w -> route(stops.subList(w.first, w.last + 1), i == 0) }
        return CrossArea.join(parts, windows.map { AreaLeg("stops", it.first, it.last) })
    }
}
