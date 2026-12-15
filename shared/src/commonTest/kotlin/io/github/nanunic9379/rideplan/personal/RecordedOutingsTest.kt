package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.TrackCodec
import io.github.nanunic9379.rideplan.log.TrackPoint
import io.github.nanunic9379.rideplan.log.TrackSummary
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecordedOutingsTest {
    private fun road(lat: Double = 45.0): List<LatLon> =
        (0 until 60).map { i -> LatLon(lat + i * 0.0007, 9.0 + i * 0.0006 + 0.002 * sin(i / 6.0)) }

    private fun ride(name: String, track: List<LatLon>, ends: List<LatLon> = track) =
        Ride(name, track, listOf(Stop(null, ends.first()), Stop(null, ends.last())), Ride.Source.GPX)

    private fun outing(track: List<LatLon>) = OutingTrack(
        rideId = "", day = 0, startedAt = 0,
        points = TrackCodec.encodePoints(track.mapIndexed { i, p -> TrackPoint(p.lat, p.lon, i * 10) }),
        summary = TrackSummary(10.0, 600, 600, 80.0),
    )

    private fun withSaved(): Pair<ProfileData, String> = ProfileData.fresh(0).save(ride("Lake loop", road()), null, 1)

    @Test
    fun recordedOutingOnASavedRoadIsAnotherTimeDone() {
        val (data, id) = withSaved()
        val after = data.saveBackgroundOuting(ride("Auto", emptyList(), road()), outing(road().reversed()), keepRoute = false, now = 5000)
        assertEquals(1, after.rides.size)
        val r = after.rides.single()
        assertEquals(listOf(5000L), r.ridden)
        assertTrue(5000L in r.riddenAuto)
        assertEquals(id, after.tracks.single().rideId)
    }

    @Test
    fun anotherRoadStaysARideOfItsOwn() {
        val (data, _) = withSaved()
        val after = data.saveBackgroundOuting(ride("Auto", emptyList(), road()), outing(road(lat = 46.0)), keepRoute = false, now = 5000)
        assertEquals(2, after.rides.size)
        assertTrue(after.rides.all { it.riddenAuto.isEmpty() })
    }

    @Test
    fun switchedOffNeverLinks() {
        val (data, _) = withSaved()
        val off = data.copy(settings = data.settings.copy(recogniseRides = false))
        val after = off.saveBackgroundOuting(ride("Auto", emptyList(), road()), outing(road()), keepRoute = false, now = 5000)
        assertEquals(2, after.rides.size)
    }

    @Test
    fun unlinkMakesARideOfItsOwnAgain() {
        val (data, id) = withSaved()
        val linked = data.saveBackgroundOuting(ride("Auto", emptyList(), road()), outing(road()), keepRoute = false, now = 5000)
        val (after, newId) = assertNotNull(linked.unlinkOuting(id, 5000))
        assertEquals(2, after.rides.size)
        assertTrue(after.rides.first { it.id == id }.ridden.isEmpty())
        val own = after.rides.first { it.id == newId }
        assertEquals(listOf(5000L), own.ridden)
        assertEquals(2, own.stops.size)
        assertEquals(newId, after.tracks.single().rideId)
        assertNull(after.unlinkOuting(newId, 5000))
    }

    @Test
    fun onePassGroupsRecordedRidesOnTheSameRoad() {
        // Two recorded rides with their road kept, one on a saved ride's road, two more on a road of their own.
        var d = ProfileData.fresh(0).save(ride("Lake loop", road()), null, 1).first
        for ((day, lat) in listOf(100L to 45.0, 200L to 46.0, 300L to 46.0)) {
            val r = ride("Auto $day", road(lat))
            val (saved, id) = d.save(r, null, day)
            d = saved.markRidden(id, day)
        }
        val after = d.recogniseOutings()
        assertEquals(2, after.rides.size)
        assertEquals(listOf(100L), after.rides.first { it.name == "Lake loop" }.ridden)
        assertEquals(listOf(200L, 300L), after.rides.first { it.name == "Auto 200" }.ridden)
    }
}
