package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PrivateZone
import io.github.nanunic9379.rideplan.ride.RideGroup
import io.github.nanunic9379.rideplan.ride.RideGroupKey
import io.github.nanunic9379.rideplan.social.RelayListener
import io.github.nanunic9379.rideplan.social.RelaySocket
import io.github.nanunic9379.rideplan.social.RelayTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sharing in a room outside a ride (#617), through a relay in memory and virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class RoomShareHubTest {
    private class Recorder : RelayTransport {
        val sent = java.util.Collections.synchronizedList(mutableListOf<String>())
        override fun connect(url: String, listener: RelayListener): RelaySocket {
            listener.onOpen()
            return object : RelaySocket {
                override fun send(text: String): Boolean { sent += text; return true }
                override fun close() {}
            }
        }
        /** Distinct events: each goes to every relay of the group (the rider's own plus the defaults, #966). */
        fun events() = synchronized(sent) { sent.filter { it.startsWith("[\"EVENT\"") }.distinct().size }
    }

    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val relays = Recorder()
    private var now = 0L
    private var dayEndMs = 10 * HOUR
    private val group = RideGroup("ride-1", RideGroupKey.random().code, nickname = "Nico")
    private val home = PrivateZone("h", "Home", 45.0, 9.0, 500)
    private var inZone = PrivateZoneShare.NOTHING
    private val hub = LiveShareHub(relays, scope, clock = { now }, sendContext = dispatcher, wallClock = { 1_000_000L + now }, msToDayEnd = { dayEndMs }).apply {
        source = LiveShareSource(
            groupFor = { id -> group.takeIf { id == it.savedId } },
            relays = { listOf("wss://relay.test") },
            zones = { listOf(home) },
            inZone = { inZone },
        )
    }

    @AfterTest
    fun tearDown() = scope.cancel()

    private fun settle() = scheduler.runCurrent()

    /** The clock and the timers go on together, a second at a time: the timers read the clock while they wait. */
    private fun advance(ms: Long) {
        var left = ms
        while (left > 0) {
            val step = minOf(left, 1_000L)
            now += step
            scheduler.advanceTimeBy(step)
            scheduler.runCurrent()
            left -= step
        }
    }

    private fun fix(lat: Double = 45.1) = Fix(LatLon(lat, 9.0), now, speedMps = 14.0, bearing = 0.0)

    @Test
    fun roomSharingHasAnEndAndAName() {
        val seen = mutableListOf<ShareStatus?>()
        hub.onRoomChange = { seen += it }
        assertTrue(hub.startRoomSharing("ride-1", "Saturday ride", HOUR, SharePrecision.CITY))
        val s = hub.status!!
        assertTrue(s.room)
        assertEquals(HOUR, s.endsAtMs)
        assertEquals(1_000_000L + HOUR, s.endsAtWallMs)
        assertEquals("Saturday ride", s.roomName)
        assertEquals(SharePrecision.CITY, s.precision)
        assertEquals(1, seen.size)
        assertEquals(HOUR, hub.roomRemainingMs())
    }

    @Test
    fun onlyARideWithAGroupCanBeShared() {
        assertFalse(hub.startRoomSharing("other", "x", HOUR, SharePrecision.EXACT))
        assertNull(hub.status)
    }

    @Test
    fun itEndsByItselfAtTheEndTime() {
        val seen = mutableListOf<ShareStatus?>()
        hub.onRoomChange = { seen += it }
        hub.startRoomSharing("ride-1", "Saturday ride", 30 * MIN, SharePrecision.EXACT)
        settle()
        advance(30 * MIN - 1)
        assertNotNull(hub.status)
        advance(1)
        assertNull(hub.status)
        assertEquals(ShareStop.EXPIRED, hub.lastStop)
        assertTrue(hub.lastStopWasRoom)
        assertNull(seen.last(), "the platform is told to drop the notice")
    }

    @Test
    fun theReminderComesFiveMinutesBeforeTheEndAndOnlyOnce() {
        val reminders = mutableListOf<Boolean>()
        hub.onRoomReminder = { _, canExtend -> reminders += canExtend }
        hub.startRoomSharing("ride-1", "Saturday ride", 30 * MIN, SharePrecision.EXACT)
        settle()
        advance(25 * MIN - 1)
        assertTrue(reminders.isEmpty())
        advance(1)
        assertEquals(listOf(true), reminders)
        advance(5 * MIN)
        assertEquals(1, reminders.size)
        assertNull(hub.status)
    }

    @Test
    fun prolongingMovesTheReminderAndStoppingDropsIt() {
        val reminders = mutableListOf<Boolean>()
        hub.onRoomReminder = { _, canExtend -> reminders += canExtend }
        hub.startRoomSharing("ride-1", null, 30 * MIN, SharePrecision.EXACT)
        settle()
        advance(20 * MIN)
        assertTrue(hub.extendRoomSharing())
        // The end is now 80 min from the start: the old reminder at 25 min must not fire.
        advance(10 * MIN)
        assertTrue(reminders.isEmpty())
        advance(45 * MIN)
        assertEquals(1, reminders.size)
        hub.startRoomSharing("ride-1", null, 30 * MIN, SharePrecision.EXACT)
        settle()
        hub.stopSharing(ShareStop.BY_RIDER)
        advance(40 * MIN)
        assertEquals(1, reminders.size, "a stopped sharing is not reminded")
    }

    @Test
    fun afterASleepTheTimersFollowTheClock() {
        val reminders = mutableListOf<Boolean>()
        hub.onRoomReminder = { _, canExtend -> reminders += canExtend }
        hub.startRoomSharing("ride-1", null, 60 * MIN, SharePrecision.EXACT)
        settle()
        advance(10 * MIN)
        now += 45 * MIN // asleep: the clock goes on, the timers do not
        advance(MIN)
        assertEquals(1, reminders.size)
        now += 10 * MIN
        advance(MIN)
        assertNull(hub.status)
        assertEquals(ShareStop.EXPIRED, hub.lastStop)
        assertEquals(1, reminders.size)
    }

    @Test
    fun aPositionAfterASleepBringsTheReminderAtOnce() {
        val reminders = mutableListOf<Boolean>()
        hub.onRoomReminder = { _, canExtend -> reminders += canExtend }
        hub.startRoomSharing("ride-1", null, 60 * MIN, SharePrecision.EXACT)
        settle()
        now += 56 * MIN
        hub.onFix(fix())
        assertEquals(1, reminders.size)
        assertNotNull(hub.status)
    }

    @Test
    fun aSharingThatIsOverCannotBeProlonged() {
        hub.startRoomSharing("ride-1", null, 60 * MIN, SharePrecision.EXACT)
        settle()
        now += 70 * MIN
        assertFalse(hub.extendRoomSharing())
        assertNull(hub.status)
        assertEquals(ShareStop.EXPIRED, hub.lastStop)
    }

    @Test
    fun aSharingShorterThanTheReminderGetsNone() {
        val reminders = mutableListOf<Boolean>()
        hub.onRoomReminder = { _, canExtend -> reminders += canExtend }
        hub.startRoomSharing("ride-1", null, 4 * MIN, SharePrecision.EXACT)
        settle()
        advance(4 * MIN)
        assertTrue(reminders.isEmpty())
    }

    @Test
    fun aFixAfterTheEndStopsItToo() {
        hub.startRoomSharing("ride-1", null, 30 * MIN, SharePrecision.EXACT)
        settle()
        now += 30 * MIN
        hub.onFix(fix())
        assertNull(hub.status)
        assertEquals(ShareStop.EXPIRED, hub.lastStop)
        settle()
        assertEquals(0, relays.events(), "nothing sent after the end")
    }

    @Test
    fun theEightHoursOfARideDoNotCutARoomSharingShort() {
        hub.startRoomSharing("ride-1", null, 12 * HOUR, SharePrecision.EXACT)
        settle()
        now += 9 * HOUR
        hub.onFix(fix())
        assertNotNull(hub.status)
    }

    @Test
    fun navigationNeitherStartsNorStopsIt() {
        hub.startRoomSharing("ride-1", null, HOUR, SharePrecision.EXACT)
        settle()
        hub.stopSharing(ShareStop.NAVIGATION_ENDED, remember = false)
        hub.arrived()
        assertNotNull(hub.status)
        assertTrue(hub.startSharing("ride-1"), "navigation joins the sharing already going")
        assertTrue(hub.status!!.room)
    }

    @Test
    fun theRiderStopsItAndNothingIsKept() {
        hub.startRoomSharing("ride-1", null, HOUR, SharePrecision.EXACT)
        settle()
        hub.onFix(fix())
        settle()
        assertEquals(1, relays.events())
        hub.stopRoomSharing(ShareStop.BY_RIDER)
        assertNull(hub.status)
        assertEquals(ShareStop.BY_RIDER, hub.lastStop)
        assertNull(hub.roomRemainingMs())
        hub.onFix(fix())
        settle()
        assertEquals(1, relays.events())
    }

    @Test
    fun turningTheSwitchOffLeavesANavigationSharingAlone() {
        assertTrue(hub.startSharing("ride-1"))
        hub.stopRoomSharing(ShareStop.DISABLED)
        assertNotNull(hub.status)
        assertFalse(hub.status!!.room)
    }

    @Test
    fun prolongingRestartsFromNowWithinTheDay() {
        hub.startRoomSharing("ride-1", null, 30 * MIN, SharePrecision.EXACT)
        settle()
        advance(20 * MIN)
        dayEndMs = 3 * HOUR
        assertTrue(hub.canExtendRoomSharing())
        assertTrue(hub.extendRoomSharing())
        assertEquals(now + HOUR, hub.status!!.endsAtMs)
        assertEquals(1_000_000L + now + HOUR, hub.status!!.endsAtWallMs)
        advance(HOUR - 1)
        assertNotNull(hub.status)
        advance(1)
        assertNull(hub.status, "the new end holds, the old timer is gone")
    }

    @Test
    fun prolongingStopsAtTheEndOfTheDay() {
        hub.startRoomSharing("ride-1", null, 30 * MIN, SharePrecision.EXACT)
        settle()
        dayEndMs = 45 * MIN
        assertTrue(hub.extendRoomSharing())
        assertEquals(45 * MIN, hub.status!!.endsAtMs)
        assertFalse(hub.extendRoomSharing(), "already at the end of the day")
        assertFalse(hub.canExtendRoomSharing())
    }

    @Test
    fun nothingToProlongWithoutARoomSharing() {
        assertFalse(hub.extendRoomSharing())
        assertTrue(hub.startSharing("ride-1"))
        assertFalse(hub.extendRoomSharing())
    }

    @Test
    fun roomSharingSendsTheAreaInsideAPrivateZoneByDefault() {
        inZone = PrivateZoneShare.AREA
        hub.startRoomSharing("ride-1", null, HOUR, SharePrecision.EXACT)
        settle()
        hub.onFix(fix(45.0))
        settle()
        assertEquals(1, relays.events())
        assertTrue(hub.status!!.areaOnly)
        advance(SharePolicy.MAX_INTERVAL_MS)
        hub.onFix(fix(45.1))
        settle()
        assertEquals(2, relays.events(), "the chosen precision applies again outside")
        assertFalse(hub.status!!.areaOnly)
    }

    @Test
    fun nothingIsSentInsideAPrivateZone() {
        hub.startRoomSharing("ride-1", null, HOUR, SharePrecision.EXACT)
        settle()
        hub.onFix(fix(45.0))
        settle()
        assertEquals(0, relays.events())
        assertTrue(hub.status!!.inPrivateZone)
        advance(SharePolicy.MAX_INTERVAL_MS)
        hub.onFix(fix(45.1))
        settle()
        assertEquals(1, relays.events())
    }

    @Test
    fun theAreaGoesOutRarely() {
        hub.startRoomSharing("ride-1", null, HOUR, SharePrecision.CITY)
        settle()
        hub.onFix(fix(45.1))
        settle()
        assertEquals(1, relays.events())
        advance(SharePolicy.MAX_INTERVAL_MS)
        hub.onFix(fix(45.2))
        settle()
        assertEquals(1, relays.events(), "a minute later is too soon for the area")
        advance(RoomSharePolicy.CITY_INTERVAL_MS)
        hub.onFix(fix(45.3))
        settle()
        assertEquals(2, relays.events())
    }

    @Test
    fun navigationEndKeepsAGroupSharingAsATimedRoomSharing() {
        hub.keepAfterNavigation = RoomShareDuration.ONE_HOUR
        hub.roomNameOf = { "Saturday ride" }
        val seen = mutableListOf<ShareStatus?>()
        hub.onRoomChange = { seen += it }
        assertTrue(hub.startSharing("ride-1"))
        settle()
        assertFalse(hub.status!!.room)
        hub.stopSharing(ShareStop.NAVIGATION_ENDED, remember = false)
        val s = hub.status!!
        assertTrue(s.room)
        assertEquals(HOUR, s.endsAtMs)
        assertEquals("Saturday ride", s.roomName)
        assertEquals(SharePrecision.EXACT, s.precision)
        assertEquals(s, hub.continued)
        assertEquals(listOf<ShareStatus?>(s), seen)
        advance(HOUR)
        assertNull(hub.status)
        assertEquals(ShareStop.EXPIRED, hub.lastStop)
    }

    @Test
    fun theFinishAlsoKeepsIt() {
        hub.keepAfterNavigation = RoomShareDuration.HALF_HOUR
        hub.startSharing("ride-1")
        hub.arrived()
        assertEquals(30 * MIN, hub.status!!.endsAtMs)
    }

    @Test
    fun theRideAfterTheWayToItsStartTakesTheSharingBack() {
        hub.keepAfterNavigation = RoomShareDuration.ONE_HOUR
        hub.startSharing("ride-1")
        hub.arrived()
        // Another ride: it still ends on time.
        hub.resumeNavigationSharing("ride-2")
        assertTrue(hub.status!!.room)
        val seen = mutableListOf<ShareStatus?>()
        hub.onRoomChange = { seen += it }
        hub.resumeNavigationSharing("ride-1")
        assertFalse(hub.status!!.room)
        assertNull(hub.status!!.endsAtMs)
        assertEquals(listOf<ShareStatus?>(null), seen)
        advance(2 * HOUR)
        assertEquals("ride-1", hub.status?.savedId)
        // The finish of the ride keeps it for the hour chosen, as always.
        hub.arrived()
        assertTrue(hub.status!!.room)
    }

    @Test
    fun aTimeTheRiderChoseIsNeverProlongedByANavigation() {
        hub.startRoomSharing("ride-1", null, HOUR, SharePrecision.EXACT)
        hub.resumeNavigationSharing("ride-1")
        assertEquals(HOUR, hub.status!!.endsAtMs)
    }

    @Test
    fun withTheSwitchOffNavigationEndStopsIt() {
        hub.keepAfterNavigation = null
        hub.startSharing("ride-1")
        hub.stopSharing(ShareStop.NAVIGATION_ENDED, remember = false)
        assertNull(hub.status)
        assertNull(hub.continued)
    }

    @Test
    fun aPrivateZoneStillBlocksAfterTheNavigation() {
        hub.keepAfterNavigation = RoomShareDuration.ONE_HOUR
        hub.startSharing("ride-1")
        settle()
        hub.stopSharing(ShareStop.NAVIGATION_ENDED, remember = false)
        hub.onFix(fix(lat = 45.0))
        settle()
        assertEquals(0, relays.events(), "nothing leaves a private zone")
        assertTrue(hub.status!!.inPrivateZone)
    }

    @Test
    fun theRiderCanStopItAndTheMaximumStillCaps() {
        hub.keepAfterNavigation = RoomShareDuration.TONIGHT
        dayEndMs = 40 * HOUR
        hub.startSharing("ride-1")
        hub.stopSharing(ShareStop.NAVIGATION_ENDED, remember = false)
        assertEquals(RoomSharePolicy.MAX_DURATION_MS, hub.status!!.endsAtMs)
        hub.stopRoomSharing(ShareStop.BY_RIDER)
        assertNull(hub.status)
    }

    @Test
    fun theDecisionOnNavigationEnd() {
        for (reason in listOf(ShareStop.NAVIGATION_ENDED, ShareStop.ARRIVED)) {
            assertEquals(AfterNavigation.CONVERT, SharePolicy.afterNavigation(reason, room = false, keep = true))
            assertEquals(AfterNavigation.STOP, SharePolicy.afterNavigation(reason, room = false, keep = false))
            assertEquals(AfterNavigation.UNTOUCHED, SharePolicy.afterNavigation(reason, room = true, keep = true))
            assertEquals(AfterNavigation.UNTOUCHED, SharePolicy.afterNavigation(reason, room = true, keep = false))
        }
        for (reason in listOf(ShareStop.BY_RIDER, ShareStop.MAX_TIME, ShareStop.EXPIRED, ShareStop.DISABLED)) {
            assertEquals(AfterNavigation.STOP, SharePolicy.afterNavigation(reason, room = false, keep = true))
            assertEquals(AfterNavigation.STOP, SharePolicy.afterNavigation(reason, room = true, keep = true))
        }
    }

    private companion object {
        const val MIN = 60_000L
        const val HOUR = 60 * MIN
    }
}
