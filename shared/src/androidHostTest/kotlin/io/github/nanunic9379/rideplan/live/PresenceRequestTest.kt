package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PrivateZone
import io.github.nanunic9379.rideplan.social.RideGroups
import io.github.nanunic9379.rideplan.social.Secp256k1Verifier
import io.github.nanunic9379.rideplan.social.SocialStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** #861: a member who starts listening asks "who is there?" and the members who are sharing answer at once. */
class PresenceRequestTest {
    private val relays = GroupSharingBothWaysTest.Relays()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() = scope.cancel()

    private inner class Phone(val zones: List<PrivateZone> = emptyList(), val inZone: PrivateZoneShare = PrivateZoneShare.AREA, var picture: RiderPicture? = null, val pictureStore: GroupPictureStore? = null) {
        var saved: String? = null
        val groups = RideGroups(SocialStore({ saved }, { saved = it }), { 1L })
        @Volatile var now = 0L
        /** Seconds added to the real clock of the group connection (the announcer's floor is in seconds). */
        @Volatile var skew = 0L
        private val keyStore = OwnKeys()
        val hub = LiveShareHub(
            relays, scope, clock = { now }, sendContext = Dispatchers.Default, ownKeys = keyStore,
            open = { g, r, t, s -> LivePositions(g.secret, g.nickname, r, t, s, clock = { kotlin.time.Clock.System.now().epochSeconds + skew }, keyStore = keyStore, slot = g.id) },
            pictureStore = pictureStore,
        ).apply {
            source = LiveShareSource(
                groupFor = { id -> groups.resolve(id) },
                relays = { listOf("wss://one.example.org") },
                zones = { zones },
                inZone = { inZone },
                picture = { picture },
            )
        }
        val fix = Fix(LatLon(41.3, 16.3), 0, speedMps = 0.0, bearing = 0.0)

        var lastListener: kotlinx.coroutines.Job? = null

        fun listen(groupId: String): Channel<List<FriendPosition>> {
            val ch = Channel<List<FriendPosition>>(Channel.UNLIMITED)
            lastListener = scope.launch(start = CoroutineStart.UNDISPATCHED) { hub.positionsOf(groupId).collect { ch.send(it) } }
            return ch
        }
    }

    private fun join(a: Phone, name: String, b: Phone): Pair<String, String> {
        val made = a.groups.create(name, "Gory")
        val joined = b.groups.joinStandalone(made.groupKey, name, "Nico")
        return made.groupId to joined.groupId
    }

    /** One position sent by [sender] before anybody listens: it is gone, as ephemeral events are. */
    private suspend fun shareOnce(sender: Phone, groupId: String) {
        assertTrue(sender.hub.startRoomSharing(groupId, "x", 3_600_000L, SharePrecision.EXACT))
        val before = relays.forwarded.count { it == PositionCodec.KIND }
        sender.hub.onFix(sender.fix)
        // Gone before anybody listens, however slow the machine: a listener must not take it for the answer to its request.
        // Where nothing is sent (a private zone) the wait just ends.
        withTimeoutOrNull(3_000) { while (relays.forwarded.count { it == PositionCodec.KIND } == before) delay(20) }
        delay(100)
    }

    @Test
    fun aNewListenerSeesTheSharingMemberAtOnce() = runBlocking {
        val gory = Phone()
        val nico = Phone()
        val (goryId, nicoId) = join(gory, "Barletta", nico)
        shareOnce(gory, goryId)
        val heard = nico.listen(nicoId)
        // No further fix from the sender: only the answer to the request can bring the position.
        val list = withTimeout(5_000) { heard.receive() }
        assertEquals(listOf("Gory"), list.map { it.nickname })
    }

    /** #892: the joiner's request also brings the sender's picture, which no relay kept. */
    @Test
    fun aNewListenerGetsThePictureAtOnce() = runBlocking {
        val pic = RiderPicture.of(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(3000) { (it * 7).toByte() })!!
        val gory = Phone(picture = pic)
        val nico = Phone()
        val (goryId, nicoId) = join(gory, "Barletta", nico)
        shareOnce(gory, goryId)
        // Past the anti-spam floor since the first picture, which nobody was there to hear.
        gory.skew += 15
        val pictures = scope.async { withTimeout(5_000) { nico.hub.picturesOf(nicoId).first { it.isNotEmpty() } } }
        delay(300)
        nico.listen(nicoId)
        assertEquals(listOf(pic), pictures.await().values.toList())
    }

    /** #892: the picture goes with the answer, so a rider who sends nothing in a private zone sends no picture either. */
    @Test
    fun noPictureWhenTheAnswerIsNothing() = runBlocking {
        val pic = RiderPicture.of(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(3000) { (it * 5).toByte() })!!
        val home = PrivateZone("h", "Home", 41.3, 16.3, 500)
        val gory = Phone(zones = listOf(home), inZone = PrivateZoneShare.NOTHING, picture = pic)
        val nico = Phone()
        val (goryId, nicoId) = join(gory, "Barletta", nico)
        shareOnce(gory, goryId)
        gory.skew += 15
        val pictures = scope.async { nico.hub.picturesOf(nicoId).first { it.isNotEmpty() } }
        delay(300)
        nico.listen(nicoId)
        delay(2_000)
        assertFalse(pictures.isCompleted)
        pictures.cancel()
    }

    /** #892: a picture once received stays on the phone after the connection closes, but shows again only once its rider is heard. */
    @Test
    fun aReceivedPictureIsKeptAfterCloseAndShownOnlyOnceItsRiderIsHeard() = runBlocking {
        val pic = RiderPicture.of(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(3000) { (it * 3).toByte() })!!
        val files = mutableMapOf<String, String>()
        val store = GroupPictureStore({ files[it] }, { id, text -> if (text == null) files.remove(id) else files[id] = text }, { held -> files.keys.retainAll(held) })
        val gory = Phone(picture = pic)
        val nico = Phone(pictureStore = store)
        val (goryId, nicoId) = join(gory, "Barletta", nico)
        shareOnce(gory, goryId)
        gory.skew += 15
        val first = scope.async { withTimeout(5_000) { nico.hub.picturesOf(nicoId).first { it.isNotEmpty() } } }
        delay(300)
        val listener = nico.listen(nicoId)
        assertEquals(listOf(pic), first.await().values.toList())
        // The connection closes (last collector gone); nobody is there to send it again.
        listener.cancel()
        nico.lastListener!!.cancelAndJoin()
        relays.breakSockets()
        delay(1_000)
        assertTrue(files.isNotEmpty())
        // Reopened: the kept picture waits for its rider (it may have been withdrawn meanwhile).
        assertTrue(withTimeout(5_000) { nico.hub.picturesOf(nicoId).first() }.isEmpty())
    }

    /** #892: the picture is read again when answering: switched off since sharing started, nothing is sent. */
    @Test
    fun noPictureWhenItWasSwitchedOff() = runBlocking {
        val pic = RiderPicture.of(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(3000) { (it * 11).toByte() })!!
        val gory = Phone(picture = pic)
        val nico = Phone()
        val (goryId, nicoId) = join(gory, "Barletta", nico)
        shareOnce(gory, goryId)
        gory.skew += 15
        gory.picture = null
        val pictures = scope.async { nico.hub.picturesOf(nicoId).first { it.isNotEmpty() } }
        delay(300)
        nico.listen(nicoId)
        delay(2_000)
        assertFalse(pictures.isCompleted)
        pictures.cancel()
    }

    /** #892: what was kept is part of every later write, not replaced by the first picture received. */
    @Test
    fun keptPicturesAreNotDroppedByTheFirstSave() = runBlocking {
        val pic = RiderPicture.of(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(3000) { (it * 13).toByte() })!!
        val old = RiderPicture.of(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(3000) { (it * 17).toByte() })!!
        val files = mutableMapOf<String, String>()
        val store = GroupPictureStore({ files[it] }, { id, text -> if (text == null) files.remove(id) else files[id] = text }, { held -> files.keys.retainAll(held) })
        val gory = Phone(picture = pic)
        val nico = Phone(pictureStore = store)
        val (goryId, nicoId) = join(gory, "Barletta", nico)
        store.allow(nicoId)
        store.save(nicoId, listOf(ReceivedPicture("someone-else", 1, kotlin.time.Clock.System.now().epochSeconds, old)), kotlin.time.Clock.System.now().epochSeconds)
        shareOnce(gory, goryId)
        gory.skew += 15
        val got = scope.async { withTimeout(5_000) { nico.hub.picturesOf(nicoId).first { it.isNotEmpty() } } }
        delay(300)
        nico.listen(nicoId)
        // Only the rider heard shows; the kept one of someone not heard yet waits, but stays in the file.
        assertEquals(listOf(pic), got.await().values.toList())
        delay(500)
        assertEquals(2, store.load(nicoId, kotlin.time.Clock.System.now().epochSeconds).size)
    }

    @Test
    fun aMemberInAPrivateZoneAnswersWithTheAreaOnly() = runBlocking {
        val home = PrivateZone("h", "Home", 41.3, 16.3, 500)
        val gory = Phone(zones = listOf(home))
        val nico = Phone()
        val (goryId, nicoId) = join(gory, "Barletta", nico)
        shareOnce(gory, goryId)
        val heard = nico.listen(nicoId)
        val seen = withTimeout(5_000) { heard.receive() }.single()
        val area = RoomSharePolicy.applyPrecision(LiveFix(lat = 41.3, lon = 16.3), SharePrecision.CITY)
        assertEquals(area.lat, seen.lat, 1e-9)
        assertEquals(area.lon, seen.lon, 1e-9)
        assertNull(seen.speedKmh)
    }

    @Test
    fun aMemberInAPrivateZoneWhoSendsNothingDoesNotAnswer() = runBlocking {
        val home = PrivateZone("h", "Home", 41.3, 16.3, 500)
        val gory = Phone(zones = listOf(home), inZone = PrivateZoneShare.NOTHING)
        val nico = Phone()
        val (goryId, nicoId) = join(gory, "Barletta", nico)
        shareOnce(gory, goryId)
        val heard = nico.listen(nicoId)
        delay(2_000)
        assertNull(heard.tryReceive().getOrNull())
    }

    @Test
    fun answersAreLimitedToOneEveryTwentySeconds() = runBlocking {
        val gory = Phone()
        val a = Phone()
        val b = Phone()
        val made = gory.groups.create("Barletta", "Gory")
        val ida = a.groups.joinStandalone(made.groupKey, "Barletta", "A").groupId
        val idb = b.groups.joinStandalone(made.groupKey, "Barletta", "B").groupId
        shareOnce(gory, made.groupId)
        val heardA = a.listen(ida)
        withTimeout(5_000) { heardA.receive() }
        // On a slow machine A may hear the first position late: the answer to its request must be gone too before B listens.
        withTimeout(5_000) { while (relays.forwarded.count { it == PositionCodec.KIND } < 2) delay(20) }
        val heardB = b.listen(idb)
        delay(1_500)
        // B asked within the same 20 s: no second answer, so B has not heard the rider yet.
        assertNull(heardB.tryReceive().getOrNull())
        gory.now += 21_000
        val c = Phone()
        val idc = c.groups.joinStandalone(made.groupKey, "Barletta", "C").groupId
        val heardC = c.listen(idc)
        assertEquals(listOf("Gory"), withTimeout(5_000) { heardC.receive() }.map { it.nickname })
    }

    /** The phone slept past the end, and so did the timer: the request that wakes it gets no answer. */
    @Test
    fun nothingIsAnsweredOnceTheTimeIsOver() = runBlocking {
        val gory = Phone()
        val nico = Phone()
        val (goryId, nicoId) = join(gory, "Barletta", nico)
        shareOnce(gory, goryId)
        gory.now += 100 * 3_600_000L
        val heard = nico.listen(nicoId)
        delay(2_000)
        assertNull(heard.tryReceive().getOrNull())
        assertNull(gory.hub.status)
    }

    @Test
    fun aSessionNeverAnswersItsOwnRequest() = runBlocking {
        val gory = Phone()
        val nico = Phone()
        val (goryId, _) = join(gory, "Barletta", nico)
        shareOnce(gory, goryId)
        // The sender also listens (the map does): its own request must not trigger its own answer.
        val own = gory.listen(goryId)
        delay(1_500)
        assertNull(own.tryReceive().getOrNull())
    }

    @Test
    fun nothingIsAnsweredWhenNotSharing() = runBlocking {
        val gory = Phone()
        val nico = Phone()
        val (goryId, nicoId) = join(gory, "Barletta", nico)
        gory.listen(goryId)
        delay(300)
        val heard = nico.listen(nicoId)
        delay(1_500)
        assertNull(heard.tryReceive().getOrNull())
    }

    @Test
    fun theScheduleWithholdsAPositionInAPrivateZoneAndAppliesTheSamePrecision() {
        val fix = Fix(LatLon(41.30004, 16.30004), 0, speedMps = 5.0, bearing = 90.0)
        val zone = PrivateZone("h", "Home", 41.3, 16.3, 500)
        assertNull(ShareSchedule().now(fix, 1_000, listOf(zone), inZone = PrivateZoneShare.NOTHING))
        val inZone = assertNotNull(ShareSchedule().now(fix, 1_000, listOf(zone)))
        assertFalse(inZone.lat == 41.30004 && inZone.lon == 16.30004)
        assertNull(inZone.speedKmh)
        assertNull(inZone.headingDeg)
        val exact = assertNotNull(ShareSchedule(SharePrecision.EXACT).now(fix, 1_000, emptyList()))
        assertEquals(41.30004, exact.lat, 1e-9)
        val area = assertNotNull(ShareSchedule(SharePrecision.CITY).now(fix, 1_000, emptyList()))
        assertFalse(area.lat == 41.30004 && area.lon == 16.30004)
    }

    @Test
    fun theRequestIsReadOnlyByTheGroupAndUnknownKindsAreIgnoredByOldApps() {
        val keys = LiveGroupKeys(ByteArray(32) { it.toByte() })
        val other = LiveGroupKeys(ByteArray(32) { (it + 1).toByte() })
        val key = ThrowawayKey()
        val codec = PresenceRequestCodec(keys, key)
        val event = codec.seal(1_000_000L)
        assertTrue(codec.open(event, 1_000_000L, Secp256k1Verifier))
        // Another group, or a request that is too old, is not an answer to give.
        assertFalse(PresenceRequestCodec(other, key).open(event, 1_000_000L, Secp256k1Verifier))
        assertFalse(codec.open(event, 1_000_000L + PresenceRequestCodec.MAX_AGE_SECONDS + 1, Secp256k1Verifier))
        // A position codec does not take it for a position: older versions drop an unknown kind the same way.
        assertNull(PositionCodec(keys, key, "x").open(event, 1_000_000L, ReplayGuard(), Secp256k1Verifier))
    }

    @Test
    fun theTapOnABubbleZoomsPastTheMergeZoom() {
        assertTrue(friendClusterTapZoom(5.0) > FRIEND_CLUSTER_MAX_ZOOM)
        assertTrue(friendClusterTapZoom(17.0) > FRIEND_CLUSTER_MAX_ZOOM)
        assertTrue(friendClusterTapZoom(18.4) <= 18.5)
    }
}
