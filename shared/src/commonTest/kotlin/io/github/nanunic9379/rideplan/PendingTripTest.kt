package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.live.PendingTrip
import io.github.nanunic9379.rideplan.live.PendingTrip.Step
import io.github.nanunic9379.rideplan.route.RouteError
import io.github.nanunic9379.rideplan.route.RouteState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PendingTripTest {
    private fun step(
        pending: Boolean = true, plan: Boolean = true, ride: Boolean = true,
        straight: Boolean = false, route: RouteState = RouteState.Idle,
    ) = PendingTrip.step(pending, plan, ride, straight, route)

    @Test fun nothingPendingDoesNothing() = assertEquals(Step.NONE, step(pending = false))

    @Test fun waitsWhileTheRoadIsCalculated() {
        assertEquals(Step.WAIT, step(straight = true))
        assertEquals(Step.WAIT, step(straight = true, route = RouteState.Computing))
        assertEquals(Step.WAIT, step(route = RouteState.Computing))
        assertEquals(Step.WAIT, step(route = RouteState.Checking))
    }

    @Test fun navigatesWhenTheRoadIsReady() = assertEquals(Step.NAVIGATE, step())

    @Test fun routingFailureEndsTheTripAndSharing() {
        val failed = step(route = RouteState.Failed(RouteError.ENGINE))
        assertEquals(Step.ABANDON, failed)
        assertTrue(PendingTrip.dropsSharing(failed))
        assertEquals(Step.ABANDON, step(route = RouteState.NotCovered()))
    }

    @Test fun doneByHandKeepsSharing() {
        val done = step(plan = false, ride = true)
        assertEquals(Step.FINISHED_BY_HAND, done)
        assertFalse(PendingTrip.dropsSharing(done))
    }

    @Test fun leavingThePlanEndsSharing() {
        val left = step(plan = false, ride = false)
        assertEquals(Step.CANCELLED, left)
        assertTrue(PendingTrip.dropsSharing(left))
    }

    @Test fun waitAndNavigateKeepSharing() {
        assertFalse(PendingTrip.dropsSharing(Step.WAIT))
        assertFalse(PendingTrip.dropsSharing(Step.NAVIGATE))
    }
}
