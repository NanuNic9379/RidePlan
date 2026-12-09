package io.github.nanunic9379.rideplan.ride

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StopUndoStackTest {
    private val a = Stop("A", LatLon(45.0, 10.0))
    private val b = Stop(null, LatLon(45.1, 10.1), Stop.Kind.VIA)
    private val c = Stop("C", LatLon(45.2, 10.2))
    private val d = Stop(null, LatLon(45.3, 10.3), Stop.Kind.VIA)

    @Test
    fun emptyHasNothingToUndo() {
        val s = StopUndoStack()
        assertFalse(s.canUndo)
        assertNull(s.undo(listOf(a, c)))
    }

    @Test
    fun undoesOneStepAtATime() {
        val s = StopUndoStack()
        s.record(listOf(a, b, c), listOf(a, c))
        s.record(listOf(a, c), listOf(c, a))
        assertTrue(s.canUndo)
        assertEquals(listOf(a, c), s.undo(listOf(c, a)))
        assertEquals(listOf(a, b, c), s.undo(listOf(a, c)))
        assertFalse(s.canUndo)
        assertNull(s.undo(listOf(a, b, c)))
    }

    @Test
    fun keepsOnlyTheLastFiftySteps() {
        val s = StopUndoStack()
        var stops = listOf(a, c)
        repeat(60) { i ->
            val next = listOf(a, Stop(null, LatLon(46.0 + i / 100.0, 10.0), Stop.Kind.VIA), c)
            s.record(stops, next)
            stops = next
        }
        var steps = 0
        while (true) {
            stops = s.undo(stops) ?: break
            steps++
        }
        assertEquals(StopUndoStack.MAX_UNDO, steps)
    }

    @Test
    fun anOutsideChangeDropsTheOldSteps() {
        val s = StopUndoStack()
        s.record(listOf(a, b, c), listOf(a, c))
        // The stops changed some other way (a fuel stop added): undoing would lose that.
        assertNull(s.undo(listOf(a, d, c)))
        assertFalse(s.canUndo)
        // A new edit after an outside change starts a fresh history.
        s.record(listOf(a, b, c), listOf(a, c))
        s.record(listOf(a, d, c), listOf(a, c))
        assertEquals(listOf(a, d, c), s.undo(listOf(a, c)))
        assertNull(s.undo(listOf(a, d, c)))
    }

    @Test
    fun noOpEditsAreNotRecorded() {
        val s = StopUndoStack()
        s.record(listOf(a, c), listOf(a, c))
        assertFalse(s.canUndo)
    }

    @Test
    fun clearForgetsEverything() {
        val s = StopUndoStack()
        s.record(listOf(a, b, c), listOf(a, c))
        s.clear()
        assertFalse(s.canUndo)
        assertNull(s.undo(listOf(a, c)))
    }

    @Test
    fun restoringStopsPutsThemBack() {
        val ride = Ride(null, emptyList(), listOf(a, c), Ride.Source.PLANNED)
        assertEquals(listOf(a, b, c), ride.withStopsRestored(listOf(a, b, c)).stops)
    }
}
