package io.github.nanunic9379.rideplan.social

/** HMAC-SHA256 (RFC 2104 / FIPS 198-1) on top of [Sha256]. */
object HmacSha256 {
    private const val BLOCK = 64

    fun mac(key: ByteArray, data: ByteArray): ByteArray {
        val k = (if (key.size > BLOCK) Sha256.hash(key) else key).copyOf(BLOCK)
        val inner = ByteArray(BLOCK + data.size)
        val outer = ByteArray(BLOCK + 32)
        for (i in 0 until BLOCK) {
            inner[i] = (k[i].toInt() xor 0x36).toByte()
            outer[i] = (k[i].toInt() xor 0x5c).toByte()
        }
        data.copyInto(inner, BLOCK)
        Sha256.hash(inner).copyInto(outer, BLOCK)
        return Sha256.hash(outer)
    }
}

/** HKDF with SHA-256 (RFC 5869), as NIP-44 v2 uses it. */
object Hkdf {
    /** PRK = HMAC(salt, ikm); an empty salt means 32 zero bytes. */
    fun extract(salt: ByteArray, ikm: ByteArray): ByteArray =
        HmacSha256.mac(if (salt.isEmpty()) ByteArray(32) else salt, ikm)

    /** [length] bytes of output keying material from [prk] and [info] (at most 255 * 32). */
    fun expand(prk: ByteArray, info: ByteArray, length: Int): ByteArray {
        require(length in 0..255 * 32) { "HKDF-SHA256 output too long" }
        val out = ByteArray(length)
        var t = ByteArray(0)
        var done = 0
        var i = 1
        while (done < length) {
            t = HmacSha256.mac(prk, t + info + byteArrayOf(i.toByte()))
            val n = minOf(t.size, length - done)
            t.copyInto(out, done, 0, n)
            done += n
            i++
        }
        return out
    }
}

/** Equal content, in time that does not depend on where the arrays differ (for MACs). */
internal fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
    if (a.size != b.size) return false
    var diff = 0
    for (i in a.indices) diff = diff or (a[i].toInt() xor b[i].toInt())
    return diff == 0
}
