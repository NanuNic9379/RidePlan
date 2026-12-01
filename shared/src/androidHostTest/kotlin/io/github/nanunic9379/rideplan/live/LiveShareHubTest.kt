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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sharing during navigation (#199) through a relay in memory that accepts everything. */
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

        fun events() = sent.count { it.startsWith("[\"EVENT\"") }
        fun reqs() = sent.count { it.startsWith("[\"REQ\"") }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val relays = Recorder()
    private var now = 0L
    private val group = RideGroup("ride-1", RideGroupKey.random().code, nickname = "Nico")
    private val home = PrivateZone("h", "Home", 45.0, 9.0, 500)
    private val hub = LiveShareHub(relays, scope, clock = { now }).apply {
        source = LiveShareSource(
            groupFor = { id -> group.takeIf { id == it.savedId } },
            relays = { listOf("wss://relay.test") },
            zones = { listOf(home) },
        )
    }

    @AfterTest
    fun tearDown() = scope.cancel()

    private fun waitFor(what: String, check: () -> Boolean) = runBlocking {
        withTimeout(5_000) { while (!check()) delay(10) }
        assertTrue(check(), what)
    }

    private fun fix(lat: Double, kmh: Double = 50.0) = Fix(LatLon(lat, 9.0), now, speedMps = kmh / 3.6, bearing = 0.0)

    private fun connected() {
        waitFor("subscribed") { relays.reqs() > 0 }
        // The socket counts as open right after the subscription is sent.
        runBlocking { delay(100) }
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
        waitFor("first position sent") { relays.events() == 1 }
        now += 1_000
        hub.onFix(fix(45.1001))
        now += SharePolicy.MIN_INTERVAL_MS
        hub.onFix(fix(45.1002))
        runBlocking { delay(200) }
        assertEquals(1, relays.events(), "50 km/h: not yet")
        now += SharePolicy.MAX_INTERVAL_MS
        hub.onFix(fix(45.1003))
        waitFor("second position sent") { relays.events() == 2 }
        assertFalse(hub.status!!.offline)
    }

    @Test
    fun nothingIsSentInsideAPrivateZone() {
        assertTrue(hub.startSharing("ride-1"))
        connected()
        repeat(5) {
            hub.onFix(fix(45.0))
            now += SharePolicy.MAX_INTERVAL_MS
        }
        runBlocking { delay(200) }
        assertEquals(0, relays.events())
        assertTrue(hub.status!!.inPrivateZone)
        hub.onFix(fix(45.05))
        waitFor("sent once out of the zone") { relays.events() == 1 }
        assertFalse(hub.status!!.inPrivateZone)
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
        waitFor("connection closed") { relays.openSockets == 0 }
        hub.onFix(fix(45.1))
        runBlocking { delay(100) }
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
        runBlocking { delay(100) }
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
        waitFor("feed subscribed") { relays.reqs() > 0 }
        assertTrue(hub.startSharing("ride-1"))
        hub.stopSharing(ShareStop.BY_RIDER)
        runBlocking { delay(100) }
        assertEquals(1, relays.connections)
        assertEquals(1, relays.openSockets, "the friends stay on the map")
        collecting.cancel()
        waitFor("closed with the last user") { relays.openSockets == 0 }
    }

    @Test
    fun noFeedWithoutAGroup() {
        val ride = Ride(null, listOf(LatLon(45.1, 9.0), LatLon(45.2, 9.0)), emptyList(), Ride.Source.GPX)
        runBlocking { hub.feed.positions(ride, null).collect {} }
        runBlocking { hub.feed.positions(ride, "other").collect {} }
        assertEquals(0, relays.connections)
    }
}
