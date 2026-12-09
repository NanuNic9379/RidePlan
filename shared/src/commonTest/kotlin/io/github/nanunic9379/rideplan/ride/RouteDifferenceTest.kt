package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.Engine
import io.github.nanunic9379.rideplan.profile.forBike
import io.github.nanunic9379.rideplan.route.Curves
import io.github.nanunic9379.rideplan.route.Polyline
import io.github.nanunic9379.rideplan.route.RouteInfo
import io.github.nanunic9379.rideplan.route.RouteOptions
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A received ride that computes differently from the sender's (#105). */
class RouteDifferenceTest {
    private val stops = listOf(
        Stop("Matera", LatLon(40.6667, 16.6043)),
        Stop("Bari", LatLon(41.1171, 16.8719)),
    )
    private val asked = RouteOptions(Curves.NORMAL)

    private fun routed(km: Double, options: RouteOptions = asked, data: String = "cells-20261101") = Ride(
        "Motorway ride", listOf(stops[0].point, stops[1].point), stops, Ride.Source.PLANNED,
        route = RouteInfo(km, km * 40, data, "2026-11-01", "valhalla 3", options),
        sharedOptions = asked,
    )

    /** What the receiver's phone does: compute the road again with its own data and bike. */
    private fun Ride.computed(km: Double, options: RouteOptions = asked, data: String = "cells-20261101") =
        copy(track = line, route = RouteInfo(km, km * 40, data, "2026-11-01", "valhalla 3", options))

    private fun receive(sender: Ride): Ride = RideLink.decode(RideLink.encode(sender, sender.sharedOptions)).ride

    @Test
    fun linkRoundTripCarriesSenderRoute() {
        val got = receive(routed(112.34, asked.forBike(Bike("b", "Vespa", engine = Engine.UP_TO_150))))
        val sent = assertNotNull(got.sent)
        assertEquals(112.3, sent.route.km)
        assertEquals("cells-20261101", sent.route.dataId)
        assertTrue(sent.route.noMotorways)
        assertEquals(stops.map { it.point to it.kind }, sent.stops)
        assertEquals(RideLink.optionsCode(asked), sent.options?.let(RideLink::optionsCode))
        // Still a stops-only link: the receiver computes the road.
        assertTrue(got.needsRoute)
    }

    @Test
    fun senderCodeRoundTrip() {
        val s = RideLink.SenderRoute(87.0, "cells-alps-1+cells-2", noMotorways = false)
        assertEquals(s, RideLink.parseSender(RideLink.senderCode(s)))
        assertEquals("87", RideLink.senderCode(s).substringBefore('\u001f'))
        assertEquals(RideLink.SenderRoute(5.5), RideLink.parseSender(RideLink.senderCode(RideLink.SenderRoute(5.5))))
        // Nonsense or tampering is ignored, never an error.
        assertNull(RideLink.parseSender("abc"))
        assertNull(RideLink.parseSender("-3"))
        assertNull(RideLink.parseSender("1e9"))
        assertNull(RideLink.parseSender(""))
    }

    /** Old links (no check value, fewer fields) still open and never warn. */
    @Test
    fun oldLinkWithoutSenderRoute() {
        val old = listOf("1", "Old", "MAX", Polyline.encode(stops.map { it.point }, 5), "A\u001fB", "").joinToString("\n")
        val link = RideLink.PREFIX + Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(old.encodeToByteArray())
        val got = RideLink.decode(link).ride
        assertNull(got.sent)
        assertNull(RouteDifference.of(got.computed(300.0)))
        // A ride without a computed road sends no check value either.
        val plain = RideLink.decode(RideLink.encode(Ride(null, emptyList(), stops, Ride.Source.GOOGLE_LINK))).ride
        assertNull(plain.sent)
    }

    /** Older apps read the fields by position: the check value comes after all of them. */
    @Test
    fun checkValueIsTheLastField() {
        val link = RideLink.encode(routed(100.0))
        val fields = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(link.substringAfter('#')).decodeToString().split('\n')
        assertEquals(RideLink.SENDER_FIELD + 1, fields.size)
        assertEquals("", fields[RideLink.GROUP_FIELD])
        assertTrue(fields[RideLink.SENDER_FIELD].startsWith("100"))
    }

    /** The "done when" of #105: a 125 cc default bike opening a motorway ride. */
    @Test
    fun smallBikeOnMotorwayRide() {
        val got = receive(routed(68.0))
        val small = Bike("b", "125", engine = Engine.UP_TO_150)
        val diff = assertNotNull(RouteDifference.of(got.computed(91.0, got.sharedOptions!!.forBike(small))))
        assertEquals(RouteDifference.Reason.OWN_SMALL_BIKE, diff.reason)
        assertEquals(68.0, diff.senderKm)
        assertEquals(23.0, diff.diffKm, 1e-9)
    }

    @Test
    fun senderSmallBike() {
        val got = receive(routed(91.0, asked.forBike(Bike("b", "125", engine = Engine.UP_TO_150))))
        assertEquals(RouteDifference.Reason.SENDER_SMALL_BIKE, RouteDifference.of(got.computed(68.0))?.reason)
    }

    @Test
    fun sameRoadNoWarning() {
        val got = receive(routed(100.0))
        assertNull(RouteDifference.of(got), "not computed yet")
        assertNull(RouteDifference.of(got.computed(100.4)))
        // Within 3% of a long ride.
        assertNull(RouteDifference.of(receive(routed(400.0)).computed(410.0)))
        assertNull(RouteDifference.of(got.computed(102.9)))
        assertNotNull(RouteDifference.of(got.computed(104.0)))
        // On a short ride the floor is 1 km.
        assertNotNull(RouteDifference.of(receive(routed(10.0)).computed(11.2)))
    }

    @Test
    fun reasons() {
        val got = receive(routed(100.0))
        assertEquals(RouteDifference.Reason.ROAD_DATA, RouteDifference.of(got.computed(110.0, data = "cells-20261201"))?.reason)
        assertEquals(RouteDifference.Reason.UNKNOWN, RouteDifference.of(got.computed(110.0))?.reason)
        val curvy = got.copy(sharedOptions = RouteOptions(Curves.MAX)).computed(130.0, RouteOptions(Curves.MAX))
        assertEquals(RouteDifference.Reason.SETTINGS, RouteDifference.of(curvy)?.reason)
    }

    /** Once the rider moves or adds a stop, the sender's km say nothing any more. */
    @Test
    fun editedStopsNoWarning() {
        val got = receive(routed(100.0))
        val moved = got.copy(stops = got.stops + Stop("Polignano", LatLon(40.996, 17.217))).computed(150.0)
        assertNull(RouteDifference.of(moved))
    }

    /** A link carrying a track is not computed again: nothing to compare. */
    @Test
    fun trackLinkHasNoCheck() {
        val track = (0 until 50).map { LatLon(40.6 + it * 0.01, 16.6) }
        val got = RideLink.decode(RideLink.encode(Ride(null, track, stops, Ride.Source.GPX), sender = RideLink.SenderRoute(50.0))).ride
        assertNull(got.sent)
    }
}
