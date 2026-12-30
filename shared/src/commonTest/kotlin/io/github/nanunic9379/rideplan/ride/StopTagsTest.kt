package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.DaySpan
import io.github.nanunic9379.rideplan.route.PricedStation
import io.github.nanunic9379.rideplan.route.RidePlanAdvisor
import io.github.nanunic9379.rideplan.route.RouteInfo
import io.github.nanunic9379.rideplan.route.StationOnRide
import io.github.nanunic9379.rideplan.route.withRefuelStop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Fuel stops have letters and are not counted in the numbers of the stops (#987). */
class StopTagsTest {
    private val fuel = StopPlan(StopPlan.Purpose.FUEL)

    private fun stop(name: String, lat: Double, plan: StopPlan? = null) = Stop(name, LatLon(lat, 12.0), plan = plan)

    private fun tags(vararg stops: Stop) = stopTags(stops.toList()).joinToString(" ") { it.text }

    @Test
    fun fuelStopsAreNotCounted() {
        assertEquals("1 A 2 B 3", tags(stop("Start", 41.0), stop("Eni", 41.2, fuel), stop("Lake", 41.4), stop("Q8", 41.6, fuel), stop("End", 42.0)))
        assertEquals("1 2 3", tags(stop("Start", 41.0), stop("Bar", 41.4, StopPlan(StopPlan.Purpose.COFFEE)), stop("End", 42.0)))
        assertEquals("", tags())
    }

    /** A ride that starts or ends at a station still has a start and a finish. */
    @Test
    fun startAndFinishKeepTheirNumber() =
        assertEquals("1 2 3", tags(stop("Eni", 41.0, fuel), stop("Lake", 41.4), stop("Q8", 42.0, fuel)))

    @Test
    fun lettersStartAgainAfterZ() {
        assertEquals("Z", StopTags.letter(25))
        assertEquals("AA", StopTags.letter(26))
        assertEquals("AB", StopTags.letter(27))
        assertEquals("AZ", StopTags.letter(51))
        assertEquals("BA", StopTags.letter(52))
        assertEquals(80, (0 until 80).map(StopTags::letter).toSet().size)
    }

    @Test
    fun theMapTellsFuelStopsApart() {
        val json = stopsJson(listOf(stop("Start", 41.0), stop("Eni", 41.2, fuel), stop("End", 42.0)))
        assertTrue(""""n":"A","f":"1","e":"0"""" in json)
        assertTrue(""""n":"2","f":"0","e":"1"""" in json)
    }

    @Test
    fun stopsAtTheSamePlaceShareOneSign() {
        val stops = listOf(stop("Home", 41.0), stop("Pass", 41.5), stop("Eni", 41.0, fuel), stop("Home", 41.0005))
        assertEquals(listOf("1·3", "2", "A", "1·3"), StopTags.signs(stops.map { it.point }, stopTags(stops)))
        assertTrue(""""n":"1·3","f":"0","e":"1","w":"1"""" in stopsJson(stops))
    }

    /** The last handle is on top: the finish of a loop stays under its start, fuel stops under the other stops. */
    @Test
    fun theHandlesFollowWhatTheMapShows() {
        val tags = StopTags.of(listOf(false, true, false, true, false, false))
        assertEquals(listOf(3, 1, 4, 2, 5, 0), StopTags.handleOrder(tags))
        assertEquals(listOf(0), StopTags.handleOrder(StopTags.of(listOf(false))))
        assertEquals(emptyList(), StopTags.handleOrder(emptyList()))
    }

    private val line = (0..10).map { LatLon(41.0 + it / 10.0, 12.0) }
    private fun ride(vararg stops: Stop) = Ride("Ride", line, stops.toList(), Ride.Source.PLANNED, route = RouteInfo(111.0, 3600.0, "cells", "d", "e"))
    private fun station(lat: Double, km: Double) = StationOnRide(FuelStation(LatLon(lat, 12.0), "Eni", null), km, 0.0)

    @Test
    fun aStationAddedToTheRideIsAFuelStop() {
        val fresh = ride(stop("Start", 41.0), stop("Lake", 41.5), stop("End", 42.0)).withRefuelStop(station(41.3, 33.0))
        assertEquals("1 A 2 3", tags(*fresh.stops.toTypedArray()))
    }

    /** The plan and the ride say the same letter for the same station; a new suggestion never repeats one. */
    @Test
    fun thePlanUsesTheLettersOfTheRide() {
        val stops = listOf(stop("Start", 41.0), stop("Eni", 41.6, fuel), stop("End", 42.0))
        val near = RidePlanAdvisor.unpriced(listOf(station(41.3, 33.0), station(41.6, 66.0)))
        fun plan(own: List<PricedStation>) = RidePlanAdvisor.plan(near, listOf(DaySpan(1, 0.0, 111.0)), 45.0, riderStops = own)
        val plan = plan(near.drop(1))
        assertEquals(listOf(33.0, 66.0), plan.stops.map { it.km })
        assertEquals(listOf("B", "A"), plan.lettered(stops).stops.map { it.letter })
        assertEquals(listOf("A", "B"), plan.lettered(stops.filter { !it.isFuel }).stops.map { it.letter })
    }
}
