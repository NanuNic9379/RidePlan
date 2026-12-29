package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Two areas that overlap for a degree, a motorway straight through both and a dead-end valley where the junction is (#1044). */
class JunctionRoadTest {
    private fun box(id: String, vararg bbox: Double) = RoutingAreas.parse(
        """{"format": 1, "areas": [{"id": "$id", "release": "routing-$id", "bbox": [${bbox.joinToString()}]}]}""",
    ).first { it.id == id }

    private val areas = listOf(box("north", 0.0, 42.0, 6.0, 46.0), box("south", 0.0, 38.0, 6.0, 43.0))
    private val start = LatLon(45.0, 3.0)
    private val finish = LatLon(39.0, 3.0)
    private val valley = LatLon(42.5, 1.0)
    private val asked = ArrayList<AreaLeg>()

    /** Along the valley road to the motorway (meridian 3), then along it, a point every 2 km or so. */
    private fun road(from: LatLon, to: LatLon, ferry: Boolean = false): ValhallaRoute.Result {
        fun line(a: LatLon, b: LatLon): List<LatLon> {
            val n = (distanceKm(a, b) / 2).toInt().coerceAtLeast(1)
            return (0..n).map { LatLon(a.lat + (b.lat - a.lat) * it / n, a.lon + (b.lon - a.lon) * it / n) }
        }
        val by = listOf(from, LatLon(from.lat, 3.0), LatLon(to.lat, 3.0), to)
        val shape = by.zipWithNext { a, b -> if (a == b) emptyList() else line(a, b) }.flatten().fold(emptyList<LatLon>()) { l, p -> if (l.lastOrNull() == p) l else l + p }
        val km = shape.zipWithNext(::distanceKm).sum()
        return ValhallaRoute.Result(shape, km, km * 40, listOf(Maneuver(if (ferry) 28 else 1, "Go.", 0, shape.lastIndex), Maneuver(4, "Arrive.", shape.lastIndex, shape.lastIndex)))
    }

    private fun engine(leg: AreaLeg): ValhallaRoute.Result {
        asked += leg
        return road(leg.before ?: start, leg.after ?: finish)
    }

    private fun through(at: LatLon): AcrossRoute.Routed {
        val legs = listOf(AreaLeg("north", 0, 0, after = at), AreaLeg("south", 1, 1, before = at))
        return AcrossRoute.Routed(legs.map(::engine), legs).also { asked.clear() }
    }

    private fun km(r: AcrossRoute.Routed) = r.parts.sumOf { it.km }

    @Test
    fun aJunctionInADeadEndGoesOntoTheMotorway() {
        val better = JunctionRoad.improve(through(valley), areas) { _, leg -> engine(leg) }
        assertEquals(distanceKm(start, finish), km(better), 1.0)
        val at = better.legs[0].after!!
        assertTrue(abs(at.lon - 3.0) < 0.001 && CrossArea.depth(areas[0], areas[1], at) >= CrossArea.DEEP_KM)
        // The second leg goes on where the first one ends.
        assertEquals(better.parts[0].shape.last(), better.legs[1].before)
        assertEquals(better.parts[0].shape.last(), better.parts[1].shape.first())
        assertTrue(asked.size <= 3 * JunctionRoad.MAX_ROUNDS)
    }

    @Test
    fun aJunctionOnTheRoadIsNotMoved() {
        val at = LatLon(42.5, 3.0)
        assertEquals(at, JunctionRoad.improve(through(at), areas) { _, leg -> engine(leg) }.legs[0].after)
    }

    @Test
    fun aJunctionSettledBeforeIsNotLookedForAgain() {
        JunctionRoad.improve(through(valley), areas, settled = setOf(0)) { _, leg -> engine(leg) }
        assertEquals(0, asked.size)
    }

    @Test
    fun aRoadThatCannotBeRoutedKeepsTheOneFound() {
        val found = through(valley)
        val same = JunctionRoad.improve(found, areas) { _, _ -> throw RouteException(RouteError.NO_ROUTE, "no data") }
        assertSame(found.parts[0], same.parts[0])
        assertEquals(valley, same.legs[0].after)
        assertTrue(same.complete)
        assertTrue(!JunctionRoad.improve(found, areas) { _, _ -> throw RouteException(RouteError.ENGINE, "broken") }.complete)
    }

    @Test
    fun aFerryIsNotAFasterRoad() {
        val same = JunctionRoad.improve(through(valley), areas) { _, leg -> road(leg.before ?: start, leg.after ?: finish, ferry = true) }
        assertEquals(valley, same.legs[0].after)
    }

    /** Bessan - Alcolea del Pinar: the best road near the first junction is slow; the motorway pass is further, but faster. */
    @Test
    fun aMotorwayPassIsTakenWhenItIsFaster() {
        val pass = BorderGates.ALL.first()[1]
        val french = box("france", 0.0, 42.0, 6.0, 46.0)
        val spanish = box("spain", -8.0, 36.0, 4.0, 42.7)
        val bessan = LatLon(43.362, 3.423)
        val alcolea = LatLon(41.034, -2.467)
        val valley = LatLon(42.54, 1.33)
        val legs = listOf(AreaLeg("france", 0, 0, after = valley), AreaLeg("spain", 1, 1, before = valley))
        for ((passSpeed, gates) in listOf(100.0 to true, 100.0 to false, 20.0 to true)) {
            fun leg(l: AreaLeg): ValhallaRoute.Result {
                val ends = listOf(l.before ?: bessan, l.after ?: alcolea)
                val km = distanceKm(ends[0], ends[1])
                val speed = if (pass in ends) passSpeed else 50.0
                return ValhallaRoute.Result(ends, km, km / speed * 3600, listOf(Maneuver(1, "Go.", 0, 1), Maneuver(4, "Arrive.", 1, 1)))
            }
            val found = JunctionRoad.improve(AcrossRoute.Routed(legs.map(::leg), legs), listOf(french, spanish), places = { a, b, from, to -> if (gates) BorderGates.between(a, b, from, to) else emptyList() }) { _, l -> leg(l) }
            assertEquals(if (gates && passSpeed > 50) pass else valley, found.legs[0].after)
        }
    }

    /** Curvy: the engine asks more for the quick main road than for the slower pass, and the pass stays. */
    @Test
    fun theEngineDecidesWhichRoadIsBetter() {
        val legs = listOf(AreaLeg("north", 0, 0, after = valley), AreaLeg("south", 1, 1, before = valley))
        fun priced(l: AreaLeg) = engine(l).let { it.copy(cost = it.seconds * if (valley in listOf(l.before, l.after)) 1 else 10) }
        val same = JunctionRoad.improve(AcrossRoute.Routed(legs.map(::priced), legs), areas) { _, l -> priced(l) }
        assertEquals(valley, same.legs[0].after)
    }

    @Test
    fun theRoadRiddenSoFarSaysWhereItChangesArea() {
        val at = JunctionRoad.on(road(start, finish).shape, areas[0], areas[1], start, finish)!!
        assertTrue(CrossArea.depth(areas[0], areas[1], at) >= CrossArea.DEEP_KM)
        assertEquals(null, JunctionRoad.on(road(start, LatLon(44.0, 3.0)).shape, areas[0], areas[1], start, finish))
    }

    /** On the way: the planned place is tried first and is enough. */
    @Test
    fun aRerouteStopsAtTheRoadItKnows() {
        val at = LatLon(42.5, 3.0)
        val better = JunctionRoad.improve(through(valley), areas, quick = true, places = { _, _, _, _ -> listOf(at) }) { _, leg -> engine(leg) }
        assertEquals(at, better.legs[0].after)
        assertEquals(2, asked.size)
        // Already there: no look around either.
        val there = JunctionRoad.improve(through(at), areas, quick = true, places = { _, _, _, _ -> listOf(at) }) { _, leg -> engine(leg) }
        assertEquals(at, there.legs[0].after)
        assertEquals(2, asked.size)
    }

    /** Three areas, no stop in the middle one: the first change follows when the second leaves its valley. */
    @Test
    fun aChangeNextToOneThatMovedIsLookedAtAgain() {
        val three = areas + box("far", 0.0, 34.0, 6.0, 39.0)
        val end = LatLon(35.0, 3.0)
        val low = LatLon(38.5, 1.0)
        val legs = listOf(AreaLeg("north", 0, 0, after = valley), AreaLeg("south", 1, 0, before = valley, after = low), AreaLeg("far", 1, 1, before = low))
        val turns = ArrayList<List<Int>>()
        fun leg(l: AreaLeg) = road(l.before ?: start, l.after ?: end)
        val better = JunctionRoad.improve(AcrossRoute.Routed(legs.map(::leg), legs), three, together = { all, work -> turns += all; all.forEach(work) }) { _, l -> leg(l) }
        assertEquals(distanceKm(start, end), km(better), 1.0)
        assertEquals(listOf(listOf(0), listOf(1), listOf(0)), turns)
    }

    /** A loop: over the border by the motorway, back by a road nearer to the way asked for. */
    @Test
    fun theWayBackOfALoopIsNotWhereItLeaves() {
        val out = road(start, finish).shape
        val back = (0..300).map { LatLon(39.0 + 6.0 * it / 300, 5.0) }
        val at = JunctionRoad.on(out + back, areas[0], areas[1], LatLon(45.0, 5.0), LatLon(39.0, 5.0))!!
        assertEquals(3.0, at.lon, 0.001)
    }

    /** The end of a leg routed again is on the other side of the road: the next leg starts there. */
    @Test
    fun theLegsMeetAfterAChangeMoved() {
        val three = areas + box("far", 0.0, 34.0, 6.0, 39.0)
        val low = LatLon(38.5, 3.0)
        val legs = listOf(AreaLeg("north", 0, 0, after = valley), AreaLeg("south", 1, 0, before = valley, after = low), AreaLeg("far", 1, 1, before = low))
        fun leg(l: AreaLeg): ValhallaRoute.Result {
            val r = road(l.before ?: start, l.after ?: LatLon(35.0, 3.0))
            return if (l.after == low && l.before != valley) r.copy(shape = r.shape.dropLast(1) + LatLon(38.5, 3.0002)) else r
        }
        val better = JunctionRoad.improve(AcrossRoute.Routed(legs.map(::leg), legs), three) { _, l -> leg(l) }
        for ((a, b) in better.parts.zipWithNext()) assertEquals(a.shape.last(), b.shape.first())
    }

    /** A point to ride through inside both areas: the junction goes after it, not before. */
    @Test
    fun aJunctionStaysAfterAPointToRideThrough() {
        val by = LatLon(42.6, 3.0)
        val legs = listOf(AreaLeg("north", 0, 1, after = valley), AreaLeg("south", 2, 2, before = valley))
        fun leg(l: AreaLeg): ValhallaRoute.Result {
            val end = l.after ?: return road(l.before!!, finish)
            val one = road(start, by)
            val two = road(by, end)
            val shape = one.shape + two.shape.drop(1)
            return ValhallaRoute.Result(shape, one.km + two.km, one.seconds + two.seconds, listOf(Maneuver(1, "Go.", 0, shape.lastIndex), Maneuver(4, "Arrive.", shape.lastIndex, shape.lastIndex)))
        }
        val better = JunctionRoad.improve(AcrossRoute.Routed(legs.map(::leg), legs), areas, points = listOf(start, by, finish)) { _, l -> leg(l) }
        assertEquals(distanceKm(start, finish), km(better), 1.0)
        assertTrue(better.legs[0].after!!.lat < by.lat)
    }

    /** The next area cannot go on from the new end: the legs found first, which meet. */
    @Test
    fun legsThatCannotMeetAreNotUsed() {
        val three = areas + box("far", 0.0, 34.0, 6.0, 39.0)
        val low = LatLon(38.5, 3.0)
        val other = LatLon(38.5, 3.0002)
        val legs = listOf(AreaLeg("north", 0, 0, after = valley), AreaLeg("south", 1, 0, before = valley, after = low), AreaLeg("far", 1, 1, before = low))
        fun leg(l: AreaLeg): ValhallaRoute.Result {
            if (l.before == other) throw RouteException(RouteError.NO_ROUTE, "no road")
            val r = road(l.before ?: start, l.after ?: LatLon(35.0, 3.0))
            return if (l.after == low && l.before != valley) r.copy(shape = r.shape.dropLast(1) + other) else r
        }
        val better = JunctionRoad.improve(AcrossRoute.Routed(legs.map(::leg), legs), three) { _, l -> leg(l) }
        for ((a, b) in better.parts.zipWithNext()) assertEquals(a.shape.last(), b.shape.first())
    }
}
