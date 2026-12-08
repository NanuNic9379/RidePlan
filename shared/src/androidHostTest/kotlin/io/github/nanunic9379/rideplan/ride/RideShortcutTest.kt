package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.SavedRide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RideShortcutTest {
    private fun ride(id: String, name: String?) = SavedRide(id, name, 0L, 10.0, null, "planned", emptyList())

    @Test
    fun shortcutIdRoundTrips() {
        assertEquals("abc-1", RideShortcut.rideIdOf(RideShortcut.shortcutId("abc-1")))
        assertNull(RideShortcut.rideIdOf("automatic-ride-detection"))
        assertNull(RideShortcut.rideIdOf(null))
        assertNull(RideShortcut.rideIdOf("ride-"))
    }

    @Test
    fun twoRidesGiveTwoDistinctShortcutIds() {
        val a = RideShortcut.shortcutId("ride-a")
        val b = RideShortcut.shortcutId("ride-b")
        assertTrue(a != b)
        // The same ride always gets the same id, so pinning it again only updates its shortcut.
        assertEquals(a, RideShortcut.shortcutId("ride-a"))
    }

    @Test
    fun syncTouchesOnlyTheShortcutOfTheChangedRide() {
        val rides = listOf(ride("a", "Alps"), ride("b", "Coast 2"))
        val pinned = listOf(RideShortcut.Pinned("ride-a", "Alps"), RideShortcut.Pinned("ride-b", "Coast"))
        val sync = RideShortcut.sync(pinned, rides)
        assertTrue(sync.disable.isEmpty())
        assertEquals(listOf(RideShortcut.Pinned("ride-b", "Coast 2")), sync.rename)
    }

    @Test
    fun resolveFindsMissingOrNone() {
        val rides = listOf(ride("a", "Alps"))
        assertEquals(RideShortcut.Target.Open(rides[0]), RideShortcut.resolve("a", rides))
        assertEquals(RideShortcut.Target.Missing, RideShortcut.resolve("gone", rides))
        assertEquals(RideShortcut.Target.None, RideShortcut.resolve(null, rides))
        assertEquals(RideShortcut.Target.None, RideShortcut.resolve(" ", rides))
    }

    @Test
    fun syncDisablesDeletedAndRenamesChanged() {
        val rides = listOf(ride("a", "Alps 2"), ride("b", null), ride("c", "Same"))
        val pinned = listOf(
            RideShortcut.Pinned("ride-a", "Alps"),
            RideShortcut.Pinned("ride-b", "A to B"),
            RideShortcut.Pinned("ride-c", "Same"),
            RideShortcut.Pinned("ride-d", "Deleted"),
            RideShortcut.Pinned("automatic-ride-detection", "RidePlan"),
        )
        val sync = RideShortcut.sync(pinned, rides)
        assertEquals(listOf("ride-d"), sync.disable)
        assertEquals(listOf(RideShortcut.Pinned("ride-a", "Alps 2")), sync.rename)
        assertTrue(RideShortcut.sync(emptyList(), rides).let { it.disable.isEmpty() && it.rename.isEmpty() })
    }
}
