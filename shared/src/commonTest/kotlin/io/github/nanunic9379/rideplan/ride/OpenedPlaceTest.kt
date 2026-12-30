package io.github.nanunic9379.rideplan.ride

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenedPlaceTest {
    private val rides = RideScreenState().apply { page = Page.MAP }

    private fun mayApplyAfter(change: RideScreenState.() -> Unit): Boolean {
        val before = rides.snapshot()
        rides.change()
        return mayStillApply(before, rides.snapshot())
    }

    @Test
    fun appliesWhenNothingChanged() = assertTrue(mayApplyAfter {})

    @Test
    fun appliesOverThePlanWithOnlyItsStartThatWasAlreadyThere() {
        rides.startPlan(LatLon(45.0, 9.0))
        assertTrue(mayApplyAfter {})
    }

    @Test
    fun notAfterARideWasOpened() =
        assertFalse(mayApplyAfter { show(Result.success(Ride("Sunday", emptyList(), emptyList(), Ride.Source.RIDEPLAN_LINK))) })

    @Test
    fun notAfterAPlanWasStartedWithOnePoint() = assertFalse(mayApplyAfter { startPlan(LatLon(45.0, 9.0)) })

    @Test
    fun notAfterALoopWasBegun() {
        rides.startPlan(LatLon(45.0, 9.0))
        assertFalse(mayApplyAfter { loop = LoopSetup() })
    }

    @Test
    fun notAfterNavigationStarted() = assertFalse(mayApplyAfter { navigating = true })

    @Test
    fun notAfterTheRiderWentToAnotherTab() = assertFalse(mayApplyAfter { tab(Page.HOME) })
}
