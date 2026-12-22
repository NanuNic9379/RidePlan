package io.github.nanunic9379.rideplan.update

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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

    private val dir: File = Files.createTempDirectory("apk-stream").toFile()

    @AfterTest
    fun cleanup() {
        dir.deleteRecursively()
    }

    @Test
    fun `a verified download replaces the old file and leaves no partial one`() {
        val apk = File(dir, "rideplan.apk").apply { writeText("old") }
        val data = ByteArray(100_000) { (it % 11).toByte() }
        val stored = ApkStream.store(ByteArrayInputStream(data), apk, sha(data), data.size.toLong()) {}
        assertEquals(apk, stored)
        assertContentEquals(data, apk.readBytes())
        assertFalse(File(dir, "rideplan.apk.part").exists())
    }

    @Test
    fun `a checksum mismatch removes the partial file and keeps nothing`() {
        val apk = File(dir, "rideplan.apk")
        val e = assertFailsWith<UpdateException> {
            ApkStream.store(ByteArrayInputStream(ByteArray(1000)), apk, "0".repeat(64), 1000L) {}
        }
        assertEquals(UpdateError.CHECKSUM, e.reason)
        assertFalse(apk.exists())
        assertFalse(File(dir, "rideplan.apk.part").exists())
    }

    @Test
    fun `a download that breaks halfway removes the partial file`() {
        val apk = File(dir, "rideplan.apk")
        val broken = object : InputStream() {
            var sent = 0
            override fun read(): Int = throw IOException("reset")
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (sent > 0) throw IOException("connection reset")
                sent = 100
                return 100
            }
        }
        assertFailsWith<IOException> { ApkStream.store(broken, apk, "x", 1000L) {} }
        assertFalse(apk.exists())
        assertFalse(File(dir, "rideplan.apk.part").exists())
    }

    @Test
    fun `a bad download does not touch the APK already there`() {
        val apk = File(dir, "rideplan.apk").apply { writeText("good") }
        assertFailsWith<UpdateException> { ApkStream.store(ByteArrayInputStream(ByteArray(10)), apk, "0".repeat(64), 10L) {} }
        assertEquals("good", apk.readText())
    }

    @Test
    fun `clearOthers keeps only the wanted file`() {
        val keep = File(dir, "new.apk").apply { writeText("n") }
        File(dir, "old.apk").writeText("o")
        File(dir, "new.apk.part").writeText("p")
        ApkStream.clearOthers(dir, keep)
        assertEquals(listOf("new.apk"), dir.list()!!.toList())
        assertTrue(keep.exists())
    }
}
