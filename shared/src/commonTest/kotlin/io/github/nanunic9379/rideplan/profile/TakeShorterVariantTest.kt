package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.ride.RideVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TakeShorterVariantTest {
    private val original = SavedRide(
        id = "a", name = "Loop", savedAt = 1, km = 140.0, seconds = 9000, source = "PLANNED",
        stops = listOf(SavedStop("A", 0.0, 0.0), SavedStop("B", 0.0, 0.5), SavedStop("C", 0.5, 1.0), SavedStop("D", 0.0, 1.5)),
        routeShape = "abc", legSeconds = listOf(1.0, 2.0, 3.0), version = RideVersion("a", 1, "", 0),
        variants = listOf(SavedVariant("v1", "Short", 1, 3, listOf(SavedStop("V", 0.0, 1.0)))),
    )
    private val data = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), rides = listOf(original))

    @Test
    fun replacesTheStretchAndDropsTheOldRoad() {
        val ride = data.takeShorterVariant("a", "v1", 100.0, now = 50).rides.single()
        assertEquals(listOf("A", "B", "V", "D"), ride.stops.map { it.name })
        assertEquals(100.0, ride.km)
        assertNull(ride.routeShape)
        assertNull(ride.legSeconds)
        assertEquals(emptyList(), ride.variants)
        assertEquals(2, ride.version?.number)
    }

    @Test
    fun undoPutsTheRideBackExactly() {
        val taken = data.takeShorterVariant("a", "v1", 100.0, now = 50)
        assertEquals(original, taken.restored(original).rides.single())
    }

    @Test
    fun unknownVariantChangesNothing() {
        assertEquals(data, data.takeShorterVariant("a", "nope", 1.0, now = 50))
    }
}
