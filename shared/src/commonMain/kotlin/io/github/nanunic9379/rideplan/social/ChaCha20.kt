package io.github.nanunic9379.rideplan.social

/**
 * ChaCha20 stream cipher, the IETF variant of RFC 8439 (256-bit key, 96-bit nonce, 32-bit block
 * counter). Plain Kotlin because common code has no cipher API; NIP-44 v2 uses it with counter 0.
 * Not constant-time critical: ChaCha20 uses only additions, rotations and XOR on ints.
 */
object ChaCha20 {
    const val KEY_SIZE = 32
    const val NONCE_SIZE = 12
    private const val BLOCK_SIZE = 64

    /** The 64-byte keystream block for [counter] (RFC 8439 section 2.3). */
    fun block(key: ByteArray, nonce: ByteArray, counter: Int): ByteArray {
        val out = ByteArray(BLOCK_SIZE)
        writeBlock(initialState(key, nonce), counter, out)
        return out
    }

    /** [data] XOR the keystream starting at block [counter]: encrypts and decrypts (RFC 8439 section 2.4). */
    fun xor(key: ByteArray, nonce: ByteArray, data: ByteArray, counter: Int = 0): ByteArray {
        val state = initialState(key, nonce)
        val out = ByteArray(data.size)
        val stream = ByteArray(BLOCK_SIZE)
        var block = counter
        var offset = 0
        while (offset < data.size) {
            writeBlock(state, block++, stream)
            val n = minOf(BLOCK_SIZE, data.size - offset)
            for (i in 0 until n) out[offset + i] = (data[offset + i].toInt() xor stream[i].toInt()).toByte()
            offset += n
        }
        return out
    }

    private fun initialState(key: ByteArray, nonce: ByteArray): IntArray {
        require(key.size == KEY_SIZE) { "ChaCha20 key must be 32 bytes" }
        require(nonce.size == NONCE_SIZE) { "ChaCha20 nonce must be 12 bytes" }
        val s = IntArray(16)
        s[0] = 0x61707865; s[1] = 0x3320646e; s[2] = 0x79622d32; s[3] = 0x6b206574
        for (i in 0 until 8) s[4 + i] = key.intLe(4 * i)
        for (i in 0 until 3) s[13 + i] = nonce.intLe(4 * i)
        return s
    }

    private fun writeBlock(initial: IntArray, counter: Int, out: ByteArray) {
        initial[12] = counter
        val x = initial.copyOf()
        repeat(10) {
            quarterRound(x, 0, 4, 8, 12); quarterRound(x, 1, 5, 9, 13)
            quarterRound(x, 2, 6, 10, 14); quarterRound(x, 3, 7, 11, 15)
            quarterRound(x, 0, 5, 10, 15); quarterRound(x, 1, 6, 11, 12)
            quarterRound(x, 2, 7, 8, 13); quarterRound(x, 3, 4, 9, 14)
        }
        for (i in 0 until 16) {
            val v = x[i] + initial[i]
            out[4 * i] = v.toByte()
            out[4 * i + 1] = (v ushr 8).toByte()
            out[4 * i + 2] = (v ushr 16).toByte()
            out[4 * i + 3] = (v ushr 24).toByte()
        }
    }

    private fun quarterRound(x: IntArray, a: Int, b: Int, c: Int, d: Int) {
        x[a] += x[b]; x[d] = (x[d] xor x[a]).rotateLeft(16)
        x[c] += x[d]; x[b] = (x[b] xor x[c]).rotateLeft(12)
        x[a] += x[b]; x[d] = (x[d] xor x[a]).rotateLeft(8)
        x[c] += x[d]; x[b] = (x[b] xor x[c]).rotateLeft(7)
    }

    private fun ByteArray.intLe(o: Int): Int =
        (this[o].toInt() and 0xff) or ((this[o + 1].toInt() and 0xff) shl 8) or
            ((this[o + 2].toInt() and 0xff) shl 16) or ((this[o + 3].toInt() and 0xff) shl 24)
}
