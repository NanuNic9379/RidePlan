package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.social.Hkdf
import io.github.nanunic9379.rideplan.social.HmacSha256
import io.github.nanunic9379.rideplan.social.constantTimeEquals
import io.github.nanunic9379.rideplan.social.hex
import io.github.nanunic9379.rideplan.social.unhex

/**
 * Keys of one ride group, all derived from its 32-byte secret (shared in the ride's link or QR,
 * #197). Nothing here identifies a rider.
 *
 * Derivation (HKDF-SHA256, RFC 5869):
 * ```
 * prk              = HKDF-Extract(salt = "rideplan-live-v1", ikm = groupSecret)
 * conversationKey  = HKDF-Expand(prk, "nip44-v2 conversation key", 32)
 * topicKey         = HKDF-Expand(prk, "topic key", 32)
 * writeKey         = HKDF-Expand(prk, "member write key", 32)
 * topic(window)    = hex(HMAC-SHA256(topicKey, "topic" || window as 8-byte big-endian))[0..32)
 * window           = floor(unix seconds / WINDOW_SECONDS)
 * ```
 * NIP-44 between two people takes its conversation key from ECDH of their keys. A ride group has
 * no such pair: every member must read every other member, so the conversation key comes from
 * the group secret instead, and the per-message keys follow NIP-44 v2 unchanged (fresh random
 * nonce, ChaCha20, HMAC). Separate HKDF labels keep the encryption key and the topic key
 * independent: knowing topics (which relays see) says nothing about the encryption key.
 *
 * The topic tag lets relays route events to the group without understanding them; it changes
 * every window, so the tag alone does not tie two windows to the same group. It is not full
 * unlinkability, though: the throwaway key that signs the events is fixed for a whole sharing
 * session, so a relay can still link the windows of one session by that key (and by the IP).
 *
 * Read-only follow links: the conversation key and the topic key are enough to find and decrypt
 * positions, and also to build a ciphertext that decrypts. So that a follower cannot also send,
 * every position carries a MAC under the write key, which only members have: the follow link
 * never holds it, and HKDF is one-way, so it cannot be worked out from the two read keys.
 */
class LiveGroupKeys private constructor(
    internal val conversationKey: ByteArray,
    private val topicKey: ByteArray,
    /** Null for the keys of a follow link: they can read, never write. */
    private val writeKey: ByteArray?,
) {
    constructor(groupSecret: ByteArray) : this(
        derive(groupSecret, CONVERSATION_LABEL),
        derive(groupSecret, TOPIC_LABEL),
        derive(groupSecret, WRITE_LABEL),
    )

    /** True for a member's keys: they can sign ([sign]). A follower's keys cannot. */
    val canWrite: Boolean get() = writeKey != null

    /** 16-byte tag over [message] under the member write key; an error for the keys of a follow link. */
    internal fun sign(message: ByteArray): String =
        HmacSha256.mac(checkNotNull(writeKey) { "a follow link cannot sign" }, message).copyOf(TAG_BYTES).hex()

    /**
     * Whether [tag] is [sign] of [message]. The keys of a follow link cannot check it: they read
     * what members wrote and never judge it, so this is true for them.
     */
    internal fun verifies(message: ByteArray, tag: String): Boolean {
        val key = writeKey ?: return true
        val expected = HmacSha256.mac(key, message).copyOf(TAG_BYTES)
        val got = tag.unhex(TAG_BYTES) ?: return false
        return constantTimeEquals(expected, got)
    }

    /**
     * The read key of a follow link (#453): the two derived keys above, never the group secret.
     * Enough to find and decrypt the group's positions; not enough to find the secret again
     * (HKDF is one-way), so not enough to open the ride link, join the group or compute its id.
     */
    fun followKey(): FollowKey = FollowKey.of(conversationKey + topicKey)

    /** Topic tag value of [window] (32 lowercase hex characters). */
    fun topic(window: Long): String {
        val msg = "topic".encodeToByteArray() + ByteArray(8) { i -> (window ushr (56 - 8 * i)).toByte() }
        return HmacSha256.mac(topicKey, msg).copyOf(16).hex()
    }

    /**
     * Topics a subscriber listens to at [epochSeconds]: the current window, the previous one and the next one. A sender whose
     * clock runs ahead (the app accepts up to two minutes) already tags with the next window near the end of this one.
     */
    fun listeningTopics(epochSeconds: Long): List<String> {
        val w = windowOf(epochSeconds)
        return listOf(topic(w), topic(w - 1), topic(w + 1))
    }

    companion object {
        /** The keys of a follow link (#453): the same topics and conversation key as the group's. */
        fun of(follow: FollowKey): LiveGroupKeys {
            val b = follow.bytes
            return LiveGroupKeys(b.copyOfRange(0, 32), b.copyOfRange(32, 64), null)
        }

        private const val CONVERSATION_LABEL = "nip44-v2 conversation key"
        private const val TOPIC_LABEL = "topic key"
        private const val WRITE_LABEL = "member write key"
        private const val TAG_BYTES = 16

        private fun derive(groupSecret: ByteArray, label: String): ByteArray {
            require(groupSecret.size == 32) { "group secret must be 32 bytes" }
            return Hkdf.expand(Hkdf.extract(SALT, groupSecret), label.encodeToByteArray(), 32)
        }

        /** Ten minutes: short enough to stop long-term linking, long enough to rarely resubscribe. */
        const val WINDOW_SECONDS = 600L
        private val SALT = "rideplan-live-v1".encodeToByteArray()

        fun windowOf(epochSeconds: Long): Long = epochSeconds.floorDiv(WINDOW_SECONDS)
    }
}
