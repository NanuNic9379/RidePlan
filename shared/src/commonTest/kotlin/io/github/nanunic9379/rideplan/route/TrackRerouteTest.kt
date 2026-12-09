package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** "Recompute on roads" from the track-ban warning (#76). */
class TrackRerouteTest {
    private val mPerDegLat = 6371008.8 * PI / 180

    private fun at(north: Double) = LatLon(45.0 + north / mPerDegLat, 9.0)

    private fun northOf(p: LatLon) = (p.lat - 45.0) * mPerDegLat

    /** [km] north, a point every 100 m. */
    private fun track(km: Int) = (0..km * 10).map { at(it * 100.0) }

    private fun gpx(km: Int, stops: List<Stop> = emptyList()) = Ride("Imported", track(km), stops, Ride.Source.GPX)

    @Test
    fun aShortTrackBecomesStartAndFinish() {
        val out = TrackReroute.ride(gpx(10), emptyList())
        assertTrue(out.straightLines)
        assertTrue(out.needsRoute)
        assertTrue(out.routable)
        assertEquals(2, out.stops.size)
        assertEquals(at(0.0), out.stops.first().point)
        assertEquals(at(10_000.0), out.stops.last().point)
        assertTrue(out.stops.all { it.kind == Stop.Kind.STOP })
    }

    @Test
    fun aLongTrackGetsEvenShapingPoints() {
        val stops = TrackReroute.stops(gpx(60), emptyList())
        // 60 km / 15 km = 4 shaping points, every 12 km.
        assertEquals(6, stops.size)
        val shaping = stops.drop(1).dropLast(1)
        assertTrue(shaping.all { it.kind == Stop.Kind.VIA && it.name == null })
        shaping.forEachIndexed { i, s -> near(12_000.0 * (i + 1), northOf(s.point)) }
    }

    @Test
    fun shapingPointsAreCapped() {
        val stops = TrackReroute.stops(gpx(400), emptyList())
        assertEquals(TrackReroute.MAX_SHAPING + 2, stops.size)
    }

    @Test
    fun noShapingPointOnOrNextToABannedStretch() {
        // The 2nd shaping point (24 km) falls inside a closed road from 23.5 to 25 km.
        val ban = BanStretch(23_500.0, 25_000.0, BanKind.NO_ACCESS, "SS1")
        val stops = TrackReroute.stops(gpx(60), listOf(ban))
        val shaping = stops.drop(1).dropLast(1).map { northOf(it.point) }
        assertTrue(shaping.none { it in (ban.fromM - TrackReroute.CLEAR_M)..(ban.toM + TrackReroute.CLEAR_M) }, "$shaping")
        // Moved to the nearest clear side rather than dropped.
        assertEquals(4, shaping.size)
        assertTrue(shaping.any { kotlin.math.abs(it - (ban.fromM - TrackReroute.CLEAR_M)) < 5 })
    }

    @Test
    fun aShapingPointInALongBanIsDropped() {
        // A whole motorway from 5 to 55 km: nothing in between may pin the route to it.
        val ban = BanStretch(5_000.0, 55_000.0, BanKind.MOTORWAY)
        val stops = TrackReroute.stops(gpx(60), listOf(ban))
        assertEquals(2, stops.size)
    }

    @Test
    fun theFileStopsOnTheTrackAreKeptInOrder() {
        val bar = Stop("Bar", LatLon(at(20_000.0).lat, 9.001), Stop.Kind.STOP)
        val far = Stop("Far away", LatLon(at(30_000.0).lat, 9.1), Stop.Kind.STOP)
        val home = Stop("Home", at(0.0))
        val end = Stop("Lake", at(60_000.0))
        val stops = TrackReroute.stops(gpx(60, listOf(home, bar, far, end)), emptyList())
        assertEquals("Home", stops.first().name)
        assertEquals("Lake", stops.last().name)
        assertTrue(stops.none { it.name == "Far away" })
        val i = stops.indexOfFirst { it.name == "Bar" }
        assertTrue(i > 0)
        assertSame(bar, stops[i])
        val along = stops.map { northOf(it.point) }
        assertEquals(along.sorted(), along)
        assertTrue(along.zipWithNext().all { (a, b) -> b - a >= TrackReroute.MIN_GAP_M - 100 })
    }

    @Test
    fun aFileStopOnABannedStretchIsLeftOut() {
        val onBan = Stop("On the motorway", at(30_000.0), Stop.Kind.VIA)
        val ban = BanStretch(28_000.0, 32_000.0, BanKind.MOTORWAY)
        val stops = TrackReroute.stops(gpx(60, listOf(onBan)), listOf(ban))
        assertTrue(stops.none { it.name == "On the motorway" })
    }

    @Test
    fun undoGivesTheOriginalTrackBack() {
        val state = RideScreenState()
        val original = gpx(60)
        state.ride = original
        val fresh = state.recomputeTrack(original, emptyList())
        assertTrue(fresh.needsRoute)
        assertSame(original, state.trackOriginal)
        val back = state.undoTrackRecompute()
        assertSame(original, back)
        assertEquals(original.track, back?.track)
        assertNull(state.trackOriginal)
        assertNull(state.undoTrackRecompute())
    }

    @Test
    fun anotherRideForgetsTheOriginal() {
        val state = RideScreenState()
        val original = gpx(60)
        state.recomputeTrack(original, emptyList())
        state.show(Result.success(gpx(10)))
        assertNull(state.trackOriginal)
    }

    private fun near(expected: Double, actual: Double, tolerance: Double = 5.0) =
        assertTrue(kotlin.math.abs(expected - actual) <= tolerance, "expected $expected, got $actual")
}
