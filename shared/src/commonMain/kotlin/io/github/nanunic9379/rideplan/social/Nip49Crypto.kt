package io.github.nanunic9379.rideplan.social

/** Unicode NFKC of a password, as NIP-49 asks before the key derivation (#96). */
internal expect fun normalizeNfkc(text: String): String

/** Poly1305 one-time authenticator (RFC 8439 section 2.5), 26-bit limbs in Longs. */
internal object Poly1305 {
    const val TAG_SIZE = 16
    private const val MASK = 0x3ffffffL

    fun mac(key: ByteArray, msg: ByteArray): ByteArray {
        require(key.size == 32) { "Poly1305 key must be 32 bytes" }
        val r0 = le32(key, 0) and 0x3ffffff
        val r1 = (le32(key, 3) ushr 2) and 0x3ffff03
        val r2 = (le32(key, 6) ushr 4) and 0x3ffc0ff
        val r3 = (le32(key, 9) ushr 6) and 0x3f03fff
        val r4 = (le32(key, 12) ushr 8) and 0x00fffff
        val s1 = r1 * 5
        val s2 = r2 * 5
        val s3 = r3 * 5
        val s4 = r4 * 5
        var h0 = 0L
        var h1 = 0L
        var h2 = 0L
        var h3 = 0L
        var h4 = 0L
        var offset = 0
        val block = ByteArray(16)
        while (offset < msg.size) {
            val n = minOf(16, msg.size - offset)
            val hibit: Long
            if (n == 16) {
                msg.copyInto(block, 0, offset, offset + 16)
                hibit = 1L shl 24
            } else {
                block.fill(0)
                msg.copyInto(block, 0, offset, offset + n)
                block[n] = 1
                hibit = 0L
            }
            h0 += le32(block, 0) and MASK
            h1 += (le32(block, 3) ushr 2) and MASK
            h2 += (le32(block, 6) ushr 4) and MASK
            h3 += (le32(block, 9) ushr 6) and MASK
            h4 += (le32(block, 12) ushr 8) or hibit
            val d0 = h0 * r0 + h1 * s4 + h2 * s3 + h3 * s2 + h4 * s1
            var d1 = h0 * r1 + h1 * r0 + h2 * s4 + h3 * s3 + h4 * s2
            var d2 = h0 * r2 + h1 * r1 + h2 * r0 + h3 * s4 + h4 * s3
            var d3 = h0 * r3 + h1 * r2 + h2 * r1 + h3 * r0 + h4 * s4
            var d4 = h0 * r4 + h1 * r3 + h2 * r2 + h3 * r1 + h4 * r0
            var c = d0 ushr 26
            h0 = d0 and MASK
            d1 += c; c = d1 ushr 26; h1 = d1 and MASK
            d2 += c; c = d2 ushr 26; h2 = d2 and MASK
            d3 += c; c = d3 ushr 26; h3 = d3 and MASK
            d4 += c; c = d4 ushr 26; h4 = d4 and MASK
            h0 += c * 5; c = h0 ushr 26; h0 = h0 and MASK
            h1 += c
            offset += n
        }
        // Full carry.
        var c = h1 ushr 26
        h1 = h1 and MASK
        h2 += c; c = h2 ushr 26; h2 = h2 and MASK
        h3 += c; c = h3 ushr 26; h3 = h3 and MASK
        h4 += c; c = h4 ushr 26; h4 = h4 and MASK
        h0 += c * 5; c = h0 ushr 26; h0 = h0 and MASK
        h1 += c
        // h - p, kept only when h >= p.
        var g0 = h0 + 5
        c = g0 ushr 26; g0 = g0 and MASK
        var g1 = h1 + c
        c = g1 ushr 26; g1 = g1 and MASK
        var g2 = h2 + c
        c = g2 ushr 26; g2 = g2 and MASK
        var g3 = h3 + c
        c = g3 ushr 26; g3 = g3 and MASK
        val g4 = h4 + c - (1L shl 26)
        val useG = (g4 ushr 63) - 1 // all ones when g4 >= 0, that is h >= p
        val useH = useG.inv()
        h0 = (h0 and useH) or (g0 and useG)
        h1 = (h1 and useH) or (g1 and useG)
        h2 = (h2 and useH) or (g2 and useG)
        h3 = (h3 and useH) or (g3 and useG)
        h4 = (h4 and useH) or ((g4 and MASK) and useG)
        // h mod 2^128, then add the second half of the key.
        val w0 = (h0 or (h1 shl 26)) and 0xffffffffL
        val w1 = ((h1 ushr 6) or (h2 shl 20)) and 0xffffffffL
        val w2 = ((h2 ushr 12) or (h3 shl 14)) and 0xffffffffL
        val w3 = ((h3 ushr 18) or (h4 shl 8)) and 0xffffffffL
        val out = ByteArray(16)
        var f = w0 + le32(key, 16)
        putLe32(out, 0, f)
        f = w1 + le32(key, 20) + (f ushr 32)
        putLe32(out, 4, f)
        f = w2 + le32(key, 24) + (f ushr 32)
        putLe32(out, 8, f)
        f = w3 + le32(key, 28) + (f ushr 32)
        putLe32(out, 12, f)
        return out
    }

    private fun le32(b: ByteArray, o: Int): Long =
        (b[o].toLong() and 0xff) or ((b[o + 1].toLong() and 0xff) shl 8) or
            ((b[o + 2].toLong() and 0xff) shl 16) or ((b[o + 3].toLong() and 0xff) shl 24)

    private fun putLe32(out: ByteArray, o: Int, v: Long) {
        out[o] = v.toByte()
        out[o + 1] = (v ushr 8).toByte()
        out[o + 2] = (v ushr 16).toByte()
        out[o + 3] = (v ushr 24).toByte()
    }
}

/** XChaCha20-Poly1305 (draft-irtf-cfrg-xchacha): a 24-byte nonce, built on [ChaCha20] and [Poly1305]. */
internal object XChaCha20Poly1305 {
    const val NONCE_SIZE = 24
    const val TAG_SIZE = 16

    /** HChaCha20: a subkey from a key and the first 16 bytes of the nonce. */
    fun hChaCha20(key: ByteArray, nonce16: ByteArray): ByteArray {
        require(key.size == 32 && nonce16.size == 16)
        val x = IntArray(16)
        x[0] = 0x61707865; x[1] = 0x3320646e; x[2] = 0x79622d32; x[3] = 0x6b206574
        for (i in 0 until 8) x[4 + i] = intLe(key, 4 * i)
        for (i in 0 until 4) x[12 + i] = intLe(nonce16, 4 * i)
        repeat(10) {
            qr(x, 0, 4, 8, 12); qr(x, 1, 5, 9, 13); qr(x, 2, 6, 10, 14); qr(x, 3, 7, 11, 15)
            qr(x, 0, 5, 10, 15); qr(x, 1, 6, 11, 12); qr(x, 2, 7, 8, 13); qr(x, 3, 4, 9, 14)
        }
        val out = ByteArray(32)
        val idx = intArrayOf(0, 1, 2, 3, 12, 13, 14, 15)
        for (i in 0 until 8) {
            val v = x[idx[i]]
            out[4 * i] = v.toByte()
            out[4 * i + 1] = (v ushr 8).toByte()
            out[4 * i + 2] = (v ushr 16).toByte()
            out[4 * i + 3] = (v ushr 24).toByte()
        }
        return out
    }

    /** Ciphertext followed by the 16-byte tag. */
    fun seal(key: ByteArray, nonce: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray {
        require(key.size == 32 && nonce.size == NONCE_SIZE)
        val sub = hChaCha20(key, nonce.copyOfRange(0, 16))
        val n12 = ByteArray(12).also { nonce.copyInto(it, 4, 16, 24) }
        val otk = ChaCha20.block(sub, n12, 0).copyOf(32)
        val cipher = ChaCha20.xor(sub, n12, plain, counter = 1)
        val tag = Poly1305.mac(otk, macData(aad, cipher))
        return cipher + tag
    }

    /** The plain bytes, or null when the tag does not match (wrong key or changed data). */
    fun open(key: ByteArray, nonce: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray? {
        require(key.size == 32 && nonce.size == NONCE_SIZE)
        if (sealed.size < TAG_SIZE) return null
        val sub = hChaCha20(key, nonce.copyOfRange(0, 16))
        val n12 = ByteArray(12).also { nonce.copyInto(it, 4, 16, 24) }
        val otk = ChaCha20.block(sub, n12, 0).copyOf(32)
        val cipher = sealed.copyOfRange(0, sealed.size - TAG_SIZE)
        val tag = sealed.copyOfRange(sealed.size - TAG_SIZE, sealed.size)
        if (!constantTimeEquals(tag, Poly1305.mac(otk, macData(aad, cipher)))) return null
        return ChaCha20.xor(sub, n12, cipher, counter = 1)
    }

    private fun macData(aad: ByteArray, cipher: ByteArray): ByteArray {
        val padA = (16 - aad.size % 16) % 16
        val padC = (16 - cipher.size % 16) % 16
        val lens = aad.size + padA + cipher.size + padC
        val out = ByteArray(lens + 16)
        aad.copyInto(out, 0)
        cipher.copyInto(out, aad.size + padA)
        for (i in 0 until 4) {
            out[lens + i] = (aad.size ushr (8 * i)).toByte()
            out[lens + 8 + i] = (cipher.size ushr (8 * i)).toByte()
        }
        return out
    }

    private fun qr(x: IntArray, a: Int, b: Int, c: Int, d: Int) {
        x[a] += x[b]; x[d] = (x[d] xor x[a]).rotateLeft(16)
        x[c] += x[d]; x[b] = (x[b] xor x[c]).rotateLeft(12)
        x[a] += x[b]; x[d] = (x[d] xor x[a]).rotateLeft(8)
        x[c] += x[d]; x[b] = (x[b] xor x[c]).rotateLeft(7)
    }

    private fun intLe(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xff) or ((b[o + 1].toInt() and 0xff) shl 8) or
            ((b[o + 2].toInt() and 0xff) shl 16) or ((b[o + 3].toInt() and 0xff) shl 24)
}

/**
 * scrypt (RFC 7914) in plain Kotlin, on top of [HmacSha256]. Memory is 128 * r * N bytes (64 MiB
 * for NIP-49's default), so call it off the main thread.
 */
internal object Scrypt {
    fun derive(password: ByteArray, salt: ByteArray, logN: Int, r: Int, p: Int, dkLen: Int): ByteArray {
        require(logN in 1..30 && r >= 1 && p >= 1 && dkLen >= 1)
        val n = 1 shl logN
        val words = 32 * r
        val b = pbkdf2One(password, salt, p * 128 * r)
        val x = IntArray(words)
        val v = IntArray(words * n)
        val y = IntArray(words)
        val s = IntArray(16)
        for (i in 0 until p) {
            for (w in 0 until words) x[w] = intLe(b, i * 128 * r + 4 * w)
            for (k in 0 until n) {
                x.copyInto(v, k * words)
                blockMix(x, y, s, r)
            }
            for (k in 0 until n) {
                val base = (x[words - 16] and (n - 1)) * words
                for (w in 0 until words) x[w] = x[w] xor v[base + w]
                blockMix(x, y, s, r)
            }
            for (w in 0 until words) {
                val o = i * 128 * r + 4 * w
                b[o] = x[w].toByte()
                b[o + 1] = (x[w] ushr 8).toByte()
                b[o + 2] = (x[w] ushr 16).toByte()
                b[o + 3] = (x[w] ushr 24).toByte()
            }
        }
        return pbkdf2One(password, b, dkLen)
    }

    /** PBKDF2-HMAC-SHA256 with one iteration, the only form scrypt needs. */
    private fun pbkdf2One(password: ByteArray, salt: ByteArray, length: Int): ByteArray {
        val out = ByteArray(length)
        var block = 1
        var done = 0
        while (done < length) {
            val counter = byteArrayOf((block ushr 24).toByte(), (block ushr 16).toByte(), (block ushr 8).toByte(), block.toByte())
            val t = HmacSha256.mac(password, salt + counter)
            val n = minOf(32, length - done)
            t.copyInto(out, done, 0, n)
            done += n
            block++
        }
        return out
    }

    private fun blockMix(b: IntArray, y: IntArray, s: IntArray, r: Int) {
        b.copyInto(s, 0, (2 * r - 1) * 16, 2 * r * 16)
        for (i in 0 until 2 * r) {
            for (k in 0 until 16) s[k] = s[k] xor b[i * 16 + k]
            salsa8(s)
            s.copyInto(y, i * 16)
        }
        for (i in 0 until r) {
            y.copyInto(b, i * 16, (2 * i) * 16, (2 * i) * 16 + 16)
            y.copyInto(b, (r + i) * 16, (2 * i + 1) * 16, (2 * i + 1) * 16 + 16)
        }
    }

    /** Salsa20/8 core, in place: b = b + rounds(b). */
    private fun salsa8(b: IntArray) {
        val x = b.copyOf()
        repeat(4) {
            x[4] = x[4] xor (x[0] + x[12]).rotateLeft(7); x[8] = x[8] xor (x[4] + x[0]).rotateLeft(9)
            x[12] = x[12] xor (x[8] + x[4]).rotateLeft(13); x[0] = x[0] xor (x[12] + x[8]).rotateLeft(18)
            x[9] = x[9] xor (x[5] + x[1]).rotateLeft(7); x[13] = x[13] xor (x[9] + x[5]).rotateLeft(9)
            x[1] = x[1] xor (x[13] + x[9]).rotateLeft(13); x[5] = x[5] xor (x[1] + x[13]).rotateLeft(18)
            x[14] = x[14] xor (x[10] + x[6]).rotateLeft(7); x[2] = x[2] xor (x[14] + x[10]).rotateLeft(9)
            x[6] = x[6] xor (x[2] + x[14]).rotateLeft(13); x[10] = x[10] xor (x[6] + x[2]).rotateLeft(18)
            x[3] = x[3] xor (x[15] + x[11]).rotateLeft(7); x[7] = x[7] xor (x[3] + x[15]).rotateLeft(9)
            x[11] = x[11] xor (x[7] + x[3]).rotateLeft(13); x[15] = x[15] xor (x[11] + x[7]).rotateLeft(18)
            x[1] = x[1] xor (x[0] + x[3]).rotateLeft(7); x[2] = x[2] xor (x[1] + x[0]).rotateLeft(9)
            x[3] = x[3] xor (x[2] + x[1]).rotateLeft(13); x[0] = x[0] xor (x[3] + x[2]).rotateLeft(18)
            x[6] = x[6] xor (x[5] + x[4]).rotateLeft(7); x[7] = x[7] xor (x[6] + x[5]).rotateLeft(9)
            x[4] = x[4] xor (x[7] + x[6]).rotateLeft(13); x[5] = x[5] xor (x[4] + x[7]).rotateLeft(18)
            x[11] = x[11] xor (x[10] + x[9]).rotateLeft(7); x[8] = x[8] xor (x[11] + x[10]).rotateLeft(9)
            x[9] = x[9] xor (x[8] + x[11]).rotateLeft(13); x[10] = x[10] xor (x[9] + x[8]).rotateLeft(18)
            x[12] = x[12] xor (x[15] + x[14]).rotateLeft(7); x[13] = x[13] xor (x[12] + x[15]).rotateLeft(9)
            x[14] = x[14] xor (x[13] + x[12]).rotateLeft(13); x[15] = x[15] xor (x[14] + x[13]).rotateLeft(18)
        }
        for (i in 0 until 16) b[i] += x[i]
    }

    private fun intLe(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xff) or ((b[o + 1].toInt() and 0xff) shl 8) or
            ((b[o + 2].toInt() and 0xff) shl 16) or ((b[o + 3].toInt() and 0xff) shl 24)
}
