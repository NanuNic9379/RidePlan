package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RouteStateTest {
    private val asked = Ride(name = "Lake", track = emptyList(), stops = listOf(Stop("A", LatLon(45.0, 9.0)), Stop("B", LatLon(46.0, 9.0))), source = Ride.Source.PLANNED)
    private val moved = asked.copy(stops = asked.stops.reversed())

    @Test
    fun aRideRenamedOrWithAnotherDayStillGetsItsError() {
        assertTrue(RouteState.isAbout(asked.copy(name = "Lake Como", date = 20_000), asked, RouteState.Checking))
    }

    @Test
    fun anotherRideOrNoneDoesNot() {
        assertFalse(RouteState.isAbout(moved, asked, RouteState.Checking))
        assertFalse(RouteState.isAbout(null, asked, RouteState.Checking))
    }

    @Test
    fun aDownloadThatEndsCountsForTheEditedRide() {
        val state = RouteState.Downloading(AreasDownload(emptyList(), emptyList()), 0)
        assertTrue(RouteState.isAbout(moved, asked, state))
        assertFalse(RouteState.isAbout(null, asked, state))
    }
}
