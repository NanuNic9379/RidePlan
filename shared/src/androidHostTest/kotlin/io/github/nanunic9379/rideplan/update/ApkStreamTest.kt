package io.github.nanunic9379.rideplan.update

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** #129: the byte-level part of the update download. */
class ApkStreamTest {
    private fun sha(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun `copies every byte and returns its sha-256`() {
        val data = ByteArray(200_000) { (it % 251).toByte() }
        val out = ByteArrayOutputStream()
        val hex = ApkStream.copyHashed(ByteArrayInputStream(data), out, data.size.toLong()) {}
        assertContentEquals(data, out.toByteArray())
        assertEquals(sha(data), hex)
    }

    @Test
    fun `reports percent when the size is known and ends at 100`() {
        val data = ByteArray(150_000)
        val seen = mutableListOf<Int?>()
        ApkStream.copyHashed(ByteArrayInputStream(data), ByteArrayOutputStream(), data.size.toLong()) { seen += it }
        assertEquals(100, seen.last())
        assertEquals(seen.sortedBy { it }, seen)
    }

    @Test
    fun `reports null progress when the size is unknown`() {
        val seen = mutableListOf<Int?>()
        ApkStream.copyHashed(ByteArrayInputStream(ByteArray(10)), ByteArrayOutputStream(), -1L) { seen += it }
        assertEquals(listOf<Int?>(null), seen)
    }

    @Test
    fun `an empty download hashes to the empty digest`() {
        val hex = ApkStream.copyHashed(ByteArrayInputStream(ByteArray(0)), ByteArrayOutputStream(), 0L) {}
        assertEquals(sha(ByteArray(0)), hex)
    }

    @Test
    fun `a checksum mismatch is the CHECKSUM error`() {
        val e = assertFailsWith<UpdateException> { ApkStream.requireChecksum("aa", "bb") }
        assertEquals(UpdateError.CHECKSUM, e.reason)
        ApkStream.requireChecksum("aa", "aa")
    }
}
