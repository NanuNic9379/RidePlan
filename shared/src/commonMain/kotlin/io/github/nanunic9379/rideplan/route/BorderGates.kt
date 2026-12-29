package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm

/**
 * Where the main roads of Europe and North America cross the borders and the Alps (#1044, #1049): the areas of road data meet at the borders, and a
 * ride that starts from a place in the mountains between two of these never finds them by itself ([JunctionRoad]).
 * Only places to try: the ride goes there only when that is faster. Within a km or two: the road is found from there.
 */
object BorderGates {
    /** A place by the motorway on each side, about 20 km from the border: many areas end at the border itself. */
    internal val ALL = listOf(
        listOf(LatLon(42.66, 2.84), LatLon(42.28, 2.94)), // Le Perthus, France - Spain
        listOf(LatLon(43.46, -1.56), LatLon(43.29, -1.95)), // Biriatou, France - Spain
        listOf(LatLon(43.72, 7.20), LatLon(43.86, 7.85)), // Ventimiglia, France - Italy
        listOf(LatLon(45.22, 6.48), LatLon(45.12, 7.02)), // Frejus tunnel, France - Italy
        listOf(LatLon(45.94, 6.63), LatLon(45.74, 7.20)), // Mont Blanc tunnel, France - Italy
        listOf(LatLon(45.96, 8.92), LatLon(45.70, 9.03)), // Chiasso, Switzerland - Italy
        listOf(LatLon(47.25, 11.40), LatLon(46.87, 11.45)), // Brenner, Austria - Italy
        listOf(LatLon(46.60, 13.83), LatLon(46.50, 13.30)), // Tarvisio, Austria - Italy
        listOf(LatLon(45.81, 13.52), LatLon(45.78, 14.20)), // Fernetti, Italy - Slovenia
        listOf(LatLon(46.86, 15.55), LatLon(46.55, 15.67)), // Spielfeld, Austria - Slovenia
        listOf(LatLon(47.99, 16.86), LatLon(47.66, 17.60)), // Nickelsdorf, Austria - Hungary
        listOf(LatLon(47.83, 12.12), LatLon(47.49, 12.07)), // Kufstein, Germany - Austria
        listOf(LatLon(47.82, 12.65), LatLon(47.73, 13.07)), // Walserberg, Germany - Austria
        listOf(LatLon(48.53, 13.33), LatLon(48.24, 13.50)), // Suben, Germany - Austria
        listOf(LatLon(47.69, 9.85), LatLon(47.42, 9.72)), // Hoerbranz, Germany - Austria
        listOf(LatLon(47.80, 7.58), LatLon(47.49, 7.72)), // Basel, Germany - Switzerland
        listOf(LatLon(46.38, 6.22), LatLon(45.90, 6.08)), // Bardonnex, Switzerland - France
        listOf(LatLon(49.13, 6.70), LatLon(49.28, 7.12)), // Saarbruecken, France - Germany
        listOf(LatLon(55.03, 9.33), LatLon(54.55, 9.46)), // Flensburg, Denmark - Germany
        listOf(LatLon(49.09, -122.80), LatLon(48.79, -122.50)), // Peace Arch, Vancouver - Seattle
        listOf(LatLon(49.03, -119.46), LatLon(48.94, -119.43)), // Osoyoos, British Columbia - Washington
        listOf(LatLon(49.15, -112.08), LatLon(48.88, -111.91)), // Coutts, Alberta - Montana
        listOf(LatLon(49.36, -97.36), LatLon(48.80, -97.24)), // Emerson, Manitoba - North Dakota
        listOf(LatLon(31.77, -106.45), LatLon(31.55, -106.45)), // El Paso - Ciudad Juarez
        listOf(LatLon(27.55, -99.50), LatLon(27.42, -99.55)), // Laredo - Nuevo Laredo
    )

    /** A gate this much longer than the straight line is of another ride. */
    private const val MAX_DETOUR = 1.2

    /** Less than for a place in the open: a motorway is there on both sides of the edge, and [JunctionRoad] then moves the place along it. */
    internal const val DEPTH_KM = 2.0

    /**
     * The main road between the area [ofEnd] and another it meets along a wilderness. [otherwise]: the part of [ofEnd] with
     * roads of its own across the border (lon min, lat min, lon max, lat max).
     */
    private class Only(val at: LatLon, val ofEnd: String, val otherwise: List<Double>)

    /** By the ids of the areas, in either order (#1049): the search starts there, as it would try mountains and ports first. */
    private val ONLY = mapOf(
        // The Alaska Highway; the towns of the panhandle (Haines, Skagway, Hyder) have their own roads to Canada.
        setOf("us-alaska-hawaii", "ca-west") to Only(LatLon(62.965, -141.638), "us-alaska-hawaii", listOf(-138.0, 54.0, -129.5, 60.0)),
    )

    /** The place of the main road between [a] and [b] for a ride [from]-[to], when there is one. */
    fun only(a: RoutingArea, b: RoutingArea, from: LatLon, to: LatLon): LatLon? {
        val road = ONLY[setOf(a.id, b.id)] ?: return null
        val end = if (a.id == road.ofEnd) from else to
        val (west, south, east, north) = road.otherwise
        val own = (if (a.id == road.ofEnd) a else b).covers(end) && end.lon in west..east && end.lat in south..north
        return road.at.takeIf { !own && CrossArea.depth(a, b, it) >= DEPTH_KM }
    }

    /** The gates within [CrossArea.ALTERNATIVE_RADIUS_KM] of [around], a junction that failed; the nearest first. */
    fun near(a: RoutingArea, b: RoutingArea, around: LatLon): List<LatLon> =
        ALL.mapNotNull { sides -> sides.maxByOrNull { CrossArea.depth(a, b, it) }?.takeIf { CrossArea.depth(a, b, it) >= DEPTH_KM } }
            .filter { distanceKm(around, it) <= CrossArea.ALTERNATIVE_RADIUS_KM }
            .sortedBy { distanceKm(around, it) }

    /** For each gate on the way [from]-[to], its place deepest in both [a] and [b]; the straightest first. */
    fun between(a: RoutingArea, b: RoutingArea, from: LatLon, to: LatLon): List<LatLon> {
        fun km(p: LatLon) = distanceKm(from, p) + distanceKm(p, to)
        val most = distanceKm(from, to) * MAX_DETOUR
        return ALL.mapNotNull { sides -> sides.filter { km(it) <= most }.maxByOrNull { CrossArea.depth(a, b, it) }?.takeIf { CrossArea.depth(a, b, it) >= DEPTH_KM } }
            .sortedBy(::km)
    }
}
