package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.PricedStation
import io.github.nanunic9379.rideplan.route.StationOnRide
import io.github.nanunic9379.rideplan.route.StationPrice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The price chips JSON (#743) and the zoom from which the route markers appear. */
class MapFuelPricesJsonTest {
    private fun st(id: Int, price: Double) = PricedStation(
        StationOnRide(FuelStation(LatLon(45.0, 9.0 + id / 100.0)), id.toDouble(), 0.1),
        StationPrice(id, LatLon(45.0, 9.0 + id / 100.0), price, "2026-12-21", "Q8"),
        0,
    )

    @Test
    fun onlyTheCheapestIsFlagged() {
        val json = fuelPriceJson(listOf(st(1, 1.87), st(2, 1.719), st(3, 1.899)), cheapestIds = setOf(2), comma = false)
        assertEquals(1, Regex(""""c":"1"""").findAll(json).count())
        assertEquals(2, Regex(""""c":"0"""").findAll(json).count())
        assertTrue(json.contains(""""id":2,"p":"1.719","c":"1""""))
    }

    @Test
    fun routeMarkersWaitForARoadLevelZoomButNotTheWholeRouteView() {
        // Whole-route views of a long ride sit at zoom 5-6; the markers must not show there.
        assertTrue(ROUTE_MARKER_MIN_ZOOM > 6f)
        assertTrue(ROUTE_MARKER_MIN_ZOOM < FuelMapZoomGuard.PIN)
    }
}

private object FuelMapZoomGuard { val PIN = io.github.nanunic9379.rideplan.route.FuelMap.PIN_MIN_ZOOM }
