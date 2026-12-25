package io.github.nanunic9379.rideplan.route

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlin.coroutines.cancellation.CancellationException

/** The byte-level part of the road data downloads, apart from the HTTP connection (#129). */
object RouteStream {
    /** All of [input], or an [IOException] as soon as it holds more than [max] bytes. */
    fun readCapped(input: InputStream, max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1 shl 14)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > max) throw IOException("file too big")
        }
        return out.toByteArray()
    }

    /** Largest tile accepted inside a pack, and the most a whole pack may unpack to. */
    const val MAX_ENTRY_BYTES = 256L * 1024 * 1024
    const val MAX_PACK_BYTES = 8L * 1024 * 1024 * 1024

    /**
     * Copies [input] to [out] and returns the bytes copied, or throws a checksum [RouteException] as
     * soon as it passes [maxEntry] (this entry) or [maxTotal] (this entry and [alreadyWritten] before it):
     * a pack that unpacks to far more than it should is bad before its SHA-256 is even known.
     */
    fun copyCapped(input: InputStream, out: java.io.OutputStream, maxEntry: Long = MAX_ENTRY_BYTES, maxTotal: Long = MAX_PACK_BYTES, alreadyWritten: Long = 0): Long {
        val buf = ByteArray(1 shl 16)
        var n = 0L
        while (true) {
            val r = input.read(buf)
            if (r < 0) break
            n += r
            if (n > maxEntry || alreadyWritten + n > maxTotal) throw RouteException(RouteError.CHECKSUM, "entry too big")
            out.write(buf, 0, r)
        }
        return n
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /**
     * Decompresses the gzip [raw] into [part] while reading it, and checks the SHA-256 of the
     * compressed bytes against [expectedSha]. [isActive] false: [CancellationException].
     * On any failure [part] is removed; on success it is the finished file.
     */
    fun unpackVerified(raw: InputStream, part: File, expectedSha: String, isActive: () -> Boolean, progress: (Long) -> Unit) {
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val hashed = DigestInputStream(CountingStream(raw, progress), digest)
            // Do not close the gzip stream: it would close the source before the hash is complete.
            val gz = GZIPInputStream(hashed, 1 shl 16)
            val buf = ByteArray(1 shl 16)
            part.outputStream().buffered(1 shl 16).use { out ->
                while (true) {
                    if (!isActive()) throw CancellationException()
                    val n = gz.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                }
            }
            while (hashed.read(buf) >= 0) Unit
            val sha = digest.digest().joinToString("") { "%02x".format(it) }
            if (sha != expectedSha) throw RouteException(RouteError.CHECKSUM)
        } catch (e: Throwable) {
            part.delete()
            throw e
        }
    }

    /** Reports the bytes read so far, at most once per megabyte. */
    class CountingStream(private val inner: InputStream, private val progress: (Long) -> Unit) : InputStream() {
        private var count = 0L
        private var reported = 0L
        override fun read(): Int = inner.read().also { if (it >= 0) add(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, len).also { if (it > 0) add(it.toLong()) }
        override fun close() = inner.close()
        private fun add(n: Long) {
            count += n
            if (count - reported >= 1_000_000) {
                reported = count
                progress(count)
            }
        }
    }
}
