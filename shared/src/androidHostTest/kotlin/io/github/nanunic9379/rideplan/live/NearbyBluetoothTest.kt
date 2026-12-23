package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.social.Backoff
import io.github.nanunic9379.rideplan.social.RelayListener
import io.github.nanunic9379.rideplan.social.RelaySocket
import io.github.nanunic9379.rideplan.social.RelayTransport
import io.github.nanunic9379.rideplan.social.unhex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Group positions between nearby bikes over Bluetooth (#201): the frame, the merge with the relays, staleness. */
class NearbyBluetoothTest {
    private val groupSecret = Random(17).nextBytes(32)
    private val keys = LiveGroupKeys(groupSecret)
    private val alice = ThrowawayKey()
    private var now = 1_800_000_300L // the middle of a 10-minute window
    private val milan = LiveFix(lat = 45.464211, lon = 9.190123, speedKmh = 63.4, headingDeg = 92.0)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() = scope.cancel()

    private fun seal(fix: LiveFix = milan, sequence: Long = 1, at: Long = now, nickname: String = "Alice") =
        NearbyFrame.seal(keys, alice.pubkey, nickname, fix, sequence, at)

    // --- Encoding and decoding -------------------------------------------------------------

    @Test
    fun frameRoundTripsAtTheRelayPrecision() {
        val frame = seal()
        val p = assertNotNull(NearbyFrame.open(keys, frame, now, ReplayGuard()))
        assertEquals(alice.pubkey, p.rider)
        assertEquals("Alice", p.nickname)
        assertEquals(45.4642, p.lat)
        assertEquals(9.1901, p.lon)
        assertEquals(60, p.speedKmh)
        assertEquals(90.0, p.headingDeg)
        assertFalse(p.stopped)
        assertEquals(1, p.sequence)
        assertEquals(now, p.sentAt)
        assertTrue(p.nearby)
        // The same position through the relay codec decodes to the same values.
        val relay = PositionCodec(keys, alice, "Alice").seal(milan, 1, now)
        val viaRelay = assertNotNull(PositionCodec(keys, ThrowawayKey(), "Bob").open(relay, now, ReplayGuard(), io.github.nanunic9379.rideplan.social.Secp256k1Verifier))
        assertEquals(viaRelay.copy(nearby = true), p)
    }

    @Test
    fun unknownSpeedHeadingAndExtremeCoordinatesSurvive() {
        val fix = LiveFix(lat = -89.99999, lon = 179.99999, speedKmh = null, headingDeg = null, stopped = true)
        val p = assertNotNull(NearbyFrame.open(keys, seal(fix), now, ReplayGuard()))
        assertEquals(-90.0, p.lat)
        assertEquals(180.0, p.lon)
        assertNull(p.speedKmh)
        assertNull(p.headingDeg)
        assertTrue(p.stopped)
        val west = assertNotNull(NearbyFrame.open(keys, seal(LiveFix(10.0, -170.12346), sequence = 2), now, ReplayGuard()))
        assertEquals(-170.1235, west.lon, 1e-9)
    }

    @Test
    fun everyFrameFitsOneExtendedAdvertisement() {
        // Padding hides the nickname length: every frame has the same size.
        for (name in listOf("", "A", "Alice", "x".repeat(32), "Ünïcödé €€€ 🏍️".repeat(4))) {
            val frame = seal(nickname = name)
            assertEquals(NearbyFrame.MAX_SIZE, frame.data.size, name)
            assertEquals(164, frame.data.size)
            assertEquals(16, frame.serviceId.size)
        }
        // Service data header and 128-bit id included: well under the ~245 bytes of one packet.
        assertTrue(2 + 16 + NearbyRadio.MAX_FRAME_BYTES <= 200)
        // A 32-character nickname arrives whole; a long multi-byte one is cut on a character.
        assertEquals("x".repeat(32), NearbyFrame.open(keys, seal(nickname = "x".repeat(32)), now, ReplayGuard())?.nickname)
        val emoji = "🏍".repeat(16) // 16 motorcycles, 64 UTF-8 bytes
        val cut = assertNotNull(NearbyFrame.open(keys, seal(nickname = emoji), now, ReplayGuard())).nickname
        assertEquals("🏍".repeat(11), cut)
    }

    @Test
    fun utf8PrefixNeverSplitsACharacter() {
        assertContentEquals("abc".encodeToByteArray(), NearbyFrame.utf8Prefix("abc", 5))
        assertContentEquals("ab".encodeToByteArray(), NearbyFrame.utf8Prefix("abc", 2))
        assertContentEquals("a".encodeToByteArray(), NearbyFrame.utf8Prefix("aé", 2))
        assertContentEquals("aé".encodeToByteArray(), NearbyFrame.utf8Prefix("aé", 3))
        assertContentEquals(ByteArray(0), NearbyFrame.utf8Prefix("€", 2))
    }

    @Test
    fun onlyCiphertextGoesOverTheAir() {
        val frame = seal(nickname = "Alice")
        val air = frame.serviceId + frame.data
        fun contains(needle: ByteArray) = (0..air.size - needle.size).any { i -> air.copyOfRange(i, i + needle.size).contentEquals(needle) }
        assertFalse(contains("Alice".encodeToByteArray()))
        assertFalse(contains(alice.pubkey.unhex(32)!!.copyOf(8)), "the throwaway key is inside the ciphertext")
        // The service id is the relay topic of the window, which rotates.
        assertEquals(keys.topic(LiveGroupKeys.windowOf(now)), frame.serviceId.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') })
        val later = seal(at = now + LiveGroupKeys.WINDOW_SECONDS, sequence = 2)
        assertFalse(frame.serviceId.contentEquals(later.serviceId))
        // Two frames of the same position share nothing but the version byte (fresh nonce).
        val again = seal()
        assertFalse(frame.data.copyOfRange(1, 40).contentEquals(again.data.copyOfRange(1, 40)))
    }

    @Test
    fun wrongGroupTamperingAndOwnFramesAreDropped() {
        val frame = seal()
        val other = LiveGroupKeys(Random(18).nextBytes(32))
        // Another group: not even its service id.
        assertNull(NearbyFrame.open(other, frame, now, ReplayGuard()))
        // Another group's key under this group's service id: the MAC fails.
        assertNull(NearbyFrame.open(other, NearbyAdvert(NearbyFrame.serviceId(other, LiveGroupKeys.windowOf(now)), frame.data), now, ReplayGuard()))
        for (i in listOf(0, 1, 10, 60, frame.data.size - 1)) {
            val bad = frame.data.copyOf().also { it[i] = (it[i].toInt() xor 0x01).toByte() }
            assertNull(NearbyFrame.open(keys, NearbyAdvert(frame.serviceId, bad), now, ReplayGuard()), "byte $i flipped")
        }
        assertNull(NearbyFrame.open(keys, NearbyAdvert(frame.serviceId, frame.data.copyOf(100)), now, ReplayGuard()), "truncated")
        assertNull(NearbyFrame.open(keys, NearbyAdvert(frame.serviceId, ByteArray(0)), now, ReplayGuard()))
        assertNull(NearbyFrame.open(keys, frame, now, ReplayGuard(), self = alice.pubkey), "own frame")
    }

    // --- Staleness -------------------------------------------------------------------------

    @Test
    fun staleFutureAndOtherWindowFramesAreDropped() {
        assertNull(NearbyFrame.open(keys, seal(at = now - PositionCodec.MAX_AGE_SECONDS - 1), now, ReplayGuard()))
        assertNull(NearbyFrame.open(keys, seal(at = now + PositionCodec.MAX_FUTURE_SECONDS + 1), now, ReplayGuard()))
        assertNotNull(NearbyFrame.open(keys, seal(at = now - PositionCodec.MAX_AGE_SECONDS), now, ReplayGuard()))
        // A frame from the previous window still opens just after the rotation.
        val window = LiveGroupKeys.windowOf(now)
        val edge = (window + 1) * LiveGroupKeys.WINDOW_SECONDS
        assertNotNull(NearbyFrame.open(keys, seal(at = edge - 10), edge + 10, ReplayGuard()))
        // Under a service id two windows away: not listened to, dropped.
        val far = NearbyAdvert(NearbyFrame.serviceId(keys, window - 2), seal().data)
        assertNull(NearbyFrame.open(keys, far, now, ReplayGuard()))
    }

    @Test
    fun aFriendHeardOnlyOverBluetoothFadesAndGoes() {
        val config = FriendsConfig()
        val state = FriendsState(config)
        val p = assertNotNull(NearbyFrame.open(keys, seal(), now, ReplayGuard())).toFriendPosition(receivedAtMs = 1_000)
        state.receive(listOf(p))
        assertFalse(state.update(null, null, null, 1_000 + config.staleAfterMs).friends.single().stale)
        assertTrue(state.update(null, null, null, 1_001 + config.staleAfterMs).friends.single().stale)
        assertTrue(state.update(null, null, null, 1_001 + config.hideAfterMs).friends.isEmpty())
    }

    // --- Merging with the relays -----------------------------------------------------------

    @Test
    fun oneReplayGuardForBothChannels() {
        val relayCodec = PositionCodec(keys, alice, "Alice")
        val bob = PositionCodec(keys, ThrowawayKey(), "Bob")
        val verifier = io.github.nanunic9379.rideplan.social.Secp256k1Verifier
        val guard = ReplayGuard()
        // Sequence 2 came by relay first; its Bluetooth copy and the older frame 1 are dropped.
        assertNotNull(bob.open(relayCodec.seal(milan, 2, now), now, guard, verifier))
        assertNull(NearbyFrame.open(keys, seal(sequence = 2), now, guard))
        assertNull(NearbyFrame.open(keys, seal(sequence = 1), now, guard))
        // Sequence 3 over Bluetooth wins, and then its relay copy is the duplicate.
        assertEquals(3, NearbyFrame.open(keys, seal(sequence = 3), now, guard)?.sequence)
        assertNull(bob.open(relayCodec.seal(milan, 3, now), now, guard, verifier))
    }

    @Test
    fun friendsStateKeepsTheNewestWhicheverChannelBroughtIt() {
        val state = FriendsState()
        fun pos(seq: Long, at: Long, lat: Double, nearby: Boolean) =
            FriendPosition("a", "Alice", lat, 9.0, 50, false, receivedAtMs = at, sequence = seq, nearby = nearby)
        state.receive(listOf(pos(5, 1_000, 45.0, nearby = true)))
        // The relay delivers sequence 4 late (received after): the friend does not move back.
        state.receive(listOf(pos(4, 2_000, 44.0, nearby = false)))
        assertEquals(45.0, state.update(null, null, null, 2_000).friends.single().point.lat)
        // The same sequence again from the other channel changes nothing.
        state.receive(listOf(pos(5, 3_000, 45.0, nearby = false)))
        assertEquals(2_000, state.update(null, null, null, 3_000).friends.single().ageMs)
        // A newer one from either channel moves them.
        state.receive(listOf(pos(6, 4_000, 46.0, nearby = false)))
        assertEquals(46.0, state.update(null, null, null, 4_000).friends.single().point.lat)
        // Without sequence numbers (a fake feed), the last received still wins.
        val plain = FriendsState()
        plain.receive(listOf(FriendPosition("b", "Bob", 1.0, 1.0, null, false, 1_000)))
        plain.receive(listOf(FriendPosition("b", "Bob", 2.0, 1.0, null, false, 2_000)))
        assertEquals(2.0, plain.update(null, null, null, 2_000).friends.single().point.lat)
    }

    @Test
    fun latestPositionsKeepsTheHigherSequence() {
        val latest = LatestPositions()
        latest.add(FriendPosition("a", "Alice", 45.0, 9.0, null, false, 1_000, sequence = 7, nearby = true))
        val list = latest.add(FriendPosition("a", "Alice", 44.0, 9.0, null, false, 2_000, sequence = 6))
        assertEquals(45.0, list.single().lat)
        assertEquals(46.0, latest.add(FriendPosition("a", "Alice", 46.0, 9.0, null, false, 3_000, sequence = 8)).single().lat)
    }

    /** Radios in one room: every advertisement reaches every listener, a few times like a real one. */
    private class Ether {
        val air = MutableSharedFlow<NearbyAdvert>(extraBufferCapacity = 256)

        fun radio() = FakeRadio(this)
    }

    private class FakeRadio(private val ether: Ether) : NearbyRadio {
        override val state: StateFlow<NearbyState> = MutableStateFlow(NearbyState.READY)
        var advertising = false

        override fun advertise(serviceId: ByteArray, data: ByteArray) {
            advertising = true
            repeat(3) { ether.air.tryEmit(NearbyAdvert(serviceId, data)) }
        }

        override fun stopAdvertising() {
            advertising = false
        }

        override fun listen(serviceIds: List<ByteArray>): Flow<NearbyAdvert> =
            ether.air.filter { a -> serviceIds.any { it.contentEquals(a.serviceId) } }
    }

    /** Relays out of reach: sockets that never open (airplane mode). */
    private val noSignal = RelayTransport { _, _ ->
        object : RelaySocket {
            override fun send(text: String) = false
            override fun close() {}
        }
    }

    private fun member(nickname: String, transport: RelayTransport = noSignal) =
        LivePositions(groupSecret, nickname, listOf("wss://one.example.org"), transport, scope, clock = { now }, backoff = Backoff(10, 50))

    private fun LivePositions.inbox(): Channel<ReceivedPosition> {
        val ch = Channel<ReceivedPosition>(Channel.UNLIMITED)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { received.collect { ch.send(it) } }
        return ch
    }

    @Test
    fun withoutSignalNearbyBikesSeeEachOther() = runBlocking {
        val ether = Ether()
        val alice = member("Alice").apply { nearby = ether.radio() }
        val bob = member("Bob").apply { nearby = ether.radio() }
        val bobInbox = bob.inbox()
        val aliceInbox = alice.inbox()
        withTimeout(20_000) { ether.air.subscriptionCount.first { it >= 2 } }

        assertEquals(0, alice.send(milan), "no relay reached")
        val p = withTimeout(20_000) { bobInbox.receive() }
        assertEquals(alice.rider, p.rider)
        assertEquals("Alice", p.nickname)
        assertTrue(p.nearby)
        // Heard three times: delivered once. Alice does not see herself. Nothing waits on a clock:
        // the next position each of them hears must be the next one sent, so no copy came between.
        alice.send(milan.copy(stopped = true))
        val second = withTimeout(20_000) { bobInbox.receive() }
        assertTrue(second.stopped, "a copy of the first position came before the second one")
        bob.send(milan)
        assertEquals(bob.rider, withTimeout(20_000) { aliceInbox.receive() }.rider, "Alice heard herself")

        // Bluetooth is turned off: nothing more goes out. A third bike speaks after it and is the
        // next thing Bob hears, so Alice's last position did not leak out in between.
        val carol = member("Carol").apply { nearby = ether.radio() }
        val radio = alice.nearby
        alice.nearby = null
        alice.send(milan)
        carol.send(milan)
        assertEquals(carol.rider, withTimeout(20_000) { bobInbox.receive() }.rider, "Alice sent after Bluetooth was off")
        assertNotNull(radio)
        listOf(alice, bob, carol).forEach { it.close() }
    }

    @Test
    fun stopNearbyStopsBroadcastingButKeepsListening() = runBlocking {
        val ether = Ether()
        val radio = ether.radio()
        val alice = member("Alice").apply { nearby = radio }
        alice.send(milan)
        assertTrue(radio.advertising)
        alice.stopNearby()
        assertFalse(radio.advertising)
        assertEquals(radio, alice.nearby)
        alice.close()
        assertNull(alice.nearby)
    }
}
