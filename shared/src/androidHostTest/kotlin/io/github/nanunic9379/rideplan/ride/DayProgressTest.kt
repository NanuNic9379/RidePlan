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

    @Test fun allDoneHasNoNextDay() {
        assertNull(DayProgress.next(3, 3))
        assertNull(DayProgress.next(9, 3))
        assertEquals(listOf(false, false, false), (1..3).map { DayProgress.canGo(it, 3, 3) })
    }

    @Test fun arrivalCountsOnlyTheNextDay() {
        assertEquals(1, DayProgress.afterArrival(0, 1, 3))
        assertEquals(2, DayProgress.afterArrival(1, 2, 3))
        assertEquals(1, DayProgress.afterArrival(1, 1, 3)) // a done day ridden again
        assertEquals(1, DayProgress.afterArrival(1, 3, 3)) // a later day: nothing
    }

    @Test fun theLastDayClosesTheTrip() {
        assertEquals(0, DayProgress.afterArrival(2, 3, 3))
    }

    @Test fun negativeAndTooLargeCountsAreClamped() {
        assertEquals(DayProgress.State.NEXT, DayProgress.stateOf(1, -4, 2))
        assertEquals(DayProgress.State.DONE, DayProgress.stateOf(2, 7, 2))
    }
}
