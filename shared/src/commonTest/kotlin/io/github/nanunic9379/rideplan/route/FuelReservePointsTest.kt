package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FuelReservePointsTest {
    private fun st(id: Int, km: Double, price: Double) = PricedStation(
        StationOnRide(FuelStation(LatLon(45.0, 9.0 + km / 100)), km, 0.1),
        StationPrice(id, LatLon(45.0, 9.0 + km / 100), price, "2026-12-21", "Q8"),
        0,
    )

    // a station every 10 km, price falls with the id
    private val all = (1..120).map { st(it, it * 10.0, 1.9 - (it % 7) * 0.01) }

    @Test
    fun fuelCoveringTheRideShowsNothing() {
        assertTrue(FuelReservePoints.windows(all, 300.0, 400.0, 340.0).isEmpty())
    }

    @Test
    fun firstWindowIsJustBeforeTheReservePoint() {
        val w = FuelReservePoints.windows(all, 1000.0, 200.0, 300.0).first()
        assertEquals(200.0, w.reserveKm)
        assertTrue(w.stations.all { it.km in 170.0..200.0 })
        assertTrue(w.best in w.stations)
        assertEquals(w.stations.minOf { it.price.perLitre }, w.best.price.perLitre)
    }

    @Test
    fun nextReservePointFollowsTheAssumedRefuel() {
        val ws = FuelReservePoints.windows(all, 1000.0, 200.0, 300.0)
        assertEquals(ws[0].best.km + 300.0, ws[1].reserveKm)
        assertTrue(ws.size in 3..4)
        assertTrue(ws.zipWithNext().all { (a, b) -> b.best.km > a.best.km })
    }

    @Test
    fun noStationInTheWindowUsesTheClosestBefore() {
        val few = listOf(st(1, 100.0, 1.8), st(2, 400.0, 1.7))
        val w = FuelReservePoints.windows(few, 350.0, 200.0, 300.0).first()
        assertEquals(listOf(1), w.stations.map { it.price.id })
    }

    @Test
    fun noStationsGivesNoWindows() {
        assertTrue(FuelReservePoints.windows(emptyList(), 500.0, 100.0, 300.0).isEmpty())
    }
}
