package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.route.Maneuver
import io.github.nanunic9379.rideplan.route.TurnSign
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The floating window while navigating (#439): when it is wanted and what it shows. */
class PipNavigationTest {
    private val right = Maneuver(10, "Turn right onto Via Roma.", 30, 50, streets = listOf("Via Roma"))
    private val unnamed = Maneuver(10, "Turn right.", 30, 50)
    private val arrival = Maneuver(4, "You have arrived.", 60, 60)

    private fun update(
        next: Maneuver? = right,
        toNext: Double? = 250.0,
        offRoute: Boolean = false,
        finished: Boolean = false,
        rejoin: Rejoin? = null,
    ) = NavUpdate(
        position = LatLon(45.0, 9.0), onRoute = !offRoute, offRoute = offRoute, offsetM = 80.0, alongM = 100.0, remainingM = 9_000.0,
        remainingSeconds = null, next = next?.let { PlacedManeuver(1, it, 350.0) }, distanceToNextM = toNext, then = null,
        speedMps = 20.0, bearing = 0.0, announcements = emptyList(), reroute = false, finished = finished, lastArrival = null,
        rejoin = rejoin,
    )

    private fun view(
        update: NavUpdate? = update(),
        permission: Boolean? = true,
        paused: Boolean = false,
        rerouting: Boolean = false,
        rerouteFailed: Boolean = false,
        canReroute: Boolean = true,
        guide: NavUpdate? = null,
    ) = pipView(permission, paused, update, rerouting, rerouteFailed, canReroute, guide)

    @Test
    fun onlyWantedWhileNavigatingWithTheSettingOn() {
        assertTrue(NavPip.wanted(navigating = true, enabled = true))
        assertFalse(NavPip.wanted(navigating = false, enabled = true))
        assertFalse(NavPip.wanted(navigating = true, enabled = false))
        assertFalse(NavPip.wanted(navigating = false, enabled = false))
    }

    @Test
    fun settingIsOnByDefaultAlsoForOlderProfiles() {
        assertTrue(AppSettings().pictureInPicture)
        assertTrue(Json.decodeFromString<AppSettings>("{}").pictureInPicture)
    }

    @Test
    fun windowIsWiderThanTall() {
        assertTrue(NavPip.ASPECT_WIDTH > NavPip.ASPECT_HEIGHT)
    }

    @Test
    fun showsTheNextTurnWithTheRoadName() {
        assertEquals(PipView.Turn(TurnSign.of(10), 250.0, "Via Roma"), view())
    }

    @Test
    fun fallsBackToTheInstructionWhenTheRoadHasNoName() {
        assertEquals(PipView.Turn(TurnSign.of(10), 250.0, "Turn right."), view(update(next = unnamed)))
        assertEquals("Turn right.", pipLabel("  ", "Turn right."))
        assertEquals("Via Roma", pipLabel("Via Roma", "Turn right onto Via Roma."))
    }

    @Test
    fun followsTheRouteWithoutAManeuverAhead() {
        assertEquals(PipView.Follow(9_000.0), view(update(next = null, toNext = null)))
    }

    @Test
    fun showsArrival() {
        assertEquals(PipView.Arrived(9_000.0), view(update(next = arrival, toNext = 0.0, finished = true)))
    }

    @Test
    fun statusMessagesComeBeforeTheTurn() {
        assertEquals(PipView.NoPermission, view(permission = false))
        assertEquals(PipView.Paused, view(paused = true))
        assertEquals(PipView.Waiting, view(update = null))
        assertEquals(PipView.Rerouting, view(rerouting = true))
        assertEquals(PipView.RerouteFailed, view(update(offRoute = true), rerouteFailed = true))
    }

    @Test
    fun offATrackThatCannotBeReroutedShowsTheWayBack() {
        val off = update(offRoute = true, rejoin = Rejoin(LatLon(45.0, 9.0), 90.0, 120.0, 0.0))
        assertEquals(PipView.OffTrack(120.0), view(off, canReroute = false))
        assertEquals(PipView.OffTrack(80.0), view(update(offRoute = true), canReroute = false))
    }

    @Test
    fun offATrackShowsTheNextTurnOnceBackOnIt() {
        val off = update(offRoute = true)
        assertEquals(PipView.Turn(TurnSign.of(10), 250.0, "Via Roma"), view(off, canReroute = false, guide = update()))
        // The last point of the track is not a turn: the way back is shown instead.
        val last = update(next = arrival, toNext = 300.0)
        assertEquals(PipView.OffTrack(80.0), view(off, canReroute = false, guide = last))
    }
}
