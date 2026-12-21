package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FriendGlidesTest {
    private fun friend(lat: Double, ageMs: Long = 0, stale: Boolean = false, stopped: Boolean = false) = FriendView(
        id = "a", nickname = "Anna", point = LatLon(lat, 9.0), speedKmh = 50, stopped = stopped,
        ageMs = ageMs, stale = stale, straightM = null, gapM = null,
    )

    private fun lat(g: FriendGlides, f: FriendView, now: Long) = g.apply(listOf(f), now).single().point.lat

    @Test
    fun interpolateIsClampedBetweenTheEnds() {
        val a = LatLon(45.0, 9.0)
        val b = LatLon(45.1, 9.0)
        assertEquals(a, FriendGlides.interpolate(a, b, 1000, 10_000, 0))
        assertEquals(45.05, FriendGlides.interpolate(a, b, 0, 10_000, 5_000).lat, 1e-9)
        assertEquals(b, FriendGlides.interpolate(a, b, 0, 10_000, 99_000))
        assertEquals(b, FriendGlides.interpolate(a, b, 0, 0, 5))
    }

    @Test
    fun firstFixIsDrawnWhereItIs() {
        val g = FriendGlides()
        val f = friend(45.0)
        g.observe(listOf(f), 0, animate = true)
        assertFalse(g.active(0))
        assertEquals(45.0, lat(g, f, 0), 0.0)
    }

    @Test
    fun nextFixGlidesFromThePreviousOneAndStopsAtIt() {
        val g = FriendGlides()
        g.observe(listOf(friend(45.0)), 0, animate = true)
        val next = friend(45.01)
        g.observe(listOf(next), 20_000, animate = true)
        assertTrue(g.active(20_000))
        assertEquals(45.0, lat(g, next, 20_000), 1e-9)
        assertEquals(45.005, lat(g, next, 30_000), 1e-9)
        assertEquals(45.01, lat(g, next, 40_000), 1e-9)
        assertFalse(g.active(40_000))
        // Never beyond the last fix, however late the next one is.
        assertEquals(45.01, lat(g, next, 400_000), 0.0)
    }

    @Test
    fun glideTimeFollowsTheGapClamped() {
        val g = FriendGlides()
        assertEquals(2_000, g.glideMs(100))
        assertEquals(20_000L, g.glideMs(30_000))
        assertEquals(15_000, g.glideMs(15_000))
    }

    @Test
    fun aNewFixMidGlideContinuesFromWhereTheMarkerIs() {
        val g = FriendGlides()
        g.observe(listOf(friend(45.0)), 0, animate = true)
        g.observe(listOf(friend(45.01)), 20_000, animate = true)
        val third = friend(45.02)
        g.observe(listOf(third), 30_000, animate = true)
        assertEquals(45.005, lat(g, third, 30_000), 1e-9)
    }

    @Test
    fun noGlideWhenAnimationIsOff() {
        val g = FriendGlides()
        g.observe(listOf(friend(45.0)), 0, animate = false)
        val next = friend(45.01)
        g.observe(listOf(next), 20_000, animate = false)
        assertFalse(g.active(20_000))
        assertEquals(45.01, lat(g, next, 20_000), 0.0)
    }

    @Test
    fun noGlideForAStaleOrStoppedFriend() {
        for (still in listOf(friend(45.01, stale = true), friend(45.01, stopped = true))) {
            val g = FriendGlides()
            g.observe(listOf(friend(45.0)), 0, animate = true)
            g.observe(listOf(still), 20_000, animate = true)
            assertFalse(g.active(20_000))
            assertEquals(45.01, lat(g, still, 20_000), 0.0)
        }
    }

    @Test
    fun aBigJumpMovesAtOnce() {
        val g = FriendGlides()
        g.observe(listOf(friend(45.0)), 0, animate = true)
        val far = friend(45.1) // about 11 km
        g.observe(listOf(far), 20_000, animate = true)
        assertFalse(g.active(20_000))
        assertEquals(45.1, lat(g, far, 20_000), 0.0)
    }

    @Test
    fun friendsWhoLeaveAreForgotten() {
        val g = FriendGlides()
        g.observe(listOf(friend(45.0)), 0, animate = true)
        g.observe(emptyList(), 1_000, animate = true)
        val back = friend(45.01)
        g.observe(listOf(back), 2_000, animate = true)
        assertFalse(g.active(2_000))
    }
}
