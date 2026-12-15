package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RouteMatchTest {
    /** A winding road of [n] fixes about 100 m apart, starting at [lat], [lon]. */
    private fun road(n: Int = 60, lat: Double = 45.0, lon: Double = 9.0): List<LatLon> =
        (0 until n).map { i -> LatLon(lat + i * 0.0007, lon + i * 0.0006 + 0.002 * sin(i / 6.0)) }

    @Test
    fun resamplesEveryStep() {
        val r = RouteMatch.resample(road(), 40.0)
        val gaps = r.zipWithNext { a, b -> distanceKm(a, b) * 1000 }
        assertTrue(gaps.dropLast(1).all { it in 30.0..41.0 }, gaps.toString())
        assertTrue(r.size > 100)
    }

    @Test
    fun sameRoadWithAnotherSamplingAndSmallOffset() {
        val a = road()
        // Every other fix, about 20 m to the side.
        val b = a.filterIndexed { i, _ -> i % 2 == 0 }.map { LatLon(it.lat + 0.0002, it.lon) }
        assertTrue(RouteMatch.same(a, b))
        assertTrue(RouteMatch.same(b, a))
    }

    @Test
    fun reverseDirectionIsTheSameRoad() {
        val a = road()
        assertTrue(RouteMatch.same(a, a.reversed()))
    }

    @Test
    fun differentRoadDoesNotMatch() {
        val a = road()
        // Parallel, about 1 km away.
        assertFalse(RouteMatch.same(a, a.map { LatLon(it.lat + 0.009, it.lon) }))
        // Far away: the bounding boxes do not even touch.
        assertFalse(RouteMatch.same(a, road(lat = 46.0)))
    }

    @Test
    fun shortPieceDoesNotMatchTheLongRide() {
        val a = road()
        val piece = a.take(20)
        assertFalse(RouteMatch.same(a, piece))
        assertFalse(RouteMatch.same(piece, a))
    }

    @Test
    fun partialOverlapBelowEightyPercentDoesNotMatch() {
        val a = road()
        // The first 60% of the road, then another way.
        val b = a.take(36) + (1..24).map { i -> LatLon(a[35].lat - i * 0.0007, a[35].lon + i * 0.0006) }
        assertFalse(RouteMatch.same(a, b))
    }

    @Test
    fun mostlyTheSameRoadWithADetourStillMatches() {
        val a = road(100)
        // A detour of 10% of the points.
        val b = a.take(45) + (1..10).map { i -> LatLon(a[44].lat + 0.004, a[44].lon + i * 0.0003) } + a.drop(55)
        assertTrue(RouteMatch.same(a, b))
    }

    @Test
    fun tooShortATrackNeverMatches() {
        val a = road(3)
        assertFalse(RouteMatch.same(a, a))
        assertEquals(0.0, RouteMatch.score(RouteMatch.Road(a), RouteMatch.Road(road())))
    }
}
