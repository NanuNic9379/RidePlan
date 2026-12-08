package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LoopRideTest {
    private val como = LatLon(45.81, 9.08)

    private fun length(line: List<LatLon>) = line.zipWithNext().sumOf { (a, b) -> distanceKm(a, b) }

    /** A fake engine: the road is [factor] times the straight lines (plus [grow] per km squared). */
    private fun road(factor: Double, grow: Double = 0.0, kmh: Double = 50.0): (List<LatLon>) -> LoopAttempt = { points ->
        val straight = length(points)
        val km = factor * straight + grow * straight * straight
        LoopAttempt.Routed(km, km / kmh * 3600, points)
    }

    @Test
    fun destinationIsThatFarAway() {
        val p = LoopGeometry.destination(como, 77.0, 42.0)
        assertEquals(42.0, distanceKm(como, p), 0.2)
        val north = LoopGeometry.destination(como, 0.0, 10.0)
        assertTrue(north.lat > como.lat)
        assertEquals(como.lon, north.lon, 1e-6)
    }

    @Test
    fun waypointsSitOnACircleThroughTheStart() {
        val radius = 20.0
        val bearing = 120.0
        val centre = LoopGeometry.destination(como, bearing, radius)
        val points = LoopGeometry.waypoints(como, radius, bearing)
        assertEquals(LoopSearch.WAYPOINTS, points.size)
        points.forEach { assertEquals(radius, distanceKm(centre, it), 0.2) }
        // Start, waypoints and back: about the polygon the factor stands for.
        val perimeter = length(listOf(como) + points + como)
        assertEquals(radius * LoopGeometry.perimeterFactor(), perimeter, perimeter * 0.01)
        // The square inscribed in a circle: 4 sides of r·√2.
        assertEquals(4 * kotlin.math.sqrt(2.0), LoopGeometry.perimeterFactor(3), 1e-9)
    }

    @Test
    fun radiusGivesTheLengthBack() {
        for (curves in Curves.entries) {
            val r = LoopGeometry.radiusFor(150.0, curves)
            assertEquals(150.0, r * LoopGeometry.roadFactor(curves) * LoopGeometry.perimeterFactor(), 1e-9)
        }
        // Curvier roads wind more: a smaller circle for the same km.
        assertTrue(LoopGeometry.radiusFor(150.0, Curves.MAX) < LoopGeometry.radiusFor(150.0, Curves.NORMAL))
    }

    @Test
    fun bearingsAreSpreadAndTurned() {
        assertEquals(listOf(0.0, 120.0, 240.0), LoopGeometry.bearings(3))
        assertEquals(listOf(60.0, 180.0, 300.0), LoopGeometry.bearings(3, 60.0))
        assertEquals(listOf(330.0, 90.0, 210.0), LoopGeometry.bearings(3, -30.0))
    }

    @Test
    fun radiusIsCorrectedByWhatIsMissing() {
        assertEquals(15.0, LoopFit.nextRadius(10.0, 150.0, 100.0), 1e-9)
        assertEquals(7.5, LoopFit.nextRadius(10.0, 150.0, 200.0), 1e-9)
        // Never more than twice or half at once.
        assertEquals(20.0, LoopFit.nextRadius(10.0, 150.0, 10.0), 1e-9)
        assertEquals(5.0, LoopFit.nextRadius(10.0, 150.0, 1000.0), 1e-9)
        assertEquals(20.0, LoopFit.nextRadius(10.0, 150.0, 0.0), 1e-9)
    }

    @Test
    fun withinFifteenPercent() {
        assertTrue(LoopFit.within(150.0, 170.0))
        assertTrue(LoopFit.within(150.0, 130.0))
        assertTrue(!LoopFit.within(150.0, 175.0))
        assertTrue(!LoopFit.within(150.0, 0.0))
        assertEquals(0.1, LoopFit.error(100.0, 110.0), 1e-9)
    }

    @Test
    fun outAndBackIsHalfRiddenTwice() {
        val far = LoopGeometry.destination(como, 45.0, 10.0)
        val overlap = LoopGeometry.overlap(listOf(como, far, como))
        assertTrue(overlap in 0.4..0.55, "overlap $overlap")
    }

    @Test
    fun aRealLoopIsNotRiddenTwice() {
        val square = listOf(como) + LoopGeometry.waypoints(como, 5.0, 90.0) + como
        val overlap = LoopGeometry.overlap(square)
        assertTrue(overlap < 0.05, "overlap $overlap")
    }

    @Test
    fun similarityTellsTheSameLoop() {
        val a = listOf(como) + LoopGeometry.waypoints(como, 10.0, 0.0) + como
        val b = listOf(como) + LoopGeometry.waypoints(como, 10.0, 180.0) + como
        assertEquals(1.0, LoopGeometry.similarity(a, a), 1e-9)
        assertTrue(LoopGeometry.similarity(a, b) < 0.2)
    }

    @Test
    fun aHundredFiftyKmLoopEndsWithinFifteenPercent() {
        // The issue's "done when": a 150 km request returns loops within 15%.
        val outcome = LoopSearch.run(como, LoopTarget.Distance(150.0), Curves.NORMAL, route = road(1.6))
        val loops = (outcome as LoopOutcome.Found).loops
        assertEquals(LoopSearch.CANDIDATES, loops.size)
        loops.forEach { assertTrue(abs(it.km / 150.0 - 1) <= LoopFit.TOLERANCE, "km ${it.km}") }
        // Each loop starts and ends where asked.
        loops.forEach { assertEquals(como, it.points.first()); assertEquals(como, it.points.last()) }
    }

    @Test
    fun aRoadThatGrowsFasterStillFits() {
        val outcome = LoopSearch.run(como, LoopTarget.Distance(150.0), Curves.MORE, route = road(1.1, grow = 0.004))
        val loops = (outcome as LoopOutcome.Found).loops
        assertTrue(loops.isNotEmpty())
        loops.forEach { assertTrue(LoopFit.within(150.0, it.km), "km ${it.km}") }
    }

    @Test
    fun aTimeIsMatchedByTime() {
        // Slower roads than guessed: the circle shrinks until the ride takes about two hours.
        val outcome = LoopSearch.run(como, LoopTarget.Duration(120.0), Curves.NORMAL, route = road(1.4, kmh = 40.0))
        val loops = (outcome as LoopOutcome.Found).loops
        loops.forEach { assertTrue(LoopFit.within(120.0, it.seconds / 60), "minutes ${it.seconds / 60}") }
    }

    @Test
    fun noDataGivesNotCoveredAfterSmallerCircles() {
        val tried = ArrayList<List<LatLon>>()
        val outcome = LoopSearch.run(como, LoopTarget.Distance(150.0), Curves.NORMAL) { tried += it; LoopAttempt.NotCovered }
        assertEquals(LoopOutcome.NotCovered, outcome)
        assertEquals(LoopSearch.MAX_ATTEMPTS, tried.size)
        // Each retry in the same direction is a smaller circle.
        val reach = tried.take(LoopSearch.MAX_ADJUST + 1).map { pts -> pts.maxOf { distanceKm(como, it) } }
        assertTrue(reach.zipWithNext().all { (a, b) -> b < a }, "reach $reach")
    }

    @Test
    fun noRoadGivesNoRoute() {
        assertEquals(LoopOutcome.NoRoute, LoopSearch.run(como, LoopTarget.Distance(150.0), Curves.NORMAL) { LoopAttempt.Failed })
    }

    @Test
    fun progressCountsTheEngineCalls() {
        val seen = ArrayList<Int>()
        LoopSearch.run(como, LoopTarget.Distance(150.0), Curves.NORMAL, progress = { seen += it }, route = road(1.3))
        assertEquals((1..seen.size).toList(), seen)
        assertTrue(seen.size <= LoopSearch.MAX_ATTEMPTS)
    }

    @Test
    fun aCancelledSearchStops() {
        var calls = 0
        LoopSearch.run(como, LoopTarget.Distance(150.0), Curves.NORMAL, isActive = { calls < 2 }) { calls++; LoopAttempt.Failed }
        assertEquals(2, calls)
    }

    @Test
    fun waypointsOnlyPassNear() {
        val points = listOf(como) + LoopGeometry.waypoints(como, 10.0, 0.0) + como
        assertEquals(
            listOf(Stop.Kind.STOP, Stop.Kind.PASS, Stop.Kind.PASS, Stop.Kind.PASS, Stop.Kind.STOP),
            LoopSearch.stops(points).map { it.kind },
        )
    }

    @Test
    fun pickDropsTheSameLoopAndFarOffOnes() {
        val shape = listOf(como) + LoopGeometry.waypoints(como, 10.0, 0.0) + como
        val other = listOf(como) + LoopGeometry.waypoints(como, 10.0, 180.0) + como
        fun loop(s: List<LatLon>, error: Double) = LoopCandidate(s, 150 * (1 + error), 0.0, s, error, 0.0)
        val picked = LoopSearch.pick(listOf(loop(shape, 0.12), loop(shape, 0.02), loop(other, 0.5)))
        // The same roads twice: only the closer one; and 50% off goes when a good one exists.
        assertEquals(listOf(0.02), picked.map { it.error })
        // With nothing within the tolerance, the closest ones are still offered.
        assertEquals(2, LoopSearch.pick(listOf(loop(shape, 0.4), loop(other, 0.5))).size)
    }
}
