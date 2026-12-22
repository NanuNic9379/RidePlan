package io.github.nanunic9379.rideplan.nav

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NavWarningPriorityTest {
    @Test
    fun nothingActiveShowsNothing() {
        assertNull(NavWarningPriority.pick(emptySet()))
        assertEquals(0, NavWarningPriority.hidden(emptySet()))
    }

    @Test
    fun aSingleWarningIsShown() {
        assertEquals(NavWarning.SUNSET, NavWarningPriority.pick(setOf(NavWarning.SUNSET)))
        assertEquals(0, NavWarningPriority.hidden(setOf(NavWarning.SUNSET)))
    }

    @Test
    fun theMostUrgentComesFirst() {
        val all = NavWarning.entries.toSet()
        assertEquals(NavWarning.SPEED_CAMERA, NavWarningPriority.pick(all))
        assertEquals(all.size - 1, NavWarningPriority.hidden(all))
        assertEquals(NavWarning.entries.toList(), NavWarningPriority.ordered(all))
    }

    @Test
    fun aSpeedCameraBeatsEverythingElse() {
        val active = setOf(NavWarning.SUNSET, NavWarning.ZTL, NavWarning.SPEED_CAMERA, NavWarning.BREAK)
        assertEquals(NavWarning.SPEED_CAMERA, NavWarningPriority.pick(active))
    }

    @Test
    fun lowFuelBeatsTheLegalAndComfortWarnings() {
        val active = setOf(NavWarning.ZTL, NavWarning.LOW_RANGE, NavWarning.BREAK, NavWarning.DETOUR)
        assertEquals(NavWarning.LOW_RANGE, NavWarningPriority.pick(active))
    }

    @Test
    fun aSafetyWarningCannotBeCycledAway() {
        val active = setOf(NavWarning.SPEED_CAMERA, NavWarning.SUNSET)
        for (cycle in -3..6) assertEquals(NavWarning.SPEED_CAMERA, NavWarningPriority.pick(active, cycle))
        assertFalse(NavWarningPriority.canCycle(active))
    }

    @Test
    fun withoutSafetyWarningsTheRiderCanWalkThroughTheRest() {
        val active = setOf(NavWarning.SUNSET, NavWarning.ZTL, NavWarning.BREAK)
        assertTrue(NavWarningPriority.canCycle(active))
        assertEquals(NavWarning.ZTL, NavWarningPriority.pick(active, 0))
        assertEquals(NavWarning.BREAK, NavWarningPriority.pick(active, 1))
        assertEquals(NavWarning.SUNSET, NavWarningPriority.pick(active, 2))
        assertEquals(NavWarning.ZTL, NavWarningPriority.pick(active, 3))
    }

    @Test
    fun oneWarningHasNothingToCycle() {
        assertFalse(NavWarningPriority.canCycle(setOf(NavWarning.ZTL)))
    }

    @Test
    fun theRiderTapsResetWhenTheSetChanges() {
        val w = NavWarnings()
        w.report(NavWarning.ZTL)
        w.report(NavWarning.SUNSET)
        w.next()
        assertEquals(NavWarning.SUNSET, w.shown)
        w.report(NavWarning.SPEED_CAMERA)
        assertEquals(NavWarning.SPEED_CAMERA, w.shown)
        w.clear(NavWarning.SPEED_CAMERA)
        assertEquals(NavWarning.ZTL, w.shown)
    }

    @Test
    fun aRoadConditionIsBelowTheCamerasAndAboveTheGroupAndBreakWarnings() {
        val order = NavWarning.entries
        assertTrue(order.indexOf(NavWarning.ROAD_CONDITION) > order.indexOf(NavWarning.SPEED_CAMERA))
        assertTrue(order.indexOf(NavWarning.ROAD_CONDITION) > order.indexOf(NavWarning.AVERAGE_SPEED))
        assertTrue(order.indexOf(NavWarning.ROAD_CONDITION) < order.indexOf(NavWarning.FRIEND))
        assertTrue(order.indexOf(NavWarning.ROAD_CONDITION) < order.indexOf(NavWarning.DETOUR))
        assertTrue(order.indexOf(NavWarning.ROAD_CONDITION) < order.indexOf(NavWarning.BREAK))
        assertFalse(NavWarning.ROAD_CONDITION.safety)
        assertEquals(NavWarning.SPEED_CAMERA, NavWarningPriority.pick(setOf(NavWarning.ROAD_CONDITION, NavWarning.SPEED_CAMERA)))
        assertEquals(NavWarning.ROAD_CONDITION, NavWarningPriority.pick(setOf(NavWarning.ROAD_CONDITION, NavWarning.FRIEND, NavWarning.BREAK)))
    }
}
