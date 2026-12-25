package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.social.Backoff
import io.github.nanunic9379.rideplan.social.LiveRelay
import io.github.nanunic9379.rideplan.social.NostrFilter
import io.github.nanunic9379.rideplan.social.RelayTransport
import io.github.nanunic9379.rideplan.social.SchnorrVerifier
import io.github.nanunic9379.rideplan.social.Secp256k1Verifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

/**
 * Live positions of one ride group over Nostr relays (#16, #198). No UI and no location code:
 * the caller feeds [send] and shows [received] (#199, #200).
 *
 * - Encrypted with NIP-44 v2 under a key derived from [groupSecret] ([LiveGroupKeys]); relays and
 *   anyone without the secret see only ciphertext, a throwaway pubkey, the time and a topic tag.
 * - Ephemeral events (kind [PositionCodec.KIND]): relays forward them and do not store them.
 * - Signed with a key made for this session only ([rider]); the rider's Nostr identity is never used.
 * - Tagged with a topic that rotates every [LiveGroupKeys.WINDOW_SECONDS]; the subscription
 *   follows the current and the previous window.
 *
 * With a [nearby] radio (#201) the same positions also go over Bluetooth LE to bikes in range
 * ([NearbyFrame]: same group key, same throwaway key, same sequence numbers), and frames heard
 * from them join the relay events: one replay guard for both, so whichever channel brings a
 * position first wins and the copy from the other one is dropped.
 *
 * The rider's profile picture, when they share one ([picture]), goes as a separate encrypted event
 * of its own ([PictureCodec]) along with the positions, only now and then ([PictureAnnouncer]);
 * the pictures of the others are kept in memory ([pictures]) until [close].
 *
 * Everything runs in [scope]; [close] (or cancelling [scope]) stops sharing and closes the sockets.
 */
class LivePositions(
    groupSecret: ByteArray,
    private val nickname: String,
    relays: List<String>,
    transport: RelayTransport,
    private val scope: CoroutineScope,
    private val clock: () -> Long = { Clock.System.now().epochSeconds },
    private val verifier: SchnorrVerifier = Secp256k1Verifier,
    backoff: Backoff = Backoff(),
    relayRefreshMs: Long = LiveRelay.REFRESH_MS,
    /** Where this phone's throwaway keys are kept; [slot] names the group's key in it (#864). */
    keyStore: OwnKeys = OwnKeys(),
    private val slot: String = "",
) {
    private val keys = LiveGroupKeys(groupSecret)
    private val key = if (slot.isEmpty()) ThrowawayKey().also { keyStore.add(it.pubkey) } else keyStore.keyFor(slot)

    /** Every key of this phone, not only this connection's: a position signed by one is never shown back (#864). */
    @kotlin.concurrent.Volatile internal var ownKeys: OwnKeys = keyStore
        set(value) { field = value; value.add(key.pubkey) }
    private val codec = PositionCodec(keys, key, nickname).also { c -> c.onReject = { why -> rejects.update { it + (why to ((it[why] ?: 0) + 1)) } } }
    /** Position events from others that were dropped, by reason (diagnostics). */
    private val rejects = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val pictureCodec = PictureCodec(keys, key)
    private val renewedCodec = RenewedNoticeCodec(keys, key)
    private val renewedHeard = MutableStateFlow(false)
    private val presenceCodec = PresenceRequestCodec(keys, key)
    private val ridingCodec = RidingToCodec(keys, key)
    private var ridingSequence = 0L
    private val announcer = PictureAnnouncer()
    private var pictureSequence = 0L
    private val ownPicture = MutableStateFlow<RiderPicture?>(null)
    private val pictureCache = MutableStateFlow(PictureCache())
    /** Riders heard so far (throwaway keys): a new one gets the picture again. */
    private val ridersSeen = MutableStateFlow<Set<String>>(emptySet())
    /** Riders heard on this connection, by a position or a picture: a kept picture shows only once its rider is, since it may have been withdrawn while this phone was away (#892). */
    private val heardRiders = MutableStateFlow<Set<String>>(emptySet())
    private val relay = LiveRelay(transport, relays, scope, filtersAt(clock()), backoff, verifier, relayRefreshMs)
    private val sendLock = Mutex()
    private var sequence = 0L
    /** A key kept for the group across connections must go on counting where it stopped, or the others drop the new positions as replays. */
    private fun nextSequence(): Long = if (slot.isEmpty()) ++sequence else ownKeys.nextSequence(slot)
    private val radio = MutableStateFlow<NearbyRadio?>(null)
    private val nearbyIds = MutableStateFlow(NearbyFrame.listeningIds(keys, clock()))

    /**
     * Bluetooth between nearby bikes (#201); null = off. Received frames are listened for at once;
     * own positions are broadcast from the next [send] on. Turning it off stops broadcasting.
     */
    var nearby: NearbyRadio?
        get() = radio.value
        set(value) {
            val old = radio.value
            if (old === value) return
            old?.stopAdvertising()
            radio.value = value
        }

    /**
     * The picture this rider shares with the group (null = none, or the switch is off). It goes
     * out with the next [send]; turning it off sends a removal to the riders who got it.
     */
    var picture: RiderPicture?
        get() = ownPicture.value
        set(value) { ownPicture.value = value }

    /**
     * True once a member announced on this link that the organiser made a new one (best effort:
     * only riders listening at that moment hear it). Memory only; cleared by [close].
     */
    val renewed: StateFlow<Boolean> get() = renewedHeard

    /** Adds [rider] to the heard set; when full the oldest goes, so riders heard later still show their picture. */
    private fun hearNow(heard: Set<String>, rider: String): Set<String> =
        if (rider in heard) heard else if (heard.size >= MAX_RIDERS) heard.drop(1).toSet() + rider else heard + rider

    private var pictureStore: GroupPictureStore? = null
    private var pictureGroup = ""
    @kotlin.concurrent.Volatile private var picturesClosed = false

    /**
     * Keeps the pictures received in this group on the phone (#892): what an earlier connection stored comes back at
     * once, and every change is written again, off the calling thread. A newer picture or a removal still replaces
     * an older one by its sequence. Once is enough.
     */
    internal fun keepPictures(store: GroupPictureStore, groupId: String) {
        if (pictureStore != null) return
        pictureStore = store
        pictureGroup = groupId
        store.allow(groupId)
        scope.launch(relay.job + Dispatchers.Default) {
            val saved = runCatching { store.load(groupId, clock()) }.getOrNull().orEmpty()
            if (picturesClosed) return@launch
            var changed = false
            pictureCache.update { c -> saved.fold(c) { acc, r -> acc.with(r) }.also { changed = it !== c } }
            // Nothing new from disk: no rewrite on every reconnect.
            if (changed) savePictures()
        }
    }

    /** Hands the cache to the store, off the calling thread; the store orders and merges the writes. Never after [close]. */
    private fun savePictures() {
        val store = pictureStore ?: return
        if (picturesClosed) return
        val snapshot = pictureCache.value.all()
        store.saveLater(scope, pictureGroup, snapshot, clock())
    }

    /** Pictures of the other riders, by their throwaway key ([ReceivedPosition.rider]); memory only. */
    val pictures: Flow<Map<String, RiderPicture>> get() = combine(pictureCache, heardRiders) { c, heard -> c.pictures.filterKeys { it in heard } }

    /** This session's throwaway public key (hex): how friends tell this rider's positions apart. */
    val rider: String get() = key.pubkey

    /** Relays connected and subscribed right now. */
    val connected: StateFlow<Set<String>> get() = relay.connected

    /**
     * Friends' positions, decrypted and checked, newest per friend only (an older or replayed
     * sequence number is dropped). Own positions echoed by relays are skipped. Each collector
     * keeps its own replay state; positions arriving while nobody collects are not kept.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val received: Flow<ReceivedPosition> = flow {
        val guard = ReplayGuard()
        val heard = LinkedHashSet<String>()
        // "Riding to you" notices (#893) arrive apart from the positions: the newest of each rider, and the last position of each to carry it.
        val ridingGuard = ReplayGuard()
        val riding = HashMap<String, Pair<RidingToMe, Long>>()
        val lastPosition = LinkedHashMap<String, ReceivedPosition>()
        val nearbyFrames = combine(radio, nearbyIds) { r, ids -> r to ids }
            .flatMapLatest { (r, ids) -> r?.listen(ids) ?: emptyFlow() }
        merge(relay.events, nearbyFrames).collect { item ->
            val position = when (item) {
                is io.github.nanunic9379.rideplan.social.NostrEvent -> when {
                    item.pubkey == key.pubkey || item.pubkey in ownKeys -> null
                    item.kind == RenewedNoticeCodec.KIND -> {
                        if (renewedCodec.open(item, clock(), verifier)) renewedHeard.value = true
                        null
                    }
                    item.kind == PresenceRequestCodec.KIND -> null
                    item.kind == RidingToCodec.KIND -> {
                        ridingCodec.open(item, clock(), ridingGuard, verifier)?.let { h ->
                            if (h.riding == null) riding.remove(h.sender) else riding[h.sender] = h.riding to clock()
                            // Said again to the map at once, with the position it already has: a notice does not wait for the next one.
                            lastPosition[h.sender]?.let { last -> emit(last.copy(ridingToMe = h.riding)) }
                        }
                        null
                    }
                    item.kind == PictureCodec.KIND -> {
                        pictureCodec.open(item, clock(), verifier)?.let { r ->
                            heardRiders.update { hearNow(it, r.rider) }
                            var changed = false
                            pictureCache.update { c -> c.with(r).also { changed = it !== c } }
                            if (changed) savePictures()
                        }
                        null
                    }
                    else -> codec.open(item, clock(), guard, verifier)
                }
                is NearbyAdvert -> {
                    // The same advertisement is heard many times a second: decrypt it once.
                    val nonce = NearbyFrame.nonceOf(item)
                    if (nonce == null || !heard.add(nonce)) null
                    else {
                        if (heard.size > MAX_HEARD) heard.remove(heard.first())
                        NearbyFrame.open(keys, item, clock(), guard, self = key.pubkey)
                    }
                }
                else -> null
            }
            if (item is io.github.nanunic9379.rideplan.social.NostrEvent && item.pubkey != key.pubkey && item.pubkey !in ownKeys && item.kind == PositionCodec.KIND) {
                heardEvents++
                if (position != null) heardPositions++
                if (heardEvents == 1) diagnostics?.invoke("first position event heard, readable=${position != null}")
            }
            position?.let { stamped ->
                val p = stamped.copy(ridingToMe = riding[stamped.rider]?.takeIf { clock() - it.second <= RidingToSender.HOLD_MS / 1000 }?.first)
                lastPosition.remove(p.rider)
                lastPosition[p.rider] = p
                while (lastPosition.size > MAX_RIDERS) lastPosition.remove(lastPosition.keys.first())
                heardRiders.update { hearNow(it, p.rider) }
                ridersSeen.update { if (p.rider in it || it.size >= MAX_RIDERS) it else it + p.rider }
                emit(p)
            }
        }
    }

    /**
     * Called when another rider of the group asks who is sharing (#861); the hub answers with a
     * position if this rider is sharing. [newRider]: the asker was not heard yet, so it has no picture of ours (#892).
     * Never called for this session's own requests.
     */
    @kotlin.concurrent.Volatile var onPresenceRequest: ((newRider: Boolean) -> Unit)? = null
    private var requestListener: kotlinx.coroutines.Job? = null

    /**
     * Starts hearing "who is there?" requests, whether or not anybody collects [received]: a rider
     * who only shares must answer too. Once is enough; it stops with [close].
     */
    fun answerPresenceRequests() {
        if (requestListener != null) return
        requestListener = scope.launch(relay.job) {
            relay.events.collect { e ->
                if (e.kind == PresenceRequestCodec.KIND && e.pubkey != key.pubkey && e.pubkey !in ownKeys && presenceCodec.open(e, clock(), verifier)) {
                    // A rider never heard is a joiner who has no picture of ours yet (#892); the hub decides what is sent.
                    onPresenceRequest?.invoke(e.pubkey !in ridersSeen.value)
                }
            }
        }
    }

    /**
     * Asks the group who is sharing right now (#861): every member who is sharing answers with a
     * position at once. Waits up to [waitMs] until a relay is connected. Best effort; how many relays took it.
     */
    suspend fun requestPresence(waitMs: Long = 10_000L): Int {
        var waited = 0L
        while (connected.value.isEmpty() && waited < waitMs) {
            delay(200)
            waited += 200
        }
        if (connected.value.isEmpty()) return 0
        return runCatching { relay.publish(presenceCodec.seal(clock())) }.getOrDefault(0)
    }

    /**
     * Where the "GroupShare" diagnostics go (#856); null = nowhere. Counts only: never a position,
     * a nickname, a key or a relay address.
     */
    var diagnostics: ((String) -> Unit)? = null
    /** Other riders' position events that reached this phone, and how many of them could be read (diagnostics). */
    @kotlin.concurrent.Volatile private var heardEvents = 0
    @kotlin.concurrent.Volatile private var heardPositions = 0
    @kotlin.concurrent.Volatile private var sentPositions = 0
    @kotlin.concurrent.Volatile private var sentToNobody = 0

    /** Collectors of the relay events behind [received]; it only sees events sent after it is subscribed (tests wait on it). */
    internal val relayCollectors: StateFlow<Int> get() = relay.eventCollectors

    /** [received] in the map's form ([FriendPosition]), stamped with this phone's clock ([nowMs]) on arrival. */
    fun friendPositions(nowMs: () -> Long = { Clock.System.now().toEpochMilliseconds() }): Flow<FriendPosition> =
        flow {
            // A position said again with a notice (#893) keeps the time it was first heard: the notice does not make it fresher.
            val firstHeard = HashMap<String, Pair<Long, Long>>()
            received.collect { p ->
                val at = firstHeard[p.rider]?.takeIf { it.first == p.sequence }?.second ?: nowMs().also { firstHeard[p.rider] = p.sequence to it }
                emit(p.toFriendPosition(at))
            }
        }

    init {
        scope.launch(relay.job) {
            while (true) {
                val now = clock()
                val next = (LiveGroupKeys.windowOf(now) + 1) * LiveGroupKeys.WINDOW_SECONDS
                delay(((next - now).coerceIn(1, LiveGroupKeys.WINDOW_SECONDS) + 1) * 1000)
                rotate()
            }
        }
    }

    /** Encrypts and publishes [fix]; how many relays took it (0 when none is connected). */
    suspend fun send(fix: LiveFix): Int = sendLock.withLock {
        val seq = nextSequence()
        val now = clock()
        radio.value?.let { r -> runCatching { val f = NearbyFrame.seal(keys, key.pubkey, nickname, fix, seq, now); r.advertise(f.serviceId, f.data) } }
        relay.publish(codec.seal(fix, seq, now)).also {
            if (it > 0) sentPositions++ else sentToNobody++
            sendPictureIfDue(now)
        }
    }

    /**
     * Tells [target] (a member's throwaway key) that this rider is on the way, or, with [riding] null, that they no
     * longer are (#893). Encrypted for [target] only; relays only, never Bluetooth. How many relays took it.
     */
    suspend fun sendRidingTo(target: String, riding: RidingToMe?): Int = sendLock.withLock {
        val seq = if (slot.isEmpty()) ++ridingSequence else ownKeys.nextSequence("$slot#ride")
        val event = ridingCodec.seal(target, riding, seq, clock()) ?: return@withLock 0
        runCatching { relay.publish(event) }.getOrDefault(0)
    }

    /**
     * Tells the riders still listening on this (old) link that it was renewed. Best effort: waits
     * up to [waitMs] for a relay, sends once, and returns how many relays took it (0 = nobody heard).
     */
    suspend fun announceRenewal(waitMs: Long = 4_000L): Int {
        var waited = 0L
        while (connected.value.isEmpty() && waited < waitMs) {
            delay(200)
            waited += 200
        }
        // Said a few times, a new event each: a rider whose connection blinked at the first one still hears the next (#856).
        var took = 0
        repeat(RENEWAL_REPEATS) { i ->
            if (i > 0) delay(RENEWAL_GAP_MS)
            took = maxOf(took, runCatching { relay.publish(renewedCodec.seal(clock())) }.getOrDefault(0))
        }
        return took
    }

    /** The picture after a position, when [announcer] says so; over the relays only, never Bluetooth. */
    private fun sendPictureIfDue(now: Long) {
        publishPicture(announcer.next(ownPicture.value, ridersSeen.value.size, now), now)
    }

    /**
     * Our picture for a rider who just asked who is there and was not heard before (#892), over the
     * relays only. The hub calls it once it decided to answer, so every privacy guard of the answer
     * applies; at most once per [PictureAnnouncer] request gap whoever asks.
     */
    suspend fun sendPictureNow(): Unit = sendLock.withLock {
        val now = clock()
        publishPicture(announcer.onPresenceRequest(ownPicture.value, now), now)
    }

    /** Callers hold [sendLock]: the sequence and the announcer are not safe otherwise. */
    private fun publishPicture(due: PictureAnnouncer.Send?, now: Long) {
        due ?: return
        val seen = ridersSeen.value.size
        val published = runCatching { relay.publish(pictureCodec.seal(due.picture, if (slot.isEmpty()) ++pictureSequence else ownKeys.nextSequence("$slot#picture"), now)) }.getOrDefault(0)
        if (published > 0) announcer.sent(due, seen, now)
    }

    /** Stops broadcasting over Bluetooth (sharing ended); listening goes on while [nearby] is set. */
    fun stopNearby() {
        radio.value?.stopAdvertising()
    }

    /** Stops sharing and receiving. */
    fun close() {
        diagnostics?.invoke("closed: heard=$heardEvents readable=$heardPositions sent=$sentPositions unsent=$sentToNobody dropped=${rejects.value}")
        nearby = null
        relay.close()
        picturesClosed = true
        pictureCache.value = PictureCache()
        ridersSeen.value = emptySet()
        heardRiders.value = emptySet()
        renewedHeard.value = false
    }

    /** Follows the topic window of [clock]; called by the timer, and by tests with a fake clock. */
    internal fun rotate() {
        val now = clock()
        relay.subscribe(filtersAt(now))
        nearbyIds.value = NearbyFrame.listeningIds(keys, now)
        // One line per window tells the cases apart: connected but nothing heard (the others' relays or keys
        // differ), heard but not readable (key or clock), sent to nobody (no relay took it).
        diagnostics?.invoke(
            "window rotated: relays=${connected.value.size} collectors=${relayCollectors.value} " +
                "heard=$heardEvents readable=$heardPositions sent=$sentPositions unsent=$sentToNobody riders=${ridersSeen.value.size} dropped=${rejects.value}",
        )
        // Per relay, by its place in the list (no address): up/connects/subscriptions sent/closed by the relay/events received.
        diagnostics?.invoke("relays: ${relay.stats.value.joinToString(" ")}")
    }

    private companion object {
        /** Nonces of the frames already heard, to skip repeats. */
        const val MAX_HEARD = 256
        /** Riders counted for [PictureAnnouncer]: more than any real group. */
        const val MAX_RIDERS = 256
        const val RENEWAL_REPEATS = 3
        const val RENEWAL_GAP_MS = 1_500L
    }

    private fun filtersAt(now: Long) = listOf(NostrFilter(kinds = listOf(PositionCodec.KIND, PictureCodec.KIND, RenewedNoticeCodec.KIND, PresenceRequestCodec.KIND, RidingToCodec.KIND), t = keys.listeningTopics(now)))
}
