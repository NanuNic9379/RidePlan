package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.FuelReservePoints
import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.RouteInfo
import io.github.nanunic9379.rideplan.route.StationOnRide
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RideDaysPlanTest {
    private val barletta = LatLon(41.32, 16.28)

    /** 2027-04-15 10:00 UTC, the phone in Italy in summer time. */
    private val spring = PlanClock(1_807_783_200_000, 120)

    private fun between(a: LatLon, b: LatLon, n: Int) =
        (0..n).map { LatLon(a.lat + (b.lat - a.lat) * it / n + 3.0 * sin(3.14159 * it / n), a.lon + (b.lon - a.lon) * it / n) }

    private fun ride(to: LatLon, km: Double, hours: Double, stops: Int, pause: Int = 0): Ride {
        val line = between(barletta, to, 2000)
        val at = (0..stops).map { i ->
            val plan = if (i == 0) StopPlan(time = 9 * 60) else if (i == 1 && pause > 0) StopPlan(pauseMinutes = pause) else null
            Stop("S$i", line[2000 * i / stops], Stop.Kind.STOP, plan = plan)
        }
        return Ride(
            name = "far", track = line, stops = at, source = Ride.Source.PLANNED,
            route = RouteInfo(km, hours * 3600, "it", "2027-04-01", "valhalla"),
        )
    }

    private fun plan(ride: Ride) = rideDaysPlan(ride, SplitPrefs(), PlanInputs(clock = spring))

    @Test
    fun aRideToTheFarEastReadsTheClockOfEachPlace() {
        val r = ride(LatLon(48.5, 135.1), 12051.0, 142.87, 40)
        val p = plan(r)
        val proposal = assertNotNull(p.proposal)
        assertTrue(proposal.days in 21..23, "${proposal.days}")
        val days = assertNotNull(p.planned).days
        // Evening arrivals before an evening sunset, to the far end.
        days.forEach { assertTrue(assertNotNull(it.sunsetMinutes) in 17 * 60..22 * 60, "day ${it.day}: ${it.sunsetMinutes}") }
        assertTrue(proposal.endsInLight)
    }

    @Test
    fun aRideAtHomeReadsThePhonesClock() {
        val rome = barletta
        for (place in listOf(LatLon(45.07, 7.69), LatLon(40.35, 18.17), LatLon(48.2, 16.4))) {
            assertEquals(0, SolarTimes.clockShiftMinutes(place, rome, 120))
        }
        // Spain and Galicia keep their own civil time, far from the solar one.
        assertEquals(0, SolarTimes.clockShiftMinutes(LatLon(42.9, -8.5), LatLon(40.4, -3.7), 120))
        assertEquals(8 * 60, SolarTimes.clockShiftMinutes(LatLon(48.5, 135.1), barletta, 120))
        // A ride that is all far away, planned from home.
        assertEquals(5 * 60, SolarTimes.clockShiftMinutes(LatLon(56.0, 93.0), LatLon(55.0, 90.0), 60))
    }

    @Test
    fun theLightIsSaidOnlyWhenEveryDayKeepsItsOwnPauses() {
        val to = LatLon(52.5, 13.4)
        assertTrue(assertNotNull(plan(ride(to, 1800.0, 24.0, 4)).proposal).endsInLight)
        // Nine hours at one stop: that day ends late, however the other days go.
        val late = plan(ride(to, 1800.0, 24.0, 4, pause = 9 * 60))
        assertFalse(assertNotNull(late.proposal).endsInLight)
    }

    @Test
    fun theEndsAloneAreTheEndsOfTheDays() {
        val r = ride(LatLon(48.5, 135.1), 12051.0, 142.87, 40)
        val cap = SplitSuggestion.capFor(r, 24)
        assertEquals(Stages.split(r, cap).map { it.endKm }, Stages.dayEndsKm(r, cap, emptyList(), Stages.Road(r)))
    }

    @Test
    fun aLongRideHasAllItsReservePoints() {
        val stations = (1..1200).map { StationOnRide(FuelStation(barletta), it * 15.0, 0.1) }
        val refills = FuelReservePoints.refills(stations, 18000.0, 150.0, 150.0)
        assertTrue(refills.size > 100 && refills.last().first > 17800, "${refills.size}")
    }
}
