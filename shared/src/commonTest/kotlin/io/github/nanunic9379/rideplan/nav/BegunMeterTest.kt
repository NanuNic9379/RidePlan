package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.profile.SavedRide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** When a ride counts as begun (#988). */
class BegunMeterTest {
    /** Rides from [fromM] to [toM] in steps of 100 m: where the ride was called begun, or null. */
    private fun BegunMeter.ride(fromM: Int, toM: Int, lengthM: Double): Int? =
        (fromM..toM step 100).firstOrNull { onUpdate(it.toDouble(), lengthM) }

    @Test
    fun aFewStreetsAreNotEnough() {
        val m = BegunMeter()
        assertNull(m.ride(0, 4_000, 200_000.0))
        // Off the road or on a detour nothing is added; back on it the count goes on.
        assertFalse(m.onUpdate(null, 200_000.0))
        assertEquals(51_000, m.ride(50_000, 60_000, 200_000.0))
        // Once only.
        assertNull(m.ride(60_000, 70_000, 200_000.0))
    }

    @Test
    fun aShortRideIsBegunAfterAQuarter() {
        assertEquals(1_000, BegunMeter().ride(0, 4_000, 4_000.0))
    }

    @Test
    fun aJumpIsNotRiddenRoad() {
        val m = BegunMeter()
        assertFalse(m.onUpdate(0.0, 200_000.0))
        assertFalse(m.onUpdate(150_000.0, 200_000.0))
    }

    @Test
    fun theWayToTheStartDoesNotCount() {
        val m = BegunMeter()
        m.newRoad(fromM = 20_000.0)
        assertEquals(25_000, m.ride(0, 100_000, 200_000.0))
    }

    private val now = 1_800_000_000_000L
    private fun saved(begun: Map<Int, Long>) = SavedRide(id = "a", name = null, savedAt = 0, km = 1.0, source = "PLANNED", stops = emptyList(), begun = begun)

    @Test
    fun aRideLeftHalfwayIsRememberedForSomeDays() {
        val hour = 3_600_000L
        assertTrue(saved(mapOf(0 to now - 12 * hour)).begunRecently(null, now))
        assertFalse(saved(mapOf(0 to now - 7 * 24 * hour)).begunRecently(null, now))
        assertFalse(saved(emptyMap()).begunRecently(null, now))
    }

    @Test
    fun aDayOfATripIsBegunOnItsOwn() {
        val r = saved(mapOf(1 to now))
        assertFalse(r.begunRecently(2, now))
        assertTrue(r.begunRecently(1, now))
        assertTrue(r.begunRecently(null, now))
        assertTrue(saved(mapOf(0 to now)).begunRecently(2, now))
    }
}
