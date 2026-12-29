package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.distanceKm
import io.github.nanunic9379.rideplan.ride.isFuel

/**
 * What decides the road data of a ride, or of its piece in one area (#1023). The corridor follows
 * [points]. The fuel stops at the positions in [fuel] are along the road between the others: they
 * do not move the corridor, so adding them to a calculated ride asks for no other data. One too
 * far from the way between the others is off that road and counts as any stop ([road]).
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

    /** The positions of the fuel stops that are not along the way between the others, the ones already found to be away included. */
    private val away: Set<Int> by lazy {
        val out = HashSet<Int>()
        // One that counts as a stop moves the way: the ones left are looked at again.
        while (true) {
            val way = points.filterIndexed { i, _ -> i !in fuel || i in out }
            val legs = if (way.size == 1) listOf(way[0] to way[0]) else way.zipWithNext()
            val more = fuel.filter { it !in out && legs.none { (a, b) -> beside(points[it], a, b) } }
            if (more.isEmpty()) break
            out += more
        }
        out
    }

    /** The stops the corridor goes through: without the fuel stops along the way. */
    val road: List<LatLon> get() = if (fuel.isEmpty()) points else points.filterIndexed { i, _ -> i !in fuel || i in away }

    /** The fuel stops along the way: inside the corridor of [road]. */
    val along: List<LatLon> get() = fuel.filter { it !in away }.map(points::get)

    /** Inside the corridor of the leg [a]-[b], with room for the roads around it. */
    private fun beside(p: LatLon, a: LatLon, b: LatLon): Boolean =
        Corridor.near(a, b, listOf(p.lon, p.lat, p.lon, p.lat), Corridor.marginKm(distanceKm(a, b)) - ROOM_KM)

    companion object {
        /** A fuel stop this close to the edge of the corridor is not along the road. */
        const val ROOM_KM = 10.0

        /** [p] is next to the calculated [road], as the suggested fuel stops are ([FuelAlong.NEAR_KM]). */
        fun nextTo(p: LatLon, road: List<LatLon>): Boolean {
            val at = listOf(p.lon, p.lat, p.lon, p.lat)
            return (1..road.lastIndex).any { Corridor.near(road[it - 1], road[it], at, FuelAlong.NEAR_KM) }
        }

        /** The positions in [stops] of the fuel stops between the start and the end of the ride. */
        fun fuelIn(stops: List<Stop>): Set<Int> = (1 until stops.lastIndex).filterTo(LinkedHashSet()) { stops[it].isFuel }
    }
}
