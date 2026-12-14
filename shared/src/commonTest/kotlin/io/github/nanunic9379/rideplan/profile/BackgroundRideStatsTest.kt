package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.TrackSummary
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Rides saved by the background detection (#391) the way the service saves them count in the statistics (#504). */
class BackgroundRideStatsTest {
    private val dayMs = 86_400_000L
    /** 15 June 2026. */
    private val now = 20_618 * dayMs + 10 * 3_600_000L

    /** What the background service does when a movement ends: a new unnamed ride plus an outing with its recorded road. */
    private fun ProfileData.detected(at: Long, km: Double): ProfileData {
        val points = listOf(LatLon(45.0, 9.0), LatLon(45.0, 9.1))
        val ride = Ride(name = "Ride", track = points, stops = listOf(Stop(null, points.first()), Stop(null, points.last())), source = Ride.Source.GPX)
        val (saved, id) = save(ride, null, at)
        val track = OutingTrack(id, at, at - 1_800_000, "", TrackSummary(km, 1500, 1800, 60.0))
        return saved.markRidden(id, at, defaultBike?.name, track = track, bikeId = defaultBikeId)
    }

    private fun empty() = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0))

    @Test
    fun detectedRidesCountInTheTotals() {
        val data = empty().detected(now - dayMs, 42.0).detected(now, 18.5)
        val all = RideStats.of(data, Period.ALL, now)
        assertEquals(2, all.outings)
        assertEquals(60.5, all.km, 0.001)
        assertEquals(3000L, all.ridingSeconds)
        assertEquals(2, all.recordedOutings)
        assertEquals(2, RideStats.of(data, Period.THIS_YEAR, now).outings)
    }

    @Test
    fun detectedRidesAreInTheLogAndTheHistory() {
        val data = empty().detected(now, 18.5)
        assertEquals(1, RideStats.log(data).sumOf { it.second.size })
        val month = RideHistory.months(RideStats.outings(data), HistoryFilter()).single()
        assertEquals(1, month.figures.outings)
        assertNotNull(RideStats.outings(data).single().track)
    }
}
