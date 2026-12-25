package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.RouteInfo
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

class SharePreviewKmTest {
    private fun near(expected: Double, actual: Double) = assertTrue(abs(expected - actual) < 0.05, "$actual instead of $expected")

    // 0.01° of latitude ≈ 1.112 km, so ten steps are a known line.
    private val line = (0..10).map { LatLon(40.0 + it * 0.01, 16.0) }

    @Test
    fun trackIsSummedInKm() {
        val ride = Ride("r", line, listOf(Stop("A", line.first()), Stop("B", line.last())), Ride.Source.GPX)
        val preview = SharePreview.of(ride, emptyList(), trimEnds = false)
        near(distanceKm(line.first(), line.last()), preview.km)
        near(11.12, preview.km)
    }

    @Test
    fun plannedRideUsesRoadLengthLessTheCutEnds() {
        // Stops only (the road is not in the ride): crow-fly would be far shorter than the road.
        val ride = Ride("r", emptyList(), listOf(Stop("A", line.first()), Stop("B", line.last())), Ride.Source.PLANNED, route = RouteInfo(331.0, 18000.0, "it", "2026-12-01", "test"))
        val preview = SharePreview.of(ride, emptyList(), trimEnds = true)
        near(331.0 - 2.0, preview.km)
    }

    @Test
    fun plannedRideWithoutCutKeepsRoadLength() {
        val ride = Ride("r", emptyList(), listOf(Stop("A", line.first()), Stop("B", line.last())), Ride.Source.PLANNED, route = RouteInfo(331.0, 18000.0, "it", "2026-12-01", "test"))
        near(331.0, SharePreview.of(ride, emptyList(), trimEnds = false).km)
    }
}
