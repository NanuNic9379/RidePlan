package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.SavedPlace
import io.github.nanunic9379.rideplan.route.RegionDownload
import io.github.nanunic9379.rideplan.route.RouteState
import io.github.nanunic9379.rideplan.route.RoutingRegion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RideScreenStateTest {
    private fun ride(source: Ride.Source) =
        Ride("Ride", emptyList(), listOf(Stop("A", LatLon(40.0, 15.0)), Stop("B", LatLon(40.5, 16.0))), source)

    private fun takeHeld(s: RideScreenState): Result<Ride>? {
        var taken: Result<Ride>? = null
        s.openHeld { taken = it }
        return taken
    }

    private val broken = Result.failure<Ride>(ImportException(ImportError.UNKNOWN_FORMAT))
    private val unreadable = Result.failure<Ride>(ImportException(ImportError.FILE_UNREADABLE))

    /** The end of a navigation, as the phone does it. */
    private fun endNavigation(s: RideScreenState) {
        s.navigating = false
        s.openHeld { s.openIncoming(it) {} }
    }

    private fun riding() = RideScreenState().apply {
        show(Result.success(ride(Ride.Source.GPX)))
        navigating = true
    }

    /** #399: the rider sees the good ride and, once, that the other link was broken. */
    @Test
    fun aBrokenLinkAfterAGoodRideIsToldWhenTheRideOpens() {
        val s = riding()
        val good = ride(Ride.Source.RIDEPLAN_LINK)
        s.hold(Result.success(good))
        s.hold(broken)
        assertNull(s.error, "nothing on the ride being navigated")
        endNavigation(s)
        assertEquals(good, s.ride)
        assertEquals(broken.exceptionOrNull(), s.error)
        s.error = null
        s.navigating = true
        endNavigation(s)
        assertNull(s.error, "only once")
    }

    @Test
    fun ofTwoBrokenLinksTheLastOneIsTold() {
        val s = riding()
        val current = s.ride
        s.hold(broken)
        s.hold(unreadable)
        endNavigation(s)
        assertEquals(current, s.ride)
        assertEquals(unreadable.exceptionOrNull(), s.error)
    }

    /** A ride that arrives after a broken link is what the rider was after: the failure is forgotten. */
    @Test
    fun aGoodRideAfterABrokenLinkForgetsTheFailure() {
        val s = riding()
        s.hold(broken)
        s.hold(Result.success(ride(Ride.Source.RIDEPLAN_LINK)))
        endNavigation(s)
        assertNull(s.error)
        s.navigating = true
        s.hold(Result.success(ride(Ride.Source.RIDEPLAN_LINK)))
        s.hold(broken)
        s.hold(Result.success(ride(Ride.Source.GPX)))
        endNavigation(s)
        assertNull(s.error)
    }

    @Test
    fun aHeldFailureDoesNotOutliveTheHeldRide() {
        listOf<RideScreenState.() -> Unit>({ goHome() }, { show(Result.success(ride(Ride.Source.GPX))) }).forEach { leave ->
            val s = riding()
            s.hold(Result.success(ride(Ride.Source.RIDEPLAN_LINK)))
            s.hold(broken)
            s.leave()
            s.navigating = true
            endNavigation(s)
            assertNull(s.error)
            s.navigating = true
            s.hold(Result.success(ride(Ride.Source.RIDEPLAN_LINK)))
            endNavigation(s)
            assertNull(s.error)
        }
    }

    private fun quickTrip() = RideScreenState().apply {
        quickOrigin = Page.MAP
        startQuickTrip(LatLon(40.0, 15.0), SavedPlace("p", "Home", 40.5, 16.0))
        finishPlan("Home")
        navigating = true
    }

    /** #170: the quick trip leaves nothing behind, but a ride received on the way still opens. */
    @Test
    fun aRideReceivedDuringAQuickTripOpensWhenItEnds() {
        val s = quickTrip()
        val received = ride(Ride.Source.RIDEPLAN_LINK)
        s.hold(Result.success(received))
        s.hold(broken)
        s.endQuickTrip()
        assertNull(s.ride, "nothing of the quick trip is left")
        assertFalse(s.quickTrip)
        assertEquals(Page.MAP, s.page)
        s.openHeld { s.openIncoming(it) {} }
        assertEquals(received, s.ride)
        assertEquals(broken.exceptionOrNull(), s.error)
    }

    @Test
    fun aBrokenLinkReceivedDuringAQuickTripIsToldWhenItEnds() {
        val s = quickTrip()
        s.hold(broken)
        s.endQuickTrip()
        s.openHeld { s.openIncoming(it) {} }
        assertNull(s.ride)
        assertEquals(broken.exceptionOrNull(), s.error)
    }

    /** #402: the approach and the ride it leads to are one trip: the received ride waits for both. */
    @Test
    fun aRideReceivedDuringAnApproachWaitsForTheRideItLeadsTo() {
        val s = riding()
        val received = ride(Ride.Source.RIDEPLAN_LINK)
        val next = ride(Ride.Source.GPX)
        s.hold(Result.success(received))
        s.hold(broken)
        s.continueFromApproach { s.show(Result.success(next)) }
        assertNull(takeHeld(s), "the next navigation is about to start")
        s.navigateWhenRouted = false
        s.navigating = true
        assertNull(takeHeld(s))
        endNavigation(s)
        assertEquals(received, s.ride)
        assertEquals(broken.exceptionOrNull(), s.error)
    }

    /** The road to the next ride never came and the rider left it: nothing else is going to start. */
    @Test
    fun aHeldRideOpensWhenTheContinuationIsLeftBeforeItStarts() {
        val s = riding()
        val received = ride(Ride.Source.RIDEPLAN_LINK)
        s.hold(Result.success(received))
        s.continueFromApproach { s.show(Result.success(ride(Ride.Source.GPX))) }
        // A broken link meanwhile shows its error and drops nothing.
        s.openIncoming(broken) {}
        s.goHome()
        endNavigation(s)
        assertEquals(received, s.ride)
    }

    /** The way to the next ride is left for a new plan: the held ride waits for that too. */
    @Test
    fun aHeldRideNeverReplacesAPlanTheRiderBegan() {
        val received = ride(Ride.Source.RIDEPLAN_LINK)
        listOf<RideScreenState.() -> Unit>({ finishPlan() }, { goHome() }).forEach { end ->
            val s = riding()
            s.hold(Result.success(received))
            s.continueFromApproach { s.show(Result.success(ride(Ride.Source.GPX))) }
            s.startPlan(LatLon(40.0, 15.0))
            s.plan = s.plan!!.withTap(LatLon(40.5, 16.0))
            assertNull(takeHeld(s), "the plan stays")
            s.ride = s.plan!!.ride()
            s.end()
            assertEquals(received, takeHeld(s)?.getOrNull())
        }
    }

    @Test
    fun deletingAllDataForgetsTheHeldRide() {
        val s = riding()
        s.hold(Result.success(ride(Ride.Source.RIDEPLAN_LINK)))
        s.hold(broken)
        s.continueFromApproach { s.show(Result.success(ride(Ride.Source.GPX))) }
        s.goHome()
        s.dropHeld()
        assertNull(takeHeld(s))
        assertNull(s.error)
    }

    /** #48: a ride received by link is not saved by itself; the others are. */
    @Test
    fun previewOnlyForReceivedRides() {
        val s = RideScreenState()
        s.show(Result.success(ride(Ride.Source.RIDEPLAN_LINK)))
        assertTrue(s.isPreview)
        s.savedId = "abc"
        assertFalse(s.isPreview, "after saving it is no longer a preview")
        s.show(Result.success(ride(Ride.Source.GPX)))
        assertFalse(s.isPreview)
        s.show(Result.success(ride(Ride.Source.GOOGLE_LINK)))
        assertFalse(s.isPreview)
    }

    /**
     * #399: a link opened from the group chat while riding must not end the navigation (and the
     * recording of the ride): it waits until the navigation is over.
     */
    @Test
    fun aRideOpenedWhileNavigatingWaitsForTheEnd() {
        val s = RideScreenState()
        val current = ride(Ride.Source.GPX)
        s.show(Result.success(current))
        s.savedId = "mine"
        s.navigating = true
        val shared = Result.success(ride(Ride.Source.RIDEPLAN_LINK))
        s.hold(shared)
        assertEquals(shared, s.held)
        assertFalse(s.busy)
        assertTrue(s.navigating, "still navigating")
        assertEquals(current, s.ride)
        assertEquals("mine", s.savedId)
        assertNull(takeHeld(s), "not while navigating")
        assertEquals(shared, s.held)
        s.navigating = false
        assertEquals(shared, takeHeld(s))
        assertNull(s.held)
        assertNull(takeHeld(s), "only once")
    }

    @Test
    fun aHeldRideIsDroppedWhenAnotherIsShownOrTheRiderGoesHome() {
        val s = RideScreenState()
        s.navigating = true
        s.hold(Result.success(ride(Ride.Source.RIDEPLAN_LINK)))
        s.navigating = false
        s.show(Result.success(ride(Ride.Source.GPX)))
        assertNull(s.held)
        s.navigating = true
        s.hold(Result.success(ride(Ride.Source.RIDEPLAN_LINK)))
        s.goHome()
        assertNull(s.held)
    }

    /** A broken link or file leaves the ride on screen: its route calculation goes on. */
    @Test
    fun aFailedImportDoesNotStopTheRouteBeingCalculated() {
        val s = RideScreenState()
        val current = ride(Ride.Source.GPX)
        val invite = RideGroupKey.random()
        s.show(Result.success(current.copy(invite = invite)))
        val download = RegionDownload(RoutingRegion("region", listOf(6.0, 43.0, 14.0, 47.0), "f.tar", 10, 20, "sha", "2026-12-01", "3.5"))
        listOf(RouteState.Checking, RouteState.Computing, RouteState.Downloading(download, 1)).forEach { running ->
            s.route = running
            s.busy = true
            val error = ImportException(ImportError.UNKNOWN_FORMAT)
            var cancelled = false
            s.openIncoming(Result.failure(error)) { cancelled = true }
            assertFalse(cancelled, "the calculation goes on while $running")
            assertEquals(running, s.route)
            assertEquals(current, s.ride)
            assertEquals(invite, s.groupInvite, "the invite of the ride on screen is still asked")
            assertEquals(error, s.error)
            assertFalse(s.busy)
        }
    }

    @Test
    fun anImportedRideStopsTheRouteOfThePreviousOne() {
        val s = RideScreenState()
        s.show(Result.success(ride(Ride.Source.GPX)))
        s.route = RouteState.Computing
        var cancelled = false
        val next = ride(Ride.Source.GOOGLE_LINK)
        s.openIncoming(Result.success(next)) { cancelled = true }
        assertTrue(cancelled)
        assertEquals(next, s.ride)
        assertEquals(RouteState.Idle, s.route)
    }

    /** #399: a broken link after a good one, both while riding: the good ride is still shown at the end. */
    @Test
    fun aHeldRideIsNotReplacedByAFailure() {
        val s = RideScreenState()
        val broken = Result.failure<Ride>(ImportException(ImportError.UNKNOWN_FORMAT))
        val first = Result.success(ride(Ride.Source.RIDEPLAN_LINK))
        val second = Result.success(ride(Ride.Source.GPX))
        fun hold(result: Result<Ride>) {
            s.busy = true
            s.hold(result)
            assertFalse(s.busy)
        }
        s.navigating = true
        hold(broken)
        assertEquals(broken, s.held, "a lone failure is shown after the navigation")
        hold(first)
        assertEquals(first, s.held)
        hold(broken)
        assertEquals(first, s.held, "the good ride stays")
        hold(second)
        assertEquals(second, s.held, "the newer ride wins")
        s.navigating = false
        assertEquals(second, takeHeld(s))
    }

    @Test
    fun aFailedImportWithNoRideOrAnEmptyPlanOnlyShowsTheError() {
        val s = RideScreenState()
        val error = ImportException(ImportError.UNKNOWN_FORMAT)
        s.openIncoming(Result.failure(error)) { error("nothing to cancel") }
        assertNull(s.ride)
        assertEquals(error, s.error)
        s.startPlan()
        val plan = s.plan
        s.openIncoming(Result.failure(error)) { error("nothing to cancel") }
        assertEquals(plan, s.plan)
        assertEquals(error, s.error)
    }

    /** #2: after an edit on the map the camera stays put, until another ride is shown. */
    @Test
    fun stopsEditedResetsWithANewRide() {
        val s = RideScreenState()
        s.show(Result.success(ride(Ride.Source.GOOGLE_LINK)))
        assertFalse(s.stopsEdited)
        s.stopsEdited = true
        s.show(Result.success(ride(Ride.Source.GPX)))
        assertFalse(s.stopsEdited)
        s.stopsEdited = true
        s.goHome()
        assertFalse(s.stopsEdited)
    }

    /** #33: a plan is not a saved ride until "Done"; back asks only when points would be lost. */
    @Test
    fun planningFromStartToDone() {
        val s = RideScreenState()
        s.page = Page.MAP
        s.startPlan()
        assertTrue(s.onMap)
        assertTrue(s.stopsEdited, "the camera does not jump while tapping")
        assertFalse(s.askBeforeLeavingPlan(), "nothing tapped: leave at once")
        assertFalse(s.hasPlanInProgress, "an empty plan is not work to protect")
        assertNull(s.finishPlan(), "no route without two points")
        s.plan = s.plan!!.withTap(LatLon(45.8, 9.1)).withTap(LatLon(46.0, 9.2)).withName("Lake")
        assertTrue(s.hasPlanInProgress)
        assertTrue(s.askBeforeLeavingPlan())
        assertTrue(s.planLeaving)
        s.planLeaving = false
        val done = s.finishPlan()!!
        assertEquals("Lake", done.name)
        assertNull(s.plan)
        assertTrue(s.panelOpen)
        assertFalse(s.stopsEdited, "the finished ride is framed")
        assertFalse(s.askBeforeLeavingPlan())
    }

    /** #33: leaving a plan started from the map goes back to the map, not to the rides. */
    @Test
    fun leavingAPlanKeepsTheTab() {
        val s = RideScreenState()
        s.page = Page.MAP
        s.startPlan()
        s.goHome()
        assertEquals(Page.MAP, s.page)
        assertNull(s.plan)
        assertNull(s.ride)
        s.startPlan()
        s.show(Result.success(ride(Ride.Source.GPX)))
        assertNull(s.plan, "an imported ride ends the plan")
    }
}
