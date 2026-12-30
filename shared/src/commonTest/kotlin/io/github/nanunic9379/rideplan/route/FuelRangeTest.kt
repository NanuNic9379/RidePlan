package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FuelRangeTest {
    private fun at(km: Double) = StationOnRide(FuelStation(LatLon(45.0, 9.0 + km / 100)), km, 0.1)

    @Test
    fun rangeShrinksWithKmRiddenAndRefuelResets() {
        val r = RangeLeft(200.0)
        assertEquals(170.0, r.leftKm, 1e-9)
        r.add(100.0)
        assertEquals(70.0, r.leftKm, 1e-9)
        r.add(-5.0)
        assertEquals(70.0, r.leftKm, 1e-9)
        r.add(500.0)
        assertEquals(0.0, r.leftKm, 1e-9)
        r.refuel()
        assertEquals(170.0, r.leftKm, 1e-9)
    }

    @Test
    fun aFillUpTakenBackLeavesTheTankOfBeforeLessTheKmSince() {
        val r = RangeLeft(200.0)
        r.add(100.0)
        r.refuel()
        r.add(10.0)
        r.undoRefuel()
        assertEquals(60.0, r.leftKm, 1e-9)
        // Once only.
        r.undoRefuel()
        assertEquals(60.0, r.leftKm, 1e-9)
        // Filled by mistake just before the trip: the tank had 25 km, 10 of them ridden since.
        val before = RangeLeft(200.0)
        before.add(10.0)
        before.undoRefuel(25.0)
        assertEquals(15.0, before.leftKm, 1e-9)
    }

    @Test
    fun theTripStartsFromTheEstimateOfTheBikeNotAFullTank() {
        // The widget says 90 km left: the Ride Display agrees, and a fill-up during the ride gives the full 85% back.
        val r = RangeLeft(200.0, startLeftKm = 90.0)
        assertEquals(90.0, r.leftKm, 1e-9)
        r.add(30.0)
        assertEquals(60.0, r.leftKm, 1e-9)
        r.add(100.0)
        assertEquals(0.0, r.leftKm, 1e-9)
        r.refuel()
        assertEquals(170.0, r.leftKm, 1e-9)
    }

    @Test
    fun anEstimateAboveTheTankIsCappedAndNoEstimateMeansFull() {
        assertEquals(170.0, RangeLeft(200.0, startLeftKm = 999.0).leftKm, 1e-9)
        assertEquals(0.0, RangeLeft(200.0, startLeftKm = -4.0).leftKm, 1e-9)
        assertEquals(170.0, RangeLeft(200.0, startLeftKm = null).leftKm, 1e-9)
    }

    @Test
    fun noWarningWhenTheFinishIsInReach() {
        assertNull(FuelRange.warning(listOf(at(50.0)), 100.0, 60.0, 50.0))
    }

    @Test
    fun warnsAtTheLastStationBeforeALongStretch() {
        // 40 km of range, station 3 km ahead, then 70 km to the next one.
        val stations = listOf(at(103.0), at(173.0))
        val w = assertNotNull(FuelRange.warning(stations, 300.0, 100.0, 40.0))
        assertEquals(103.0, w.station.km)
        assertEquals(3.0, w.toStationKm, 1e-9)
        assertEquals(70.0, w.gapKm, 1e-9)
        assertTrue(!w.toFinish)
    }

    @Test
    fun skipsToTheFarthestReachableStation() {
        val stations = listOf(at(105.0), at(125.0), at(190.0))
        // 30 km left: the one at 125 is out of the 10 km window, so nothing yet.
        assertNull(FuelRange.warning(stations, 300.0, 100.0, 30.0))
        // At 118 km, 12 km left: the last reachable is 125 (7 km), after it 65 km.
        val w = assertNotNull(FuelRange.warning(stations, 300.0, 118.0, 12.0))
        assertEquals(125.0, w.station.km)
        assertEquals(65.0, w.gapKm, 1e-9)
    }

    @Test
    fun lastStationBeforeTheFinish() {
        val w = assertNotNull(FuelRange.warning(listOf(at(105.0)), 200.0, 100.0, 20.0))
        assertTrue(w.toFinish)
        assertEquals(95.0, w.gapKm, 1e-9)
    }

    @Test
    fun noStationInReachOffersTheNearest() {
        val w = assertNotNull(FuelRange.warning(listOf(at(108.0), at(150.0)), 300.0, 100.0, 5.0))
        assertEquals(108.0, w.station.km)
    }

    @Test
    fun noWarningWithoutStationsAheadOrWhenStillFar() {
        assertNull(FuelRange.warning(listOf(at(90.0)), 300.0, 100.0, 5.0))
        assertNull(FuelRange.warning(emptyList(), 300.0, 100.0, 5.0))
        assertNull(FuelRange.warning(listOf(at(150.0)), 300.0, 100.0, 60.0))
    }

    @Test
    fun stationGoesBetweenTheStopsItFallsBetween() {
        fun s(n: String) = Stop(n, LatLon(0.0, 0.0))
        val remaining = listOf(s("a"), s("b"), s("finish"))
        val st = s("fuel")
        assertEquals(listOf("fuel", "a", "b", "finish"), FuelRange.withStation(remaining, listOf(5000.0, 9000.0, 20000.0), st, 1000.0).map { it.name })
        assertEquals(listOf("a", "fuel", "b", "finish"), FuelRange.withStation(remaining, listOf(5000.0, 9000.0, 20000.0), st, 6000.0).map { it.name })
        assertEquals(listOf("a", "b", "fuel", "finish"), FuelRange.withStation(remaining, listOf(5000.0, 9000.0, 20000.0), st, 30000.0).map { it.name })
        assertEquals(listOf("fuel", "finish"), FuelRange.withStation(listOf(s("finish")), listOf(20000.0), st, 100.0).map { it.name })
    }
}
