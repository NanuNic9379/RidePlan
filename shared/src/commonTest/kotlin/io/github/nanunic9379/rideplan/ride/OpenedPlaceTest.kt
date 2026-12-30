package io.github.nanunic9379.rideplan.ride

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A place that took a while to find is planned only when [RideScreenState.riderActions] did not move. */
class OpenedPlaceTest {
    private val here = LatLon(45.0, 9.0)
    private val ride = Ride("Sunday", emptyList(), emptyList(), Ride.Source.RIDEPLAN_LINK)
    private val rides = RideScreenState()

    private fun counts(action: RideScreenState.() -> Unit): Boolean {
        val before = rides.riderActions
        rides.action()
        return rides.riderActions != before
    }

    @Test
    fun whatTheAppWritesDoesNotCount() {
        rides.show(Result.success(ride))
        assertFalse(
            counts {
                this.ride = this@OpenedPlaceTest.ride.copy(name = "Road")
                route = io.github.nanunic9379.rideplan.route.RouteState.Computing
                savedId = "saved"
                page = Page.MAP
            },
        )
    }

    @Test
    fun whatTheRiderDoesCounts() {
        assertTrue(counts { show(Result.success(this@OpenedPlaceTest.ride)) })
        assertTrue(counts { startPlan(here) })
        assertTrue(counts { plan = plan?.withPlace("Bar", LatLon(46.0, 9.0)) })
        assertTrue(counts { loop = LoopSetup() })
        assertTrue(counts { goHome() })
        assertTrue(counts { tab(Page.YOU) })
        assertTrue(counts { open(Dest.Garage) })
        assertTrue(counts { navigating = true })
        assertTrue(counts { choosingPhotoSpot = true })
        assertTrue(counts { photoSpotCoordinate = here })
        assertTrue(counts { stopsEdited = true })
    }

    @Test
    fun aBrokenLinkDoesNotCount() = assertFalse(counts { show(Result.failure(IllegalStateException("broken"))) })

    @Test
    fun openingASheetPageCountsAndClosingItDoesNot() {
        assertTrue(counts { sheetPage = RidePage.OPTIONS })
        assertFalse(counts { sheetPage = null })
    }

    @Test
    fun theListenerStaysWhileAnyOtherRequestOfTheMapIsRunning() {
        assertFalse(mapListenerInUse(navigating = false, locating = false, planLocating = false, firstFix = false))
        assertTrue(mapListenerInUse(navigating = true, locating = false, planLocating = false, firstFix = false))
        assertTrue(mapListenerInUse(navigating = false, locating = true, planLocating = false, firstFix = false))
        assertTrue(mapListenerInUse(navigating = false, locating = false, planLocating = true, firstFix = false))
        assertTrue(mapListenerInUse(navigating = false, locating = false, planLocating = false, firstFix = true))
    }

    @Test
    fun aNewPlanNeverStartsNavigatingByItself() {
        rides.approachTo = "saved"
        rides.navigateWhenRouted = true
        rides.startPlan(here)
        assertNull(rides.approachTo)
        assertFalse(rides.navigateWhenRouted)
    }

    @Test
    fun theProgressOfALoopSearchDoesNotCountButStartingItDoes() {
        rides.loop = LoopSetup()
        assertTrue(counts { loop = loop?.copy(phase = LoopSetup.Phase.Searching()) })
        assertFalse(counts { loop = loop?.copy(phase = LoopSetup.Phase.Searching(2)) })
        assertFalse(counts { loop = loop?.copy(phase = LoopSetup.Phase.NoRoute) })
    }
}
