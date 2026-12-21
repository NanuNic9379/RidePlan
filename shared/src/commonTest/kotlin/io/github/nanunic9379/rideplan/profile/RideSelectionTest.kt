package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class RideSelectionTest {
    @Test
    fun startsEmptyAndInactive() {
        val s = RideSelection()
        assertFalse(s.active)
        assertEquals(0, s.count)
    }

    @Test
    fun firstToggleStartsTheSelection() {
        val s = RideSelection().toggle("a")
        assertTrue(s.active)
        assertTrue("a" in s)
        assertEquals(1, s.count)
    }

    @Test
    fun toggleAddsAndRemoves() {
        val s = RideSelection().toggle("a").toggle("b").toggle("a")
        assertEquals(setOf("b"), s.ids)
    }

    @Test
    fun removingTheLastRideEndsTheSelection() {
        val s = RideSelection().toggle("a").toggle("a")
        assertFalse(s.active)
    }

    @Test
    fun keepOnlyDropsRidesThatAreGone() {
        val s = RideSelection().toggle("a").toggle("b").toggle("c").keepOnly(setOf("a", "c", "z"))
        assertEquals(setOf("a", "c"), s.ids)
    }

    @Test
    fun keepOnlyEndsTheSelectionWhenNothingIsLeft() {
        assertFalse(RideSelection().toggle("a").keepOnly(emptySet()).active)
    }

    @Test
    fun keepOnlyReturnsTheSameWhenNothingChanges() {
        val s = RideSelection().toggle("a")
        assertSame(s, s.keepOnly(setOf("a", "b")))
    }
}
