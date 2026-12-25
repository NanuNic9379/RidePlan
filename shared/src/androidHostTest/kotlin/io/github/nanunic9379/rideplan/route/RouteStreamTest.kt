package io.github.nanunic9379.rideplan.route

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.util.zip.GZIPOutputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** #129: error paths of the road data downloads: size caps, checksum, cancel, partial files. */
class RouteStreamTest {
    private val dir: File = Files.createTempDirectory("route-stream").toFile()

    @AfterTest
    fun cleanup() {
        dir.deleteRecursively()
    }

    private fun gzip(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(data) }
        return out.toByteArray()
    }

    @Test
    fun `readCapped returns a file at the cap`() {
        val data = ByteArray(5000) { 3 }
        assertContentEquals(data, RouteStream.readCapped(ByteArrayInputStream(data), 5000))
    }

    @Test
    fun `readCapped refuses a file one byte over the cap`() {
        val e = assertFailsWith<IOException> { RouteStream.readCapped(ByteArrayInputStream(ByteArray(5001)), 5000) }
        assertEquals("file too big", e.message)
    }

    @Test
    fun `readCapped stops reading an endless stream early`() {
        var served = 0L
        val endless = object : InputStream() {
            override fun read(): Int = 1.also { served++ }
            override fun read(b: ByteArray, off: Int, len: Int): Int { served += len; return len }
        }
        assertFailsWith<IOException> { RouteStream.readCapped(endless, 10_000) }
        assertTrue(served < 100_000)
    }

    @Test
    fun `sha256Hex is lowercase hex of the digest`() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", RouteStream.sha256Hex(ByteArray(0)))
    }

    @Test
    fun `a good download is unpacked and kept`() {
        val tar = ByteArray(300_000) { (it % 97).toByte() }
        val packed = gzip(tar)
        val part = File(dir, "it.tar.part")
        RouteStream.unpackVerified(ByteArrayInputStream(packed), part, RouteStream.sha256Hex(packed), { true }) {}
        assertContentEquals(tar, part.readBytes())
    }

    @Test
    fun `a checksum mismatch is CHECKSUM and leaves no partial file`() {
        val packed = gzip(ByteArray(1000))
        val part = File(dir, "it.tar.part")
        val e = assertFailsWith<RouteException> {
            RouteStream.unpackVerified(ByteArrayInputStream(packed), part, "0".repeat(64), { true }) {}
        }
        assertEquals(RouteError.CHECKSUM, e.error)
        assertFalse(part.exists())
    }

    @Test
    fun `the checksum covers the compressed bytes, not the unpacked ones`() {
        val tar = ByteArray(1000)
        val packed = gzip(tar)
        val part = File(dir, "it.tar.part")
        val e = assertFailsWith<RouteException> {
            RouteStream.unpackVerified(ByteArrayInputStream(packed), part, RouteStream.sha256Hex(tar), { true }) {}
        }
        assertEquals(RouteError.CHECKSUM, e.error)
    }

    @Test
    fun `cancelling stops the download and removes the partial file`() {
        val packed = gzip(ByteArray(2_000_000) { (it % 13).toByte() })
        val part = File(dir, "it.tar.part")
        var calls = 0
        assertFailsWith<CancellationException> {
            RouteStream.unpackVerified(ByteArrayInputStream(packed), part, RouteStream.sha256Hex(packed), { ++calls < 3 }) {}
        }
        assertFalse(part.exists())
    }

    @Test
    fun `a truncated or corrupt download fails and removes the partial file`() {
        val packed = gzip(ByteArray(500_000) { (it % 7).toByte() })
        val part = File(dir, "it.tar.part")
        assertFailsWith<IOException> {
            RouteStream.unpackVerified(ByteArrayInputStream(packed.copyOf(packed.size / 2)), part, RouteStream.sha256Hex(packed), { true }) {}
        }
        assertFalse(part.exists())
        assertFailsWith<IOException> {
            RouteStream.unpackVerified(ByteArrayInputStream("not gzip".encodeToByteArray()), part, "x", { true }) {}
        }
        assertFalse(part.exists())
    }

    @Test
    fun `progress is reported at most once per megabyte`() {
        val packed = gzip(java.util.Random(1).let { r -> ByteArray(3_000_000).also { r.nextBytes(it) } })
        val seen = mutableListOf<Long>()
        RouteStream.unpackVerified(ByteArrayInputStream(packed), File(dir, "p.part"), RouteStream.sha256Hex(packed), { true }) { seen += it }
        assertTrue(seen.zipWithNext().all { (a, b) -> b - a >= 1_000_000 })
        assertTrue(seen.isNotEmpty() && seen.last() <= packed.size)
    }

    @Test
    fun copyCappedCopiesWithinTheCaps() {
        val out = ByteArrayOutputStream()
        assertEquals(100L, RouteStream.copyCapped(ByteArrayInputStream(ByteArray(100) { 1 }), out, maxEntry = 100, maxTotal = 150))
        assertEquals(100, out.size())
    }

    @Test
    fun copyCappedRefusesAnEntryOverItsCap() {
        val e = assertFailsWith<RouteException> {
            RouteStream.copyCapped(ByteArrayInputStream(ByteArray(101)), ByteArrayOutputStream(), maxEntry = 100)
        }
        assertEquals(RouteError.CHECKSUM, e.error)
    }

    @Test
    fun copyCappedRefusesAPackOverItsTotalCap() {
        val e = assertFailsWith<RouteException> {
            RouteStream.copyCapped(ByteArrayInputStream(ByteArray(60)), ByteArrayOutputStream(), maxEntry = 100, maxTotal = 100, alreadyWritten = 50)
        }
        assertEquals(RouteError.CHECKSUM, e.error)
    }
}
