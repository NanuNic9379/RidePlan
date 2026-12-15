package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.log.RecordingCodec
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** #129: size caps and raw-recording detection when reading downloaded or imported bytes. */
class BoundedReadTest {
    @Test
    fun `capped returns a file at the limit`() {
        val data = ByteArray(1000) { 7 }
        assertContentEquals(data, BoundedRead.capped(ByteArrayInputStream(data), 1000, "big"))
    }

    @Test
    fun `capped refuses a file one byte over the limit`() {
        val e = assertFailsWith<IOException> { BoundedRead.capped(ByteArrayInputStream(ByteArray(1001)), 1000, "prices file too big") }
        assertEquals("prices file too big", e.message)
    }

    @Test
    fun `capped stops reading a huge stream early`() {
        var served = 0L
        val endless = object : InputStream() {
            override fun read(): Int = 1.also { served++ }
            override fun read(b: ByteArray, off: Int, len: Int): Int { served += len; return len }
        }
        assertFailsWith<IOException> { BoundedRead.capped(endless, 10_000, "big") }
        assertTrue(served < 100_000)
    }

    @Test
    fun `import returns the bytes of a normal file`() {
        val data = "<gpx></gpx>".encodeToByteArray()
        assertContentEquals(data, BoundedRead.importFile(ByteArrayInputStream(data), 1000))
    }

    @Test
    fun `import keeps a file shorter than the header`() {
        val data = "ab".encodeToByteArray()
        assertContentEquals(data, BoundedRead.importFile(ByteArrayInputStream(data), 1000))
        assertContentEquals(ByteArray(0), BoundedRead.importFile(ByteArrayInputStream(ByteArray(0)), 1000))
    }

    @Test
    fun `import refuses a raw telemetry recording even above the size limit`() {
        val data = RecordingCodec.header() + ByteArray(5000)
        val e = assertFailsWith<ImportException> { BoundedRead.importFile(ByteArrayInputStream(data), 100) }
        assertEquals(ImportError.RAW_RECORDING, e.error)
    }

    @Test
    fun `import refuses a file over the limit`() {
        val e = assertFailsWith<ImportException> { BoundedRead.importFile(ByteArrayInputStream(ByteArray(2000) { 'x'.code.toByte() }), 1000) }
        assertEquals(ImportError.FILE_TOO_BIG, e.error)
    }

    @Test
    fun `import finds the recording header across short reads`() {
        val data = RecordingCodec.header() + ByteArray(10)
        val slow = object : InputStream() {
            private val inner = ByteArrayInputStream(data)
            override fun read(): Int = inner.read()
            override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, minOf(len, 1))
        }
        val e = assertFailsWith<ImportException> { BoundedRead.importFile(slow, 1000) }
        assertEquals(ImportError.RAW_RECORDING, e.error)
    }
}
