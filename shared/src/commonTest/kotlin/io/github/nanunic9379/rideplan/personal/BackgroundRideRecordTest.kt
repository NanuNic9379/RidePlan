package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.log.CurveStat
import io.github.nanunic9379.rideplan.log.LeanStatus
import io.github.nanunic9379.rideplan.log.LeanSummary
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.TrackSummary
import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.profile.Outing
import io.github.nanunic9379.rideplan.profile.Period
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.Profile
import io.github.nanunic9379.rideplan.profile.RideStats
import io.github.nanunic9379.rideplan.profile.RidingTrends
import io.github.nanunic9379.rideplan.profile.HistoryFilter
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.TrendSpan
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Rides of the background detection keep the figures, not the road, unless asked (#505); they still count (#504). */
class BackgroundRideRecordTest {
    private val track = OutingTrack(
        "r", 0, 0, "abcdef", TrackSummary(42.0, 1500, 1800, 60.0),
        storedLean = LeanSummary(LeanStatus.OK, leanAt = "xyz", leanGaps = "q"),
    )

    @Test
    fun offByDefault() {
        assertFalse(AppSettings().keepBackgroundRoute)
    }

    @Test
    fun theFiguresStayAndTheRoadGoes() {
        val kept = BackgroundRideRecord.outing(track, keepRoute = false)
        assertEquals("", kept.points)
        assertEquals(track.summary, kept.summary)
        assertEquals("", kept.storedLean!!.leanAt)
        assertEquals(LeanStatus.OK, kept.storedLean!!.status)
        assertTrue(BackgroundRideRecord.rideTrack(listOf(LatLon(45.0, 9.0), LatLon(45.0, 9.1)), false).isEmpty())
    }

    @Test
    fun keepingTheRoadChangesNothing() {
        assertEquals(track, BackgroundRideRecord.outing(track, keepRoute = true))
        val points = listOf(LatLon(45.0, 9.0), LatLon(45.0, 9.1))
        assertEquals(points, BackgroundRideRecord.rideTrack(points, true))
    }

    @Test
    fun aRideWithoutItsRoadStillCountsInTheTotals() {
        val day = 20_618 * 86_400_000L
        val a = LatLon(45.0, 9.0)
        val b = LatLon(45.0, 9.1)
        val ride = Ride("Ride", BackgroundRideRecord.rideTrack(listOf(a, b), false), listOf(Stop(null, a), Stop(null, b)), Ride.Source.GPX)
        val data = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0))
        val (saved, id) = data.save(ride, null, day)
        val full = saved.markRidden(id, day, null, track = BackgroundRideRecord.outing(track, false))
        val all = RideStats.of(full, Period.ALL, day)
        assertEquals(1, all.outings)
        assertEquals(42.0, all.km, 0.001)
        assertEquals(1, all.recordedOutings)
    }

    @Test
    fun theCurvesStayInTheTrendsButLoseTheirPlace() {
        fun curve(right: Boolean) =
            CurveStat(0, 5.0, 45.0, 9.0, right, if (right) 25 else -25, 20, if (right) 25 else -25, 60, 50, 60, 2.0, -1.0, false, 1.0, 1, "", "")
        val withCurves = OutingTrack("r", 0, 0, "abcdef", TrackSummary(42.0, 1500, 1800, 60.0), storedLean = LeanSummary(LeanStatus.OK, listOf(curve(false), curve(true))))
        val kept = BackgroundRideRecord.outing(withCurves, keepRoute = false)
        assertEquals(2, kept.lean!!.curves.size)
        assertTrue(kept.lean!!.curves.none { it.hasPlace })
        assertTrue(withCurves.lean!!.curves.all { it.hasPlace })
        val ride = SavedRide(id = "r", name = "r", savedAt = 0, km = 0.0, source = "GPX", stops = emptyList())
        val trends = RidingTrends.of(listOf(Outing(20_759 * 86_400_000L, ride, null, track = kept)), HistoryFilter(), TrendSpan.MONTH)
        assertEquals(1, trends.outings)
        assertEquals(2, trends.buckets.single().curves)
    }
}
