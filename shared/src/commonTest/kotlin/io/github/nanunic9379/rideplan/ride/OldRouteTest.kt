package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.log.TrackCodec
import io.github.nanunic9379.rideplan.profile.ProfileData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OldRouteTest {
    private val a = listOf(LatLon(40.0, 16.0), LatLon(40.1, 16.1), LatLon(40.2, 16.2))
    private val b = listOf(LatLon(40.0, 16.0), LatLon(40.1, 16.3), LatLon(40.2, 16.2))

    private fun update(
        by: String = "Marco",
        note: String = "landslide on the SP12",
        oldShape: String? = TrackCodec.encodeLatLon(a),
        oldKm: Double? = 52.0,
        newKm: Double? = 58.0,
        dismissed: Boolean = false,
    ) = RideUpdate(1, 2, note, 100, by = by, oldShape = oldShape, oldKm = oldKm, newKm = newKm, mapDismissed = dismissed)

    @Test
    fun bannerWordingFollowsWhatIsKnown() {
        fun wording(by: String, note: String) = assertNotNull(OldRoute.view(update(by, note), true)).wording
        assertEquals(OldRoute.Wording.BY_AND_REASON, wording("Marco", "landslide on the SP12"))
        assertEquals(OldRoute.Wording.BY, wording("Marco", ""))
        assertEquals(OldRoute.Wording.REASON, wording("", "landslide on the SP12"))
        assertEquals(OldRoute.Wording.PLAIN, wording("  ", " "))
    }

    @Test
    fun viewCarriesTheOldRoad() {
        val v = assertNotNull(OldRoute.view(update(), true))
        assertTrue(v.showOld)
        assertEquals(3, v.oldShape.size)
        assertEquals("Marco", v.by)
    }

    @Test
    fun nothingWhenSwitchedOffDismissedOrNoUpdate() {
        assertNull(OldRoute.view(update(), false))
        assertNull(OldRoute.view(update(dismissed = true), true))
        assertNull(OldRoute.view(null, true))
    }

    @Test
    fun noRoadChangeNoBanner() {
        // Only plans or names changed: no old road kept and no stop added or removed.
        assertNull(OldRoute.view(update(oldShape = null), true))
        // A stop moved but no old road to draw: the sentence only.
        val v = assertNotNull(OldRoute.view(update(oldShape = null).copy(added = listOf("Tricarico")), true))
        assertFalse(v.showOld)
    }

    @Test
    fun keepOnlyARealRoadThatChanged() {
        assertNotNull(OldRoute.keep(true, a, b))
        assertNull(OldRoute.keep(true, a, a))
        assertNull(OldRoute.keep(false, a, b))
        assertNull(OldRoute.keep(true, a.take(1), b))
    }

    @Test
    fun longRoadsAreThinnedKeepingTheEnds() {
        val long = (0 until 10_000).map { LatLon(40.0 + it * 1e-4, 16.0) }
        val thin = OldRoute.thin(long)
        assertEquals(OldRoute.MAX_POINTS, thin.size)
        assertEquals(long.first(), thin.first())
        assertEquals(long.last(), thin.last())
    }

    @Test
    fun distanceChangeSaysNewThenOld() {
        assertEquals(58.0 to 52.0, OldRoute.distanceChange(update()))
        assertNull(OldRoute.distanceChange(update(newKm = 52.2)))
        assertNull(OldRoute.distanceChange(update(newKm = null)))
        assertNull(OldRoute.distanceChange(null))
    }

    @Test
    fun receivedUpdateKeepsTheOldRoadAndWhoSentIt() {
        fun trackRide(points: List<LatLon>, version: RideVersion?) = Ride(
            "Saturday", points, listOf(Stop("A", points.first()), Stop("B", points.last())), Ride.Source.GPX, version = version,
        )
        val v1 = RideVersion("abc123abc123", 1, "", 1)
        val v2 = RideVersion("abc123abc123", 2, "landslide on the SP12", 2)
        val (d1, id) = ProfileData.fresh(0).receive(trackRide(a, v1), 10)
        val (d2, _) = d1.receive(trackRide(b, v2), 20, by = "Marco")
        val u = assertNotNull(d2.rides.first { it.id == id }.update)
        assertEquals("Marco", u.by)
        assertEquals("landslide on the SP12", u.note)
        assertNotNull(u.oldShape)
        assertEquals(a.size, TrackCodec.decodeLatLon(u.oldShape!!).size)
        assertTrue(assertNotNull(u.oldKm) > 0)
        assertTrue(assertNotNull(u.newKm) > 0)
        // Hide old route: the grey road goes, the card note stays, the banner does not come back.
        val hidden = d2.hideOldRoute(id).rides.first { it.id == id }.update
        assertNotNull(hidden)
        assertNull(hidden.oldShape)
        assertNull(OldRoute.view(hidden, true))
        // Got it removes the whole update.
        assertNull(d2.dismissUpdate(id).rides.first { it.id == id }.update)
    }

    private val road = (0..20).map { LatLon(40.0 + it * 0.01, 16.0 + it * 0.01) }
    private val stops = listOf(Stop("A", road.first()), Stop("B", road.last()))
    private val v1 = RideVersion("def456def456", 1, "", 1)
    private val routed = Ride("Sat", road, stops, Ride.Source.PLANNED, route = io.github.nanunic9379.rideplan.route.RouteInfo(52.0, 4000.0, "it", "2026-11-01", "test"), version = v1)

    @Test
    fun timeOnlyUpdateOfARoutedRideShowsNoOldRoad() {
        val (d1, id) = ProfileData.fresh(0).receive(routed, 10)
        // The update arrives as stops only (no road) and only a time changed.
        val timed = stops.map { it.copy(plan = StopPlan(time = 540)) }
        val incoming = Ride("Sat", emptyList(), timed, Ride.Source.RIDEPLAN_LINK, version = v1.copy(number = 2, note = "start earlier"))
        val u = assertNotNull(d1.receive(incoming, 20, by = "Marco").first.rides.first { it.id == id }.update)
        assertNull(u.oldShape)
        assertNull(OldRoute.view(u, true))
        assertEquals(52.0, u.oldKm)
        assertNull(u.newKm)
    }

    @Test
    fun movedStopOfARoutedRideKeepsTheOldRoadAndFillsKmOnceRouted() {
        val (d1, id) = ProfileData.fresh(0).receive(routed, 10)
        val moved = listOf(stops[0], Stop("C", LatLon(40.1, 16.3)), stops[1])
        val incoming = Ride("Sat", emptyList(), moved, Ride.Source.RIDEPLAN_LINK, version = v1.copy(number = 2))
        val d2 = d1.receive(incoming, 20, by = "Marco").first
        val u = assertNotNull(d2.rides.first { it.id == id }.update)
        assertNotNull(u.oldShape)
        assertNull(u.newKm)
        // Routed on this phone: the new length is filled in.
        val newRoad = road.map { LatLon(it.lat, it.lon + 0.05) }
        val rerouted = incoming.copy(track = newRoad, route = routed.route!!.copy(km = 58.0))
        val d3 = d2.save(rerouted, id, 30).first
        assertEquals(58.0, assertNotNull(d3.rides.first { it.id == id }.update).newKm)
    }
}
