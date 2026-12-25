package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.TrackCodec
import io.github.nanunic9379.rideplan.log.TrackPoint
import io.github.nanunic9379.rideplan.log.TrackSummary
import io.github.nanunic9379.rideplan.nav.shouldHandOverUnsavedRecording
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UnsavedNavigationRecordTest {
    private fun road(): List<LatLon> = (0 until 60).map { i -> LatLon(45.0 + i * 0.0007, 9.0 + i * 0.0006) }

    private fun track(km: Double, points: List<LatLon> = road()) = OutingTrack(
        rideId = "", day = 0, startedAt = 1000,
        points = TrackCodec.encodePoints(points.mapIndexed { i, p -> TrackPoint(p.lat, p.lon, i * 10) }),
        summary = TrackSummary(km, 600, 600, 80.0),
    )

    private fun keep(data: ProfileData, t: OutingTrack, recordRides: Boolean, odometer: Boolean = false, keepRoute: Boolean = false) =
        data.keepUnsavedNavigation(t, "Quick", recordRides, odometer, keepRoute, now = 5000)

    @Test
    fun quickTripEndWithRecordingOnSavesOneOuting() {
        val after = keep(ProfileData.fresh(0), track(10.0), recordRides = true)
        val ride = after.rides.single()
        assertEquals("Quick", ride.name)
        assertEquals(listOf(5000L), ride.ridden)
        assertTrue(ride.road().isNullOrEmpty())
    }

    @Test
    fun routeIsKeptOnlyWhenTheSettingSaysSo() {
        val after = keep(ProfileData.fresh(0), track(10.0), recordRides = true, keepRoute = true)
        assertTrue(after.rides.single().road()?.isNotEmpty() == true)
    }

    @Test
    fun recordingOffSavesNothing() {
        val data = ProfileData.fresh(0)
        assertEquals(data, keep(data, track(10.0), recordRides = false))
    }

    @Test
    fun tooShortSavesNothing() {
        val data = ProfileData.fresh(0)
        assertEquals(data, keep(data, track(0.05), recordRides = true))
        assertEquals(data, keep(data, track(10.0, road().take(1)), recordRides = true))
    }

    @Test
    fun odometerCountsWithRecordingOffWhenOn() {
        val bike = Bike(id = "b1", name = "Daily", odometerFromRides = true)
        val data = ProfileData.fresh(0).copy(bikes = listOf(bike), defaultBikeId = "b1")
        val after = keep(data, track(10.0), recordRides = false, odometer = true)
        assertTrue(after.rides.isEmpty())
        assertEquals(10, after.bikes.single().odometerKm)
        assertNull(keep(data, track(10.0), recordRides = false, odometer = false).rides.firstOrNull())
    }

    @Test
    fun savedRideKeepsItsMarkDonePath() {
        assertFalse(shouldHandOverUnsavedRecording(canMarkDone = true, alreadyHandedOver = false))
        assertTrue(shouldHandOverUnsavedRecording(canMarkDone = false, alreadyHandedOver = false))
        assertFalse(shouldHandOverUnsavedRecording(canMarkDone = false, alreadyHandedOver = true))
    }

    @Test fun stampHasDateAndTimeOnThePhoneClock() {
        val at = 1_766_660_000_000L
        val stamp = localRideStamp(at)
        assertTrue(Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}""").matches(stamp), stamp)
        val minutes = ((at + localUtcOffsetMinutes(at) * 60_000L) / 60_000L % 1440L).toInt()
        assertEquals("${(minutes / 60).toString().padStart(2, '0')}:${(minutes % 60).toString().padStart(2, '0')}", stamp.takeLast(5))
    }
}
