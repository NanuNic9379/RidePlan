package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.TrackSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecordedDaysTest {
    private fun data(rides: List<SavedRide> = emptyList(), tracks: List<OutingTrack> = emptyList()) =
        ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), rides = rides, tracks = tracks)

    private fun ride(id: String, vararg days: Long) =
        SavedRide(id = id, name = id, savedAt = 0, km = 10.0, source = "GPX", stops = emptyList(), ridden = days.toList())

    private fun track(rideId: String, day: Long) =
        OutingTrack(rideId, day, day, "", TrackSummary(10.0, 600, 700, 80.0))

    @Test
    fun onlyDaysWithATrackAreListedNewestFirst() {
        val data = data(listOf(ride("a", 1, 2, 3, 4)), listOf(track("a", 2), track("a", 4)))
        assertEquals(listOf(4L, 2L), data.recordedDays("a"))
    }

    @Test
    fun otherRidesAndUnmarkedDaysAreIgnored() {
        val data = data(
            listOf(ride("a", 1, 2), ride("b", 5)),
            listOf(track("a", 1), track("a", 9), track("b", 5)),
        )
        assertEquals(listOf(1L), data.recordedDays("a"))
        assertEquals(listOf(5L), data.recordedDays("b"))
    }

    @Test
    fun noRideOrNoTracksGivesNothing() {
        assertTrue(data(rides = listOf(ride("a", 1))).recordedDays("a").isEmpty())
        assertTrue(data(tracks = listOf(track("x", 1))).recordedDays("x").isEmpty())
    }
}
