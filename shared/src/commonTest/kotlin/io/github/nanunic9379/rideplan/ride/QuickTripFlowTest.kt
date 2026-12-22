package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.MissingCoverage
import io.github.nanunic9379.rideplan.route.RegionDownload
import io.github.nanunic9379.rideplan.route.RidingMode
import io.github.nanunic9379.rideplan.route.RoadDataStatus
import io.github.nanunic9379.rideplan.route.RouteError
import io.github.nanunic9379.rideplan.route.RouteInfo
import io.github.nanunic9379.rideplan.route.RouteState
import io.github.nanunic9379.rideplan.route.RoutingRegion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QuickTripFlowTest {
    private val a = LatLon(45.0, 9.0)
    private val b = LatLon(45.2, 9.2)

    private fun download(bytes: Long = 212_000_000, tarBytes: Long = 500_000_000) =
        RegionDownload(RoutingRegion("it-nord-est", listOf(6.0, 43.0, 14.0, 47.0), "f.tar", bytes, tarBytes, "sha", "2026-12-01", "3.5"))

    private val planned = PlanDraft().withStartHere(a).withPlace("Work", b)

    private fun routedRide() = planned.ride().copy(track = listOf(a, b), route = RouteInfo(14.2, 1080.0, "it", "2026-12-01", "test"))

    private fun step(route: RouteState, ride: Ride? = planned.ride()) = QuickTripFlow.step(route, ride)

    @Test
    fun readyRoadWithTheDefaultModeGoesStraightToTheRideDisplay() {
        val ready = step(RouteState.Idle, routedRide())
        assertEquals(QuickTripFlow.Step.Ready(14.2, 1080.0), ready)
        assertTrue(QuickTripFlow.startsAtOnce(ready, RidingMode.FAST))
        assertFalse(QuickTripFlow.showsSheet(ready, RidingMode.FAST))
    }

    @Test
    fun readyRoadInAnotherModeAsksFirst() {
        val ready = step(RouteState.Idle, routedRide())
        assertFalse(QuickTripFlow.startsAtOnce(ready, RidingMode.CURVY))
        assertTrue(QuickTripFlow.showsSheet(ready, RidingMode.CURVY))
        // A custom set of switches has no mode at all.
        assertFalse(QuickTripFlow.startsAtOnce(ready, null))
        assertTrue(QuickTripFlow.showsSheet(ready, null))
    }

    @Test
    fun aRiderWhoTouchedTheModeStartsWithTheButton() {
        val ready = step(RouteState.Idle, routedRide())
        assertFalse(QuickTripFlow.startsAtOnce(ready, RidingMode.FAST, chose = true))
        assertTrue(QuickTripFlow.showsSheet(ready, RidingMode.FAST, chose = true))
    }

    @Test
    fun theRoadStillBeingWorkedOutShowsNothing() {
        for (route in listOf(RouteState.Checking, RouteState.Computing, RouteState.Idle)) {
            // Idle with only the straight line between the stops is not a road yet.
            val working = step(route)
            assertEquals(QuickTripFlow.Step.Working, working)
            assertFalse(QuickTripFlow.showsSheet(working, RidingMode.FAST))
            assertFalse(QuickTripFlow.startsAtOnce(working, RidingMode.FAST))
        }
    }

    @Test
    fun missingRoadDataShowsTheSheetWhateverTheMode() {
        val states = listOf(
            RouteState.NeedsData(download(), freeBytes = 50_000_000_000),
            RouteState.NeedsData(download(), waitingForWifi = true, freeBytes = 50_000_000_000),
            RouteState.NeedsData(download(), freeBytes = 100_000_000),
            RouteState.Downloading(download(), 90_000_000, automatic = true),
            RouteState.NotCovered(),
            RouteState.Failed(RouteError.NO_ROUTE),
        )
        for (route in states) {
            val s = step(route)
            assertTrue(QuickTripFlow.showsSheet(s, RidingMode.FAST), route.toString())
            assertFalse(QuickTripFlow.startsAtOnce(s, RidingMode.FAST), route.toString())
        }
    }

    @Test
    fun theDownloadStatesMapToTheSavedRideStatuses() {
        val big = 50_000_000_000L
        assertEquals(RoadDataStatus.Ready, QuickTripFlow.roadData(step(RouteState.Idle, routedRide())))
        assertEquals(
            RoadDataStatus.Downloading(90_000_000, 212_000_000),
            QuickTripFlow.roadData(step(RouteState.Downloading(download(), 90_000_000, automatic = true))),
        )
        assertEquals(
            RoadDataStatus.WaitingForWifi(212_000_000),
            QuickTripFlow.roadData(step(RouteState.NeedsData(download(), waitingForWifi = true, freeBytes = big))),
        )
        assertEquals(RoadDataStatus.Manual, QuickTripFlow.roadData(step(RouteState.NeedsData(download(), freeBytes = big))))
        assertNull(QuickTripFlow.roadData(step(RouteState.Failed(RouteError.NETWORK))))
        assertNull(QuickTripFlow.roadData(QuickTripFlow.Step.Working))
    }

    @Test
    fun aFullPhoneIsToldSoBeforeAnyNetworkRule() {
        // 500 MB unpacked plus the 200 MB margin do not fit in 600 MB, even when the data waits for Wi-Fi.
        val s = step(RouteState.NeedsData(download(), waitingForWifi = true, freeBytes = 600_000_000))
        val noSpace = assertIs<QuickTripFlow.Step.NoSpace>(s)
        assertEquals(700_000_000L, noSpace.needed)
        assertEquals(600_000_000L, noSpace.free)
        assertEquals(RoadDataStatus.NoSpace(700_000_000, 600_000_000), QuickTripFlow.roadData(s))
    }

    @Test
    fun askingOnMobileDataKeepsTheDownloadAndSaysSo() {
        val s = step(RouteState.NeedsData(download(), onMobile = true, freeBytes = 50_000_000_000))
        val wait = assertIs<QuickTripFlow.Step.WaitWifi>(s)
        assertTrue(wait.ask)
        assertEquals(212_000_000L, wait.download.bytes)
    }

    @Test
    fun downloadPercentIsClamped() {
        assertEquals(42, QuickTripFlow.Step.Downloading(91_000_000, 212_000_000).percent)
        assertEquals(0, QuickTripFlow.Step.Downloading(5, 0).percent)
        assertEquals(100, QuickTripFlow.Step.Downloading(300, 200).percent)
    }

    @Test
    fun notCoveredKeepsTheMissingCountries() {
        val missing = MissingCoverage(listOf("TR"), between = false)
        val s = assertIs<QuickTripFlow.Step.NotCovered>(step(RouteState.NotCovered(missing = missing)))
        assertEquals(missing, s.missing)
    }

    @Test
    fun theQuickTripStartsInFastMode() {
        assertEquals(RidingMode.FAST, QuickTripFlow.MODE)
        val rides = RideScreenState()
        rides.startQuickTrip(a, io.github.nanunic9379.rideplan.profile.SavedPlace("w", "Work", b.lat, b.lon))
        assertEquals(QuickTripFlow.MODE, QuickTripFlow.modeOf(rides.options))
    }

    @Test
    fun aDestinationOnlyPlanTakesTheNextPointAsItsStart() {
        val draft = PlanDraft.toDestination("Work", b)
        assertEquals(listOf(b), draft.points)
        val tapped = draft.withTap(a)
        assertEquals(listOf(a, b), tapped.points)
        assertEquals("Work", tapped.ride().stops.last().name)
        assertFalse(tapped.awaitingStart)
        // From then on taps add stops after the last one, as always.
        assertEquals(listOf(a, b, LatLon(46.0, 10.0)), tapped.withTap(LatLon(46.0, 10.0)).points)
        // A searched place does the same.
        assertEquals(listOf(a, b), draft.withPlace("Home", a).points)
        assertEquals(listOf("Home", "Work"), draft.withPlace("Home", a).ride().stops.map { it.name })
    }

    @Test
    fun `a trip asked from outside waits behind the cancel strip unless the rider already waited`() {
        assertTrue(QuickTripFlow.guards(external = true, waited = false))
        assertFalse(QuickTripFlow.guards(external = true, waited = true))
        assertFalse(QuickTripFlow.guards(external = false, waited = false))
        assertEquals(4_000L, QuickTripFlow.GUARD_MS)
        assertTrue(QuickTripFlow.waits(QuickTripFlow.Step.Downloading(1, 2)))
        assertFalse(QuickTripFlow.waits(QuickTripFlow.Step.Working))
    }
}
