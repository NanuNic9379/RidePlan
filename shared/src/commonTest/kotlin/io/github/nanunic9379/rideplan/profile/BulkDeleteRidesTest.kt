package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals

class BulkDeleteRidesTest {
    private fun ride(id: String) = SavedRide(
        id = id, name = id, savedAt = 1, km = 50.0, source = "GPX",
        stops = listOf(SavedStop("A", 45.0, 9.0), SavedStop("B", 45.05, 9.0)),
    )

    private fun data(vararg ids: String) =
        ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), rides = ids.map(::ride))

    @Test
    fun deletesOnlyTheSelectedRides() {
        val d = data("a", "b", "c", "d").deleteRides(setOf("b", "d"))
        assertEquals(listOf("a", "c"), d.rides.map { it.id })
    }

    @Test
    fun sameResultAsDeletingOneByOne() {
        val d = data("a", "b", "c")
        assertEquals(d.delete("a").delete("c"), d.deleteRides(setOf("a", "c")))
    }

    @Test
    fun restoringInOrderPutsRidesBack() {
        val d = data("a", "b", "c", "d")
        val gone = d.rides.withIndex().filter { it.value.id in setOf("a", "c") }
        val after = d.deleteRides(setOf("a", "c"))
        val back = gone.fold(after) { acc, (i, r) -> acc.restoreDeletedRide(r, i) }
        assertEquals(d.rides, back.rides)
    }
}
