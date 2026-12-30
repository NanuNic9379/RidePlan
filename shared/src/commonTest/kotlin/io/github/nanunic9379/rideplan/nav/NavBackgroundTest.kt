package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.profile.EmergencyContact
import io.github.nanunic9379.rideplan.profile.EmergencyMode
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
import kotlin.math.roundToInt
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Navigation in the background (#65): the notification text, the idle pause, when the service runs. */
class NavBackgroundTest {
    private val mPerDegLat = 6371008.8 * PI / 180
    private val mPerDegLon = mPerDegLat * cos(45.0 * PI / 180)
    private fun at(north: Double, east: Double = 0.0) = LatLon(45.0 + north / mPerDegLat, 9.0 + east / mPerDegLon)

    /** 3 km north, right turn, 2 km east. */
    private val shape = (0..30).map { at(it * 100.0) } + (1..20).map { at(3000.0, it * 100.0) }
    private fun onL(d: Double) = if (d <= 3000) at(d) else at(3000.0, d - 3000)
    private val region = RoutingRegion("test", listOf(8.0, 44.0, 10.0, 46.0), "test.tar.gz", 1, 1, "ab", "2026-11-22T21:00:00Z", "3.9.2")
    private val right = Maneuver(10, "Turn right.", 30, 50, km = 2.0, seconds = 200.0, verbalAlert = "Turn right.")
    private val ride: Ride = Ride("test", emptyList(), listOf(Stop("Home", shape.first()), Stop("Bar", shape.last())), Ride.Source.GOOGLE_LINK)
        .routed(
            ValhallaRoute.Result(
                shape, 5.0, 500.0,
                listOf(Maneuver(1, "Head north.", 0, 30, km = 3.0, seconds = 300.0), right, Maneuver(4, "You have arrived.", 50, 50)),
            ),
            region,
        )

    private val texts = NoticeTexts("Waiting for GPS…", "Recalculating…", "Follow the track", "You have arrived", "to the finish", "Stop navigation", "Navigation")
    private val metres: (Double) -> String = { "${(it / 10).roundToInt() * 10} m" }

    private fun update(next: PlacedManeuver?, toNext: Double?, remaining: Double, finished: Boolean = false) = NavUpdate(
        position = at(0.0), onRoute = true, offRoute = false, offsetM = 0.0, alongM = 0.0, remainingM = remaining,
        remainingSeconds = null, next = next, distanceToNextM = toNext, then = null, speedMps = 20.0, bearing = 0.0,
        announcements = emptyList(), reroute = false, finished = finished, lastArrival = null,
    )

    // Notification text

    @Test
    fun noticeShowsTheNextTurnAndWhatIsLeft() {
        val n = navNotice(update(PlacedManeuver(1, right, 3000.0), 300.0, 4200.0), false, texts, metres)
        assertEquals("300 m · Turn right.", n.title)
        assertEquals("4200 m to the finish", n.text)
        assertEquals("Stop navigation", n.stop)
        assertEquals("Navigation", n.channel)
        assertEquals(null, n.stopSharing)
    }

    @Test
    fun noticeOffersStopSharingOnlyWhileSharing() {
        val u = update(PlacedManeuver(1, right, 3000.0), 300.0, 4200.0)
        val sharing = navNotice(u, false, texts.copy(stopSharing = "Stop sharing"), metres, sharing = true)
        assertEquals("Stop sharing", sharing.stopSharing)
        assertEquals(null, navNotice(u, false, texts.copy(stopSharing = "Stop sharing"), metres, sharing = false).stopSharing)
    }

    @Test
    fun noticeWhileWaitingRecalculatingFollowingAndArrived() {
        assertEquals(NavNotice("Waiting for GPS…", "", "Stop navigation", "Navigation"), navNotice(null, false, texts, metres))
        assertEquals("Recalculating…", navNotice(update(PlacedManeuver(1, right, 3000.0), 300.0, 4200.0), true, texts, metres).title)
        assertEquals("Follow the track", navNotice(update(null, null, 1000.0), false, texts, metres).title)
        val done = navNotice(update(null, null, 0.0, finished = true), false, texts, metres)
        assertEquals("You have arrived", done.title)
        assertEquals("", done.text)
    }

    // Idle pause

    private fun fixAt(north: Double, t: Long, speed: Double? = 0.0) = Fix(at(north), t, speedMps = speed, accuracyM = 5.0)

    @Test
    fun idleAfterALongStopOnly() {
        val w = IdleWatch(limitMs = 1000)
        w.start(0)
        w.onFix(fixAt(0.0, 0), 0)
        // GPS jitter around the parked bike does not count as moving.
        w.onFix(fixAt(20.0, 500), 500)
        assertFalse(w.idle(999))
        assertTrue(w.idle(1000))
        // Riding again: the clock restarts.
        w.onFix(fixAt(25.0, 1100, speed = 15.0), 1100)
        assertFalse(w.idle(2000))
        assertTrue(w.idle(2100))
        // Pushed 200 m without speed: moved.
        w.onFix(fixAt(225.0, 2200), 2200)
        assertFalse(w.idle(3100))
    }

    @Test
    fun ridingWithAReportedZeroIsNotIdle() {
        // #300: a receiver stuck at 0 while riding 15 m/s. The distance from where it stopped,
        // not the reported speed, keeps the pause away.
        val w = IdleWatch(limitMs = 20_000)
        w.start(0)
        for (s in 0..60L) w.onFix(fixAt(s * 15.0, s * 1000), s * 1000)
        assertFalse(w.idle(60_000))
        assertFalse(w.idle(70_000))
    }

    @Test
    fun noFixAtAllAlsoCountsAsIdle() {
        val w = IdleWatch(limitMs = 1000)
        assertFalse(w.idle(5000))
        w.start(100)
        assertFalse(w.idle(1099))
        assertTrue(w.idle(1100))
    }

    // When the background service runs

    private class FakePlatform : NavigationPlatform {
        val notices = mutableListOf<NavNotice?>()
        var onFix: ((Fix) -> Unit)? = null
        var granted = true
        var batteryPromptNeeded = false
        var batterySettingsOpened = false
        override fun shouldExplainBatteryOptimization() = batteryPromptNeeded
        override fun openBatteryOptimizationSettings() { batterySettingsOpened = true }
        override suspend fun requestLocation() = granted
        override fun startLocation(onFix: (Fix) -> Unit) { this.onFix = onFix }
        override fun stopLocation() { onFix = null }
        override fun speak(text: String) = Unit
        override fun stopSpeaking() = Unit
        override fun keepScreenOn(on: Boolean) = Unit
        override fun background(notice: NavNotice?) { notices += notice }
        override suspend fun reroute(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride? = null
        val alarms = mutableListOf<String?>()
        val sent = mutableListOf<EmergencyRequest>()
        var callsStopped = false
        override fun emergencyAlarm(title: String?, text: String?) { alarms += title }
        override suspend fun sendEmergency(request: EmergencyRequest): EmergencyOutcome {
            sent += request
            return EmergencyOutcome(request.contacts.size, 0, request.call)
        }
        override fun stopEmergencyCalls() { callsStopped = true }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private var now = 0L

    @AfterTest
    fun cancelScope() = scope.cancel()

    private fun session(platform: FakePlatform, withTexts: Boolean = true) =
        NavigationSession(ride, platform, scope, say = { null }, noticeTexts = { texts.takeIf { withTexts } }, distance = metres, clock = { now })

    // Crash alert (#229, #310)

    private val contacts = listOf(EmergencyContact("Anna", "+391234567"), EmergencyContact("", "3337654321"))
    private val emergencyTexts = EmergencyTexts(
        title = "Crash detected",
        notice = "Tap I'm OK",
        countdown = { "In $it s" },
        message = { place, note -> "Crash at ${place ?: "?"}" + if (note.isBlank()) "" else " / $note" },
        allClear = "False alarm",
        cancelled = "Cancelled",
    )

    private fun alertSession(platform: FakePlatform, settings: EmergencySettings) =
        NavigationSession(
            ride, platform, scope, say = { null }, noticeTexts = { texts }, distance = metres, clock = { now },
            emergency = settings, emergencyTexts = { emergencyTexts },
        )

    @Test
    fun crashCountsDownThenWarnsTheContacts() {
        val p = FakePlatform()
        val s = alertSession(p, EmergencySettings(enabled = true, contacts = contacts, countdownS = 30, medicalNote = "0+"))
        s.start()
        p.onFix!!(Fix(LatLon(45.0, 9.0), 1000, speedMps = 0.0, accuracyM = 5.0))
        s.onCrash()
        assertEquals(30, s.alert?.secondsLeft)
        assertEquals(listOf<String?>("Crash detected"), p.alarms)
        assertTrue(p.sent.isEmpty())
        s.alertNow()
        val r = p.sent.single()
        assertEquals(contacts, r.contacts)
        assertTrue(r.call)
        val sms = assertNotNull(r.sms)
        assertTrue(sms.startsWith("Crash at https://maps.google.com/?q=45.00000,9.00000"), sms)
        assertTrue(sms.endsWith(" / 0+"), sms)
        assertEquals(null, p.alarms.last())
        val a = assertNotNull(s.alert)
        assertTrue(a.sent)
        assertEquals(EmergencyOutcome(2, 0, true), a.outcome)
        // Fine after all: the calls stop and everyone hears it was a false alarm.
        s.imOk()
        assertNull(s.alert)
        assertTrue(p.callsStopped)
        assertEquals("False alarm", p.sent.last().sms)
        assertFalse(p.sent.last().call)
        s.stop()
    }

    @Test
    fun imOkDuringTheCountdownWarnsNobody() {
        val p = FakePlatform()
        val s = alertSession(p, EmergencySettings(enabled = true, contacts = contacts, mode = EmergencyMode.CALL))
        s.start()
        s.onCrash()
        assertNotNull(s.alert)
        s.imOk()
        assertNull(s.alert)
        assertTrue(p.sent.isEmpty())
        assertFalse(p.callsStopped)
        assertEquals(null, p.alarms.last())
        // Call only: no message, not even without a position.
        s.onCrash()
        s.alertNow()
        assertNull(p.sent.single().sms)
        s.stop()
    }

    @Test
    fun noAlertWhenOffOrWithoutContacts() {
        for (settings in listOf(EmergencySettings(enabled = false, contacts = contacts), EmergencySettings(enabled = true))) {
            val p = FakePlatform()
            val s = alertSession(p, settings)
            s.start()
            s.onCrash()
            assertNull(s.alert)
            assertTrue(p.alarms.isEmpty())
            s.stop()
        }
    }

    @Test
    fun serviceRunsFromStartToExit() {
        val p = FakePlatform()
        val s = session(p)
        s.start()
        assertTrue(s.inBackground)
        assertEquals("Waiting for GPS…", p.notices.single()?.title)
        now = 1000
        p.onFix!!(Fix(onL(100.0), 1000, speedMps = 20.0, accuracyM = 5.0))
        val turn = assertNotNull(p.notices.last())
        assertTrue(turn.title.endsWith(" · Turn right."), turn.title)
        // Same text again: no new notification.
        val count = p.notices.size
        p.onFix!!(Fix(onL(100.0), 1100, speedMps = 20.0, accuracyM = 5.0))
        assertEquals(count, p.notices.size)
        s.stop()
        assertNull(p.notices.last())
        assertFalse(s.inBackground)
        s.stop()
        assertEquals(count + 1, p.notices.size)
    }

    @Test
    fun noServiceWithoutPermission() {
        val p = FakePlatform().apply { granted = false }
        val s = session(p)
        s.start()
        assertTrue(p.notices.isEmpty())
        s.stop()
        assertTrue(p.notices.isEmpty())
    }

    @Test
    fun batteryPromptPausesNavigationUntilRiderChooses() {
        val p = FakePlatform().apply { batteryPromptNeeded = true }
        val s = session(p)

        s.start()

        assertTrue(s.batteryPrompt)
        assertFalse(s.inBackground)
        assertNull(p.onFix)
        assertTrue(p.notices.isEmpty())

        s.continueAfterBatteryPrompt(openSettings = true)

        assertFalse(s.batteryPrompt)
        assertTrue(p.batterySettingsOpened)
        assertTrue(s.inBackground)
        assertNotNull(p.onFix)
        s.stop()
    }

    @Test
    fun riderCanContinueWithoutOpeningBatterySettings() {
        val p = FakePlatform().apply { batteryPromptNeeded = true }
        val s = session(p)

        s.start()
        s.continueAfterBatteryPrompt(openSettings = false)

        assertFalse(s.batteryPrompt)
        assertFalse(p.batterySettingsOpened)
        assertTrue(s.inBackground)
        assertNotNull(p.onFix)
        s.stop()
    }

    @Test
    fun serviceStopsAtTheFinish() {
        val p = FakePlatform()
        val s = session(p)
        s.start()
        var d = 0.0
        var t = 0L
        while (d <= 5000.0) {
            now = t
            p.onFix!!(Fix(onL(d), t, speedMps = 20.0, accuracyM = 5.0))
            d += 50.0
            t += 1000
        }
        assertTrue(s.arrived)
        assertNull(p.notices.last())
        assertFalse(s.inBackground)
    }

    @Test
    fun afterASleepTheIdlePauseWaitsForAPosition() {
        val p = FakePlatform()
        val s = session(p)
        s.start()
        p.onFix!!(Fix(onL(100.0), 0, speedMps = 0.0, accuracyM = 5.0))
        now = 60_000L
        s.checkIdle()
        // An hour on a ferry, asleep: awake again, but the first position is still to come.
        now = 61 * 60_000L
        s.checkIdle()
        assertFalse(s.paused)
        // Still none a minute later: the bike is parked.
        now = 62 * 60_000L
        s.checkIdle()
        assertTrue(s.paused)
        s.stop()
    }

    @Test
    fun idlePauseStopsEverythingAndResumeRestarts() {
        val p = FakePlatform()
        val s = session(p)
        s.start()
        p.onFix!!(Fix(onL(100.0), 0, speedMps = 0.0, accuracyM = 5.0))
        now = 44 * 60_000L
        s.checkIdle()
        assertFalse(s.paused)
        now = 45 * 60_000L
        s.checkIdle()
        assertTrue(s.paused)
        assertNull(p.notices.last())
        assertNull(p.onFix)
        s.start()
        assertFalse(s.paused)
        assertTrue(s.inBackground)
        assertNotNull(p.notices.last())
        s.stop()
    }

    @Test
    fun noNotificationWithoutTexts() {
        val p = FakePlatform()
        val s = session(p, withTexts = false)
        s.start()
        p.onFix!!(Fix(onL(100.0), 0, speedMps = 20.0, accuracyM = 5.0))
        assertTrue(p.notices.isEmpty())
        s.stop()
    }

    // Curves and lean with nothing recorded (#296)

    @Test
    fun leanSaysWhyThereIsNothing() {
        val fixes = listOf(fixAt(0.0, 0))
        assertNull(leanOf(null, noSensors = false, fixes))
        assertEquals(io.github.nanunic9379.rideplan.log.LeanStatus.NO_SENSORS, leanOf(io.github.nanunic9379.rideplan.log.MotionSamples(), noSensors = true, fixes)?.summary?.status)
        assertEquals(io.github.nanunic9379.rideplan.log.LeanStatus.NO_DATA, leanOf(io.github.nanunic9379.rideplan.log.MotionSamples(), noSensors = false, fixes)?.summary?.status)
    }
}
