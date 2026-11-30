package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Guidance to and back to a GPX track (#108). */
class TrackGuideTest {
    private val mPerDegLat = 6371008.8 * PI / 180
    private val mPerDegLon = mPerDegLat * cos(45.0 * PI / 180)
    private fun at(north: Double, east: Double = 0.0) = LatLon(45.0 + north / mPerDegLat, 9.0 + east / mPerDegLon)

    /** A track going north for 3 km, a point every 100 m. */
    private val track = (0..30).map { at(it * 100.0) }
    private fun nav() = Navigator(NavRoute(Ride("gpx", track, emptyList(), Ride.Source.GPX)))
    private fun fix(p: LatLon, t: Long) = Fix(p, t * 1000, speedMps = 15.0, accuracyM = 5.0)
    private fun near(expected: Double, actual: Double, tol: Double = 5.0) =
        assertTrue(abs(expected - actual) <= tol, "expected $expected +- $tol, was $actual")

    @Test
    fun nearestPointBeforeAnyRide() {
        val line = RouteLine(track)
        val r = assertNotNull(TrackGuide.rejoin(line, at(1500.0, 5000.0), null))
        near(1500.0, r.alongM)
        near(5000.0, r.distanceM, 10.0)
        near(270.0, r.bearing, 1.0) // the track lies to the west
    }

    @Test
    fun rejoinPrefersTheTrackAheadOfWhereItWasLeft() {
        // A U-shaped track: the rider left it at 500 m, and is now closer to the way back than to the way on.
        val u = (0..10).map { at(it * 100.0) } + (1..10).map { at(1000.0, it * 20.0) } + (1..10).map { at(1000.0 - it * 100.0, 200.0) }
        val line = RouteLine(u)
        val p = at(300.0, 190.0)
        val any = assertNotNull(TrackGuide.rejoin(line, p, null))
        val ahead = assertNotNull(TrackGuide.rejoin(line, p, 500.0))
        assertTrue(any.alongM > 1000, "without history the nearest point is on the way back")
        assertTrue(ahead.alongM > 1000, "ahead of 500 m includes the way back")
        // Same position but the last point on the track was already on the way back: never sent behind.
        val late = assertNotNull(TrackGuide.rejoin(line, at(1000.0, 10.0), 2000.0))
        assertTrue(late.alongM >= 2000 - TrackGuide.BEHIND_M)
    }

    @Test
    fun relativeBearingIsSignedAndWraps() {
        val r = Rejoin(at(0.0), 0.0, 100.0, bearing = 10.0)
        near(20.0, TrackGuide.relativeBearing(r, 350.0), 0.01)
        near(-20.0, TrackGuide.relativeBearing(r.copy(bearing = 350.0), 10.0), 0.01)
        near(10.0, TrackGuide.relativeBearing(r, null), 0.01)
    }

    @Test
    fun startingAwayFromTheTrackPointsToItsNearestPoint() {
        val nav = nav()
        val far = at(-5000.0) // 5 km before the start
        nav.update(fix(far, 0))
        val off = nav.update(fix(far, 6))
        assertTrue(off.offRoute)
        val r = assertNotNull(off.rejoin)
        near(0.0, r.alongM)
        near(5000.0, r.distanceM, 10.0)
        near(0.0, r.bearing, 1.0)
    }

    @Test
    fun noRejoinWhileOnTheTrack() {
        val nav = nav()
        assertNull(nav.update(fix(at(100.0), 0)).rejoin)
    }

    @Test
    fun hysteresisKeepsTheRejoinUntilReallyBackOnTrack() {
        val nav = nav()
        for (t in 0L..5L) nav.update(fix(at(1000.0 + t * 15), t))
        val away = at(1100.0, 300.0)
        nav.update(fix(away, 20))
        assertNull(nav.update(fix(away, 22)).rejoin) // not yet 5 s away: one bad fix is not enough
        val off = nav.update(fix(away, 26))
        assertTrue(off.offRoute)
        near(300.0, assertNotNull(off.rejoin).distanceM, 10.0)
        // 35 m away: closer than the leave threshold but not the return one: still off.
        assertTrue(nav.update(fix(at(1100.0, 35.0), 30)).offRoute)
        assertFalse(nav.update(fix(at(1100.0, 10.0), 31)).offRoute)
        assertNull(nav.update(fix(at(1100.0, 10.0), 32)).rejoin)
    }
}
