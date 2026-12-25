package io.github.nanunic9379.rideplan.live

import fr.acinq.secp256k1.Secp256k1
import io.github.nanunic9379.rideplan.social.Backoff
import io.github.nanunic9379.rideplan.social.NostrDraft
import io.github.nanunic9379.rideplan.social.NostrEvent
import io.github.nanunic9379.rideplan.social.Nip44
import io.github.nanunic9379.rideplan.social.Nip44Vectors
import io.github.nanunic9379.rideplan.social.RelayListener
import io.github.nanunic9379.rideplan.social.RelaySocket
import io.github.nanunic9379.rideplan.social.RelayTransport
import io.github.nanunic9379.rideplan.social.Secp256k1Verifier
import io.github.nanunic9379.rideplan.social.hex
import io.github.nanunic9379.rideplan.social.unhex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.io.encoding.Base64
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Live positions end to end through in-memory relays (#198): real NIP-44 v2, real BIP-340
 * signatures, no network.
 */
class LivePositionsTest {

    /**
     * Relays in memory that forward events to matching subscriptions (kinds and `#t`), like real
     * ones do with ephemeral events, and keep a transcript of everything clients sent them.
     */
    private class FakeRelays : RelayTransport {
        private val lock = Any()
        private val conns = mutableListOf<Conn>()
        private val sent = mutableListOf<String>()
        private var connectionCount = 0

        /** A copy of everything clients sent: relay sockets run on background threads, so never hand out the live list. */
        val transcript: List<String> get() = synchronized(lock) { sent.toList() }
        val connections: Int get() = synchronized(lock) { connectionCount }

        inner class Conn(val url: String, val listener: RelayListener) : RelaySocket {
            val subs = mutableMapOf<String, JsonObject>()
            var alive = true

            override fun send(text: String): Boolean {
                val deliveries = mutableListOf<Pair<RelayListener, String>>()
                synchronized(lock) {
                    if (!alive) return false
                    sent += text
                    val a = Json.parseToJsonElement(text).jsonArray
                    when (a[0].jsonPrimitive.content) {
                        "EVENT" -> {
                            val e = NostrEvent.from(a[1])!!
                            deliveries += listener to """["OK","${e.id}",true,""]"""
                            deliveries += route(url, e)
                        }
                        "REQ" -> subs[a[1].jsonPrimitive.content] = a[2] as JsonObject
                        "CLOSE" -> subs.remove(a[1].jsonPrimitive.content)
                    }
                }
                deliveries.forEach { (l, m) -> l.onMessage(m) }
                return true
            }

            override fun close() {
                synchronized(lock) { alive = false; conns.remove(this) }
            }
        }

        private fun matches(f: JsonObject, e: NostrEvent): Boolean {
            val kinds = (f["kinds"] as? JsonArray)?.map { it.jsonPrimitive.content.toInt() }
            val topics = (f["#t"] as? JsonArray)?.map { it.jsonPrimitive.content }
            return (kinds == null || e.kind in kinds) && (topics == null || e.tag("t") in topics)
        }

        private fun route(url: String, e: NostrEvent): List<Pair<RelayListener, String>> =
            conns.filter { it.url == url && it.alive }.flatMap { c ->
                c.subs.filterValues { matches(it, e) }.keys.map { sub -> c.listener to """["EVENT","$sub",${e.toJson()}]""" }
            }

        /** An event arriving at [url] from someone else (an attacker, or a replay). */
        fun inject(url: String, e: NostrEvent) {
            val d = synchronized(lock) { route(url, e) }
            d.forEach { (l, m) -> l.onMessage(m) }
        }

        /** The relay at [url] drops every connection. */
        fun drop(url: String) {
            val dropped = synchronized(lock) { conns.filter { it.url == url }.onEach { it.alive = false; conns.remove(it) } }
            dropped.forEach { it.listener.onClosed() }
        }

        fun subscribedTopics(): Set<String> = synchronized(lock) {
            conns.flatMap { c -> c.subs.values.flatMap { f -> (f["#t"] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty() } }.toSet()
        }

        /** True when every open connection (all members, all relays) has a subscription on [topic]: the union alone could be satisfied by one member. */
        fun everyoneSubscribedTo(topic: String): Boolean = synchronized(lock) {
            conns.isNotEmpty() && conns.all { c -> c.subs.values.any { f -> (f["#t"] as? JsonArray)?.any { it.jsonPrimitive.content == topic } == true } }
        }

        fun publishedEvents(): List<NostrEvent> = synchronized(lock) {
            sent.map { Json.parseToJsonElement(it).jsonArray }.filter { it[0].jsonPrimitive.content == "EVENT" }.map { NostrEvent.from(it[1])!! }
        }

        override fun connect(url: String, listener: RelayListener): RelaySocket {
            val c = Conn(url, listener)
            synchronized(lock) { connectionCount++; conns += c }
            listener.onOpen()
            return c
        }
    }

    private val relays = listOf("wss://one.example.org", "wss://two.example.org")
    private val groupSecret = Random(7).nextBytes(32)
    private val otherSecret = Random(8).nextBytes(32)
    private var now = 1_800_000_300L // the middle of a 10-minute window
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val fast = Backoff(initialMs = 10, maxMs = 50)

    @AfterTest
    fun tearDown() = scope.cancel()

    private fun member(fake: FakeRelays, nickname: String, secret: ByteArray = groupSecret) =
        LivePositions(secret, nickname, relays, fake, scope, clock = { now }, backoff = fast)

    private suspend fun LivePositions.awaitConnected() = withTimeout(20_000) { connected.first { it.size == relays.size } }

    /**
     * Starts collecting [received] and returns once it is subscribed to the relay events, so
     * nothing sent afterwards is missed: the events flow is hot and `merge` subscribes from a
     * coroutine of its own, so launching the collector alone is not enough.
     */
    private suspend fun LivePositions.inbox(): Channel<ReceivedPosition> {
        val ch = Channel<ReceivedPosition>(Channel.UNLIMITED)
        val before = relayCollectors.value
        scope.launch(start = CoroutineStart.UNDISPATCHED) { received.collect { ch.send(it) } }
        withTimeout(20_000) { relayCollectors.first { it > before } }
        return ch
    }

    private suspend fun Channel<ReceivedPosition>.next(): ReceivedPosition = withTimeout(20_000) { receive() }

    /**
     * Quiescence without a clock: [sender] (a member of the same group, not the owner of this inbox)
     * sends a marker position and it must be the next thing this inbox yields. Everything the relays
     * delivered before it has been processed by then, so a duplicate, a replay or an echo that was
     * going to show up would be the item in front of the marker.
     */
    private suspend fun Channel<ReceivedPosition>.nothingBefore(sender: LivePositions) {
        sender.send(LiveFix(lat = 1.2345, lon = 2.3456))
        val p = next()
        assertEquals(sender.rider, p.rider, "something arrived before the marker: $p")
        assertEquals(1.2345, p.lat)
    }

    private val milan = LiveFix(lat = 45.464211, lon = 9.190123, speedKmh = 63.4, headingDeg = 92.0)

    @Test
    fun aRidingToNoticeReachesOnlyTheTargetAndIsClearedAfterwards() = runBlocking {
        val fake = FakeRelays()
        val anna = member(fake, "Anna")
        val marco = member(fake, "Marco")
        val luca = member(fake, "Luca")
        val marcoInbox = marco.inbox()
        val lucaInbox = luca.inbox()
        listOf(anna, marco, luca).forEach { it.awaitConnected() }

        anna.send(milan)
        assertNull(marcoInbox.next().ridingToMe, "a position says nothing about who it rides to")
        assertNull(lucaInbox.next().ridingToMe)

        assertEquals(2, anna.sendRidingTo(marco.rider, RidingToMe(725, 8400)))
        val told = marcoInbox.next()
        assertEquals(anna.rider, told.rider)
        assertEquals(RidingToMe(725, 8400), told.ridingToMe)
        // Luca, with the same group key, hears nothing of it: the next thing he gets is the marker.
        lucaInbox.nothingBefore(anna)
        // What the relays carry names nobody: not Marco, not in a tag, not in the clear.
        val notice = fake.publishedEvents().first { it.kind == RidingToCodec.KIND }
        assertFalse(marco.rider in notice.toJson())

        assertEquals(2, anna.sendRidingTo(marco.rider, null))
        marcoInbox.next() // the marker position
        assertNull(marcoInbox.next().ridingToMe, "cleared")
    }

    @Test
    fun aRidingToNoticeDoesNotFreshenThePosition() = runBlocking {
        val fake = FakeRelays()
        val anna = member(fake, "Anna")
        val marco = member(fake, "Marco")
        val feed = Channel<FriendPosition>(Channel.UNLIMITED)
        val before = marco.relayCollectors.value
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var t = 1_000L
            marco.friendPositions { t.also { t += 5_000 } }.collect { feed.send(it) }
        }
        withTimeout(20_000) { marco.relayCollectors.first { it > before } }
        listOf(anna, marco).forEach { it.awaitConnected() }
        anna.send(milan)
        val first = withTimeout(20_000) { feed.receive() }
        anna.sendRidingTo(marco.rider, RidingToMe(60, 900))
        val again = withTimeout(20_000) { feed.receive() }
        assertEquals(first.sequence, again.sequence)
        assertEquals(first.receivedAtMs, again.receivedAtMs)
        assertEquals(RidingToMe(60, 900), again.ridingToMe)
    }

    @Test
    fun positionsReachTheGroupAndRelaysSeeOnlyCiphertext() = runBlocking {
        val fake = FakeRelays()
        val alice = member(fake, "Alice")
        val bob = member(fake, "Bob")
        val eve = member(fake, "Eve", otherSecret)
        val eve2 = member(fake, "Eve2", otherSecret)
        val bobInbox = bob.inbox()
        val eveInbox = eve.inbox()
        val aliceInbox = alice.inbox()
        listOf(alice, bob, eve, eve2).forEach { it.awaitConnected() }

        assertEquals(2, alice.send(milan))
        val p = bobInbox.next()
        assertEquals(alice.rider, p.rider)
        assertEquals("Alice", p.nickname)
        assertEquals(45.4642, p.lat)
        assertEquals(9.1901, p.lon)
        assertEquals(60, p.speedKmh)
        assertEquals(90.0, p.headingDeg)
        assertFalse(p.stopped)
        assertEquals(1, p.sequence)
        assertEquals(now, p.sentAt)

        // What the relays saw: an ephemeral event signed with a throwaway key, a topic tag and
        // ciphertext. No nickname, no coordinate in any form, no speed.
        val sent = fake.publishedEvents()
        assertEquals(2, sent.size)
        val e = sent.first()
        assertEquals(PositionCodec.KIND, e.kind)
        assertTrue(e.kind in 20000..29999)
        assertEquals(alice.rider, e.pubkey)
        assertEquals(listOf("t"), e.tags.map { it[0] })
        assertEquals(2, Base64.Default.decode(e.content)[0].toInt())
        val everything = fake.transcript.joinToString("\n")
        // (Only strings that cannot turn up by chance in hex or base64.)
        for (secret in listOf("Alice", "45.46", "9.19", "\"la\":", "\"pk\":", "\"n\":")) {
            assertFalse(everything.contains(secret), "relay saw \"$secret\"")
        }
        assertFalse(everything.contains(groupSecret.hex()))

        // The same event came back from both relays: delivered once. Eve (another group) and
        // Alice herself (the relay echo) get nothing. Each inbox is checked with a marker from a
        // member of its own group, after the relay transcript above was taken.
        bobInbox.nothingBefore(alice)
        eveInbox.nothingBefore(eve2)
        aliceInbox.nothingBefore(bob)
        listOf(alice, bob, eve, eve2).forEach { it.close() }
    }

    @Test
    fun wrongGroupKeyCannotDecrypt() {
        val aliceKey = ThrowawayKey()
        val e = PositionCodec(LiveGroupKeys(groupSecret), aliceKey, "Alice").seal(milan, 1, now)
        val eveKeys = LiveGroupKeys(otherSecret)
        assertNull(Nip44.decrypt(e.content, eveKeys.conversationKey))
        assertNull(PositionCodec(eveKeys, ThrowawayKey(), "Eve").open(e, now, ReplayGuard(), Secp256k1Verifier))
        // Even with the group's topic in the tag, the wrong key cannot open it.
        val retagged = aliceKey.sign(NostrDraft(PositionCodec.KIND, listOf(listOf("t", eveKeys.topic(LiveGroupKeys.windowOf(now)))), e.content), now)
        assertNull(PositionCodec(eveKeys, ThrowawayKey(), "Eve").open(retagged, now, ReplayGuard(), Secp256k1Verifier))
        // The right key opens the original.
        assertNotNull(PositionCodec(LiveGroupKeys(groupSecret), ThrowawayKey(), "Bob").open(e, now, ReplayGuard(), Secp256k1Verifier))
    }

    @Test
    fun replayedOldAndStaleSequencesAreIgnored() {
        val keys = LiveGroupKeys(groupSecret)
        val aliceKey = ThrowawayKey()
        val alice = PositionCodec(keys, aliceKey, "Alice")
        val bob = PositionCodec(keys, ThrowawayKey(), "Bob")
        val guard = ReplayGuard()
        val e1 = alice.seal(milan, 1, now)
        val e2 = alice.seal(milan.copy(lat = 45.5), 2, now)
        val e3 = alice.seal(milan.copy(lat = 45.6), 3, now)
        assertEquals(2, bob.open(e2, now, guard, Secp256k1Verifier)?.sequence)
        assertNull(bob.open(e2, now, guard, Secp256k1Verifier), "replay")
        assertNull(bob.open(e1, now, guard, Secp256k1Verifier), "older sequence")
        assertEquals(3, bob.open(e3, now, guard, Secp256k1Verifier)?.sequence)
        // Too old to be live, or from too far in the future.
        val stale = alice.seal(milan, 10, now - PositionCodec.MAX_AGE_SECONDS - 1)
        assertNull(bob.open(stale, now, guard, Secp256k1Verifier))
        val future = alice.seal(milan, 11, now + PositionCodec.MAX_FUTURE_SECONDS + 1)
        assertNull(bob.open(future, now, guard, Secp256k1Verifier))
        // Someone copies Alice's ciphertext under a key of their own, to dodge the per-sender
        // sequence: the sender inside the ciphertext does not match.
        val mallory = ThrowawayKey()
        val copied = mallory.sign(NostrDraft(e3.kind, e3.tags, e3.content), now)
        assertTrue(copied.verify())
        assertNull(bob.open(copied, now, ReplayGuard(), Secp256k1Verifier))
    }

    @Test
    fun replayThroughTheRelayIsIgnored() = runBlocking {
        val fake = FakeRelays()
        val alice = member(fake, "Alice")
        val bob = member(fake, "Bob")
        val inbox = bob.inbox()
        alice.awaitConnected(); bob.awaitConnected()
        alice.send(milan)
        assertEquals(1, inbox.next().sequence)
        val first = fake.publishedEvents().first()
        alice.send(milan.copy(stopped = true))
        assertTrue(inbox.next().stopped)
        // A relay (or anyone) sends the first event again: dropped. Re-signed copies are covered
        // in replayedOldAndStaleSequencesAreIgnored.
        fake.inject(relays[0], first)
        inbox.nothingBefore(alice)
        listOf(alice, bob).forEach { it.close() }
    }

    @Test
    fun tamperedMacOrCiphertextIsRejected() {
        val keys = LiveGroupKeys(groupSecret)
        val aliceKey = ThrowawayKey()
        val e = PositionCodec(keys, aliceKey, "Alice").seal(milan, 1, now)
        val raw = Base64.Default.decode(e.content)
        val bob = PositionCodec(keys, ThrowawayKey(), "Bob")
        for ((what, index) in listOf("MAC" to raw.size - 1, "ciphertext" to 40, "nonce" to 5)) {
            val bad = raw.copyOf().also { it[index] = (it[index].toInt() xor 0x01).toByte() }
            // Re-signed by the sender's own key, so only the NIP-44 MAC can catch it.
            val forged = aliceKey.sign(NostrDraft(e.kind, e.tags, Base64.Default.encode(bad)), now)
            assertTrue(forged.verify())
            assertNull(bob.open(forged, now, ReplayGuard(), Secp256k1Verifier), "tampered $what")
        }
        // A relay changing the content without re-signing breaks the event signature. Flip a bit:
        // writing 0 left the content unchanged whenever that byte was already 0 (1 run in 256).
        val unsigned = e.copy(content = Base64.Default.encode(raw.copyOf().also { it[50] = (it[50].toInt() xor 0x01).toByte() }))
        assertNull(bob.open(unsigned, now, ReplayGuard(), Secp256k1Verifier))
        assertNotNull(bob.open(e, now, ReplayGuard(), Secp256k1Verifier))
    }

    @Test
    fun topicRotatesAndTheSubscriptionFollows() = runBlocking {
        val fake = FakeRelays()
        val alice = member(fake, "Alice")
        val bob = member(fake, "Bob")
        val inbox = bob.inbox()
        alice.awaitConnected(); bob.awaitConnected()
        val keys = LiveGroupKeys(groupSecret)
        val w = LiveGroupKeys.windowOf(now)
        // The next window too: a sender whose clock runs a little ahead tags with it before this one ends (#856).
        assertEquals(setOf(keys.topic(w), keys.topic(w - 1), keys.topic(w + 1)), fake.subscribedTopics())
        alice.send(milan)
        assertEquals(1, inbox.next().sequence)

        // Next window: a new topic, unlinkable to the previous one without the group secret.
        now += LiveGroupKeys.WINDOW_SECONDS
        assertNotEquals(keys.topic(w), keys.topic(w + 1))
        alice.rotate(); bob.rotate()
        withTimeout(20_000) { while (!fake.everyoneSubscribedTo(keys.topic(w + 2)) || fake.subscribedTopics() != setOf(keys.topic(w + 2), keys.topic(w + 1), keys.topic(w))) delay(10) }
        assertTrue(fake.transcript.any { it.startsWith("[\"CLOSE\"") })
        alice.send(milan.copy(lat = 45.47))
        val p = inbox.next()
        assertEquals(2, p.sequence)
        assertEquals(45.47, p.lat)
        assertEquals(keys.topic(w + 1), fake.publishedEvents().last().tag("t"))
        listOf(alice, bob).forEach { it.close() }
    }

    @Test
    fun reconnectsAndResubscribesWhenARelayDrops() = runBlocking {
        val fake = FakeRelays()
        val alice = member(fake, "Alice")
        val bob = member(fake, "Bob")
        val inbox = bob.inbox()
        alice.awaitConnected(); bob.awaitConnected()
        val before = fake.connections
        relays.forEach { fake.drop(it) }
        withTimeout(20_000) { while (fake.connections < before + 4) delay(10) }
        alice.awaitConnected(); bob.awaitConnected()
        withTimeout(20_000) { while (fake.subscribedTopics().isEmpty()) delay(10) }
        alice.send(milan)
        assertEquals("Alice", inbox.next().nickname)
        // Closing stops everything: no more sockets, nothing sent.
        alice.close(); bob.close()
        withTimeout(20_000) { alice.connected.first { it.isEmpty() } }
        assertEquals(0, alice.send(milan))
    }

    @Test
    fun throwawayKeysAreFreshEverySession() {
        val a = ThrowawayKey()
        val b = ThrowawayKey()
        assertNotEquals(a.pubkey, b.pubkey)
        assertEquals(64, a.pubkey.length)
    }

    // NIP-44 v2 conversation keys from ECDH (official vectors): checks the HKDF-extract step that
    // the group derivation does not use, so the NIP-44 code stays complete and correct.
    @Test
    fun nip44ConversationKeyVectors() {
        for (v in Nip44Vectors.conversationKeys) {
            val point = Secp256k1.pubKeyTweakMul(byteArrayOf(2) + v.pub2.unhex(32)!!, v.sec1.unhex(32)!!)
            val sharedX = point.copyOfRange(1, 33)
            assertEquals(v.conversationKey, Nip44.conversationKey(sharedX).hex(), v.sec1)
        }
    }

    @Test
    fun positionsAreCoarse() {
        val keys = LiveGroupKeys(groupSecret)
        val alice = PositionCodec(keys, ThrowawayKey(), "  A\u0000lice with a very very long nickname indeed  ")
        val bob = PositionCodec(keys, ThrowawayKey(), "Bob")
        val p = bob.open(alice.seal(LiveFix(-33.86789, 151.20732, speedKmh = 400.0, headingDeg = -10.0, stopped = true), 1, now), now, ReplayGuard(), Secp256k1Verifier)!!
        assertEquals(-33.8679, p.lat)
        assertEquals(151.2073, p.lon)
        assertEquals(250, p.speedKmh)
        assertEquals(0.0, p.headingDeg)
        assertTrue(p.stopped)
        assertEquals("Alice with a very very long nick", p.nickname)
        // The form the map uses: id = throwaway key, time = this phone's clock at receipt.
        assertEquals(
            FriendPosition(p.rider, p.nickname, -33.8679, 151.2073, 250, true, 42_000L, sequence = 1),
            p.toFriendPosition(42_000L),
        )
        val q = bob.open(alice.seal(LiveFix(0.0, 0.0), 2, now), now, ReplayGuard(), Secp256k1Verifier)!!
        assertNull(q.speedKmh)
        assertNull(q.headingDeg)
    }

    /** A small valid "JPEG" for the tests: the magic bytes and some filler. */
    private fun jpeg(fill: Int): RiderPicture =
        RiderPicture.of(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(3000) { (it * fill).toByte() })!!

    @Test
    fun pictureGoesToTheGroupOnceEncryptedAndCanBeRemoved() = runBlocking {
        val fake = FakeRelays()
        val alice = member(fake, "Alice")
        val bob = member(fake, "Bob")
        val eve = member(fake, "Eve", otherSecret)
        val eve2 = member(fake, "Eve2", otherSecret)
        val bobInbox = bob.inbox()
        val eveInbox = eve.inbox()
        listOf(alice, bob, eve, eve2).forEach { it.awaitConnected() }
        val picture = jpeg(7)
        alice.picture = picture

        alice.send(milan)
        bobInbox.next()
        val bobPictures = withTimeout(20_000) { bob.pictures.first { it.isNotEmpty() } }
        assertEquals(mapOf(alice.rider to picture), bobPictures)
        // Eve, in another group, gets neither the position nor the picture.
        eveInbox.nothingBefore(eve2)
        assertTrue(eve.pictures.first().isEmpty())

        // Sent once, not with every position.
        val before = fake.publishedEvents().count { it.kind == PictureCodec.KIND }
        assertEquals(2, before) // once, to each of the two relays
        alice.send(milan.copy(lat = 45.47))
        bobInbox.next()
        assertEquals(before, fake.publishedEvents().count { it.kind == PictureCodec.KIND })

        // The relays saw only ciphertext: no image bytes in any form.
        val everything = fake.transcript.joinToString("\n")
        assertFalse(everything.contains(picture.encode().take(40)))
        assertFalse(everything.contains("\"a\":"))

        // Switched off: the next position carries a removal.
        alice.picture = null
        alice.send(milan.copy(lat = 45.48))
        bobInbox.next()
        withTimeout(20_000) { bob.pictures.first { it.isEmpty() } }

        // The cache goes with the group connection.
        alice.picture = picture
        alice.send(milan.copy(lat = 45.49))
        withTimeout(20_000) { bob.pictures.first { it.isNotEmpty() } }
        bob.close()
        assertTrue(bob.pictures.first().isEmpty())
        listOf(alice, eve, eve2).forEach { it.close() }
    }
}
