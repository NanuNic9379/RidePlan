package io.github.nanunic9379.rideplan.social

import io.github.nanunic9379.rideplan.ride.secureRandomBytes
import kotlin.io.encoding.Base64

/**
 * NIP-44 version 2 payload encryption (https://github.com/nostr-protocol/nips/blob/master/44.md):
 * ChaCha20 with a per-message key from HKDF, HMAC-SHA256 over nonce and ciphertext, and padding
 * that hides the exact length. Validated against the official test vectors (Nip44Test).
 *
 * Only the payload layer is here. Between two people NIP-44 derives the conversation key from an
 * ECDH secret ([conversationKey]); RidePlan's ride groups derive it from the group secret instead
 * (see `LiveGroupKeys`), so everyone holding the ride link can read and write.
 */
object Nip44 {
    const val VERSION: Byte = 2
    const val MIN_PLAINTEXT = 1
    const val MAX_PLAINTEXT = 65535
    private val SALT = "nip44-v2".encodeToByteArray()

    /** Conversation key from the x coordinate of an ECDH shared point (unhashed, 32 bytes). */
    fun conversationKey(sharedX: ByteArray): ByteArray {
        require(sharedX.size == 32) { "shared x must be 32 bytes" }
        return Hkdf.extract(SALT, sharedX)
    }

    class MessageKeys(val chachaKey: ByteArray, val chachaNonce: ByteArray, val hmacKey: ByteArray)

    fun messageKeys(conversationKey: ByteArray, nonce: ByteArray): MessageKeys {
        require(conversationKey.size == 32) { "conversation key must be 32 bytes" }
        require(nonce.size == 32) { "nonce must be 32 bytes" }
        val k = Hkdf.expand(conversationKey, nonce, 76)
        return MessageKeys(k.copyOfRange(0, 32), k.copyOfRange(32, 44), k.copyOfRange(44, 76))
    }

    /** Length after padding (without the 2-byte length prefix). */
    fun paddedLength(unpadded: Int): Int {
        require(unpadded >= 1) { "nothing to pad" }
        if (unpadded <= 32) return 32
        val nextPower = 1 shl (32 - (unpadded - 1).countLeadingZeroBits())
        val chunk = if (nextPower <= 256) 32 else nextPower / 8
        return chunk * ((unpadded - 1) / chunk + 1)
    }

    private fun pad(plaintext: ByteArray): ByteArray {
        val n = plaintext.size
        require(n in MIN_PLAINTEXT..MAX_PLAINTEXT) { "NIP-44 plaintext must be 1..65535 bytes, was $n" }
        val out = ByteArray(2 + paddedLength(n))
        out[0] = (n ushr 8).toByte()
        out[1] = n.toByte()
        plaintext.copyInto(out, 2)
        return out
    }

    private fun unpad(padded: ByteArray): ByteArray? {
        if (padded.size < 2) return null
        val n = ((padded[0].toInt() and 0xff) shl 8) or (padded[1].toInt() and 0xff)
        if (n < MIN_PLAINTEXT || 2 + n > padded.size || padded.size != 2 + paddedLength(n)) return null
        return padded.copyOfRange(2, 2 + n)
    }

    /**
     * Base64 payload: version byte 2, 32-byte [nonce], ciphertext, 32-byte MAC. [nonce] must be
     * fresh random bytes for every message; it is a parameter only for the test vectors.
     */
    fun encrypt(plaintext: String, conversationKey: ByteArray, nonce: ByteArray = secureRandomBytes(32)): String =
        Base64.Default.encode(encryptBytes(plaintext.encodeToByteArray(), conversationKey, nonce))

    /**
     * The same payload as [encrypt], as raw bytes and for any plaintext bytes: version byte 2,
     * nonce, ciphertext, MAC. Used where base64 and UTF-8 text cost too much room, as in a
     * Bluetooth advertisement (#201).
     */
    fun encryptBytes(plaintext: ByteArray, conversationKey: ByteArray, nonce: ByteArray = secureRandomBytes(32)): ByteArray {
        val keys = messageKeys(conversationKey, nonce)
        val ciphertext = ChaCha20.xor(keys.chachaKey, keys.chachaNonce, pad(plaintext))
        val mac = HmacSha256.mac(keys.hmacKey, nonce + ciphertext)
        return byteArrayOf(VERSION) + nonce + ciphertext + mac
    }

    /** The plaintext, or null for an unknown version, bad encoding, wrong key, tampering or bad padding. */
    fun decrypt(payload: String, conversationKey: ByteArray): String? {
        if (payload.isEmpty() || payload[0] == '#') return null
        if (payload.length !in 132..87472) return null
        val data = runCatching { Base64.Default.decode(payload) }.getOrNull() ?: return null
        val plain = decryptBytes(data, conversationKey) ?: return null
        return runCatching { plain.decodeToString(throwOnInvalidSequence = true) }.getOrNull()
    }

    /** The plaintext bytes of a raw payload made by [encryptBytes], or null as in [decrypt]. */
    fun decryptBytes(data: ByteArray, conversationKey: ByteArray): ByteArray? {
        if (data.size !in 99..65603 || data[0] != VERSION) return null
        val nonce = data.copyOfRange(1, 33)
        val ciphertext = data.copyOfRange(33, data.size - 32)
        val mac = data.copyOfRange(data.size - 32, data.size)
        val keys = messageKeys(conversationKey, nonce)
        if (!constantTimeEquals(HmacSha256.mac(keys.hmacKey, nonce + ciphertext), mac)) return null
        return unpad(ChaCha20.xor(keys.chachaKey, keys.chachaNonce, ciphertext))
    }
}
