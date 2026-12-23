package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StopWindowsTest {
    private fun stops(n: Int) = List(n) { Stop("S$it", LatLon(45.0 + it * 0.01, 9.0 + it * 0.01)) }

    /** A fake engine with the real 50 locations limit: it fails like Valhalla error 150 above it. */
    private fun engine(requests: MutableList<Int>): (List<Stop>, Boolean) -> ValhallaRoute.Result = { part, _ ->
        val json = ValhallaRoute.request(part)
        val sent = Regex("\"lat\"").findAll(json).count()
        requests += sent
        check(sent <= 50) { "code=150 Exceeded max locations of 50" }
        val shape = part.map { it.point }
        ValhallaRoute.Result(shape, km = (part.size - 1).toDouble(), seconds = (part.size - 1) * 60.0)
    }

    @Test
    fun normalRidesAreRoutedInOneRequest() {
        val sent = mutableListOf<Int>()
        val result = StopWindows.compute(stops(12), route = engine(sent))
        assertEquals(listOf(12), sent)
        assertEquals(12, result.shape.size)
    }

    @Test
    fun ridesWithManyStopsAreRoutedInWindowsAndJoined() {
        for (n in listOf(30, 60, 100)) {
            val sent = mutableListOf<Int>()
            val list = stops(n)
            val result = StopWindows.compute(list, route = engine(sent))
            assertTrue(sent.all { it <= StopWindows.MAX_STOPS }, "$n: $sent")
            assertEquals(list.map { it.point }, result.shape, "$n")
            assertEquals((n - 1).toDouble(), result.km, 1e-6, "$n")
        }
    }

    @Test
    fun windowsShareTheirBoundaryStopAndCoverEverything() {
        val w = StopWindows.windows(100)
        assertEquals(0, w.first().first)
        assertEquals(99, w.last().last)
        w.zipWithNext().forEach { (a, b) -> assertEquals(a.last, b.first) }
    }

    @Test
    fun withoutWindowingMoreThanFiftyStopsFailInTheEngine() {
        val failed = runCatching { engine(mutableListOf())(stops(60), true) }.isFailure
        assertTrue(failed)
    }

    /**
     * The path RouteService takes for a ride across two areas (#843): each area's leg (with its
     * hidden junctions) is windowed, and a window the engine finds too long is split again with
     * a seam. No request, at any step, may carry more than the engine's 50 locations.
     */
    @Test
    fun noRequestExceedsTheEngineLimitAcrossTwoAreasWithSeams() {
        val all = stops(130)
        val junction = LatLon(45.0 + 64.5 * 0.01, 9.0 + 64.5 * 0.01)
        val legs = listOf(AreaLeg("a", 0, 64, after = junction), AreaLeg("b", 65, 129, before = junction))
        val sent = mutableListOf<Int>()
        fun tooLong(part: List<Stop>) = part.first().point.lat.let { a -> part.last().point.lat - a > 0.12 }
        val parts = legs.mapIndexed { i, leg ->
            StopWindows.compute(leg.stops(all)) { window, isFirst ->
                LongRoute.compute(
                    stops = window,
                    isDistanceLimit = { it.message.orEmpty().contains("code=154") },
                    startHeading = if (isFirst && i == 0) 90.0 else null,
                ) { part, _ ->
                    val count = Regex("\"lat\"").findAll(ValhallaRoute.request(part)).count()
                    sent += count
                    check(count <= 50) { "code=150 Exceeded max locations of 50" }
                    check(!tooLong(part)) { "code=154 Path distance exceeds the max distance limit" }
                    ValhallaRoute.Result(part.map { it.point }, km = (part.size - 1).toDouble(), seconds = (part.size - 1) * 60.0)
                }
            }
        }
        val joined = CrossArea.join(parts, legs)
        assertTrue(sent.isNotEmpty() && sent.all { it <= 50 }, "$sent")
        assertTrue(joined.shape.size >= all.size)
    }
}
