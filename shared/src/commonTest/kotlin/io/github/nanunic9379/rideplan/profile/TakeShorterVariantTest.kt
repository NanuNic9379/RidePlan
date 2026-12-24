package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.ride.RideVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TakeShorterVariantTest {
    private val original = SavedRide(
        id = "a", name = "Loop", savedAt = 1, km = 213.0, seconds = 12_780, source = "PLANNED",
        stops = listOf(SavedStop("A", 0.0, 0.0), SavedStop("B", 0.0, 0.5), SavedStop("C", 0.5, 1.0), SavedStop("D", 0.0, 1.5)),
        routeShape = "abc", legSeconds = listOf(3_300.0, 9_480.0 / 2, 9_480.0 / 2), version = RideVersion("a", 1, "", 0),
        variants = listOf(SavedVariant("v1", "Short", 1, 3, listOf(SavedStop("V", 0.0, 1.0)))),
    )
    private val data = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), rides = listOf(original))

    @Test
    fun replacesTheStretchAndKeepsAnEstimatedTime() {
        val ride = data.takeShorterVariant("a", "v1", now = 50).rides.single()
        assertEquals(listOf("A", "B", "V", "D"), ride.stops.map { it.name })
        assertTrue(ride.km < 213.0 - 40)
        // The riding time follows the shorter road, so the sheet does not fall back on 50 km/h.
        val seconds = ride.seconds!!
        assertTrue(seconds < 12_780)
        assertEquals(seconds.toDouble(), ride.legSeconds!!.sum(), 3.0)
        assertEquals(3, ride.legSeconds!!.size)
        assertNull(ride.routeShape)
        assertEquals(emptyList(), ride.variants)
        assertEquals(2, ride.version?.number)
    }

    @Test
    fun undoIsAnOrdinaryEditWithANewVersion() {
        val taken = data.takeShorterVariant("a", "v1", now = 50).let {
            // The rider edits something else in between.
            it.copy(rides = it.rides.map { r -> r.copy(notes = "bring water") })
        }
        val undone = taken.undoShorterVariant(original, now = 60).rides.single()
        assertEquals(original.stops, undone.stops)
        assertEquals(original.variants, undone.variants)
        assertEquals(original.km, undone.km)
        assertEquals(original.legSeconds, undone.legSeconds)
        assertEquals("bring water", undone.notes)
        val takenVersion = taken.rides.single().version!!
        assertNotEquals(original.version, undone.version)
        assertTrue(undone.version!!.number >= takenVersion.number)
        assertTrue(undone.version!!.updatedAt >= takenVersion.updatedAt)
    }

    @Test
    fun aRecordedOrImportedTrackIsLeftAlone() {
        val withTrack = data.copy(rides = listOf(original.copy(track = listOf(0.0, 0.0, 0.0, 0.5, 0.5, 1.0, 0.0, 1.5))))
        assertEquals(withTrack, withTrack.takeShorterVariant("a", "v1", now = 50))
    }

    @Test
    fun unknownVariantChangesNothing() {
        assertEquals(data, data.takeShorterVariant("a", "nope", now = 50))
    }
}
