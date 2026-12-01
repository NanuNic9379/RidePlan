package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.social.Backoff
import io.github.nanunic9379.rideplan.social.LiveRelay
import io.github.nanunic9379.rideplan.social.NostrFilter
import io.github.nanunic9379.rideplan.social.RelayTransport
import io.github.nanunic9379.rideplan.social.SchnorrVerifier
import io.github.nanunic9379.rideplan.social.Secp256k1Verifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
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
 * Everything runs in [scope]; [close] (or cancelling [scope]) stops sharing and closes the sockets.
 */
class LivePositions(
    groupSecret: ByteArray,
    nickname: String,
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

    /** This session's throwaway public key (hex): how friends tell this rider's positions apart. */
    val rider: String get() = key.pubkey

    /** Relays connected and subscribed right now. */
    val connected: StateFlow<Set<String>> get() = relay.connected

    /**
     * Friends' positions, decrypted and checked, newest per friend only (an older or replayed
     * sequence number is dropped). Own positions echoed by relays are skipped. Each collector
     * keeps its own replay state; positions arriving while nobody collects are not kept.
     */
    val received: Flow<ReceivedPosition> = flow {
        val guard = ReplayGuard()
        relay.events.collect { e ->
            if (e.pubkey != key.pubkey) codec.open(e, clock(), guard, verifier)?.let { emit(it) }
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
        relay.publish(codec.seal(fix, sequence, clock()))
    }

    /** Stops sharing and receiving. */
    fun close() = relay.close()

    /** Follows the topic window of [clock]; called by the timer, and by tests with a fake clock. */
    internal fun rotate() = relay.subscribe(filtersAt(clock()))

    private fun filtersAt(now: Long) = listOf(NostrFilter(kinds = listOf(PositionCodec.KIND), t = keys.listeningTopics(now)))
}
