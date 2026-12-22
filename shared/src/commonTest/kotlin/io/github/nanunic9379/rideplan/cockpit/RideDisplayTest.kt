package io.github.nanunic9379.rideplan.cockpit

import io.github.nanunic9379.rideplan.live.FriendView
import io.github.nanunic9379.rideplan.nav.NavUpdate
import io.github.nanunic9379.rideplan.nav.PlacedManeuver
import io.github.nanunic9379.rideplan.nav.StopMark
import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.Maneuver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The Ride Display presets, the chip states and what is stored (#638, #639, #640). */
class RideDisplayTest {
    private val turn = Maneuver(10, "Turn right.", 30, 50, km = 2.0, seconds = 200.0, verbalAlert = "Turn right.")
    private val update = NavUpdate(
        position = LatLon(45.0, 9.0), onRoute = true, offRoute = false, offsetM = 0.0, alongM = 1000.0, remainingM = 18_000.0,
        remainingSeconds = 1800.0, next = PlacedManeuver(1, turn, 1300.0), distanceToNextM = 300.0, then = null,
        speedMps = 20.0, speedLimitKmh = 50, bearing = 0.0, announcements = emptyList(), reroute = false, finished = false, lastArrival = null,
    )
    private val stop = StopMark(1, Stop("Bar Alpina", LatLon(45.1, 9.0)), 8000.0, arrival = true, finish = false)

    private fun nav(withStop: Boolean = true, range: Double? = 140.0) = NavInput(
        update = update, fixAgeMs = 0L, nextStop = if (withStop) stop else null, nextStopSeconds = 420.0, pauseMinutes = 0,
        rangeLeftKm = range, paused = false,
    )

    private fun friend(stale: Boolean = false) = FriendView(
        "a", "Anna", LatLon(45.0, 9.0), 70, stopped = false, ageMs = if (stale) 300_000L else 1_000L, stale = stale, straightM = 100.0, gapM = 100.0,
    )

    private fun snap(nav: NavInput? = nav(), friends: List<FriendView>? = null) =
        CockpitSnapshotProvider.build(CockpitInput(10_000L, nav, friends = friends))

    @Test
    fun essentialShowsSpeedAndArrivalOnly() {
        assertEquals(listOf(RideDisplayItem.SPEED, RideDisplayItem.ARRIVAL), RideDisplayLayout.items(RideDisplayProfile.ESSENTIAL, snap()))
    }

    @Test
    fun touringAddsTheNextStopAndTheRangeWhenTheyExist() {
        assertEquals(
            listOf(RideDisplayItem.SPEED, RideDisplayItem.ARRIVAL, RideDisplayItem.NEXT_STOP, RideDisplayItem.RANGE),
            RideDisplayLayout.items(RideDisplayProfile.TOURING, snap()),
        )
        // No stops on the route and no range for the bike: no empty chips.
        assertEquals(
            listOf(RideDisplayItem.SPEED, RideDisplayItem.ARRIVAL),
            RideDisplayLayout.items(RideDisplayProfile.TOURING, snap(nav(withStop = false, range = null))),
        )
    }

    @Test
    fun sportIsSpeedOnlyBecauseThereIsNoLiveLeanOrCurves() {
        assertEquals(listOf(RideDisplayItem.SPEED), RideDisplayLayout.items(RideDisplayProfile.SPORT, snap()))
    }

    @Test
    fun groupShowsTheGroupChipOnlyWithRiders() {
        assertEquals(
            listOf(RideDisplayItem.SPEED, RideDisplayItem.GROUP),
            RideDisplayLayout.items(RideDisplayProfile.GROUP, snap(friends = listOf(friend()))),
        )
        assertEquals(listOf(RideDisplayItem.SPEED), RideDisplayLayout.items(RideDisplayProfile.GROUP, snap(friends = emptyList())))
        // A group whose news is all old is still a group: the chip says so with its age.
        assertTrue(RideDisplayItem.GROUP in RideDisplayLayout.items(RideDisplayProfile.GROUP, snap(friends = listOf(friend(stale = true)))))
    }

    @Test
    fun theGroupProfileIsOfferedOnlyDuringAGroupRide() {
        assertFalse(RideDisplayProfile.GROUP in RideDisplayLayout.profiles(groupActive = false))
        assertTrue(RideDisplayProfile.GROUP in RideDisplayLayout.profiles(groupActive = true))
        assertEquals(RideDisplayProfile.ESSENTIAL, RideDisplayLayout.effective(RideDisplayProfile.GROUP, groupActive = false))
        assertEquals(RideDisplayProfile.GROUP, RideDisplayLayout.effective(RideDisplayProfile.GROUP, groupActive = true))
        assertEquals(RideDisplayProfile.TOURING, RideDisplayLayout.effective(RideDisplayProfile.TOURING, groupActive = false))
    }

    @Test
    fun chipStatesAreWordsNotJustColours() {
        val s = snap()
        assertEquals(ChipState.FRESH, s.speedMps.chipState())
        assertEquals(ChipState.ESTIMATED, s.eta.chipState())
        assertEquals(ChipState.ESTIMATED, s.rangeLeftKm.chipState())
        val old = CockpitSnapshotProvider.build(CockpitInput(10_000L, nav().copy(fixAgeMs = 60_000L)))
        assertEquals(ChipState.UNAVAILABLE, old.speedMps.chipState())
        assertEquals(ChipState.STALE, old.nextStop.chipState())
        assertEquals(ChipState.UNAVAILABLE, CockpitValue.error<Int>(CockpitSource.GPS).chipState())
    }

    @Test
    fun anUnknownProfileIdFallsBackToEssential() {
        assertEquals(RideDisplayProfile.ESSENTIAL, RideDisplayProfile.fromId("nonsense"))
        assertEquals(RideDisplayProfile.ESSENTIAL, RideDisplayProfile.fromId(null))
        assertEquals(RideDisplayProfile.ESSENTIAL, RideDisplayProfile.fromId(""))
        for (p in RideDisplayProfile.entries) assertEquals(p, RideDisplayProfile.fromId(p.id))
    }

    @Test
    fun theChoiceSurvivesTheProfileFile() {
        val settings = AppSettings(rideDisplayProfile = RideDisplayProfile.SPORT.id)
        val back = ProfileStore.decode(ProfileStore.encode(ProfileData.fresh(0).copy(settings = settings))).settings
        assertEquals(RideDisplayProfile.SPORT, RideDisplayProfile.fromId(back.rideDisplayProfile))
    }

    @Test
    fun aFileFromBeforeTheRideDisplayLoadsWithEssential() {
        val old = ProfileStore.encode(ProfileData.fresh(0))
            .replace(Regex(""","rideDisplayProfile":"[a-z]*""""), "")
            .replace(Regex(""","rideDisplayLayouts":"[^"]*""""), "")
        assertFalse(old.contains("rideDisplay"))
        val loaded = ProfileStore.decode(old).settings
        assertEquals(RideDisplayProfile.ESSENTIAL, RideDisplayProfile.fromId(loaded.rideDisplayProfile))
    }

    @Test
    fun theOldLayoutSwitchIsIgnoredAndTheProfileKept() {
        // Files written while the Ride Display was optional: on or off, the one screen is the Ride Display now.
        for (flag in listOf("true", "false")) {
            val json = ProfileStore.encode(ProfileData.fresh(0))
                .replace(""""rideDisplayProfile":"essential"""", """"rideDisplayEnabled":$flag,"rideDisplayProfile":"touring"""")
            assertTrue(json.contains("rideDisplayEnabled"))
            val loaded = ProfileStore.decode(json).settings
            assertEquals(RideDisplayProfile.TOURING, RideDisplayProfile.fromId(loaded.rideDisplayProfile))
        }
    }

    @Test
    fun theOldLayoutSwitchIsNotWrittenAnyMore() {
        val json = ProfileStore.encode(ProfileData.fresh(0))
        assertFalse(json.contains("rideDisplayEnabled"))
        val rewritten = ProfileStore.encode(ProfileStore.decode(json.replace(""""rideDisplayProfile":"essential"""", """"rideDisplayEnabled":true,"rideDisplayProfile":"essential"""")))
        assertFalse(rewritten.contains("rideDisplayEnabled"))
    }

    @Test
    fun aFileFromANewerAppWithAnUnknownProfileStillLoads() {
        val json = ProfileStore.encode(ProfileData.fresh(0)).replace(""""rideDisplayProfile":"essential"""", """"rideDisplayProfile":"track","rideDisplayFuture":1""")
        val loaded = ProfileStore.decode(json).settings
        assertEquals(RideDisplayProfile.ESSENTIAL, RideDisplayProfile.fromId(loaded.rideDisplayProfile))
    }

    @Test
    fun theLeaderIsTheFriendFurthestAheadWithFreshNews() {
        fun f(id: String, gap: Double?, stale: Boolean = false) = FriendView(id, id, LatLon(45.0, 9.0), 70, stopped = false, ageMs = 1_000L, stale = stale, straightM = 100.0, gapM = gap)
        assertEquals("b", io.github.nanunic9379.rideplan.nav.groupLeaderId(listOf(f("a", 300.0), f("b", 1200.0), f("c", -500.0))))
        // A friend with no recent news is never named, and nobody ahead of you means no leader.
        assertEquals("a", io.github.nanunic9379.rideplan.nav.groupLeaderId(listOf(f("a", 300.0), f("b", 1200.0, stale = true))))
        assertEquals(null, io.github.nanunic9379.rideplan.nav.groupLeaderId(listOf(f("a", -300.0), f("b", null))))
    }

    @Test
    fun theNextStopCarriesItsPlannedTimeForLateOrEarly() {
        val planned = StopMark(1, Stop("Bar Alpina", LatLon(45.1, 9.0), plan = io.github.nanunic9379.rideplan.ride.StopPlan(time = 17 * 60 + 5)), 8000.0, arrival = true, finish = false)
        val info = CockpitSnapshotProvider.build(CockpitInput(10_000L, nav().copy(nextStop = planned))).nextStop.value
        assertEquals(17 * 60 + 5, info?.plannedMinutes)
        assertEquals(null, snap().nextStop.value?.plannedMinutes)
    }
}
