package io.github.nanunic9379.rideplan.nav

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NavEtaTest {
    @Test fun clockRoundsUpToTheMinute() {
        assertEquals(10 * 60 + 41, NavEta.clockAfter(10 * 60 + 30, 10 * 60 + 1.0))
        assertEquals(10 * 60 + 40, NavEta.clockAfter(10 * 60 + 30, 600.0))
    }

    @Test fun deltaTakesTheNearestDay() {
        assertEquals(10, NavEta.deltaMinutes(5, 23 * 60 + 55))
        assertEquals(-10, NavEta.deltaMinutes(23 * 60 + 55, 5))
        assertEquals(10, NavEta.deltaMinutes(24 * 60 + 5, 23 * 60 + 55))
        assertEquals(10, NavEta.deltaMinutes(10 * 60 + 40, 10 * 60 + 30))
    }

    @Test fun statusAndText() {
        val plan = 10 * 60 + 30
        assertEquals(NavEta.Status.NONE, NavEta.status(plan, null))
        assertEquals(NavEta.Status.ON_TIME, NavEta.status(plan + 1, plan))
        assertEquals(NavEta.Status.LATE, NavEta.status(plan + 2, plan))
        assertEquals(NavEta.Status.EARLY, NavEta.status(plan - 5, plan))
        assertEquals("+10", NavEta.deltaText(plan + 10, plan))
        assertEquals("−3", NavEta.deltaText(plan - 3, plan))
        assertNull(NavEta.deltaText(plan, plan))
        assertNull(NavEta.deltaText(plan, null))
    }

    @Test fun finishIncludesPauses() {
        // 09:00 now, 2 h riding left, 45 min of pauses ahead: 11:45.
        assertEquals(11 * 60 + 45, NavEta.finishClock(9 * 60, 7200.0, 45))
    }
}
