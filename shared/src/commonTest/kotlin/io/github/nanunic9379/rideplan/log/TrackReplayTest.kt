package io.github.nanunic9379.rideplan.log

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrackReplayTest {
    private fun p(t: Int, kmh: Int? = 50) = TrackPoint(45.0 + t * 1e-4, 9.0, t, kmh)

    /** Points 4 s apart, then a 60 s step (a long straight simplified away), then 2 s. */
    private val track = listOf(p(0, 40), p(4, 60), p(8, null), p(12, 80), p(72, 90), p(74, 100))
    private val lean = listOf(0, 20, 30, null, 10, 0)

    @Test
    fun noPointsNoCursor() {
        assertNull(TrackReplay.at(emptyList(), null, 3.0))
        assertNull(TrackReplay.span(emptyList()))
    }

    @Test
    fun startAndEndAreClamped() {
        val before = assertNotNull(TrackReplay.at(track, lean, -5.0))
        assertEquals(0, before.index)
        assertEquals(0f, before.fraction)
        assertEquals(40.0, before.kmh)
        assertEquals(0.0, before.lean)
        val after = assertNotNull(TrackReplay.at(track, lean, 500.0))
        assertEquals(track.lastIndex, after.index)
        assertEquals(74.0, after.t)
        assertEquals(100.0, after.kmh)
        assertEquals(0..74, TrackReplay.span(track))
    }

    @Test
    fun onePointStaysThere() {
        val fix = assertNotNull(TrackReplay.at(listOf(p(5, 30)), listOf(12), 99.0))
        assertEquals(0, fix.index)
        assertEquals(30.0, fix.kmh)
        assertEquals(12.0, fix.lean)
        assertEquals(5..5, TrackReplay.span(listOf(p(5))))
    }

    @Test
    fun positionSpeedAndLeanBlendInTime() {
        val fix = assertNotNull(TrackReplay.at(track, lean, 1.0))
        assertEquals(0, fix.index)
        assertEquals(0.25f, fix.fraction)
        assertEquals(45.0, fix.kmh)
        assertEquals(5.0, fix.lean)
        assertFalse(fix.gap)
        // Exactly on a point: that point, at the start of its step.
        val on = assertNotNull(TrackReplay.at(track, lean, 4.0))
        assertEquals(1, on.index)
        assertEquals(0f, on.fraction)
        assertEquals(60.0, on.kmh)
        assertEquals(20.0, on.lean)
    }

    @Test
    fun aMissingValueIsNeverZero() {
        // Speed unknown at t = 8: no speed on either side of it.
        assertNull(TrackReplay.at(track, lean, 6.0)?.kmh)
        assertNull(TrackReplay.at(track, lean, 10.0)?.kmh)
        assertNull(TrackReplay.at(track, lean, 8.0)?.kmh)
        // Lean unknown at the point at t = 12: none from 8 to 12.
        assertEquals(25.0, TrackReplay.at(track, lean, 6.0)?.lean)
        assertNull(TrackReplay.at(track, lean, 10.0)?.lean)
        assertNull(TrackReplay.at(track, lean, 12.0)?.lean)
        // No lean recorded at all.
        assertNull(TrackReplay.at(track, null, 1.0)?.lean)
        assertEquals(45.0, TrackReplay.at(track, null, 1.0)?.kmh)
    }

    @Test
    fun aLongStepIsAGap() {
        val fix = assertNotNull(TrackReplay.at(track, lean, 42.0))
        assertEquals(3, fix.index)
        assertEquals(0.5f, fix.fraction)
        assertTrue(fix.gap)
        assertNull(fix.kmh)
        assertNull(fix.lean)
        // On the saved point at its edge, that point's own figures.
        val edge = assertNotNull(TrackReplay.at(track, lean, 12.0))
        assertFalse(edge.gap)
        assertEquals(80.0, edge.kmh)
        // After the gap the figures come back.
        val back = assertNotNull(TrackReplay.at(track, lean, 73.0))
        assertFalse(back.gap)
        assertEquals(95.0, back.kmh)
        assertEquals(5.0, back.lean)
    }

    @Test
    fun pointsAtTheSameSecond() {
        val same = listOf(p(0, 10), p(3, 20), p(3, 30), p(6, 40))
        val fix = assertNotNull(TrackReplay.at(same, null, 3.0))
        assertEquals(2, fix.index)
        assertEquals(30.0, fix.kmh)
        val mid = assertNotNull(TrackReplay.at(same, null, 4.5))
        assertEquals(2, mid.index)
        assertEquals(35.0, mid.kmh)
    }

    @Test
    fun advanceFollowsTheSpeedAndStopsAtTheEnd() {
        assertEquals(10.5, TrackReplay.advance(10.0, 0.5, 1, 74))
        assertEquals(18.0, TrackReplay.advance(10.0, 0.5, 16, 74))
        assertEquals(74.0, TrackReplay.advance(70.0, 1.0, 16, 74))
        assertEquals(10.0, TrackReplay.advance(10.0, -1.0, 4, 74))
        assertEquals(listOf(1, 4, 16), TrackReplay.speeds)
    }
}
