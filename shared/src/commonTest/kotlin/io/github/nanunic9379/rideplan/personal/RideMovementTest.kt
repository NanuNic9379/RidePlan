package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Automatic ride detection: a ride needs motorcycle-like speed (#503) and ends after a long stop (#502). */
class RideMovementTest {
    private val start = LatLon(45.0, 9.0)

    /** [metres] north of [start]. */
    private fun at(metres: Double) = LatLon(start.lat + metres / 111_195.0, start.lon)

    private fun fix(timeMs: Long, metres: Double, speed: Double? = null, accuracy: Double? = 8.0) =
        Fix(at(metres), timeMs, speed, null, accuracy)

    /** Feeds a constant [speed] with a fix every 5 s from [fromMs]; returns the events and the time reached. */
    private fun RideMovement.drive(fromMs: Long, seconds: Int, speed: Double, startMetres: Double = 0.0): Pair<List<MovementEvent>, Long> {
        val events = mutableListOf<MovementEvent>()
        var t = fromMs
        var metres = startMetres
        repeat(seconds / 5) {
            t += 5_000
            metres += speed * 5
            events += onFix(fix(t, metres, speed))
        }
        return events to t
    }

    @Test
    fun walkingIsNeverARide() {
        val m = RideMovement()
        val (events, _) = m.drive(0, seconds = 15 * 60, speed = 1.6)
        assertTrue(events.all { it == MovementEvent.NONE })
        assertEquals(RideMovement.Phase.STILL, m.phase)
    }

    @Test
    fun gpsJitterOfAParkedPhoneIsNotMovement() {
        // Without a reported speed: 30 m jumps every 5 s would read as 6 m/s if taken at face value.
        val m = RideMovement()
        var t = 0L
        val events = (1..200).map { i ->
            t += 5_000
            m.onFix(fix(t, if (i % 2 == 0) 0.0 else 30.0, speed = null, accuracy = 20.0))
        }
        assertTrue(events.all { it == MovementEvent.NONE })
    }

    @Test
    fun cyclingIsStartedButDroppedWithoutBeingSaved() {
        val m = RideMovement()
        val (events, t) = m.drive(0, seconds = 4 * 60, speed = 5.6) // 20 km/h
        assertEquals(MovementEvent.STARTED, events.first())
        assertTrue(MovementEvent.CONFIRMED !in events)
        assertEquals(1, events.count { it == MovementEvent.DISCARDED })
        assertEquals(RideMovement.Phase.STILL, m.phase)
        // Right after, the same slow movement does not start over.
        assertEquals(MovementEvent.NONE, m.onFix(fix(t + 5_000, 9_999.0, 5.6)))
    }

    @Test
    fun ridingSpeedHeldLongEnoughConfirmsTheRide() {
        val m = RideMovement()
        val (events, _) = m.drive(0, seconds = 60, speed = 12.0) // 43 km/h
        assertEquals(MovementEvent.STARTED, events.first())
        assertEquals(1, events.count { it == MovementEvent.CONFIRMED })
        assertEquals(RideMovement.Phase.RIDING, m.phase)
        // Not before RIDE_EVIDENCE_MS of riding speed.
        val index = events.indexOf(MovementEvent.CONFIRMED)
        assertTrue((index + 1) * 5_000L >= RideMovement.RIDE_EVIDENCE_MS)
    }

    @Test
    fun aBriefBurstOfSpeedIsNotEnough() {
        val m = RideMovement()
        val (first, t) = m.drive(0, seconds = 10, speed = 12.0)
        assertTrue(MovementEvent.CONFIRMED !in first)
        // Then it stops: the glitch is dropped once the grace time is over.
        var now = t
        val rest = (1..6).map { now += 5_000; m.onFix(fix(now, 200.0, 0.0)) }
        assertTrue(MovementEvent.DISCARDED in rest)
        assertEquals(RideMovement.Phase.STILL, m.phase)
    }

    @Test
    fun aLongStopEndsTheRideEvenWhileFixesKeepArriving() {
        val m = RideMovement()
        val (_, t) = m.drive(0, seconds = 120, speed = 14.0)
        assertEquals(RideMovement.Phase.RIDING, m.phase)
        val stoppedAt = t
        var now = t
        val events = mutableListOf<MovementEvent>()
        // Parked: a noisy receiver keeps reporting small speeds well under walking-plus pace.
        while (now - stoppedAt < DetectionPlan.RIDE_END_AFTER_MS + 60_000) {
            now += 5_000
            events += m.onFix(fix(now, 1_700.0, speed = 0.4))
        }
        assertEquals(1, events.count { it == MovementEvent.ENDED })
        assertTrue(now - stoppedAt >= DetectionPlan.RIDE_END_AFTER_MS)
        assertEquals(RideMovement.Phase.STILL, m.phase)
    }

    @Test
    fun aShortStopDoesNotEndTheRide() {
        val m = RideMovement()
        val (_, t) = m.drive(0, seconds = 120, speed = 14.0)
        assertEquals(MovementEvent.NONE, m.onTick(t + DetectionPlan.RIDE_END_AFTER_MS - 1))
        assertEquals(RideMovement.Phase.RIDING, m.phase)
        // The ride goes on after a coffee.
        val (events, _) = m.drive(t + 8 * 60_000, seconds = 60, speed = 14.0)
        assertTrue(events.all { it == MovementEvent.NONE })
        assertEquals(RideMovement.Phase.RIDING, m.phase)
    }

    @Test
    fun theRideEndsOnTimeAloneWhenNoFixArrives() {
        val m = RideMovement()
        val (_, t) = m.drive(0, seconds = 120, speed = 14.0)
        assertEquals(MovementEvent.NONE, m.onTick(t + 60_000))
        assertEquals(MovementEvent.ENDED, m.onTick(t + DetectionPlan.RIDE_END_AFTER_MS))
        assertEquals(RideMovement.Phase.STILL, m.phase)
        assertEquals(MovementEvent.NONE, m.onTick(t + DetectionPlan.RIDE_END_AFTER_MS + 1))
    }

    @Test
    fun itIsArmedForTheNextRideAfterOneEnds() {
        val m = RideMovement()
        val (_, t) = m.drive(0, seconds = 120, speed = 14.0)
        assertEquals(MovementEvent.ENDED, m.onTick(t + DetectionPlan.RIDE_END_AFTER_MS))
        val later = t + DetectionPlan.RIDE_END_AFTER_MS + 3_600_000
        val (events, _) = m.drive(later, seconds = 60, speed = 14.0, startMetres = 50_000.0)
        assertEquals(MovementEvent.STARTED, events.first())
        assertEquals(1, events.count { it == MovementEvent.CONFIRMED })
    }

    @Test
    fun crashWatchingAloneEndsTheMovementSooner() {
        val m = RideMovement(endAfterMs = DetectionPlan.SENSORS_REST_AFTER_MS)
        val (_, t) = m.drive(0, seconds = 60, speed = 14.0)
        assertEquals(MovementEvent.ENDED, m.onTick(t + DetectionPlan.SENSORS_REST_AFTER_MS))
    }

    @Test
    fun speedWithoutAReceiverReadingIgnoresJitterButSeesRealMovement() {
        val a = fix(0, 0.0, speed = null, accuracy = 10.0)
        // 50 m in 5 s with 10 m radii: (50 - 20) / 5 = 6 m/s.
        assertEquals(6.0, groundSpeedMps(a, fix(5_000, 50.0, speed = null, accuracy = 10.0)), 0.1)
        // 15 m is inside the error circles.
        assertEquals(0.0, groundSpeedMps(a, fix(5_000, 15.0, speed = null, accuracy = 10.0)))
        assertEquals(0.0, groundSpeedMps(null, a))
        // A receiver reading wins.
        assertEquals(3.0, groundSpeedMps(a, fix(5_000, 500.0, speed = 3.0)))
    }
}
