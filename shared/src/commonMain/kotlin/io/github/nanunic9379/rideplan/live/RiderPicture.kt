package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.social.Nip44
import io.github.nanunic9379.rideplan.social.NostrDraft
import io.github.nanunic9379.rideplan.social.NostrEvent
import io.github.nanunic9379.rideplan.social.SchnorrVerifier
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64

/**
 * A rider's profile picture for group rides: a small square thumbnail (JPEG or WebP, about
 * [SIZE_PX] pixels a side), already re-encoded on the phone that chose it, so no EXIF and no
 * location from the original photo. Compared by content.
 */
class RiderPicture private constructor(private val data: ByteArray) {
    /** A copy of the encoded image. */
    val bytes: ByteArray get() = data.copyOf()

    /** Size of the encoded image in bytes. */
    val size: Int get() = data.size

    override fun equals(other: Any?): Boolean = other is RiderPicture && other.data.contentEquals(data)
    override fun hashCode(): Int = data.contentHashCode()

    /** Never the image: pictures must not end up in logs. */
    override fun toString(): String = "RiderPicture(${data.size} bytes)"

    /** The form kept in the profile file and carried inside the encrypted group event. */
    fun encode(): String = b64.encode(data)

    /** A square of [size] pixels at ([left], [top]): the part of a photo that becomes the picture. */
    data class Crop(val left: Int, val top: Int, val size: Int)

    companion object {
        /** Side of the thumbnail in pixels. */
        const val SIZE_PX = 96
        /** What the platform aims for when it encodes the thumbnail. */
        const val TARGET_BYTES = 4 * 1024
        /** Anything larger is refused, chosen or received. */
        const val MAX_BYTES = 12 * 1024

        private val b64 = Base64.Default

        /** [bytes] as a picture, or null when it is not a small JPEG or WebP image. */
        fun of(bytes: ByteArray?): RiderPicture? =
            bytes?.takeIf { it.size in 12..MAX_BYTES && (isJpeg(it) || isWebp(it)) }?.let { RiderPicture(it.copyOf()) }

        /** A picture from [encode]; null for anything else. */
        fun decode(text: String?): RiderPicture? {
            if (text.isNullOrEmpty() || text.length > MAX_BYTES * 4 / 3 + 4) return null
            return of(runCatching { b64.decode(text) }.getOrNull())
        }

        /** The centred square of a [width] x [height] image: the crop of a profile picture. */
        fun centerSquare(width: Int, height: Int): Crop {
            require(width > 0 && height > 0) { "empty image" }
            val side = minOf(width, height)
            return Crop((width - side) / 2, (height - side) / 2, side)
        }

        private fun isJpeg(b: ByteArray) = b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() && b[2] == 0xFF.toByte()

        private fun isWebp(b: ByteArray) =
            b.copyOfRange(0, 4).decodeToString() == "RIFF" && b.copyOfRange(8, 12).decodeToString() == "WEBP"
    }
}

/**
 * Initials for a rider without a picture: the first letter of the first two words of the
 * nickname ("Anna Rossi" → "AR", "anna" → "A"), "?" when there is none. Punctuation is skipped;
 * an emoji (outside the basic plane) is kept whole.
 */
fun riderInitials(nickname: String): String {
    val words = nickname.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val firsts = words.mapNotNull { w ->
        // The first letter or digit of the word, or an emoji (a surrogate pair) kept whole.
        val i = w.indexOfFirst { it.isLetterOrDigit() || it.isHighSurrogate() }
        when {
            i < 0 -> null
            w[i].isHighSurrogate() -> if (i + 1 < w.length && w[i + 1].isLowSurrogate()) w.substring(i, i + 2) else null
            else -> w[i].uppercase()
        }
    }
    return firsts.take(2).joinToString("").ifEmpty { "?" }
}

/**
 * A colour for a rider, as an index in a palette of [paletteSize]: from the nickname, so the
 * same rider keeps the same colour in every ride and on every phone of the group (the throwaway
 * key changes at each ride). FNV-1a over the UTF-8 bytes: the same on every platform.
 */
fun riderColorIndex(nickname: String, paletteSize: Int): Int {
    require(paletteSize > 0) { "empty palette" }
    var h = 0x811C9DC5.toInt()
    for (b in nickname.trim().lowercase().encodeToByteArray()) {
        h = h xor (b.toInt() and 0xFF)
        h *= 0x01000193
    }
    return ((h.toLong() and 0xFFFFFFFFL) % paletteSize).toInt()
}

/** A picture received from a rider of the group; [picture] null = they removed it. */
internal data class ReceivedPicture(val rider: String, val sequence: Long, val sentAt: Long, val picture: RiderPicture?)

/** The decrypted picture event, version 1. */
@Serializable
internal data class PicturePayload(
    @SerialName("v") val version: Int,
    @SerialName("pk") val pubkey: String,
    @SerialName("q") val sequence: Long,
    @SerialName("t") val sentAt: Long,
    /** [RiderPicture.encode]; absent = no picture any more. */
    @SerialName("a") val image: String? = null,
)

/**
 * The rider's picture as a group event, apart from the positions: sent once when sharing starts,
 * when it changes and now and then for riders who join later ([PictureAnnouncer]), never with
 * every position and never over Bluetooth (#201: the nearby frame has no room for it).
 *
 * Same protection as a position ([PositionCodec]): ephemeral kind [KIND], signed with the
 * session's throwaway key, the topic tag of the window, and everything else (the image included)
 * inside the NIP-44 v2 ciphertext under the group key. Relays see only that a member sent
 * something a few kilobytes long.
 */
internal class PictureCodec(private val keys: LiveGroupKeys, private val key: ThrowawayKey) {

    fun seal(picture: RiderPicture?, sequence: Long, now: Long): NostrEvent {
        val payload = PicturePayload(version = 1, pubkey = key.pubkey, sequence = sequence, sentAt = now, image = picture?.encode())
        val content = Nip44.encrypt(json.encodeToString(PicturePayload.serializer(), payload), keys.conversationKey)
        val topic = keys.topic(LiveGroupKeys.windowOf(now))
        return key.sign(NostrDraft(KIND, listOf(listOf("t", topic)), content), now)
    }

    /** The picture in [event], or null when it is not a valid, fresh picture event of this group. */
    fun open(event: NostrEvent, now: Long, verifier: SchnorrVerifier): ReceivedPicture? {
        if (event.kind != KIND) return null
        val w = LiveGroupKeys.windowOf(now)
        val topic = event.tag("t") ?: return null
        if (topic != keys.topic(w) && topic != keys.topic(w - 1) && topic != keys.topic(w + 1)) return null
        if (!event.verify(verifier)) return null
        val text = Nip44.decrypt(event.content, keys.conversationKey) ?: return null
        val p = runCatching { json.decodeFromString(PicturePayload.serializer(), text) }.getOrNull() ?: return null
        if (p.version != 1 || p.pubkey != event.pubkey || p.sequence < 0) return null
        if (p.sentAt < now - PositionCodec.MAX_AGE_SECONDS || p.sentAt > now + PositionCodec.MAX_FUTURE_SECONDS) return null
        val picture = if (p.image == null) null else RiderPicture.decode(p.image) ?: return null
        return ReceivedPicture(event.pubkey, p.sequence, p.sentAt, picture)
    }

    companion object {
        /** Ephemeral, next to the positions' [PositionCodec.KIND]. */
        const val KIND = 24712

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    }
}

/**
 * The pictures received in one group. The phone keeps them between connections ([GroupPictureStore]),
 * never anywhere else. The newest per rider wins (by their sequence);
 * a removal deletes it. At most [maxRiders], the oldest forgotten first. Immutable: each change
 * gives a new cache, so it can live in a state flow.
 */
internal class PictureCache private constructor(
    private val entries: Map<String, ReceivedPicture>,
    private val maxRiders: Int,
) {
    constructor(maxRiders: Int = 64) : this(emptyMap(), maxRiders)

    /** The picture of each rider who has one, by throwaway key. */
    val pictures: Map<String, RiderPicture> get() = entries.mapNotNull { (k, v) -> v.picture?.let { k to it } }.toMap()

    /** Everything held, removals included (their sequence keeps an older picture from coming back). */
    fun all(): List<ReceivedPicture> = entries.values.toList()

    /** This cache with [r], or this same cache when [r] is older than what it has. */
    fun with(r: ReceivedPicture): PictureCache {
        val old = entries[r.rider]
        if (old != null && r.sequence <= old.sequence) return this
        val next = LinkedHashMap(entries)
        next.remove(r.rider)
        next[r.rider] = r
        while (next.size > maxRiders) next.remove(next.keys.first())
        return PictureCache(next, maxRiders)
    }
}

/**
 * When to send this rider's picture to the group, without platform or clock: once when there is
 * one to send, again when it changes or is removed, again when a rider not seen before shows up
 * (no relay keeps ephemeral events: a late joiner would never get it) but not more often than
 * every [minGapSeconds], and every [refreshSeconds] anyway for riders who only watch. A "who is
 * there?" request from a rider not seen yet (#892) sends it at once, at most every
 * [requestGapSeconds] whoever asks.
 */
internal class PictureAnnouncer(
    private val minGapSeconds: Long = 60,
    private val refreshSeconds: Long = 600,
    private val requestGapSeconds: Long = 10,
) {
    private var sent: RiderPicture? = null
    private var sentOnce = false
    private var everSentPicture = false
    private var lastSentAt = Long.MIN_VALUE
    private var ridersAtSend = 0

    /**
     * What to send now, if anything: [Send] with the picture, or with null to say it was removed.
     * [current]: the picture the rider shares now (null = none or switched off). [ridersSeen]:
     * how many riders of the group were heard so far.
     */
    fun next(current: RiderPicture?, ridersSeen: Int, now: Long): Send? {
        if (current != sent) return if (current == null && !sentOnce) null else Send(current)
        if (current == null) return null
        val since = now - lastSentAt
        if (ridersSeen > ridersAtSend && since >= minGapSeconds) return Send(current)
        if (since >= refreshSeconds) return Send(current)
        return null
    }

    /**
     * What to send now for a presence request from a rider not seen yet (#892): the current picture,
     * unless something was sent less than [requestGapSeconds] ago (anti-spam floor across requesters).
     * With no picture now but one shared before, the removal: a rider who was away when it was withdrawn
     * keeps the old picture otherwise. Changes still go through [next].
     */
    fun onPresenceRequest(current: RiderPicture?, now: Long): Send? {
        if (current == null && !everSentPicture) return null
        if (lastSentAt != Long.MIN_VALUE && now - lastSentAt < requestGapSeconds) return null
        return Send(current)
    }

    /** [send] reached at least one relay at [now]. */
    fun sent(send: Send, ridersSeen: Int, now: Long) {
        sent = send.picture
        sentOnce = true
        if (send.picture != null) everSentPicture = true
        lastSentAt = now
        ridersAtSend = ridersSeen
    }

    data class Send(val picture: RiderPicture?)
}
