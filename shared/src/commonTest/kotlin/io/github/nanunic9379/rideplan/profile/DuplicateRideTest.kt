package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.ride.RideVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DuplicateRideTest {
    private val original = SavedRide(
        id = "a", name = "Lake loop", savedAt = 1, km = 120.0, source = "GPX",
        stops = listOf(SavedStop("A", 45.0, 9.0), SavedStop("B", 45.05, 9.0, overnight = true)),
        ridden = listOf(10L, 20L), riddenWith = mapOf(10L to "Bike"), riddenNotes = mapOf(10L to "nice"),
        favourite = true, notes = "bring water", openedAt = 5, options = "x", bikeId = "bike1",
        version = RideVersion("a", 2), routeShape = "abc",
    )

    private fun data() = ProfileData(
        version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), rides = listOf(original),
    )

    @Test
    fun copyKeepsTheRouteAndDropsTheHistory() {
        val (d, id) = data().duplicate("a", "Lake loop (copy)", now = 99, newId = "b")!!
        assertEquals("b", id)
        val copy = d.rides.first { it.id == "b" }
        assertEquals("Lake loop (copy)", copy.name)
        assertEquals(original.stops, copy.stops)
        assertEquals("x", copy.options)
        assertEquals("bike1", copy.bikeId)
        assertEquals("bring water", copy.notes)
        assertEquals(99, copy.savedAt)
        assertTrue(copy.ridden.isEmpty() && copy.riddenWith.isEmpty() && copy.riddenNotes.isEmpty())
        assertFalse(copy.favourite)
        assertNull(copy.version)
        assertNull(copy.openedAt)
    }

    @Test
    fun copyStartsTheDaysOver() {
        val d = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), rides = listOf(original.copy(daysDone = 2)))
        val (out, _) = d.duplicate("a", "c", now = 99, newId = "b")!!
        assertEquals(0, out.rides.first { it.id == "b" }.daysDone)
        assertEquals(2, out.rides.first { it.id == "a" }.daysDone)
    }

    @Test
    fun markDayDoneFollowsTheDayRules() {
        val d = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), rides = listOf(original))
        val one = d.markDayDone("a", 1, 3)
        assertEquals(1, one.rides.first().daysDone)
        assertEquals(1, one.markDayDone("a", 3, 3).rides.first().daysDone) // a later day: nothing
        assertEquals(2, one.markDayDone("a", 2, 3).rides.first().daysDone)
        assertEquals(0, one.markDayDone("a", 2, 3).markDayDone("a", 3, 3).rides.first().daysDone) // the last day closes the trip
    }

    @Test
    fun originalIsUntouchedAndCopyIsFirst() {
        val (d, id) = data().duplicate("a", "c", now = 99)!!
        assertNotEquals("a", id)
        assertEquals(listOf(id, "a"), d.rides.map { it.id })
        assertEquals(original, d.rides.last())
    }

    @Test
    fun unknownRideGivesNothing() {
        assertNull(data().duplicate("zzz", "c", now = 1))
    }

    private fun many() = data().let { d ->
        d.copy(rides = d.rides + listOf(original.copy(id = "b", name = "Coast"), original.copy(id = "c", name = "Hills")))
    }

    @Test
    fun batchCopiesEveryPickedRideOnTopInListOrder() {
        var n = 0
        val (d, ids) = many().duplicateRides(setOf("c", "a"), { "${it.name} (copy)" }, now = 7, newId = { "n${n++}" })!!
        assertEquals(listOf("n0", "n1"), ids)
        assertEquals(listOf("n0", "n1", "a", "b", "c"), d.rides.map { it.id })
        assertEquals(listOf("Lake loop (copy)", "Hills (copy)"), d.rides.take(2).map { it.name })
        assertTrue(d.rides.take(2).all { it.savedAt == 7L && !it.favourite && it.ridden.isEmpty() })
    }

    @Test
    fun undoingTheBatchRestoresTheList() {
        val before = many()
        val (d, ids) = before.duplicateRides(setOf("a", "b"), { it.name.orEmpty() + "!" }, now = 7)!!
        assertEquals(before, d.deleteRides(ids.toSet()))
    }

    @Test
    fun batchIgnoresUnknownIdsAndGivesNothingWhenNoneExist() {
        val (d, ids) = many().duplicateRides(setOf("b", "zzz"), { it.name.orEmpty() }, now = 1)!!
        assertEquals(1, ids.size)
        assertEquals(4, d.rides.size)
        assertNull(many().duplicateRides(setOf("zzz"), { it.name.orEmpty() }, now = 1))
        assertNull(many().duplicateRides(emptySet(), { it.name.orEmpty() }, now = 1))
    }
}
