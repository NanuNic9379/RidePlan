package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A ride routed one leg at a time (#989). */
class StopLegsTest {
    private fun at(i: Int) = LatLon(45.0 + i * 0.1, 9.0)
    private fun stop(i: Int, kind: Stop.Kind = Stop.Kind.STOP) = Stop("S$i", at(i), kind)
    private fun part(vararg i: Int) = ValhallaRoute.Result(i.map(::at), km = (i.size - 1) * 10.0, seconds = (i.size - 1) * 600.0, legSeconds = listOf((i.size - 1) * 600.0))
    private fun key(i: Int, options: RouteOptions = RouteOptions()) =
        LegKey("cells-1", listOf(at(i), at(i + 1)), listOf(Stop.Kind.STOP, Stop.Kind.STOP), options, "it-IT", emptyList(), null, 0, null, false, 0)

    @Test
    fun aLegGoesFromStopToStop() {
        val stops = listOf(stop(0), stop(1, Stop.Kind.VIA), stop(2), stop(3, Stop.Kind.PASS), stop(4, Stop.Kind.VIA), stop(5))
        assertEquals(listOf(0..2, 2..5), StopLegs.of(stops))
        assertEquals(listOf(0..1), StopLegs.of(listOf(stop(0, Stop.Kind.VIA), stop(1, Stop.Kind.VIA))))
    }

    @Test
    fun theLegsJoinedAreTheWholeRoad() {
        val whole = StopLegs.join(listOf(part(0, 1, 2), part(2, 3)), listOf(0..1, 1..2))
        assertEquals((0..3).map(::at), whole.shape)
        assertEquals(30.0, whole.km)
        assertEquals(listOf(1200.0, 600.0), whole.legSeconds)
        val one = part(0, 1)
        assertEquals(one, StopLegs.join(listOf(one), listOf(0..1)))
    }

    @Test
    fun aLaterLegLeavesLaterAlsoOnTheNextDay() {
        assertEquals(0, StopLegs.minutesOn(200.0))
        assertEquals(180, StopLegs.minutesOn(2 * 3600 + 55 * 60.0))
        assertEquals(165, StopLegs.minutesOn(2 * 3600 + 50 * 60.0))
        assertEquals("2026-12-28T09:00", ValhallaRoute.dateTime(20815))
        assertEquals("2026-12-28T11:00", ValhallaRoute.dateTime(20815, 120))
        assertEquals("2026-12-29T01:15", ValhallaRoute.dateTime(20815, 16 * 60 + 15))
    }

    @Test
    fun aLegIsFoundAgainOnlyForTheSameQuestion() {
        val cache = RoadCache<LegKey>()
        cache.put(key(0), part(0, 1))
        assertNotNull(cache.get(key(0)))
        assertNull(cache.get(key(1)))
        assertNull(cache.get(key(0, RouteOptions(avoidTolls = true))))
        cache.clear()
        assertNull(cache.get(key(0)))
    }

    @Test
    fun theLegsNotUsedForLongestAreDropped() {
        val cache = RoadCache<LegKey>(maxPoints = 5)
        cache.put(key(0), part(0, 1))
        cache.put(key(1), part(1, 2))
        cache.get(key(0))
        cache.put(key(2), part(2, 3))
        assertNull(cache.get(key(1)))
        assertNotNull(cache.get(key(0)))
        assertNotNull(cache.get(key(2)))
        // Put again: still counted once.
        cache.put(key(2), part(2, 3))
        assertNotNull(cache.get(key(0)))
        assertNotNull(cache.get(key(2)))
    }

    @Test
    fun theRoadSoFarIsInRideOrder() {
        val seen = ArrayList<List<List<LatLon>>>()
        val road = RoadSoFar { seen += it }
        val a = listOf(at(0), at(1)); val b = listOf(at(1), at(2)); val c = listOf(at(2), at(3)); val d = listOf(at(1), at(3))
        road.found(1, 0, c)
        road.found(0, 0, a)
        road.found(0, 1, b)
        // The same again shows nothing new. A junction moved: the next area still starts from the old one, so it goes until found again.
        road.found(0, 0, a)
        road.found(0, 1, d)
        road.found(1, 0, c.drop(1) + at(4))
        assertEquals(listOf(listOf(c), listOf(a, c), listOf(a, b, c), listOf(a, d), listOf(a, d, listOf(at(3), at(4)))), seen)
    }
}
