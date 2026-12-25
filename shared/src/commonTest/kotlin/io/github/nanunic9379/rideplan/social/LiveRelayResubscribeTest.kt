package io.github.nanunic9379.rideplan.social

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The subscription of [LiveRelay] stays open through window rotations, relay CLOSED and dropped sockets (#966). */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveRelayResubscribeTest {
    private class Sock(val listener: RelayListener) : RelaySocket {
        val sent = mutableListOf<String>()
        var alive = true
        override fun send(text: String): Boolean { if (alive) sent += text; return alive }
        override fun close() { alive = false }
        fun verbs() = sent.map { it.substringAfter("[\"").substringBefore("\"") }
    }

    private class Fake : RelayTransport {
        val sockets = mutableListOf<Sock>()
        override fun connect(url: String, listener: RelayListener): RelaySocket =
            Sock(listener).also { sockets += it; listener.onOpen() }
    }

    private fun topics(vararg t: String) = listOf(NostrFilter(kinds = listOf(1), t = t.toList()))

    @Test
    fun rotationOpensTheNewSubscriptionBeforeClosingTheOldOne() = runTest {
        val fake = Fake()
        val relay = LiveRelay(fake, listOf("wss://a.example.org"), backgroundScope, topics("w1"), Backoff(initialMs = 10, jitter = 0.0))
        runCurrent()
        relay.subscribe(topics("w2"))
        runCurrent()
        assertEquals(listOf("REQ", "REQ", "CLOSE"), fake.sockets.single().verbs())
        assertEquals(1, relay.connected.value.size)
    }

    @Test
    fun relayClosingTheSubscriptionIsOpenedAgain() = runTest {
        val fake = Fake()
        val relay = LiveRelay(fake, listOf("wss://a.example.org"), backgroundScope, topics("w1"), Backoff(initialMs = 10, jitter = 0.0))
        runCurrent()
        fake.sockets[0].listener.onMessage("[\"CLOSED\",\"live1\",\"rate-limited\"]")
        runCurrent()
        advanceTimeBy(50)
        runCurrent()
        assertEquals(2, fake.sockets.size)
        assertEquals("REQ", fake.sockets[1].verbs().first())
        val stat = relay.stats.value.single()
        assertEquals(1, stat.closedByRelay)
        assertEquals(2, stat.connects)
        assertTrue(stat.up)
    }

    @Test
    fun droppedSocketIsReconnectedAndSubscribed() = runTest {
        val fake = Fake()
        LiveRelay(fake, listOf("wss://a.example.org", "wss://b.example.org"), backgroundScope, topics("w1"), Backoff(initialMs = 10, jitter = 0.0))
        runCurrent()
        assertEquals(2, fake.sockets.size)
        fake.sockets[0].listener.onClosed()
        runCurrent()
        advanceTimeBy(50)
        runCurrent()
        assertEquals(3, fake.sockets.size)
        assertEquals("REQ", fake.sockets[2].verbs().first())
    }

    @Test
    fun periodicRefreshSendsTheSubscriptionAgain() = runTest {
        val fake = Fake()
        LiveRelay(fake, listOf("wss://a.example.org"), backgroundScope, topics("w1"), Backoff(), refreshMs = 1_000)
        runCurrent()
        advanceTimeBy(1_100)
        runCurrent()
        assertEquals(2, fake.sockets.single().verbs().count { it == "REQ" })
    }
}
