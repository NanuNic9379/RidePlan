package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.live.SharePolicy
import io.github.nanunic9379.rideplan.profile.BatterySaverMode
import io.github.nanunic9379.rideplan.profile.EmergencyContact
import io.github.nanunic9379.rideplan.profile.EmergencySettings
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.Maneuver
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.RoutingRegion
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Battery saver during navigation (#172): when it is on, the screen, the GPS rate and sharing. */
class BatterySaverTest {
    private val turn = Maneuver(10, "Turn right.", 30, 50, km = 2.0, seconds = 200.0, verbalAlert = "Turn right.")

    private fun update(
        toNext: Double? = 5000.0,
        speed: Double? = 25.0,
        onRoute: Boolean = true,
        offRoute: Boolean = false,
        finished: Boolean = false,
        along: Double = 0.0,
    ) = NavUpdate(
        position = LatLon(45.0, 9.0), onRoute = onRoute, offRoute = offRoute, offsetM = 0.0, alongM = along, remainingM = 10_000.0,
        remainingSeconds = null, next = toNext?.let { PlacedManeuver(1, turn, along + it) }, distanceToNextM = toNext, then = null,
        speedMps = speed, bearing = 0.0, announcements = emptyList(), reroute = false, finished = finished, lastArrival = null,
    )

    // When it is on

    @Test
    fun offAndAlwaysIgnoreTheBattery() {
        assertFalse(BatterySaver.active(BatterySaverMode.OFF, BatteryLevel(5, false), wasActive = false))
        assertTrue(BatterySaver.active(BatterySaverMode.ON, BatteryLevel(90, true), wasActive = false))
        assertTrue(BatterySaver.active(BatterySaverMode.ON, null, wasActive = false))
    }

    @Test
    fun automaticAtLowBatteryWhileNotCharging() {
        assertFalse(BatterySaver.active(BatterySaverMode.AUTO, BatteryLevel(21, false), wasActive = false))
        assertTrue(BatterySaver.active(BatterySaverMode.AUTO, BatteryLevel(20, false), wasActive = false))
        assertFalse(BatterySaver.active(BatterySaverMode.AUTO, BatteryLevel(10, true), wasActive = false))
        // Unknown battery: never by itself.
        assertFalse(BatterySaver.active(BatterySaverMode.AUTO, null, wasActive = false))
    }

    @Test
    fun automaticDoesNotFlickerAroundTheThreshold() {
        assertTrue(BatterySaver.active(BatterySaverMode.AUTO, BatteryLevel(23, false), wasActive = true))
        assertTrue(BatterySaver.active(BatterySaverMode.AUTO, BatteryLevel(25, false), wasActive = true))
        assertFalse(BatterySaver.active(BatterySaverMode.AUTO, BatteryLevel(26, false), wasActive = true))
        assertFalse(BatterySaver.active(BatterySaverMode.AUTO, BatteryLevel(23, false), wasActive = false))
        // Plugged in: off at once.
        assertFalse(BatterySaver.active(BatterySaverMode.AUTO, BatteryLevel(15, true), wasActive = true))
    }

    // Screen

    @Test
    fun screenWakesAboutOneKilometreBeforeATurn() {
        assertFalse(BatterySaver.screenOn(update(), 5000.0, needsAttention = false, wasOn = true))
        assertFalse(BatterySaver.screenOn(update(speed = 15.0), 1001.0, needsAttention = false, wasOn = false))
        assertTrue(BatterySaver.screenOn(update(speed = 15.0), 1000.0, needsAttention = false, wasOn = false))
        // At 130 km/h a kilometre is under 30 s: it wakes 40 s ahead.
        assertTrue(BatterySaver.screenOn(update(speed = 36.0), 1400.0, needsAttention = false, wasOn = false))
        assertEquals(1440.0, BatterySaver.wakeDistanceM(36.0), 1e-9)
    }

    @Test
    fun screenStaysOnALittlePastTheWakeDistance() {
        assertTrue(BatterySaver.screenOn(update(speed = 15.0), 1200.0, needsAttention = false, wasOn = true))
        assertFalse(BatterySaver.screenOn(update(speed = 15.0), 1301.0, needsAttention = false, wasOn = true))
    }

    @Test
    fun screenOnWhenTheRiderMustLook() {
        assertTrue(BatterySaver.screenOn(null, null, needsAttention = false, wasOn = false))
        assertTrue(BatterySaver.screenOn(update(offRoute = true, onRoute = false), 5000.0, needsAttention = false, wasOn = false))
        assertTrue(BatterySaver.screenOn(update(finished = true), null, needsAttention = false, wasOn = false))
        assertTrue(BatterySaver.screenOn(update(), 5000.0, needsAttention = true, wasOn = false))
        // Nothing ahead: free to sleep.
        assertFalse(BatterySaver.screenOn(update(toNext = null), null, needsAttention = false, wasOn = false))
    }

    // GPS rate

    @Test
    fun longIntervalOnlyFarFromTheNextAnnouncement() {
        // 25 m/s: first announcement 2 km ahead of the turn, 30 s of lead = 750 m more.
        assertEquals(BatterySaver.FIX_LONG_MS, BatterySaver.fixIntervalMs(update(), 2750.0, false, everyFix = false))
        assertEquals(BatterySaver.FIX_MS, BatterySaver.fixIntervalMs(update(), 2749.0, false, everyFix = false))
        assertEquals(BatterySaver.FIX_LONG_MS, BatterySaver.fixIntervalMs(update(toNext = null), null, false, everyFix = false))
    }

    @Test
    fun everyFixWhereItMatters() {
        // Crash detection or lean statistics on.
        assertEquals(BatterySaver.FIX_MS, BatterySaver.fixIntervalMs(update(), 50_000.0, false, everyFix = true))
        // Slow, off the route, re-routing, unknown speed, at the finish, no fix yet.
        assertEquals(BatterySaver.FIX_MS, BatterySaver.fixIntervalMs(update(speed = 7.9), 50_000.0, false, false))
        assertEquals(BatterySaver.FIX_MS, BatterySaver.fixIntervalMs(update(offRoute = true, onRoute = false), 50_000.0, false, false))
        assertEquals(BatterySaver.FIX_MS, BatterySaver.fixIntervalMs(update(), 50_000.0, needsAttention = true, everyFix = false))
        assertEquals(BatterySaver.FIX_MS, BatterySaver.fixIntervalMs(update(speed = null), 50_000.0, false, false))
        assertEquals(BatterySaver.FIX_MS, BatterySaver.fixIntervalMs(update(finished = true), 50_000.0, false, false))
        assertEquals(BatterySaver.FIX_MS, BatterySaver.fixIntervalMs(null, null, false, false))
    }

    // Next event

    @Test
    fun nextEventIsTheNearestTurnStopOrWarning() {
        val u = update(toNext = 4000.0, along = 1000.0)
        assertEquals(4000.0, BatterySaver.nextEventM(u, emptyList(), emptyList()))
        assertEquals(2500.0, BatterySaver.nextEventM(u, listOf(500.0, 3500.0), emptyList()))
        assertEquals(1000.0, BatterySaver.nextEventM(u, listOf(3500.0), listOf(2000.0, 9000.0)))
        // A hairpin just passed still holds the screen for a moment.
        assertEquals(0.0, BatterySaver.nextEventM(u, emptyList(), listOf(970.0)))
        assertEquals(4000.0, BatterySaver.nextEventM(u, emptyList(), listOf(900.0)))
        assertNull(BatterySaver.nextEventM(update(toNext = null), emptyList(), emptyList()))
    }

    // Battery used

    @Test
    fun batteryUsePerHour() {
        assertEquals(12, BatteryUse(80, 56, 120).perHour)
        assertEquals(24, BatteryUse(80, 56, 120).used)
        assertNull(BatteryUse(80, 79, 10).perHour)
        assertNull(BatteryUse(50, 60, 60).perHour)
        assertEquals(0, BatteryUse(50, 60, 60).used)
    }

    // Sharing

    @Test
    fun sharingAtTheLongestIntervalWithTheSaver() {
        assertEquals(SharePolicy.MIN_INTERVAL_MS, SharePolicy.intervalMs(120.0, null, connected = true))
        assertEquals(SharePolicy.MAX_INTERVAL_MS, SharePolicy.intervalMs(120.0, null, connected = true, saver = true))
        assertEquals(SharePolicy.MAX_INTERVAL_MS, SharePolicy.intervalMs(60.0, 90.0, connected = true, saver = true))
    }

    // The session

    private val mPerDegLat = 6371008.8 * PI / 180
    private val mPerDegLon = mPerDegLat * cos(45.0 * PI / 180)
    private fun at(north: Double, east: Double = 0.0) = LatLon(45.0 + north / mPerDegLat, 9.0 + east / mPerDegLon)

    /** 6 km north, right turn, 2 km east. */
    private val shape = (0..60).map { at(it * 100.0) } + (1..20).map { at(6000.0, it * 100.0) }
    private val region = RoutingRegion("test", listOf(8.0, 44.0, 10.0, 46.0), "test.tar.gz", 1, 1, "ab", "2026-11-22T21:00:00Z", "3.9.2")
    private val ride: Ride = Ride("test", emptyList(), listOf(Stop("Home", shape.first()), Stop("Bar", shape.last())), Ride.Source.GOOGLE_LINK)
        .routed(
            ValhallaRoute.Result(
                shape, 8.0, 500.0,
                listOf(Maneuver(1, "Head north.", 0, 60, km = 6.0, seconds = 300.0), turn.copy(beginIndex = 60, endIndex = 80), Maneuver(4, "You have arrived.", 80, 80)),
            ),
            region,
        )

    private class SaverPlatform : NavigationPlatform {
        var onFix: ((Fix) -> Unit)? = null
        var battery: BatteryLevel? = BatteryLevel(80, false)
        val screen = mutableListOf<Boolean>()
        var wakes = 0
        val intervals = mutableListOf<Long>()
        var overLock = false
        val spoken = mutableListOf<String>()
        override suspend fun requestLocation() = true
        override fun startLocation(onFix: (Fix) -> Unit) { this.onFix = onFix }
        override fun stopLocation() { onFix = null }
        override fun speak(text: String) { spoken += text }
        override fun stopSpeaking() = Unit
        override fun keepScreenOn(on: Boolean) { screen += on }
        override suspend fun reroute(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride? = null
        override fun batteryLevel() = battery
        override fun setFixInterval(ms: Long) { intervals += ms }
        override fun showOverLockScreen(on: Boolean) { overLock = on }
        override fun wakeScreen() { wakes++ }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private var now = 0L

    @AfterTest
    fun cancelScope() = scope.cancel()

    private fun session(p: SaverPlatform, mode: BatterySaverMode, emergency: EmergencySettings = EmergencySettings()) =
        NavigationSession(
            ride, p, scope, say = { a -> if (a is Announcement.Turn) "turn ${a.stage}" else null },
            clock = { now }, batterySaver = mode, emergency = emergency,
        )

    private fun ride(p: SaverPlatform, from: Double, to: Double, step: Double = 25.0) {
        var d = from
        while (d <= to) {
            now += 1000
            p.onFix!!(Fix(at(d), now, speedMps = 25.0, bearing = 0.0, accuracyM = 5.0))
            d += step
        }
    }

    @Test
    fun withTheSaverTheScreenSleepsAndWakesBeforeTheTurn() {
        val p = SaverPlatform()
        val s = session(p, BatterySaverMode.ON)
        s.start()
        assertTrue(s.saving)
        assertTrue(p.overLock)
        ride(p, 0.0, 1000.0)
        // 5 km from the turn: screen free to sleep, GPS slower.
        assertFalse(s.screenWanted)
        assertEquals(false, p.screen.last())
        assertEquals(BatterySaver.FIX_LONG_MS, p.intervals.last())
        // The turn is still announced with the screen off.
        ride(p, 1000.0, 5100.0)
        assertTrue(s.screenWanted)
        assertEquals(true, p.screen.last())
        assertEquals(1, p.wakes)
        assertEquals(BatterySaver.FIX_MS, p.intervals.last())
        assertTrue(p.spoken.any { it.startsWith("turn") })
        s.close()
        assertFalse(p.overLock)
    }

    @Test
    fun withoutTheSaverNothingChanges() {
        val p = SaverPlatform()
        val s = session(p, BatterySaverMode.AUTO)
        s.start()
        assertFalse(s.saving)
        ride(p, 0.0, 1000.0)
        assertTrue(s.screenWanted)
        assertEquals(listOf(true), p.screen)
        assertTrue(p.intervals.isEmpty())
        assertEquals(0, p.wakes)
    }

    @Test
    fun automaticSaverFollowsTheBatteryAndCanBeTurnedOff() {
        val p = SaverPlatform()
        val s = session(p, BatterySaverMode.AUTO)
        s.start()
        ride(p, 0.0, 500.0)
        p.battery = BatteryLevel(19, false)
        now += 60_000
        s.checkBattery()
        assertTrue(s.saving)
        ride(p, 500.0, 1000.0)
        assertFalse(s.screenWanted)
        assertEquals(BatteryUse(80, 19, 1), s.batteryUse)
        s.declineSaver()
        assertFalse(s.saving)
        assertTrue(s.screenWanted)
        assertEquals(true, p.screen.last())
        assertEquals(BatterySaver.FIX_MS, p.intervals.last())
    }

    @Test
    fun crashDetectionKeepsTheGpsAtOneFixASecond() {
        val p = SaverPlatform()
        val s = session(p, BatterySaverMode.ON, EmergencySettings(enabled = true, contacts = listOf(EmergencyContact("Anna", "+391234567"))))
        s.start()
        ride(p, 0.0, 1000.0)
        assertFalse(s.screenWanted)
        assertTrue(p.intervals.isEmpty())
    }
}
