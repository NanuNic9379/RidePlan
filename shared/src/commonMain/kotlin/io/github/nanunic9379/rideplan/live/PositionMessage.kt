package io.github.nanunic9379.rideplan.live

import fr.acinq.secp256k1.Secp256k1
import io.github.nanunic9379.rideplan.social.Nip44
import io.github.nanunic9379.rideplan.social.NostrDraft
import io.github.nanunic9379.rideplan.social.NostrEvent
import io.github.nanunic9379.rideplan.social.SchnorrVerifier
import io.github.nanunic9379.rideplan.social.hex
import io.github.nanunic9379.rideplan.ride.secureRandomBytes
import io.github.nanunic9379.rideplan.social.unhex
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

/** A position to share, as the location code (#199) hands it over. Nothing is sent as given: see [PositionCodec]. */
data class LiveFix(
    val lat: Double,
    val lon: Double,
    /** Ground speed, null when unknown. */
    val speedKmh: Double? = null,
    /** Course over ground in degrees (0 = north), null when unknown. */
    val headingDeg: Double? = null,
    val stopped: Boolean = false,
    /** The member this rider is navigating to (#967); sent inside the encrypted message only. */
    val ridingTo: RidingTo? = null,
)

/** A friend's position as received: already coarse (about 10 m, speed and heading in buckets). */
data class ReceivedPosition(
    /** The friend's throwaway key for this ride (hex): stable while they share, never their identity. */
    val rider: String,
    val nickname: String,
    val lat: Double,
    val lon: Double,
    /** Lower bound of the speed bucket ([PositionCodec.SPEED_BUCKET_KMH] wide), null when unknown. */
    val speedKmh: Int?,
    /** Centre of the heading sector ([PositionCodec.HEADING_SECTORS] sectors), null when unknown. */
    val headingDeg: Double?,
    val stopped: Boolean,
    val sequence: Long,
    /** When the friend sent it, unix seconds (their clock). */
    val sentAt: Long,
    /** Heard over Bluetooth from a bike in range (#201), not from a relay. */
    val nearby: Boolean = false,
    /** Set when this rider navigates to this phone's own rider (#967). */
    val ridingToMe: RidingToMe? = null,
) {
    /**
     * The form the map and the group state use ([FriendsFeed]): [id] is the throwaway key,
     * [receivedAtMs] this phone's wall clock when the position arrived (not the sender's clock).
     */
    fun toFriendPosition(receivedAtMs: Long): FriendPosition = FriendPosition(
        id = rider, nickname = nickname, lat = lat, lon = lon, speedKmh = speedKmh, stopped = stopped,
        receivedAtMs = receivedAtMs, sequence = sequence, nearby = nearby, ridingToMe = ridingToMe,
    )
}

/**
 * The decrypted message, version 1. Short names: a position every 15-60 s for hours.
 * Coordinates in units of 1e-4 degrees (about 11 m of latitude), so the precision cannot leak.
 */
@Serializable
internal data class PositionPayload(
    @SerialName("v") val version: Int,
    @SerialName("pk") val pubkey: String,
    @SerialName("n") val nickname: String,
    @SerialName("q") val sequence: Long,
    @SerialName("t") val sentAt: Long,
    @SerialName("la") val lat: Int,
    @SerialName("lo") val lon: Int,
    @SerialName("s") val speedBucket: Int? = null,
    @SerialName("h") val headingSector: Int? = null,
    @SerialName("st") val stopped: Boolean = false,
    /** Member tag ([LiveGroupKeys.sign] of [macMessage]); missing in positions of older app versions. */
    @SerialName("g") val tag: String? = null,
    /** Riding to a member (#967): their id, the estimate in seconds and the distance in metres. Missing in older versions, which ignore it. */
    @SerialName("rt") val rideTarget: String? = null,
    @SerialName("re") val rideEtaS: Int? = null,
    @SerialName("rd") val rideDistanceM: Int? = null,
    /** Tag over [rideMacMessage]; apart from [tag] so that older versions still check their own tag unchanged. */
    @SerialName("rg") val rideTag: String? = null,
) {
    /** What [rideTag] covers: the target and the figures, tied to this very message. */
    fun rideMacMessage(): ByteArray =
        listOf("ride", version, pubkey, sequence, sentAt, rideTarget ?: "-", rideEtaS ?: "-", rideDistanceM ?: "-")
            .joinToString("|").encodeToByteArray()

    /** What the tag covers: everything a follower could otherwise change or invent, with a label so no other message type fits. */
    fun macMessage(): ByteArray =
        listOf("pos", version, pubkey, nickname, sequence, sentAt, lat, lon, speedBucket ?: "-", headingSector ?: "-", if (stopped) 1 else 0)
            .joinToString("|").encodeToByteArray()
}

/** Signing key generated for one group session and thrown away after: never the rider's Nostr identity. */
internal class ThrowawayKey(private val random: (Int) -> ByteArray = ::secureRandomBytes) {
    private val secret: ByteArray = generateSequence { random(32) }.first { Secp256k1.secKeyVerify(it) }
    val pubkey: String = Secp256k1.pubKeyCompress(Secp256k1.pubkeyCreate(secret)).copyOfRange(1, 33).hex()

    fun sign(draft: NostrDraft, createdAt: Long): NostrEvent {
        val id = NostrEvent.idOf(draft, pubkey, createdAt)
        val sig = Secp256k1.signSchnorr(id.unhex(32)!!, secret, random(32)).hex()
        return NostrEvent(id, pubkey, createdAt, draft.kind, draft.tags, draft.content, sig)
    }
}

/**
 * The throwaway keys this phone signs positions with (#864), shared by every group connection of one
 * [LiveShareHub]. Two jobs: a group keeps the same key while this app runs ([keyFor]), so a rider who
 * stops and shares again is not counted as a second rider by the others; and a position signed by any
 * of the recent keys is this phone's own, whichever connection hears it ([contains]).
 */
class OwnKeys(private val maxRecent: Int = 32) {
    @kotlin.concurrent.Volatile private var bySlot: Map<String, ThrowawayKey> = emptyMap()
    @kotlin.concurrent.Volatile private var recent: List<String> = emptyList()

    /** The key for [slot] (a group), made on first use. */
    internal fun keyFor(slot: String): ThrowawayKey =
        bySlot[slot] ?: ThrowawayKey().also { bySlot = bySlot + (slot to it); add(it.pubkey) }

    @kotlin.concurrent.Volatile private var sequences: Map<String, Long> = emptyMap()

    /** The next sequence number of the key of [slot]: it goes on counting when the group's connection is opened again. */
    internal fun nextSequence(slot: String): Long = ((sequences[slot] ?: 0L) + 1).also { sequences = sequences + (slot to it) }

    /** Remembers [pubkey] as this phone's own. */
    fun add(pubkey: String) {
        if (pubkey in recent) return
        recent = (recent + pubkey).takeLast(maxRecent)
    }

    operator fun contains(pubkey: String): Boolean = pubkey in recent
}

/** Last sequence number seen per sender: replays and out-of-order (older) positions are dropped. */
internal class ReplayGuard(private val maxSenders: Int = 256) {
    private val last = LinkedHashMap<String, Long>()

    fun accept(sender: String, sequence: Long): Boolean {
        val previous = last[sender]
        if (previous != null && sequence <= previous) return false
        last.remove(sender)
        last[sender] = sequence
        if (last.size > maxSenders) last.remove(last.keys.first())
        return true
    }
}

/**
 * Turns a [LiveFix] into a signed ephemeral event and back.
 *
 * The event (kind [KIND]) carries only: the throwaway [key]'s pubkey and signature, created_at,
 * the topic tag of the current window, and the NIP-44 v2 payload. Nickname, coordinates, speed,
 * heading, stop flag and sequence are all inside the ciphertext.
 */
internal class PositionCodec(
    private val keys: LiveGroupKeys,
    private val key: ThrowawayKey,
    nickname: String,
    /** See [ACCEPT_UNSIGNED_POSITIONS]; a parameter so tests can run with the old versions switched off. */
    private val acceptUnsigned: Boolean = ACCEPT_UNSIGNED_POSITIONS,
) {
    private val nickname = cleanNickname(nickname)

    fun seal(fix: LiveFix, sequence: Long, now: Long): NostrEvent {
        require(fix.lat.isFinite() && fix.lon.isFinite()) { "position must be finite" }
        val payload = PositionPayload(
            version = 1,
            pubkey = key.pubkey,
            nickname = nickname,
            sequence = sequence,
            sentAt = now,
            lat = latUnits(fix.lat),
            lon = lonUnits(fix.lon),
            speedBucket = speedBucket(fix.speedKmh),
            headingSector = fix.headingDeg?.takeIf { it.isFinite() }?.let(::headingSector),
            stopped = fix.stopped,
        )
        var signed = payload.copy(tag = keys.sign(payload.macMessage()))
        // Only a member can sign, and only a signed target is believed (#967): a follower cannot make a notice for someone.
        fix.ridingTo?.takeIf { RidingToYou.isMemberId(it.memberId) }?.let { r ->
            val withRide = signed.copy(rideTarget = r.memberId, rideEtaS = r.etaSeconds, rideDistanceM = r.distanceM)
            signed = withRide.copy(rideTag = keys.sign(withRide.rideMacMessage()))
        }
        val content = Nip44.encrypt(json.encodeToString(PositionPayload.serializer(), signed), keys.conversationKey)
        val topic = keys.topic(LiveGroupKeys.windowOf(now))
        return key.sign(NostrDraft(KIND, listOf(listOf("t", topic)), content), now)
    }

    /** Why a position was dropped, one word, for the counts in the diagnostics (#856); never any content. */
    var onReject: ((String) -> Unit)? = null
    private fun reject(why: String): ReceivedPosition? { onReject?.invoke(why); return null }

    /**
     * The position in [event], or null when it is not for this group (wrong key, wrong topic),
     * tampered with, badly signed, stale, or a replay according to [guard].
     */
    fun open(event: NostrEvent, now: Long, guard: ReplayGuard, verifier: SchnorrVerifier): ReceivedPosition? {
        if (event.kind != KIND) return reject("kind")
        val w = LiveGroupKeys.windowOf(now)
        val topic = event.tag("t") ?: return reject("topic-missing")
        if (topic != keys.topic(w) && topic != keys.topic(w - 1) && topic != keys.topic(w + 1)) return reject("topic")
        if (!event.verify(verifier)) return reject("signature")
        val text = Nip44.decrypt(event.content, keys.conversationKey) ?: return reject("decrypt")
        val p = runCatching { json.decodeFromString(PositionPayload.serializer(), text) }.getOrNull() ?: return reject("payload")
        if (p.version != 1 || p.pubkey != event.pubkey) return reject("identity")
        // A follow link holds the read keys, so anyone with it can make a ciphertext that decrypts:
        // only a member's tag shows the position was sent by a member. A wrong tag is never accepted.
        if (p.tag != null) { if (!keys.verifies(p.macMessage(), p.tag)) return reject("tag") }
        else if (!acceptUnsigned && keys.canWrite) return reject("unsigned")
        if (p.sentAt < now - MAX_AGE_SECONDS || p.sentAt > now + MAX_FUTURE_SECONDS) return reject("clock")
        if (p.lat !in -90 * COORD_SCALE..90 * COORD_SCALE || p.lon !in -180 * COORD_SCALE..180 * COORD_SCALE) return reject("coordinates")
        if (p.speedBucket != null && p.speedBucket !in 0..MAX_SPEED_BUCKET) return reject("speed")
        if (p.headingSector != null && p.headingSector !in 0 until HEADING_SECTORS) return reject("heading")
        if (p.sequence < 0) return reject("sequence")
        if (!guard.accept(event.pubkey, p.sequence)) return reject("replay")
        return ReceivedPosition(
            rider = event.pubkey,
            nickname = cleanNickname(p.nickname),
            lat = p.lat / COORD_SCALE.toDouble(),
            lon = p.lon / COORD_SCALE.toDouble(),
            speedKmh = p.speedBucket?.let { it * SPEED_BUCKET_KMH },
            headingDeg = p.headingSector?.let { it * 360.0 / HEADING_SECTORS },
            stopped = p.stopped,
            sequence = p.sequence,
            sentAt = p.sentAt,
            ridingToMe = ridingToMe(p),
        )
    }

    /** The "riding to you" of [p] when it is for this phone's rider and signed by a member; never a reason to drop the position. */
    private fun ridingToMe(p: PositionPayload): RidingToMe? {
        val target = p.rideTarget ?: return null
        val tag = p.rideTag ?: return null
        if (!RidingToYou.forMe(target, key.pubkey)) return null
        if (!keys.canWrite || !keys.verifies(p.rideMacMessage(), tag)) return null
        return RidingToYou.sane(p.rideEtaS, p.rideDistanceM)
    }

    companion object {
        /**
         * Ephemeral kind (NIP-01: 20000-29999, relays forward and do not store). Not registered in
         * the NIPs kind list; chosen away from the ephemeral kinds in use (22242 auth, 23194-23196
         * wallet connect, 24133 remote signing, 27235 HTTP auth).
         */
        const val KIND = 24711

        /**
         * Positions without a member tag, as sent by app versions before follow links became
         * read-only, are still accepted. A follower can forge those, so this is a bridge for one
         * release only.
         *
         * TODO(#group-link-renewal): set to false (and then delete the legacy path) one release after
         * the one that adds the tag; by then every member's app signs its positions.
         */
        const val ACCEPT_UNSIGNED_POSITIONS = true

        const val COORD_SCALE = 10_000
        const val SPEED_BUCKET_KMH = 10
        const val MAX_SPEED_BUCKET = 25
        const val HEADING_SECTORS = 16
        const val MAX_NICKNAME = 32

        /**
         * Positions older than this are dropped (stale or replayed). Relays do not keep ephemeral events, so the limit is mostly
         * the two phones' clocks disagreeing: one window, as far as the topics reach (#856).
         */
        const val MAX_AGE_SECONDS = 600L
        /** Tolerance for a sender's clock running ahead: before it was 2 minutes, and a phone 3 minutes fast was never heard. */
        const val MAX_FUTURE_SECONDS = 600L

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

        fun cleanNickname(text: String): String {
            val t = text.filter { !it.isISOControl() }.trim()
            if (t.length <= MAX_NICKNAME) return t
            val cut = t.take(MAX_NICKNAME)
            return if (cut.last().isHighSurrogate()) cut.dropLast(1) else cut
        }

        /** Latitude in units of 1e-4 degrees, the precision every channel sends. */
        internal fun latUnits(lat: Double): Int = (lat.coerceIn(-90.0, 90.0) * COORD_SCALE).roundToInt()

        internal fun lonUnits(lon: Double): Int = (normalizeLon(lon) * COORD_SCALE).roundToInt()

        internal fun speedBucket(kmh: Double?): Int? =
            kmh?.takeIf { it.isFinite() }?.let { (it.coerceAtLeast(0.0) / SPEED_BUCKET_KMH).toInt().coerceAtMost(MAX_SPEED_BUCKET) }

        private fun normalizeLon(lon: Double): Double {
            val l = ((lon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
            return if (l.isFinite()) l else 0.0
        }

        internal fun headingSector(deg: Double): Int {
            val d = ((deg % 360.0) + 360.0) % 360.0
            return ((d + 180.0 / HEADING_SECTORS) / (360.0 / HEADING_SECTORS)).toInt() % HEADING_SECTORS
        }
    }
}
