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
    private class Coast(
        val seas: List<LatLon>,
        val radiusKm: Double = 15.0,
        val ferry: Boolean = false,
        val missing: List<LatLon> = emptyList(),
        /** Places where the engine cannot start a leg on a road (the leg before ends there fine). */
        val startBad: List<LatLon> = emptyList(),
        /** Places a leg cannot start from at all: the engine fails with [startError]. */
        val missingStart: List<LatLon> = emptyList(),
        val startError: RouteError = RouteError.NO_ROUTE,
    ) {
        val asked = ArrayList<AreaLeg>()
        fun sea(p: LatLon) = seas.any { distanceKm(it, p) <= radiusKm }
        fun snap(p: LatLon): LatLon = seas.firstOrNull { distanceKm(it, p) <= radiusKm }?.let { LatLon(it.lat + 0.1, it.lon - 0.1) } ?: p
        fun route(leg: AreaLeg, first: LatLon, last: LatLon): ValhallaRoute.Result {
            asked += leg
            if (leg.after != null && missing.any { distanceKm(it, leg.after!!) < 1.0 }) throw RouteException(RouteError.NO_ROUTE, "no data")
            if (leg.before != null && missingStart.any { distanceKm(it, leg.before!!) < 1.0 }) throw RouteException(startError, "no data")
            val toSea = leg.after?.let(::sea) == true
            val fromSea = leg.before?.let(::sea) == true
            return part(
                leg.before?.let { b -> if (startBad.any { distanceKm(it, b) < 1.0 }) LatLon(b.lat + 0.1, b.lon - 0.1) else snap(b) } ?: first,
                leg.after?.let(::snap) ?: last,
                ferryAtEnd = ferry && toSea,
                ferryAtStart = ferry && fromSea,
            )
        }
    }

    private fun run(legs: List<AreaLeg>, to: LatLon, coast: Coast, hints: Map<LatLon, LatLon> = emptyMap()): AcrossRoute.Routed {
        val ride = listOf(bari, to)
        return AcrossRoute.route(legs, areas, hints) { _, leg ->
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

    /** #1044: a pass that no two areas of the catalogue hold together would never be tried. */
    @Test
    fun everyMotorwayPassCanBeUsed() {
        for (sides in BorderGates.ALL) assertTrue(
            sides.any { p -> areas.filter { it.covers(p) && CrossArea.edgeKm(it, p) >= BorderGates.DEPTH_KM }.size >= 2 }, "no two areas at $sides",
        )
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

    /** An engine on the real coast (the country outlines): a leg that ends or starts at sea takes a ferry. */
    private fun landEngine(to: LatLon, ferryInTheMiddleAt: List<LatLon> = emptyList(), asked: MutableList<AreaLeg> = ArrayList()): (Int, AreaLeg) -> ValhallaRoute.Result = { _, leg ->
        asked += leg
        val stops = leg.points(listOf(bari, to))
        val from = stops.first()
        val end = stops.last()
        val wet = ferryInTheMiddleAt.any { w -> distanceKm(w, end) < 1.0 }
        val maneuvers = buildList {
            if (Countries.named(from) == null) add(Maneuver(29, "", 0, 0))
            if (wet) { add(Maneuver(28, "", 0, 1)); add(Maneuver(29, "", 1, 1)) }
            if (Countries.named(end) == null) add(Maneuver(28, "", 1, 1))
        }
        ValhallaRoute.Result(listOf(from, end), distanceKm(from, end), distanceKm(from, end) * 40, maneuvers)
    }

    @Test
    fun bariToStockholmTouringHasNoLegOverTheSea() {
        // #959: every junction is on land and no leg takes a ferry (Ancona - Split, the Baltic).
        val legs = legsTo(stockholm)
        val routed = AcrossRoute.route(legs, areas, emptyMap(), routeLeg = landEngine(stockholm))
        assertEquals(legs.size, routed.parts.size)
        for (leg in routed.legs) leg.after?.let { assertTrue(CrossArea.onLand(it), "junction $it at sea") }
        for (part in routed.parts) assertTrue(!AcrossRoute.usesFerry(part.maneuvers), "a leg takes a ferry")
        for ((a, b) in routed.parts.zipWithNext()) assertEquals(a.shape.last(), b.shape.first())
    }

    @Test
    fun aJunctionWhoseLegCrossesTheWaterInTheMiddleIsMoved() {
        val legs = legsTo(stockholm)
        val first = legs.first().after!!
        val asked = ArrayList<AreaLeg>()
        val routed = AcrossRoute.route(legs, areas, emptyMap(), routeLeg = landEngine(stockholm, listOf(first), asked))
        assertNotEquals(first, routed.legs.first().after)
        assertTrue(routed.parts.none { AcrossRoute.usesFerry(it.maneuvers) })
        assertTrue(asked.size <= AcrossRoute.MAX_ROUTINGS)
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
    fun aWideBayAtTheFirstJunctionIsLeftBehind() {
        // Bari - Lisbon (#937): the first junction is 15 km off the Riviera and the sea round it is wider
        // than the old retries reached (5 places 8 km apart): the engine said "no suitable edges" for all.
        val legs = legsTo(lisbon)
        val first = legs.first().after!!
        val coast = Coast(listOf(first), radiusKm = 40.0)
        val routed = run(legs, lisbon, coast)
        assertOnLand(routed, coast)
        assertNotEquals(first, routed.legs.first().after)
        assertTrue(coast.asked.size <= AcrossRoute.MAX_ROUTINGS)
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
    fun aFirstJunctionWithNoWayGivesWayToAnother() {
        // On a forest road that joins the others only beyond the edge of the area (#1049): from either side.
        val legs = legsTo(lisbon)
        val first = legs.first().after!!
        for (coast in listOf(Coast(emptyList(), missing = listOf(first)), Coast(emptyList(), missingStart = listOf(first)))) {
            val routed = run(legs, lisbon, coast)
            assertNotEquals(first, routed.legs.first().after)
            assertEquals(routed.legs.first().after, routed.moved[first])
            assertContinuous(routed)
        }
    }

    @Test
    fun aRideWithNoWayFailsAfterSomeTries() {
        val legs = legsTo(lisbon)
        var asked = 0
        assertFailsWith<RouteException> { AcrossRoute.route(legs, areas) { _, _ -> asked++; throw RouteException(RouteError.NO_ROUTE, "none") } }
        assertTrue(asked <= AcrossRoute.MAX_OTHERS + 1, "$asked")
        asked = 0
        assertFailsWith<RouteException> { AcrossRoute.route(legs, areas, others = 4) { _, _ -> asked++; throw RouteException(RouteError.NO_ROUTE, "none") } }
        assertEquals(5, asked)
        // Anything but "no way" is no reason to look elsewhere.
        asked = 0
        assertFailsWith<RouteException> { AcrossRoute.route(legs, areas) { _, _ -> asked++; throw RouteException(RouteError.ENGINE, "other") } }
        assertEquals(1, asked)
    }

    @Test
    fun aPlaceThatDoesNotHelpIsGivenUp() {
        val legs = legsTo(lisbon)
        val j0 = legs[0].after!!
        val j1 = legs[1].after!!
        // The second leg can not reach its far end: moving its start, tried in turn, changes nothing and must not stay.
        val seen = ArrayList<Pair<LatLon?, LatLon?>>()
        val good = alternativesAfter(legs, 1, j1)[2]
        val ride = listOf(bari, lisbon)
        val routed = AcrossRoute.route(legs, areas) { index, leg ->
            if (index == 1) {
                seen += leg.before to leg.after
                if (leg.after == j1 || distanceKm(leg.after!!, good) > 1) throw RouteException(RouteError.NO_ROUTE, "none")
            }
            val stops = leg.points(ride)
            part(stops.first(), stops.last())
        }
        assertEquals(j0, routed.legs[0].after, "the change that worked stays where it was")
        assertEquals(mapOf(j1 to routed.legs[1].after!!), routed.moved)
        assertTrue(seen.any { it.first != j0 }, "the other end is tried too")
        assertTrue(seen.none { it.first != j0 && it.second != j1 }, "one change at a time")
    }

    private fun alternativesAfter(legs: List<AreaLeg>, seam: Int, junction: LatLon) = CrossArea.alternatives(
        areas.first { it.id == legs[seam].area }, areas.first { it.id == legs[seam + 1].area }, junction, listOf(junction), 50,
    )

    private fun assertContinuous(routed: AcrossRoute.Routed) {
        for ((a, b) in routed.parts.zipWithNext()) assertEquals(a.shape.last(), b.shape.first(), "gap between two legs")
    }

    @Test
    fun goingBackToAnEarlierJunctionDropsWhatWasLearnedFromTheOldStart() {
        val legs = legsTo(lisbon)
        assertTrue(legs.size >= 3)
        val j0 = legs[0].after!!
        val j1 = legs[1].after!!
        // The second area has no road where the first ends (the first junction moves); the next junction is at sea and every other place for it fails.
        val coast = Coast(listOf(j1), startBad = listOf(j0), missing = alternativesAfter(legs, 1, j1))
        val routed = run(legs, lisbon, coast)
        assertNotEquals(j0, routed.legs[0].after)
        // The leg after the moved junction starts where the one before ended: no jump.
        assertContinuous(routed)
    }

    @Test
    fun aJunctionThatWorkedIsKeptWhenEveryOtherOneFails() {
        val legs = legsTo(lisbon)
        val j0 = legs[0].after!!
        // The first junction routes fine but the next area has no road at its end; every other place fails (also with another kind of error).
        for (error in listOf(RouteError.NO_ROUTE, RouteError.ENGINE)) {
            val others = alternativesAfter(legs, 0, j0)
            val coast = Coast(emptyList(), startBad = listOf(j0), missingStart = others, startError = error)
            val routed = run(legs, lisbon, coast)
            assertEquals(j0, routed.legs[0].after, "the junction that worked is the one kept ($error)")
            assertEquals(legs.size, routed.parts.size)
        }
    }

    @Test
    fun theJunctionThatChangedLastIsTheOneBlamed() {
        val legs = legsTo(lisbon)
        val j0 = legs[0].after!!
        val j1 = legs[1].after!!
        val firstAlternative = alternativesAfter(legs, 1, j1).first()
        // Both junctions moved: the second is at sea and its first alternative has no data; the first one stays where it was moved.
        val coast = Coast(listOf(j1), startBad = listOf(j0), missing = listOf(firstAlternative))
        val routed = run(legs, lisbon, coast)
        val moved = alternativesAfter(legs, 0, j0).first()
        assertEquals(moved, routed.legs[0].after)
        assertNotEquals(j1, routed.legs[1].after)
        assertNotEquals(firstAlternative, routed.legs[1].after)
        assertContinuous(routed)
    }

    @Test
    fun theSearchNeverRoutesMoreLegsThanTheLimit() {
        val legs = legsTo(stockholm)
        // Every junction is at sea and every place near it fails: the search ends with the junctions it started from.
        val junctions = legs.mapNotNull { it.after }
        val missing = legs.indices.filter { legs[it].after != null }.flatMap { alternativesAfter(legs, it, legs[it].after!!) }
        val coast = Coast(junctions, missing = missing)
        val routed = run(legs, stockholm, coast)
        assertEquals(legs.size, routed.parts.size)
        assertTrue(coast.asked.size <= AcrossRoute.MAX_ROUTINGS, "${coast.asked.size} legs routed")
    }

    @Test
    fun aChosenJunctionIsReusedAndEachLegGetsOneFullRouting() {
        val legs = legsTo(lisbon)
        val sea = legs.first().after!!
        val first = run(legs, lisbon, Coast(listOf(sea)))
        val chosen = first.legs.first().after!!
        assertEquals(mapOf(sea to chosen), first.moved)
        // A second look with the hint starts at the chosen junction and routes each leg once.
        val coast = Coast(listOf(sea))
        val finished = ArrayList<AreaLeg>()
        val ride = listOf(bari, lisbon)
        val again = AcrossRoute.route(legs, areas, first.moved, { _, leg, part -> finished += leg; part }) { _, leg ->
            val stops = leg.points(ride)
            coast.route(leg, stops.first(), stops.last())
        }
        assertEquals(legs.size, coast.asked.size)
        assertEquals(chosen, coast.asked.first().after)
        assertEquals(again.legs.reversed(), finished)
        assertEquals(chosen, again.legs.first().after)
    }

    /** The same ride again (#989): the junctions found the first time are used as they are, even the least bad of a bad lot. */
    @Test
    fun settledJunctionsAreNotLookedForAgain() {
        val legs = legsTo(lisbon)
        val ride = listOf(bari, lisbon)
        val all = legs.indices.filter { legs[it].after != null }.flatMap { k -> alternativesAfter(legs, k, legs[k].after!!) + legs[k].after!! }
        val first = run(legs, lisbon, Coast(all))
        val coast = Coast(all)
        val settled = legs.indices.filter { legs[it].after != null }.associateWith { first.legs[it].after!! }
        val again = AcrossRoute.route(legs, areas, settled = settled) { _, leg ->
            val stops = leg.points(ride)
            coast.route(leg, stops.first(), stops.last())
        }
        assertEquals(legs.size, coast.asked.size)
        assertEquals(first.legs.map { it.after }, again.legs.map { it.after })
    }

    /** A ferry between two stops is the rider's way: the junction further on is not to blame. */
    @Test
    fun onlyAFerryNextToTheJunctionCounts() {
        fun m(type: Int) = Maneuver(type, "", 0, 0)
        val part = listOf(m(1), m(28), m(29), m(4), m(1), m(4), m(1), m(28), m(29), m(4))
        assertTrue(AcrossRoute.usesFerry(AcrossRoute.afterJunction(part)))
        assertTrue(AcrossRoute.usesFerry(AcrossRoute.beforeJunction(part)))
        val middle = listOf(m(1), m(4), m(1), m(28), m(29), m(4), m(1), m(4))
        assertTrue(!AcrossRoute.usesFerry(AcrossRoute.afterJunction(middle)))
        assertTrue(!AcrossRoute.usesFerry(AcrossRoute.beforeJunction(middle)))
    }

    @Test
    fun aLegThatFailsAfterASettledMovedJunctionStartsAtThatJunctionNotAtTheFirstOne() {
        val legs = legsTo(lisbon)
        val j0 = legs[0].after!!
        val others = alternativesAfter(legs, 0, j0)
        val a = others.first()
        // j0 is at sea (the leg ends 14 km off it); its first alternative is the closest that is found (5 km off), every other place has no data.
        val seaEnd = LatLon(j0.lat + 0.13, j0.lon)
        val aEnd = LatLon(a.lat + 0.045, a.lon)
        val ride = listOf(bari, lisbon)
        val starts = ArrayList<LatLon?>()
        val routed = AcrossRoute.route(legs, areas) { index, leg ->
            val stops = leg.points(ride)
            starts += leg.before
            val end = when {
                leg.after == null -> stops.last()
                leg.after == j0 -> seaEnd
                leg.after == a -> aEnd
                leg.after in others -> throw RouteException(RouteError.NO_ROUTE, "no data")
                else -> leg.after!!
            }
            // The leg after cannot start where the engine put the end of the first one, but can from the junction itself.
            if (index == 1 && leg.before == aEnd) throw RouteException(RouteError.NO_ROUTE, "no road")
            part(leg.before ?: stops.first(), end)
        }
        assertEquals(a, routed.legs[0].after)
        assertEquals(a, routed.legs[1].before, "the next leg starts at the junction in force")
        assertTrue(routed.parts[1].shape.first() == a)
        // Never at the junction first chosen, at sea.
        assertTrue(starts.none { it == j0 })
        assertTrue(distanceKm(routed.parts[0].shape.last(), routed.parts[1].shape.first()) < 10.0)
    }

    @Test
    fun theLegsAreFinishedFromTheLastOneBack() {
        val legs = legsTo(lisbon)
        val order = ArrayList<Int>()
        val ride = listOf(bari, lisbon)
        val coast = Coast(emptyList())
        AcrossRoute.route(legs, areas, emptyMap(), { index, _, part -> order += index; part }) { _, leg ->
            val stops = leg.points(ride)
            coast.route(leg, stops.first(), stops.last())
        }
        assertEquals(legs.indices.toList().reversed(), order)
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
            assertTrue(distanceKm(first, p) in CrossArea.ALTERNATIVE_MIN_SPACING_KM..CrossArea.ALTERNATIVE_RADIUS_KM)
        }
        for ((i, p) in alt.withIndex()) for (q in alt.drop(i + 1)) assertTrue(distanceKm(p, q) >= CrossArea.ALTERNATIVE_MIN_SPACING_KM)
        // The first few are far apart: they leave a wide bay behind.
        val wide = alt.take(3)
        for ((i, p) in wide.withIndex()) for (q in wide.drop(i + 1)) assertTrue(distanceKm(p, q) >= CrossArea.ALTERNATIVE_SPACING_KM)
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

