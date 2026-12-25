package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.RidingMode
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.Unpaved
import kotlin.test.Test
import kotlin.test.assertEquals

/** The one-line "Options" summary of the ride sheet (#498) names what the route avoids, in a fixed order. */
class RideSheetSummaryTest {
    @Test
    fun fastModeAvoidsOnlyUnpavedByDefault() {
        assertEquals(listOf(AvoidKind.UNPAVED), avoidedKinds(RidingMode.FAST.options))
    }

    @Test
    fun curvyModeAvoidsMotorwaysTollsUnpavedAndTowns() {
        assertEquals(
            listOf(AvoidKind.MOTORWAYS, AvoidKind.TOLLS, AvoidKind.UNPAVED, AvoidKind.TOWNS),
            avoidedKinds(RidingMode.CURVY.options),
        )
    }

    @Test
    fun unpavedStretchesLeftOnTheRouteAreNotClaimedAsAvoided() {
        val options = RidingMode.FAST.options
        assertEquals(listOf(AvoidKind.UNPAVED_REMAINS), avoidedKinds(options, unpavedRemains = true))
        // Allowing unpaved roads never names them, remaining or not.
        assertEquals(emptyList(), avoidedKinds(RouteOptions(unpaved = Unpaved.ALLOW), unpavedRemains = true))
    }

    @Test
    fun allowingUnpavedDropsItFromTheSummary() {
        val options = RidingMode.BALANCED.options.copy(unpaved = Unpaved.ALLOW)
        assertEquals(listOf(AvoidKind.TOLLS), avoidedKinds(options))
    }

    @Test
    fun aSmallBikeAlwaysAvoidsMotorwaysEvenWithTheSwitchOff() {
        val options = RouteOptions(noMotorways = true, avoidHighways = false, unpaved = Unpaved.PREFER)
        assertEquals(listOf(AvoidKind.MOTORWAYS), avoidedKinds(options))
    }

    @Test
    fun nothingAvoidedGivesAnEmptyList() {
        assertEquals(emptyList(), avoidedKinds(RouteOptions(unpaved = Unpaved.ALLOW)))
    }

    @Test
    fun ferriesComeAfterUnpaved() {
        val options = RouteOptions(avoidFerries = true, avoidHighways = true)
        assertEquals(listOf(AvoidKind.MOTORWAYS, AvoidKind.UNPAVED, AvoidKind.FERRIES), avoidedKinds(options))
    }
}
