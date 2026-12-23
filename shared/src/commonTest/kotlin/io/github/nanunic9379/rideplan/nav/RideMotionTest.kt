package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.live.ShareSchedule
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RideMotionTest {
    private fun kmh(v: Double) = v / 3.6

    @Test
    fun startsStoppedAndAnUnknownSpeedIsStopped() {
        val t = MotionTracker()
        assertEquals(RideMotion.STOPPED, t.motion)
        assertEquals(RideMotion.STOPPED, t.update(0, null))
        assertEquals(RideMotion.STOPPED, t.update(1, Double.NaN))
    }

    @Test
    fun climbsThroughSlowToMoving() {
        val t = MotionTracker()
        assertEquals(RideMotion.STOPPED, t.update(0, 0.5))
        assertEquals(RideMotion.SLOW, t.update(1, 3.0))
        assertEquals(RideMotion.MOVING, t.update(2, 8.0))
        assertEquals(RideMotion.STOPPED, t.update(3, 0.2))
    }

    @Test
    fun stoppedNeedsMoreThanTheEnterSpeedToLeave() {
        val t = MotionTracker()
        t.update(0, 0.0)
        assertEquals(RideMotion.STOPPED, t.update(1, 1.2)) // above 1.0 but below the leave value
        assertEquals(RideMotion.SLOW, t.update(2, MotionThresholds.STOPPED_LEAVE_MPS))
        assertEquals(RideMotion.SLOW, t.update(3, 1.2)) // inside the band: stays
        assertEquals(RideMotion.STOPPED, t.update(4, 0.9))
    }

    @Test
    fun movingNeedsToDropBelowTheLeaveSpeed() {
        val t = MotionTracker()
        assertEquals(RideMotion.SLOW, t.update(0, 5.3)) // below enter: not MOVING yet
        assertEquals(RideMotion.MOVING, t.update(1, MotionThresholds.MOVING_ENTER_MPS))
        assertEquals(RideMotion.MOVING, t.update(2, 5.2)) // inside the band
        assertEquals(RideMotion.SLOW, t.update(3, MotionThresholds.MOVING_LEAVE_MPS - 0.1))
    }

    @Test
    fun aSpeedOnTheLineDoesNotFlicker() {
        val t = MotionTracker()
        t.update(0, 8.0)
        val seen = (1..20).map { t.update(it * 1000L, if (it % 2 == 0) 5.1 else 5.5) }.toSet()
        assertEquals(setOf(RideMotion.MOVING), seen)
    }

    @Test
    fun stoppedForCountsFromTheFirstSlowReading() {
        val t = MotionTracker()
        assertEquals(Long.MAX_VALUE, t.stoppedForMs(0)) // never moved
        t.update(1_000, 10.0)
        assertEquals(0L, t.stoppedForMs(1_000))
        t.update(2_000, 0.3)
        t.update(5_000, 0.2)
        assertEquals(3_000L, t.stoppedForMs(5_000))
        t.update(6_000, 3.0)
        assertEquals(0L, t.stoppedForMs(6_000))
        t.update(7_000, null)
        assertEquals(Long.MAX_VALUE, t.stoppedForMs(7_000)) // lost reading: nothing says it moves
    }

    @Test
    fun statelessMappingUsesTheEnterValues() {
        assertEquals(RideMotion.STOPPED, MotionThresholds.of(null))
        assertEquals(RideMotion.STOPPED, MotionThresholds.of(0.9))
        assertEquals(RideMotion.SLOW, MotionThresholds.of(1.0))
        assertEquals(RideMotion.SLOW, MotionThresholds.of(5.5))
        assertEquals(RideMotion.MOVING, MotionThresholds.of(5.6))
    }

    // --- consumers ---------------------------------------------------------------------------

    @Test
    fun breakReminderCountsEverythingButStoppedAsRiding() {
        val t = MotionTracker()
        val r = BreakReminder(60_000)
        var at = 0L
        fun feed(mps: Double) = r.update(at.also { at += 10_000 }, t.update(at, mps) != RideMotion.STOPPED)
        repeat(3) { feed(0.0) }
        repeat(3) { feed(3.0) } // SLOW counts as riding, as 2+ m/s did
        assertFalse(r.due)
        repeat(6) { feed(15.0) }
        assertTrue(r.due)
    }

    @Test
    fun ztlTapIsOfferedUnlessMoving() {
        assertTrue(ztlTapAllowed(RideMotion.STOPPED))
        assertTrue(ztlTapAllowed(RideMotion.SLOW))
        assertFalse(ztlTapAllowed(RideMotion.MOVING))
    }

    @Test
    fun liveShareFlagsStoppedFromTheMotion() {
        val p = LatLon(45.1, 9.1)
        fun sent(speedKmh: Double, motion: RideMotion?) = ShareSchedule().let { s ->
            val fix = Fix(p, 0, speedMps = kmh(speedKmh), bearing = 0.0)
            if (motion == null) s.next(fix, 0, emptyList(), connected = true)!!
            else s.next(fix, 0, emptyList(), connected = true, motion = motion)!!
        }
        assertTrue(sent(2.0, null).stopped)
        assertFalse(sent(6.0, null).stopped)
        assertFalse(sent(2.0, RideMotion.SLOW).stopped) // the shared state wins
        assertTrue(sent(40.0, RideMotion.STOPPED).stopped)
    }
}
