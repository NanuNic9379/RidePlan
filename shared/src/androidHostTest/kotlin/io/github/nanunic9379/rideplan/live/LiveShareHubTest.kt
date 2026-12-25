package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PrivateZone
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideGroup
import io.github.nanunic9379.rideplan.ride.RideGroupKey
import io.github.nanunic9379.rideplan.social.RelayListener
import io.github.nanunic9379.rideplan.social.RelaySocket
import io.github.nanunic9379.rideplan.social.RelayTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Sharing during navigation (#199) through a relay in memory that accepts everything.
 *
 * Every coroutine of the hub, the relays and the sending runs on one test dispatcher with virtual
 * time, on the test thread: [settle] runs whatever is ready, so nothing depends on real delays or
 * on another thread's timing.
 */
class LiveShareHubTest {
    /** Opens at once, records what the app sends; nothing comes back. */
    private class Recorder : RelayTransport {
        val sent = java.util.Collections.synchronizedList(mutableListOf<String>())
        @Volatile var openSockets = 0
        @Volatile var connections = 0

        override fun connect(url: String, listener: RelayListener): RelaySocket {
            connections++
            openSockets++
            listener.onOpen()
            return object : RelaySocket {
                var closed = false
                override fun send(text: String): Boolean { sent += text; return true }
                override fun close() { if (!closed) { closed = true; openSockets-- } }
            }
        }

        /** Distinct events: each goes to every relay of the group (the rider's own plus the defaults, #966). */
        fun events() = synchronized(sent) { sent.filter { it.startsWith("[\"EVENT\"") }.distinct().size }
        /** Distinct "riding to you" notices (#893) sent. */
        fun notices() = synchronized(sent) { sent.filter { it.startsWith("[\"EVENT\"") && "\"kind\":${RidingToCodec.KIND}" in it }.distinct().size }
        fun reqs() = sent.count { it.startsWith("[\"REQ\"") }
    }

    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val relays = Recorder()
    private var now = 0L
    private val group = RideGroup("ride-1", RideGroupKey.random().code, nickname = "Nico")
    private val home = PrivateZone("h", "Home", 45.0, 9.0, 500)
    private var inZone = PrivateZoneShare.NOTHING
    private val hub = LiveShareHub(relays, scope, clock = { now }, sendContext = dispatcher).apply {
        source = LiveShareSource(
            groupFor = { id -> group.takeIf { id == it.savedId } },
            relays = { listOf("wss://relay.test") },
            zones = { listOf(home) },
            inZone = { inZone },
        )
    }

    @AfterTest
    fun tearDown() = scope.cancel()

    /** Runs every coroutine that is ready now, without moving the virtual clock. */
    private fun settle() = scheduler.runCurrent()

    private fun fix(lat: Double, kmh: Double = 50.0) = Fix(LatLon(lat, 9.0), now, speedMps = kmh / 3.6, bearing = 0.0)

    private fun connected() {
        settle()
        assertTrue(relays.reqs() > 0, "subscribed")
    }

    @Test
    fun onlyRidesWithAGroupCanShare() {
        assertNull(hub.groupFor("other"))
        assertFalse(hub.startSharing("other"))
        assertNull(hub.status)
        assertNotNull(hub.groupFor("ride-1"))
        hub.source = LiveShareSource({ group }, { emptyList() }, { emptyList() })
        assertNull(hub.groupFor("ride-1"), "no relays, nothing to share with")
    }

    @Test
    fun offUntilStartedAndFixesFollowTheInterval() {
        hub.onFix(fix(45.1))
        assertNull(hub.status)
        assertEquals(0, relays.connections, "not sharing, nothing opened")

        assertTrue(hub.startSharing("ride-1"))
        connected()
        hub.onFix(fix(45.1))
        settle()
        assertEquals(1, relays.events(), "first position sent")
        now += 1_000
        hub.onFix(fix(45.1001))
        now += SharePolicy.MIN_INTERVAL_MS
        hub.onFix(fix(45.1002))
        settle()
        assertEquals(1, relays.events(), "50 km/h: not yet")
        now += SharePolicy.MAX_INTERVAL_MS
        hub.onFix(fix(45.1003))
        settle()
        assertEquals(2, relays.events(), "second position sent")
        assertFalse(hub.status!!.offline)
    }

    @Test
    fun nothingIsSentWhenTheZonesCannotBeRead() {
        assertTrue(hub.startSharing("ride-1"))
        connected()
        hub.source = LiveShareSource(
            groupFor = { id -> group.takeIf { id == it.savedId } },
            relays = { listOf("wss://relay.test") },
            zones = { error("zones file unreadable") },
        )
        hub.onFix(fix(45.1))
        settle()
        assertEquals(0, relays.events(), "unknown zones: fail closed")
        assertTrue(hub.status!!.inPrivateZone)
    }

    @Test
    fun insideAPrivateZoneTheAreaOnlyGoesOutByDefault() {
        inZone = PrivateZoneShare.AREA
        assertTrue(hub.startSharing("ride-1"))
        connected()
        hub.onFix(fix(45.0))
        settle()
        assertEquals(1, relays.events(), "the area goes out on entering the zone")
        assertTrue(hub.status!!.inPrivateZone)
        assertTrue(hub.status!!.areaOnly)
        now += SharePolicy.MAX_INTERVAL_MS
        hub.onFix(fix(45.0))
        settle()
        assertEquals(1, relays.events(), "then only every few minutes")
        now += RoomSharePolicy.CITY_INTERVAL_MS
        hub.onFix(fix(45.0))
        settle()
        assertEquals(2, relays.events())
        hub.onFix(fix(45.05))
        settle()
        assertFalse(hub.status!!.inPrivateZone)
        assertFalse(hub.status!!.areaOnly)
    }

    @Test
    fun unreadableZonesSendNothingWhateverTheSetting() {
        inZone = PrivateZoneShare.AREA
        assertTrue(hub.startSharing("ride-1"))
        connected()
        hub.source = LiveShareSource(
            groupFor = { id -> group.takeIf { id == it.savedId } },
            relays = { listOf("wss://relay.test") },
            zones = { error("zones file unreadable") },
            inZone = { inZone },
        )
        hub.onFix(fix(45.1))
        settle()
        assertEquals(0, relays.events())
        assertFalse(hub.status!!.areaOnly)
    }

    @Test
    fun nothingIsSentInsideAPrivateZone() {
        assertTrue(hub.startSharing("ride-1"))
        connected()
        repeat(5) {
            hub.onFix(fix(45.0))
            now += SharePolicy.MAX_INTERVAL_MS
        }
        settle()
        assertEquals(0, relays.events())
        assertTrue(hub.status!!.inPrivateZone)
        hub.onFix(fix(45.05))
        settle()
        assertEquals(1, relays.events(), "sent once out of the zone")
        assertFalse(hub.status!!.inPrivateZone)
    }

    private val target = ThrowawayKey().pubkey
    private fun riding(m: Int = 5000) = RidingTo(target, 600, m)

    @Test
    fun aRidingToNoticeGoesAtOnceThenAtABoundedRateAndIsClearedWhenItEnds() {
        assertTrue(hub.startSharing("ride-1"))
        connected()
        hub.onFix(fix(45.1), ridingTo = riding())
        settle()
        assertEquals(1, relays.notices(), "told at once")
        now += 1_000
        hub.onFix(fix(45.1001), ridingTo = riding(4900))
        settle()
        assertEquals(1, relays.notices(), "not again within the refresh time")
        now += RidingToSender.REFRESH_MS
        hub.onFix(fix(45.1002), ridingTo = riding(4000))
        settle()
        assertEquals(2, relays.notices(), "refreshed")
        hub.onFix(fix(45.1003), ridingTo = null)
        settle()
        assertEquals(3, relays.notices(), "the detour ended: cleared")
        now += RidingToSender.REFRESH_MS * 2
        hub.onFix(fix(45.1004), ridingTo = null)
        settle()
        assertEquals(3, relays.notices(), "nothing more once cleared")
    }

    @Test
    fun stoppingAsTheLastUserStillDeliversTheClearBeforeTheConnectionCloses() {
        assertTrue(hub.startSharing("ride-1"))
        connected()
        hub.onFix(fix(45.1), ridingTo = riding())
        settle()
        assertEquals(1, relays.notices())
        hub.stopSharing(ShareStop.BY_RIDER)
        settle()
        assertEquals(2, relays.notices(), "the clear went out")
        assertEquals(0, relays.openSockets, "and then the connection closed")
    }

    @Test
    fun restartingWhileTheClearIsPendingKeepsTheConnectionAndBalancesUsers() {
        assertTrue(hub.startSharing("ride-1"))
        connected()
        hub.onFix(fix(45.1), ridingTo = riding())
        settle()
        hub.stopSharing(ShareStop.BY_RIDER)
        assertTrue(hub.startSharing("ride-1"))
        settle()
        assertTrue(relays.openSockets > 0, "still open for the new sharing")
        hub.stopSharing(ShareStop.BY_RIDER)
        settle()
        assertEquals(0, relays.openSockets, "closed once the last user is gone")
    }

    @Test
    fun aChangeOfTargetSendsTheClearBeforeTheNewNotice() {
        val acts = RidingToSender().run {
            next(target to RidingToMe(600, 5000), 0)
            next(ThrowawayKey().pubkey to RidingToMe(500, 4000), 1_000)
        }
        assertTrue(acts[0] is RidingToSender.Act.Clear && acts[1] is RidingToSender.Act.Notify)
        assertTrue(acts.size == 2)
        assertTrue(hub.startSharing("ride-1"))
        connected()
        hub.onFix(fix(45.1), ridingTo = riding())
        settle()
        now += 1_000
        hub.onFix(fix(45.1001), ridingTo = RidingTo(ThrowawayKey().pubkey, 500, 4000))
        settle()
        assertEquals(3, relays.notices(), "notice, clear of the old target, notice of the new one")
    }

    @Test
    fun noRidingToNoticeWithTheSwitchOffAndOneClearWhenItIsTurnedOffMidWay() {
        hub.tellRiding = { false }
        assertTrue(hub.startSharing("ride-1"))
        connected()
        hub.onFix(fix(45.1), ridingTo = riding())
        settle()
        assertEquals(0, relays.notices(), "the rider does not let them know")
        hub.tellRiding = { true }
        now += SharePolicy.MIN_INTERVAL_MS
        hub.onFix(fix(45.1001), ridingTo = riding())
        settle()
        assertEquals(1, relays.notices())
        hub.tellRiding = { false }
        now += 1_000
        hub.onFix(fix(45.1002), ridingTo = riding())
        settle()
        assertEquals(2, relays.notices(), "turned off: a clear, nothing else")
        now += RidingToSender.REFRESH_MS * 2
        hub.onFix(fix(45.1003), ridingTo = riding())
        settle()
        assertEquals(2, relays.notices())
    }

    @Test
    fun noRidingToNoticeInAPrivateZoneOrWhenTheZonesCannotBeRead() {
        assertTrue(hub.startSharing("ride-1"))
        connected()
        hub.onFix(fix(45.0), ridingTo = riding())
        settle()
        assertEquals(0, relays.notices(), "inside the zone: nothing, whatever the zone setting")
        hub.source = LiveShareSource(
            groupFor = { id -> group.takeIf { id == it.savedId } },
            relays = { listOf("wss://relay.test") },
            zones = { error("zones file unreadable") },
        )
        now += RidingToSender.REFRESH_MS
        hub.onFix(fix(45.1), ridingTo = riding())
        settle()
        assertEquals(0, relays.notices(), "unknown zones: fail closed")
    }

    @Test
    fun stopsAtArrival() {
        var changes = 0
        hub.onChange = { changes++ }
        assertTrue(hub.startSharing("ride-1"))
        connected()
        hub.arrived()
        assertNull(hub.status)
        assertEquals(ShareStop.ARRIVED, hub.lastStop)
        assertEquals(2, changes)
        settle()
        assertEquals(0, relays.openSockets, "connection closed")
        hub.onFix(fix(45.1))
        settle()
        assertEquals(0, relays.events())
    }

    @Test
    fun stopsAfterTheMaximumTime() {
        assertTrue(hub.startSharing("ride-1"))
        connected()
        now += SharePolicy.MAX_DURATION_MS
        hub.onFix(fix(45.1))
        assertNull(hub.status)
        assertEquals(ShareStop.MAX_TIME, hub.lastStop)
        settle()
        assertEquals(0, relays.events())
    }

    @Test
    fun stopByRider() {
        assertTrue(hub.startSharing("ride-1"))
        hub.stopSharing(ShareStop.BY_RIDER)
        assertNull(hub.status)
        assertEquals(ShareStop.BY_RIDER, hub.lastStop)
        // Starting again clears the last reason.
        assertTrue(hub.startSharing("ride-1"))
        assertNull(hub.lastStop)
    }

    @Test
    fun friendsAndSharingUseOneConnection() {
        val ride = Ride(null, listOf(LatLon(45.1, 9.0), LatLon(45.2, 9.0)), emptyList(), Ride.Source.GPX)
        val collecting = scope.launch { hub.feed.positions(ride, "ride-1").collect {} }
        settle()
        assertTrue(relays.reqs() > 0, "feed subscribed")
        assertTrue(hub.startSharing("ride-1"))
        hub.stopSharing(ShareStop.BY_RIDER)
        settle()
        assertEquals(GroupRelays.forGroup(listOf("wss://relay.test")).size, relays.connections)
        assertEquals(relays.connections, relays.openSockets, "the friends stay on the map")
        collecting.cancel()
        settle()
        assertEquals(0, relays.openSockets, "closed with the last user")
    }

    @Test
    fun noFeedWithoutAGroup() = runTest {
        val ride = Ride(null, listOf(LatLon(45.1, 9.0), LatLon(45.2, 9.0)), emptyList(), Ride.Source.GPX)
        hub.feed.positions(ride, null).collect {}
        hub.feed.positions(ride, "other").collect {}
        assertEquals(0, relays.connections)
    }
}
