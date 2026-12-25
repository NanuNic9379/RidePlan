package io.github.nanunic9379.rideplan.cockpit

import io.github.nanunic9379.rideplan.live.FriendView
import io.github.nanunic9379.rideplan.nav.Announcement
import io.github.nanunic9379.rideplan.nav.BatteryLevel
import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.nav.NavUpdate
import io.github.nanunic9379.rideplan.nav.NavigationPlatform
import io.github.nanunic9379.rideplan.nav.NavigationSession
import io.github.nanunic9379.rideplan.nav.PlacedManeuver
import io.github.nanunic9379.rideplan.profile.BatterySaverMode
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.MaintenanceRule
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.ReminderLevel
import io.github.nanunic9379.rideplan.profile.ServiceLimit
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.Maneuver
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.RoutingRegion
import io.github.nanunic9379.rideplan.route.TurnSign
import io.github.nanunic9379.rideplan.route.ValhallaRoute
import io.github.nanunic9379.rideplan.route.routed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The snapshot built from state the app already has (#637). */
class CockpitSnapshotProviderTest {
    private val turn = Maneuver(10, "Turn right.", 30, 50, km = 2.0, seconds = 200.0, verbalAlert = "Turn right.")

    private fun update(speed: Double? = 20.0, limit: Int? = 50, seconds: Double? = 1800.0, withTurn: Boolean = true) = NavUpdate(
        position = LatLon(45.0, 9.0), onRoute = true, offRoute = false, offsetM = 0.0, alongM = 1000.0, remainingM = 18_000.0,
        remainingSeconds = seconds, next = if (withTurn) PlacedManeuver(1, turn, 1300.0) else null,
        distanceToNextM = if (withTurn) 300.0 else null, then = null,
        speedMps = speed, speedLimitKmh = limit, bearing = 0.0, announcements = emptyList(), reroute = false, finished = false, lastArrival = null,
    )

    private fun nav(update: NavUpdate? = update(), fixAgeMs: Long? = 0L, rangeLeftKm: Double? = 140.0) = NavInput(
        update = update, fixAgeMs = fixAgeMs, nextStop = null, nextStopSeconds = null, pauseMinutes = 10,
        rangeLeftKm = rangeLeftKm, paused = false,
    )

    private fun build(now: Long = 100_000L, nav: NavInput? = nav(), bike: Bike? = null, friends: List<FriendView>? = null, battery: BatteryLevel? = null) =
        CockpitSnapshotProvider.build(CockpitInput(now, nav, bike, friends, battery))

    @Test
    fun arrivalOfAMultiDayRideIsTonightsOvernightStop() {
        val night = io.github.nanunic9379.rideplan.nav.StopMark(2, io.github.nanunic9379.rideplan.ride.Stop("Hotel", LatLon(45.2, 9.0)), 9000.0, arrival = true, finish = false)
        val s = build(nav = nav().copy(dayEnd = io.github.nanunic9379.rideplan.nav.DayEnd(night, 3600.0, 5)))
        assertEquals(EtaInfo(3600.0, 5, 8000.0), s.eta.value)
        // Time with the stops and the distance are both to the overnight stop, never to the finish (#940).
        assertEquals(3600.0 + 5 * 60.0, s.eta.value?.totalSeconds)
    }

    @Test
    fun withoutNavigationEveryNavigationValueIsUnavailable() {
        val s = build(nav = null)
        for (v in listOf<CockpitValue<*>>(s.speedMps, s.speedLimitKmh, s.nextTurn, s.remainingM, s.remainingSeconds, s.eta, s.nextStop, s.rangeLeftKm)) {
            assertEquals(CockpitState.UNAVAILABLE, v.state)
            assertNull(v.value)
        }
    }

    @Test
    fun beforeTheFirstFixNothingIsShown() {
        val s = build(nav = nav(update = null, fixAgeMs = null))
        assertEquals(CockpitState.UNAVAILABLE, s.speedMps.state)
        assertEquals(CockpitState.UNAVAILABLE, s.nextTurn.state)
    }

    @Test
    fun valuesMapFromTheNavigation() {
        val s = build()
        assertEquals(20.0, s.speedMps.value)
        assertEquals(CockpitSource.GPS, s.speedMps.source)
        assertFalse(s.speedMps.estimated)
        assertEquals(50, s.speedLimitKmh.value)
        assertEquals(TurnSign.RIGHT, s.nextTurn.value?.sign)
        assertEquals(300.0, s.nextTurn.value?.distanceM)
        assertEquals(18_000.0, s.remainingM.value)
        // Time and arrival come from road data: estimates.
        assertEquals(1800.0, s.remainingSeconds.value)
        assertTrue(s.remainingSeconds.estimated)
        assertEquals(EtaInfo(1800.0, 10, 18_000.0), s.eta.value)
        assertEquals(1800.0 + 10 * 60.0, s.eta.value?.totalSeconds)
        assertTrue(s.eta.estimated)
        assertEquals(140.0, s.rangeLeftKm.value)
        assertTrue(s.rangeLeftKm.estimated)
    }

    @Test
    fun anUnknownLimitIsUnavailableNotZero() {
        val s = build(nav = nav(update(limit = null)))
        assertEquals(CockpitState.UNAVAILABLE, s.speedLimitKmh.state)
        assertNull(s.speedLimitKmh.value)
    }

    @Test
    fun aTrackWithoutTimeHasNoEta() {
        val s = build(nav = nav(update(seconds = null)))
        assertEquals(CockpitState.UNAVAILABLE, s.eta.state)
        assertEquals(CockpitState.UNAVAILABLE, s.remainingSeconds.state)
        assertEquals(CockpitState.AVAILABLE, s.remainingM.state)
    }

    @Test
    fun withoutFixesTheSpeedIsGoneNotTheLastNumber() {
        val s = build(nav = nav(fixAgeMs = CockpitRegistry.GPS_MAX_AGE_MS + 1))
        assertEquals(CockpitState.UNAVAILABLE, s.speedMps.state)
        assertNull(s.speedMps.value)
        assertEquals(CockpitState.UNAVAILABLE, s.speedLimitKmh.state)
        // The turn is still known, but old: stale after its own max age.
        assertEquals(CockpitState.AVAILABLE, s.nextTurn.state)
        val later = build(nav = nav(fixAgeMs = CockpitRegistry.ROUTE_MAX_AGE_MS + 1))
        assertEquals(CockpitState.STALE, later.nextTurn.state)
        assertNull(later.nextTurn.current)
        assertEquals(CockpitState.STALE, later.eta.state)
    }

    @Test
    fun theOdometerIsAnEstimateAndZeroMeansNeverEntered() {
        val rules = listOf(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6000, lastKm = 10_000), MaintenanceRule(MaintenanceTask.TIRES, everyKm = 10_000, lastKm = 0))
        val s = build(bike = Bike("b", "Tracer", odometerKm = 12_500, maintenance = rules))
        assertEquals(12_500, s.odometerKm.value)
        assertTrue(s.odometerKm.estimated)
        // Oil in 3500 km, tyres in -2500 (overdue): the nearest is the overdue one.
        assertEquals(MaintenanceInfo(MaintenanceTask.TIRES, -2500, null, ReminderLevel.DUE, ServiceLimit.Km(-2500)), s.nextMaintenance.value)
        val none = build(bike = Bike("b", "New"))
        assertEquals(CockpitState.UNAVAILABLE, none.odometerKm.state)
        assertEquals(CockpitState.UNAVAILABLE, none.nextMaintenance.state)
        assertEquals(CockpitState.UNAVAILABLE, build(bike = null).odometerKm.state)
    }

    private fun friend(id: String, ageMs: Long, stale: Boolean, stopped: Boolean = false, gapM: Double? = 500.0) = FriendView(
        id = id, nickname = id, point = LatLon(45.0, 9.0), speedKmh = 70, stopped = stopped, ageMs = ageMs, stale = stale,
        straightM = 500.0, gapM = gapM,
    )

    @Test
    fun aStaleFriendIsOldNeverStopped() {
        val s = build(friends = listOf(friend("anna", 1_000, stale = false), friend("luca", 5 * 60_000L, stale = true, stopped = true, gapM = -3000.0)))
        val group = s.group.value
        assertNotNull(group)
        val luca = group.riders.first { it.id == "luca" }
        assertTrue(luca.stale)
        assertFalse(luca.stopped)
        assertEquals(5 * 60_000L, luca.ageMs)
        // A stale rider is not counted as "behind": we do not know where they are now.
        assertEquals(0, group.behind)
        assertEquals(2, group.total)
    }

    @Test
    fun aFreshFriendFarBehindIsCounted() {
        val s = build(friends = listOf(friend("anna", 1_000, false), friend("sara", 1_000, false, gapM = -2400.0)))
        assertEquals(1, s.group.value?.behind)
    }

    @Test
    fun aGroupWhoseNewsIsAllOldIsStale() {
        val s = build(friends = listOf(friend("luca", 5 * 60_000L, stale = true)))
        assertEquals(CockpitState.STALE, s.group.state)
        assertNull(s.group.current)
    }

    @Test
    fun noGroupIsUnavailable() {
        assertEquals(CockpitState.UNAVAILABLE, build(friends = null).group.state)
        assertEquals(CockpitState.UNAVAILABLE, build(friends = emptyList()).group.state)
    }

    @Test
    fun theBatteryIsKnownOnlyWhenAReadingIsGiven() {
        assertEquals(CockpitState.UNAVAILABLE, build().batteryPercent.state)
        assertEquals(63, build(battery = BatteryLevel(63, false)).batteryPercent.value)
    }

    @Test
    fun theSnapshotRateFollowsTheBatterySaverAndNeverRunsHidden() {
        assertNull(CockpitUpdatePolicy.intervalMs(surfaceVisible = false, batterySaving = false))
        assertNull(CockpitUpdatePolicy.intervalMs(surfaceVisible = false, batterySaving = true))
        assertEquals(CockpitUpdatePolicy.NORMAL_MS, CockpitUpdatePolicy.intervalMs(true, false))
        assertEquals(CockpitUpdatePolicy.SAVER_MS, CockpitUpdatePolicy.intervalMs(true, true))
        assertTrue(CockpitUpdatePolicy.SAVER_MS > CockpitUpdatePolicy.NORMAL_MS)
    }

    // From a real session, with a platform that fails on anything that starts work.

    private class ForbiddenPlatform : NavigationPlatform {
        var onFix: ((Fix) -> Unit)? = null
        var started = false
        override suspend fun requestLocation(): Boolean = true
        override fun startLocation(onFix: (Fix) -> Unit) { started = true; this.onFix = onFix }
        override fun stopLocation() = Unit
        override fun speak(text: String) = Unit
        override fun stopSpeaking() = Unit
        override fun keepScreenOn(on: Boolean) = error("the snapshot must not touch the screen")
        override fun setFixInterval(ms: Long) = error("the snapshot must not change the GPS rate")
        override fun wakeScreen() = error("the snapshot must not wake the screen")
        override fun startMotion(into: io.github.nanunic9379.rideplan.log.MotionSink): Boolean = error("no sensors")
        override fun batteryLevel(): BatteryLevel? = error("no battery reads")
        override suspend fun reroute(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride? = error("no routing")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private var now = 0L

    @AfterTest
    fun cancelScope() = scope.cancel()

    private val mPerDegLat = 6371008.8 * PI / 180
    private fun at(north: Double) = LatLon(45.0 + north / mPerDegLat, 9.0)
    private val shape = (0..60).map { at(it * 100.0) }
    private val region = RoutingRegion("test", listOf(8.0, 44.0, 10.0, 46.0), "test.tar.gz", 1, 1, "ab", "2026-11-22T21:00:00Z", "3.9.2")
    private val ride: Ride = Ride("test", emptyList(), listOf(Stop("Home", shape.first()), Stop("Bar", shape.last())), Ride.Source.GOOGLE_LINK)
        .routed(ValhallaRoute.Result(shape, 8.0, 500.0, listOf(Maneuver(1, "Head north.", 0, 60, km = 6.0, seconds = 300.0), Maneuver(4, "You have arrived.", 60, 60))), region)

    @Test
    fun buildingFromARealSessionStartsNothing() {
        val p = ForbiddenPlatform()
        val s = NavigationSession(ride, p, scope, say = { a: Announcement -> null }, clock = { now }, batterySaver = BatterySaverMode.ON)
        // Never started: no fix, no work.
        val before = CockpitSnapshotProvider.build(CockpitInput(0L, s.cockpitNav()))
        assertEquals(CockpitState.UNAVAILABLE, before.speedMps.state)
        assertFalse(p.started)
        // Fixes arrive from outside; reading them back changes nothing on the platform.
        s.onFix(Fix(at(500.0), 1_000L, speedMps = 18.0, bearing = 0.0, accuracyM = 5.0))
        now = 2_000L
        val during = CockpitSnapshotProvider.build(CockpitInput(2_000L, s.cockpitNav()))
        assertEquals(CockpitState.AVAILABLE, during.speedMps.state)
        assertFalse(p.started)
        // Seven seconds later with no fix the speed is gone.
        now = 9_000L
        val later = CockpitSnapshotProvider.build(CockpitInput(9_000L, s.cockpitNav()))
        assertEquals(CockpitState.UNAVAILABLE, later.speedMps.state)
    }
}
