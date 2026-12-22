package io.github.nanunic9379.rideplan.social

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Checking followed rides asks each relay once (#161) and the daily check follows its rules (#160). */
class RelayBatchTest {
    private val author = "3bf0c63fcb93463407af97a5e5ee64fa883d107ef9e558472c4eb9aaaefa459d"

    /** Relays that answer every REQ with end-of-stored-events and record what they were sent. */
    private class CountingRelays : RelayTransport {
        val connections = mutableListOf<String>()
        val sent = mutableListOf<Pair<String, String>>()

        override fun connect(url: String, listener: RelayListener): RelaySocket {
            connections += url
            listener.onOpen()
            return object : RelaySocket {
                override fun send(text: String): Boolean {
                    sent += url to text
                    if (text.startsWith("[\"REQ\"")) {
                        val sub = text.substringAfter("[\"REQ\",\"").substringBefore('"')
                        listener.onMessage("[\"EOSE\",\"$sub\"]")
                    }
                    return true
                }
                override fun close() {}
            }
        }
    }

    private fun filters(n: Int) = (1..n).map { NostrFilter.of(NostrAddress(RideEvent.KIND, author, "ride-$it")) }

    @Test
    fun fiveRidesAreOneConnectionAndOneRequestPerRelay() = runTest {
        val net = CountingRelays()
        val relays = listOf("wss://a.example.com", "wss://b.example.com", "wss://c.example.com")
        val fetched = RelayPool(net).fetchAll(filters(5), relays)

        assertEquals(relays.sorted(), net.connections.sorted())
        val requests = net.sent.filter { it.second.startsWith("[\"REQ\"") }
        assertEquals(relays.sorted(), requests.map { it.first }.sorted())
        requests.forEach { (_, req) ->
            // One subscription carrying a filter for each ride.
            assertEquals(5, Regex("\"#d\"").findAll(req).count())
            (1..5).forEach { assertTrue(req.contains("\"ride-$it\"")) }
        }
        assertEquals(3, fetched.answered)
    }

    @Test
    fun nothingIsSentWhenThereAreNoRides() = runTest {
        val net = CountingRelays()
        val fetched = RelayPool(net).fetchAll(emptyList(), listOf("wss://a.example.com"))
        assertTrue(net.connections.isEmpty())
        assertEquals(0, fetched.answered)
    }

    @Test
    fun theProxyAddressMustBeUsable() {
        assertEquals(RelayProxy("127.0.0.1", 9050), RelayProxy.of("127.0.0.1", 9050))
        assertNull(RelayProxy.of("", 9050))
        assertNull(RelayProxy.of("host name", 9050))
        assertNull(RelayProxy.of("127.0.0.1", 0))
        assertNull(RelayProxy.of("127.0.0.1", 70000))
    }

    @Test
    fun theProxyIsOffByDefaultAndNeverFallsBackToDirect() {
        assertNull(SocialData().relayProxy)
        assertEquals(false, SocialData().dailyCheck)
        assertNotNull(SocialData(proxyEnabled = true).relayProxy)
        // On but unusable: no proxy is returned, so the platform must refuse to connect (see FollowedRidesWorker.proxyOf).
        assertNull(SocialData(proxyEnabled = true, proxyPort = 0).relayProxy)
        // Saved settings keep the choice.
        val back = SocialStore.decode(SocialStore.encode(SocialData(proxyEnabled = true, proxyHost = "10.0.0.2", proxyPort = 9150, dailyCheck = true)))
        assertEquals(RelayProxy("10.0.0.2", 9150), back.relayProxy)
        assertTrue(back.dailyCheck)
    }

    private val followedOne = FollowedRide("s1", RideEvent.KIND, author, "ride-1")
    private val on = SocialData(enabled = true, dailyCheck = true, followed = listOf(followedOne))

    @Test
    fun theDailyCheckRunsOnlyWhenAllowed() {
        assertEquals(DailyCheck.Decision.RUN, DailyCheck.decide(on, navigating = false, notificationsAllowed = true))
        assertEquals(DailyCheck.Decision.STOP, DailyCheck.decide(on.copy(dailyCheck = false), navigating = false, notificationsAllowed = true))
        assertEquals(DailyCheck.Decision.STOP, DailyCheck.decide(on.copy(enabled = false), navigating = false, notificationsAllowed = true))
        assertEquals(DailyCheck.Decision.STOP, DailyCheck.decide(on, navigating = false, notificationsAllowed = false))
        assertEquals(DailyCheck.Decision.STOP, DailyCheck.decide(SocialData(), navigating = false, notificationsAllowed = true))
    }

    @Test
    fun theDailyCheckWaitsWhileNavigating() {
        assertEquals(DailyCheck.Decision.LATER, DailyCheck.decide(on, navigating = true, notificationsAllowed = true))
        // Turned off wins over navigating: it stops for good.
        assertEquals(DailyCheck.Decision.STOP, DailyCheck.decide(on.copy(dailyCheck = false), navigating = true, notificationsAllowed = true))
    }

    @Test
    fun theFirstRunIsADayPlusAJitter() {
        assertEquals(24L * 60, DailyCheck.initialDelayMinutes(0.0))
        assertEquals(24L * 60 + DailyCheck.JITTER_MINUTES - 1, DailyCheck.initialDelayMinutes(0.999999))
        assertEquals(24L * 60 + DailyCheck.JITTER_MINUTES / 2, DailyCheck.initialDelayMinutes(0.5))
        // Out-of-range input stays inside the window.
        assertTrue(DailyCheck.initialDelayMinutes(7.0) < 24L * 60 + DailyCheck.JITTER_MINUTES)
        assertEquals(24L * 60, DailyCheck.initialDelayMinutes(-1.0))
    }

    @Test
    fun aVersionIsToldAboutOnlyOnce() {
        val found = listOf(FollowedCheck("a", 3), FollowedCheck("b", 2))
        assertEquals(found, DailyCheck.toNotify(found, emptyMap()))
        assertEquals(listOf(FollowedCheck("b", 2)), DailyCheck.toNotify(found, mapOf("a" to 3)))
        assertEquals(listOf(FollowedCheck("a", 4)), DailyCheck.toNotify(listOf(FollowedCheck("a", 4)), mapOf("a" to 3)))
        assertTrue(DailyCheck.toNotify(found, mapOf("a" to 3, "b" to 5)).isEmpty())
    }
}
