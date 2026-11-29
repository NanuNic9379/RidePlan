package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.RouteInfo
import kotlin.test.Test
import kotlin.test.assertEquals

class RideRouteChoicesTest {
    private fun route(km: Double) = Ride(
        name = "Test",
        track = emptyList(),
        stops = emptyList(),
        source = Ride.Source.PLANNED,
        route = RouteInfo(km, km * 100, "region", "2026-01-01", "test"),
    )

    @Test
    fun selectedAlternativeKeepsItsOriginalPosition() {
        val first = route(10.0)
        val second = route(12.0)
        val third = route(15.0)
        val selected = third.copy(routeAlternatives = listOf(first, second), routeChoiceIndex = 2)

        assertEquals(listOf(10.0, 12.0, 15.0), selected.routeChoicesInStableOrder().map { it.route?.km })
    }

    @Test
    fun outOfRangeSelectionFallsBackToLastAvailableChoice() {
        val first = route(10.0)
        val second = route(12.0)
        val selected = first.copy(routeAlternatives = listOf(second), routeChoiceIndex = 99)

        assertEquals(listOf(12.0, 10.0), selected.routeChoicesInStableOrder().map { it.route?.km })
    }
}
