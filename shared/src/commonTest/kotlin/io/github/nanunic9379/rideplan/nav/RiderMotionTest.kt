package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RiderMotionTest {
    // About 111 m per 0.001° of latitude: a straight road north, then east.
    private val bend = RouteLine(listOf(LatLon(45.0, 9.0), LatLon(45.001, 9.0), LatLon(45.001, 9.0015), LatLon(45.001, 9.003)))

    @Test
    fun zoomHoldsNearAThreshold() {
        assertEquals(17.0, RiderMotion.zoomFor(30.0, null))
        assertEquals(17.0, RiderMotion.zoomFor(42.0, 17.0))
        assertEquals(16.0, RiderMotion.zoomFor(46.0, 17.0))
        assertEquals(16.0, RiderMotion.zoomFor(37.0, 16.0))
        assertEquals(17.0, RiderMotion.zoomFor(34.0, 16.0))
        assertEquals(16.0, RiderMotion.zoomFor(83.0, 16.0))
        assertEquals(15.0, RiderMotion.zoomFor(90.0, 16.0))
        assertEquals(15.0, RiderMotion.zoomFor(77.0, 15.0))
        assertEquals(15.0, RiderMotion.zoomFor(120.0, 17.0))
    }

    @Test
    fun anglesTurnTheShortWay() {
        assertEquals(20.0, RiderMotion.angleDelta(350.0, 10.0), 1e-9)
        assertEquals(-20.0, RiderMotion.angleDelta(10.0, 350.0), 1e-9)
        assertEquals(180.0, RiderMotion.angleDelta(0.0, 180.0), 1e-9)
        val next = RiderMotion.approachAngle(350.0, 10.0, 10.0, 0.45)
        assertTrue(next < 1e-3 || next > 359.999 || abs(next - 10.0) < 1e-3, "$next")
        val half = RiderMotion.approachAngle(350.0, 10.0, 0.1, 0.45)
        assertTrue(half > 350.0 || half < 10.0, "turned the long way: $half")
    }

    @Test
    fun glideFollowsTheFixRate() {
        assertEquals(1000L, RiderMotion.glideMs(null))
        assertEquals(400L, RiderMotion.glideMs(50))
        assertEquals(1500L, RiderMotion.glideMs(9000))
        assertEquals(1100L, RiderMotion.glideMs(1100))
    }

    @Test
    fun aCutShortGlideHandsOverItsFrameClock() {
        val frame = 5_000_000_000L
        // The previous glide drew the frame before this one: count from it, so this frame moves.
        assertEquals(frame - 16_666_667L, RiderMotion.glideStart(frame - 16_666_667L, frame))
        // Settled, long ago or the same frame: start afresh on this frame.
        assertEquals(frame, RiderMotion.glideStart(null, frame))
        assertEquals(frame, RiderMotion.glideStart(frame - 2_000_000_000L, frame))
        assertEquals(frame, RiderMotion.glideStart(frame, frame))
    }

    @Test
    fun pointAtFollowsTheRoad() {
        val corner = bend.pointAt(bend.along[1])!!
        assertEquals(45.001, corner.lat, 1e-9)
        assertEquals(9.0, corner.lon, 1e-9)
        val mid = bend.pointAt(bend.along[1] / 2)!!
        assertEquals(45.0005, mid.lat, 1e-9)
        assertEquals(bend.points.first(), bend.pointAt(-5.0))
        assertEquals(bend.points.last(), bend.pointAt(bend.length + 5))
    }

    @Test
    fun headingTurnsGraduallyThroughABend() {
        assertEquals(0.0, bend.headingAt(10.0), 0.5)
        val past = bend.headingAt(bend.along[1] + 50)
        assertEquals(90.0, past, 0.5)
        val turning = bend.headingAt(bend.along[1] - 10)
        assertTrue(turning > 5 && turning < 85, "$turning")
        assertEquals(90.0, bend.headingAt(bend.length), 0.5)
    }

    @Test
    fun aStretchKeepsEveryPointInIt() {
        val at = bend.along[1] / 2
        val ridden = bend.between(0.0, at)
        val ahead = bend.between(at, bend.length)
        assertEquals(listOf(bend.points[0]), ridden.dropLast(1))
        assertEquals(bend.points.drop(1), ahead.drop(1))
        assertEquals(ridden.last(), ahead.first())
        assertEquals(bend.points.drop(3), bend.between(bend.along[2] + 1, bend.length).drop(1))
        assertTrue(bend.between(bend.length + 1, bend.length + 2).isEmpty())
        assertEquals(bend.points, bend.between(0.0, bend.length))
    }

    @Test
    fun parkedGpsDriftDoesNotEndALongStop() {
        val minute = 60_000L
        val reminder = BreakReminder(60 * minute)
        var t = 0L
        // Ride 50 minutes.
        while (t <= 50 * minute) { reminder.update(t, true); t += 1000 }
        // Park 20 minutes, with a drifting "moving" fix every 2 minutes.
        val parkEnd = t + 20 * minute
        while (t < parkEnd) { reminder.update(t, (t / 1000) % 120 == 0L); t += 1000 }
        // Ride 15 more minutes: the long stop reset the clock, so no reminder yet.
        val rideEnd = t + 15 * minute
        while (t < rideEnd) { reminder.update(t, true); t += 1000 }
        assertFalse(reminder.due)
    }

    @Test
    fun breakIsDueAfterRidingTime() {
        val minute = 60_000L
        val reminder = BreakReminder(30 * minute)
        var t = 0L
        while (t <= 31 * minute) { reminder.update(t, true); t += 1000 }
        assertTrue(reminder.due)
    }

    @Test
    fun aLongTimeWithoutPositionsIsAStopNotRiding() {
        val min = 60_000L
        val r = BreakReminder(120 * min)
        for (m in 0L..90L) r.update(m * min, moving = true)
        // Into a garage, lunch, and out again: moving at both ends.
        assertFalse(r.update(180 * min, moving = true))
        for (m in 181L..299L) assertFalse(r.update(m * min, moving = true), "at $m")
        assertTrue(r.update(300 * min, moving = true))
        // A tunnel of 20 minutes: the bike came out 25 km away, it was ridden.
        assertTrue(r.update(320 * min, moving = true, movedM = 25_000.0))
    }
}
