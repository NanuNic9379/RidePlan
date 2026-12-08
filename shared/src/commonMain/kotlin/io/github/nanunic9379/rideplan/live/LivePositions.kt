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
import kotlinx.coroutines.launch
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
) {
    private val keys = LiveGroupKeys(groupSecret)
    private val key = ThrowawayKey()
    private val codec = PositionCodec(keys, key, nickname)
    private val relay = LiveRelay(transport, relays, scope, filtersAt(clock()), backoff, verifier)
    private val sendLock = Mutex()
    private var sequence = 0L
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
        val nearbyFrames = combine(radio, nearbyIds) { r, ids -> r to ids }
            .flatMapLatest { (r, ids) -> r?.listen(ids) ?: emptyFlow() }
        merge(relay.events, nearbyFrames).collect { item ->
            val position = when (item) {
                is io.github.nanunic9379.rideplan.social.NostrEvent ->
                    if (item.pubkey != key.pubkey) codec.open(item, clock(), guard, verifier) else null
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
            position?.let { emit(it) }
        }
    }

    /** [received] in the map's form ([FriendPosition]), stamped with this phone's clock ([nowMs]) on arrival. */
    fun friendPositions(nowMs: () -> Long = { Clock.System.now().toEpochMilliseconds() }): Flow<FriendPosition> =
        received.map { it.toFriendPosition(nowMs()) }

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
        sequence++
        val now = clock()
        radio.value?.let { r -> runCatching { val f = NearbyFrame.seal(keys, key.pubkey, nickname, fix, sequence, now); r.advertise(f.serviceId, f.data) } }
        relay.publish(codec.seal(fix, sequence, now))
    }

    /** Stops broadcasting over Bluetooth (sharing ended); listening goes on while [nearby] is set. */
    fun stopNearby() {
        radio.value?.stopAdvertising()
    }

    /** Stops sharing and receiving. */
    fun close() {
        nearby = null
        relay.close()
    }

    /** Follows the topic window of [clock]; called by the timer, and by tests with a fake clock. */
    internal fun rotate() {
        val now = clock()
        relay.subscribe(filtersAt(now))
        nearbyIds.value = NearbyFrame.listeningIds(keys, now)
    }

    private companion object {
        /** Nonces of the frames already heard, to skip repeats. */
        const val MAX_HEARD = 256
    }

    private fun filtersAt(now: Long) = listOf(NostrFilter(kinds = listOf(PositionCodec.KIND), t = keys.listeningTopics(now)))
}
