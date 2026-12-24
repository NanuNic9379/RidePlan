package io.github.nanunic9379.rideplan.ride

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DayProgressTest {
    @Test fun nothingDoneMakesDayOneTheNext() {
        assertEquals(DayProgress.State.NEXT, DayProgress.stateOf(1, 0, 3))
        assertEquals(DayProgress.State.LATER, DayProgress.stateOf(2, 0, 3))
        assertEquals(DayProgress.State.LATER, DayProgress.stateOf(3, 0, 3))
        assertEquals(1, DayProgress.next(0, 3))
    }

    @Test fun onlyTheNextDayHasTheButton() {
        assertEquals(DayProgress.State.DONE, DayProgress.stateOf(1, 1, 3))
        assertTrue(DayProgress.canGo(2, 1, 3))
        assertFalse(DayProgress.canGo(1, 1, 3))
        assertFalse(DayProgress.canGo(3, 1, 3))
    }

    @Test fun staleProgressNeverLeavesThePlanWithoutAButton() {
        // All days (or more) done is a finished or stale count: it starts over, day 1 can go.
        assertEquals(1, DayProgress.next(3, 3))
        assertEquals(1, DayProgress.next(9, 3))
        assertEquals(listOf(true, false, false), (1..3).map { DayProgress.canGo(it, 3, 3) })
        assertEquals(listOf(true, false), (1..2).map { DayProgress.canGo(it, 5, 2) })
        assertEquals(1, (1..4).count { DayProgress.canGo(it, 2, 4) })
    }

    @Test fun nextIsNullOnlyWithoutDays() {
        assertNull(DayProgress.next(0, 0))
    }

    @Test fun arrivalCountsOnlyTheNextDay() {
        assertEquals(1, DayProgress.afterArrival(0, 1, 3))
        assertEquals(2, DayProgress.afterArrival(1, 2, 3))
        assertEquals(1, DayProgress.afterArrival(1, 1, 3)) // a done day ridden again
        assertEquals(1, DayProgress.afterArrival(1, 3, 3)) // a later day: nothing
    }

    @Test fun theDayCountDecidesTheLastDay() {
        // A ride of 3 days: arriving at the end of day 2 is not the end of the trip, day 3 is.
        assertEquals(2, DayProgress.afterArrival(1, 2, 3))
        assertEquals(0, DayProgress.afterArrival(2, 3, 3))
        // Passing the day as its own total (the old mistake) would reset at once; with the real count it does not.
        assertEquals(2, DayProgress.afterArrival(1, 2, 3))
    }

    @Test fun theLastDayClosesTheTrip() {
        assertEquals(0, DayProgress.afterArrival(2, 3, 3))
    }

    @Test fun negativeAndTooLargeCountsAreClamped() {
        assertEquals(DayProgress.State.NEXT, DayProgress.stateOf(1, -4, 2))
        assertEquals(DayProgress.State.NEXT, DayProgress.stateOf(1, 7, 2))
    }
}
