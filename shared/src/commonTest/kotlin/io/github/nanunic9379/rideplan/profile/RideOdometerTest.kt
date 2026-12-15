package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.TrackSummary
import io.github.nanunic9379.rideplan.personal.DetectionPlan
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Rides feed the odometer of the bike (#573): rounded km, once per ride, only with the bike's switch on. */
class RideOdometerTest {
    private val empty = ProfileData(profile = Profile(id = "me", createdAt = 0L))
    private val bikeA = Bike(id = "a", name = "A", odometerKm = 1000, odometerFromRides = true)
    private val bikeB = Bike(id = "b", name = "B", odometerKm = 500, odometerFromRides = true)

    private fun track(km: Double, startedAt: Long = 1_000L) =
        OutingTrack("", 0, startedAt, "", TrackSummary(km, 1500, 1800, 60.0))

    private fun garage(vararg bikes: Bike) = empty.copy(bikes = bikes.toList(), defaultBikeId = bikes.firstOrNull()?.id)

    @Test
    fun theDistanceIsRoundedToWholeKm() {
        assertEquals(1043, garage(bikeA).countOdometer(track(42.6), null).bikes.single().odometerKm)
        assertEquals(1042, garage(bikeA).countOdometer(track(42.4), null).bikes.single().odometerKm)
        assertEquals(1000, garage(bikeA).countOdometer(track(0.3), null).bikes.single().odometerKm)
        assertEquals(1000, garage(bikeA).countOdometer(track(Double.NaN), null).bikes.single().odometerKm)
    }

    @Test
    fun aRideCountsOnlyOnce() {
        val once = garage(bikeA).countOdometer(track(10.0), null)
        val twice = once.countOdometer(track(10.0), null)
        assertEquals(1010, twice.bikes.single().odometerKm)
        assertEquals(once, twice)
        // Another ride, another start: counts.
        assertEquals(1020, twice.countOdometer(track(10.0, startedAt = 2_000L), null).bikes.single().odometerKm)
    }

    @Test
    fun theBikeOfTheOutingWinsOverTheDefault() {
        val data = garage(bikeA, bikeB).countOdometer(track(20.0), "b")
        assertEquals(1000, data.bikes.first { it.id == "a" }.odometerKm)
        assertEquals(520, data.bikes.first { it.id == "b" }.odometerKm)
        // Unknown or missing bike: the default one.
        assertEquals(1020, garage(bikeA, bikeB).countOdometer(track(20.0), "gone").bikes.first { it.id == "a" }.odometerKm)
        assertEquals(1020, garage(bikeA, bikeB).countOdometer(track(20.0), null).bikes.first { it.id == "a" }.odometerKm)
    }

    @Test
    fun nothingWithoutBikesOrWithTheSwitchOff() {
        assertEquals(empty, empty.countOdometer(track(20.0), null))
        val off = garage(bikeA.copy(odometerFromRides = false))
        assertEquals(off, off.countOdometer(track(20.0), null))
        assertFalse(Bike(id = "x", name = "x").odometerFromRides)
    }

    @Test
    fun theMemoryOfCountedRidesIsCapped() {
        var data = garage(bikeA)
        repeat(RideOdometer.MAX_COUNTED + 5) { i -> data = data.countOdometer(track(1.0, startedAt = 1L + i), null) }
        assertEquals(RideOdometer.MAX_COUNTED, data.odometerCounted.size)
        assertTrue(RideOdometer.key(track(1.0, startedAt = 1L + RideOdometer.MAX_COUNTED + 4)) in data.odometerCounted)
    }

    @Test
    fun savingTheTrackOfAnOutingCountsItOnceAndDeletingItKeepsTheKm() {
        val ride = Ride(
            name = "Out",
            track = emptyList(),
            stops = listOf(Stop(null, LatLon(45.0, 9.0)), Stop(null, LatLon(45.1, 9.1))),
            source = Ride.Source.GPX,
        )
        val (saved, id) = garage(bikeA, bikeB).save(ride, null, 1L)
        val marked = saved.markRidden(id, 5L, "B", bikeId = "b", track = track(30.0).copy(rideId = id, day = 5L))
        assertEquals(530, marked.bikes.first { it.id == "b" }.odometerKm)
        // The same outing recorded again (the track is replaced): not counted twice.
        val again = marked.attachTrack(id, 5L, track(30.0))
        assertEquals(530, again.bikes.first { it.id == "b" }.odometerKm)
        // Deleting the outing does not take the km back, nor allow them to be counted again.
        val deleted = again.undoRidden(id)
        assertEquals(530, deleted.bikes.first { it.id == "b" }.odometerKm)
        assertTrue(RideOdometer.key(track(30.0)) in deleted.odometerCounted)
    }

    @Test
    fun odometerOnlyKeepsTheDetectionRunningWithoutRecordingRides() {
        val emergency = EmergencySettings()
        val only = DetectionPlan.of(rideDetection = true, crashDetection = false, emergency = emergency, odometerOnly = true)
        assertTrue(only.running)
        assertTrue(only.odometerOnly)
        assertTrue(only.followsRides)
        assertFalse(only.recordRides)
        assertFalse(only.needsSensors(leanStats = true))
        assertEquals(DetectionPlan.RIDE_END_AFTER_MS, only.restAfterMs)
        // The detection switch off: nothing runs, whatever the option says.
        assertFalse(DetectionPlan.of(rideDetection = false, crashDetection = false, emergency = emergency, odometerOnly = true).running)
        // Without the option the rides are recorded as before.
        val recording = DetectionPlan.of(rideDetection = true, crashDetection = false, emergency = emergency)
        assertTrue(recording.recordRides)
        assertFalse(recording.odometerOnly)
        assertTrue(DetectionPlan(recordRides = false, detectCrashes = false, odometerOnly = true).running)
        assertFalse(DetectionPlan.OFF.running)
    }
}
