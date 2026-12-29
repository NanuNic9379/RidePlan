package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.isFuel

/**
 * What decides the road data of a ride, or of its piece in one area (#1023). The corridor follows
 * [points]. The fuel stops at the positions in [fuel] are along the road between the others: they
 * do not move the corridor, so adding them to a calculated ride asks for no other data. One that
 * is in none of the cells of the corridor is off that road and counts as any stop.
 * [links]: short stretches whose cells are needed too, between the place where the ride was going
 * to change area and the fuel stop where it changes instead.
 */
data class DataPoints(
    val points: List<LatLon>,
    val fuel: Set<Int> = emptySet(),
    val links: List<Pair<LatLon, LatLon>> = emptyList(),
) {
    /** Every place that must be inside the cells. */
    val all: List<LatLon> get() = if (links.isEmpty()) points else points + links.flatMap { listOf(it.first, it.second) }

    companion object {
        /** The positions in [stops] of the fuel stops between the start and the end of the ride. */
        fun fuelIn(stops: List<Stop>): Set<Int> = (1 until stops.lastIndex).filterTo(LinkedHashSet()) { stops[it].isFuel }
    }
}
