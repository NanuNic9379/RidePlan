package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Hidden junctions on land (#913): a junction is deep inside both outlines, and an outline includes
 * the sea (the junction between Italy and the south of France is 20 km off Sanremo). The engine puts
 * such a point on whatever is nearest: a dead end, a ferry line. Here the engine is replaced by one
 * that does that near the junction the search chose, on the catalogue the app really downloads.
 */
class AcrossRouteTest {
    private val index = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
        .map { File(it, "shared/src/androidHostTest/fixtures/published-areas-2026-12-24.json") }
        .first { it.isFile }
    private val areas = RoutingAreas.parse(index.readText())

    private val bari = LatLon(41.117, 16.871)
    private val lisbon = LatLon(38.722, -9.139)
    private val stockholm = LatLon(59.329, 18.069)
    private val zagreb = LatLon(45.815, 15.982)

    private fun legsTo(to: LatLon) = assertNotNull(CrossArea.split(areas, listOf(bari, to)))

    /** An engine for which the sea (a circle of [radiusKm] round each of [seas]) has no road: it snaps to [ferry] (a ferry line) or to a spur [spurKm] away. */
    private class Coast(val seas: List<LatLon>, val radiusKm: Double = 15.0, val ferry: Boolean = false, val missing: List<LatLon> = emptyList()) {
        val asked = ArrayList<AreaLeg>()
        fun sea(p: LatLon) = seas.any { distanceKm(it, p) <= radiusKm }
        fun snap(p: LatLon): LatLon = seas.firstOrNull { distanceKm(it, p) <= radiusKm }?.let { LatLon(it.lat + 0.1, it.lon - 0.1) } ?: p
        fun route(leg: AreaLeg, first: LatLon, last: LatLon): ValhallaRoute.Result {
            asked += leg
            if (leg.after != null && missing.any { distanceKm(it, leg.after!!) < 1.0 }) throw RouteException(RouteError.NO_ROUTE, "no data")
            val toSea = leg.after?.let(::sea) == true
            val fromSea = leg.before?.let(::sea) == true
            return part(
                leg.before?.let(::snap) ?: first,
                leg.after?.let(::snap) ?: last,
                ferryAtEnd = ferry && toSea,
                ferryAtStart = ferry && fromSea,
            )
        }
    }

    private fun run(legs: List<AreaLeg>, to: LatLon, coast: Coast): AcrossRoute.Routed {
        val ride = listOf(bari, to)
        return AcrossRoute.route(legs, areas) { _, leg ->
            val stops = leg.points(ride)
            coast.route(leg, stops.first(), stops.last())
        }
    }

    private fun assertOnLand(routed: AcrossRoute.Routed, coast: Coast) {
        for ((leg, part) in routed.legs.zip(routed.parts)) {
            leg.after?.let { assertTrue(!coast.sea(it), "junction $it at sea") }
            leg.before?.let { assertTrue(!coast.sea(it), "start $it at sea") }
            assertTrue(part.shape.none { coast.sea(it) }, "the route enters the sea in $leg")
        }
        // Each leg goes on where the one before ended.
        for ((a, b) in routed.parts.zipWithNext()) assertEquals(a.shape.last(), b.shape.first())
        val joined = CrossArea.join(routed.parts, routed.legs)
        assertTrue(joined.shape.none { coast.sea(it) })
    }

    @Test
    fun aJunctionAtSeaOffTheRivieraIsMovedOnLand() {
        val legs = legsTo(lisbon)
        val sea = legs.first().after!!
        val coast = Coast(listOf(sea))
        val routed = run(legs, lisbon, coast)
        assertNotEquals(sea, routed.legs.first().after)
        assertOnLand(routed, coast)
        assertEquals(legs.map { it.area }, routed.legs.map { it.area })
        // The junction is still one that both areas hold.
        val a = areas.first { it.id == routed.legs[0].area }
        val b = areas.first { it.id == routed.legs[1].area }
        assertTrue(CrossArea.depth(a, b, routed.legs[0].after!!) >= CrossArea.DEEP_KM)
    }

    @Test
    fun aJunctionTheEngineSnapsToAFerryLineIsMoved() {
        val legs = legsTo(lisbon)
        val coast = Coast(listOf(legs.first().after!!), ferry = true)
        val routed = run(legs, lisbon, coast)
        assertNotEquals(legs.first().after, routed.legs.first().after)
        assertTrue(routed.parts.none { AcrossRoute.endsOnFerry(it.maneuvers) || AcrossRoute.startsOnFerry(it.maneuvers) })
        assertOnLand(routed, coast)
    }

    @Test
    fun everyAreaChangeOfLongRidesIsChecked() {
        // Lisbon, Stockholm (the Baltic between Germany and the Nordics), Zagreb (the Adriatic): every junction at sea.
        for (to in listOf(lisbon, stockholm, zagreb)) {
            val legs = legsTo(to)
            val coast = Coast(legs.mapNotNull { it.after })
            val routed = run(legs, to, coast)
            assertOnLand(routed, coast)
            assertEquals(legs.size, routed.parts.size)
        }
    }

    @Test
    fun aJunctionOnLandIsKeptAndRoutedOnce() {
        val legs = legsTo(lisbon)
        val coast = Coast(emptyList())
        val routed = run(legs, lisbon, coast)
        assertEquals(legs.size, coast.asked.size)
        assertEquals(legs.map { it.after }, routed.legs.map { it.after })
    }

    @Test
    fun whenNoJunctionIsOnLandTheBestOneIsKeptAndTheSearchEnds() {
        val legs = legsTo(lisbon)
        // The sea everywhere around the junction: nothing within the search radius is on a road.
        val coast = Coast(listOf(legs.first().after!!), radiusKm = 500.0)
        val routed = run(legs, lisbon, coast)
        assertEquals(legs.size, routed.parts.size)
        assertTrue(coast.asked.size <= AcrossRoute.MAX_ROUTINGS)
    }

    @Test
    fun anAlternativeWhoseDataIsNotOnThePhoneFallsBackToTheFirstJunction() {
        val legs = legsTo(lisbon)
        val first = legs.first().after!!
        val all = CrossArea.alternatives(
            areas.first { it.id == legs[0].area }, areas.first { it.id == legs[1].area }, first, listOf(first), 50,
        )
        val coast = Coast(listOf(first), missing = all)
        val routed = run(legs, lisbon, coast)
        assertEquals(first, routed.legs.first().after)
    }

    @Test
    fun aMissingFirstJunctionStillFails() {
        val legs = legsTo(lisbon)
        val coast = Coast(emptyList(), missing = listOf(legs.first().after!!))
        assertFailsWith<RouteException> { run(legs, lisbon, coast) }
    }

    @Test
    fun alternativesAreDeepInBothAreasNearbyAndApart() {
        val legs = legsTo(lisbon)
        val a = areas.first { it.id == legs[0].area }
        val b = areas.first { it.id == legs[1].area }
        val first = legs[0].after!!
        val alt = CrossArea.alternatives(a, b, first, listOf(first))
        assertTrue(alt.isNotEmpty())
        for (p in alt) {
            assertTrue(CrossArea.depth(a, b, p) >= CrossArea.DEEP_KM)
            assertTrue(distanceKm(first, p) in CrossArea.ALTERNATIVE_SPACING_KM..CrossArea.ALTERNATIVE_RADIUS_KM)
        }
        for ((i, p) in alt.withIndex()) for (q in alt.drop(i + 1)) assertTrue(distanceKm(p, q) >= CrossArea.ALTERNATIVE_SPACING_KM)
    }
}

/** The ride in each leg: a straight line is enough, only its ends matter. */
private fun part(from: LatLon, to: LatLon, ferryAtEnd: Boolean = false, ferryAtStart: Boolean = false): ValhallaRoute.Result {
    val maneuvers = buildList {
        if (ferryAtStart) add(Maneuver(29, "", 0, 0))
        if (ferryAtEnd) add(Maneuver(28, "", 1, 1))
    }
    return ValhallaRoute.Result(listOf(from, to), distanceKm(from, to), distanceKm(from, to) * 40, maneuvers)
}

