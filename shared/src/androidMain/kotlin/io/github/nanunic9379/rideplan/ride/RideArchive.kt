package io.github.nanunic9379.rideplan.ride

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * The text of an imported file (#27): a GPX or KML as it is, or the ride inside a KMZ (a zip with
 * a KML inside, Google My Maps export).
 *
 * A zip can expand to far more than it weighs (#69, "zip bomb"): every byte unpacked counts
 * against [maxBytes], while it is read, and at most [maxEntries] entries are looked at. Past
 * either limit the import stops with [ImportError.FILE_TOO_BIG] before the phone runs out of memory.
 */
object RideArchive {
    /** Same limit as a plain file. */
    const val MAX_BYTES = 30 * 1024 * 1024
    /** A My Maps KMZ has the KML and a few icons. */
    const val MAX_ENTRIES = 256

    fun text(bytes: ByteArray, maxBytes: Int = MAX_BYTES, maxEntries: Int = MAX_ENTRIES): String {
        val isZip = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!isZip) return decode(bytes)
        var budget = maxBytes.toLong()
        var entries = 0
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (++entries > maxEntries) throw ImportException(ImportError.FILE_TOO_BIG, "zip entries")
                    val ride = entry.name.endsWith(".kml", ignoreCase = true) || entry.name.endsWith(".gpx", ignoreCase = true)
                    // Other entries are read through too (moving to the next one would unpack them
                    // anyway): they count against the same limit.
                    val out = if (ride) ByteArrayOutputStream() else null
                    budget -= drain(zip, out, budget)
                    if (out != null) return decode(out.toByteArray())
                }
            }
        } catch (e: java.io.IOException) {
            throw ImportException(ImportError.FILE_UNREADABLE, e.javaClass.simpleName)
        }
        throw ImportException(ImportError.ZIP_WITHOUT_RIDE)
    }

    private val declared = Regex("""^\s*<\?xml[^>]*?\bencoding\s*=\s*["']([A-Za-z0-9._:-]+)["']""")

    /**
     * XML says how its letters are written: older programs use ISO-8859-1 or UTF-16. What reads as UTF-8 is UTF-8,
     * whatever the first line says, as some programs leave a wrong one there.
     */
    internal fun decode(bytes: ByteArray): String {
        fun at(i: Int) = bytes.getOrNull(i)?.toInt()?.and(0xFF) ?: -1
        when {
            at(0) == 0xFF && at(1) == 0xFE || at(0) == '<'.code && at(1) == 0 -> return String(bytes, Charsets.UTF_16LE).removePrefix("\uFEFF")
            at(0) == 0xFE && at(1) == 0xFF || at(0) == 0 && at(1) == '<'.code -> return String(bytes, Charsets.UTF_16BE).removePrefix("\uFEFF")
        }
        val head = String(bytes, 0, minOf(bytes.size, 256), Charsets.ISO_8859_1)
        val charset = declared.find(head)?.groupValues?.get(1)?.let { runCatching { charset(it) }.getOrNull() }
        // The first line was just read a byte at a time: it cannot be UTF-16 or UTF-32, whatever it says.
        if (charset == null || charset == Charsets.UTF_8 || charset.name().startsWith("UTF-")) return bytes.decodeToString()
        return try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (_: java.nio.charset.CharacterCodingException) {
            String(bytes, charset)
        }
    }

    /** Reads the current entry into [out] (or discards it); more than [budget] bytes is too big. */
    private fun drain(input: InputStream, out: ByteArrayOutputStream?, budget: Long): Long {
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) return total
            total += n
            if (total > budget) throw ImportException(ImportError.FILE_TOO_BIG)
            out?.write(buf, 0, n)
        }
    }
}
