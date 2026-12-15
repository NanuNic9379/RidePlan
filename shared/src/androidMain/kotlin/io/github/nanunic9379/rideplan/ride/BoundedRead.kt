package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.log.RecordingCodec
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Size-capped reads of downloaded or imported bytes: a file past its cap is refused while it is read. */
object BoundedRead {
    /** All of [input], or an [IOException] as soon as it holds more than [maxBytes]. */
    fun capped(input: InputStream, maxBytes: Int, tooBig: String): ByteArray {
        val buf = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            buf.write(chunk, 0, n)
            if (buf.size() > maxBytes) throw IOException(tooBig)
        }
        return buf.toByteArray()
    }

    /**
     * The bytes of a file the rider chose to import. Our binary telemetry format is recognised from
     * its first bytes, before the size limit ([ImportError.RAW_RECORDING]); past [maxBytes] it is
     * [ImportError.FILE_TOO_BIG].
     */
    fun importFile(input: InputStream, maxBytes: Int = RideArchive.MAX_BYTES): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        val header = ByteArray(5)
        var headerSize = 0
        while (headerSize < header.size) {
            val n = input.read(header, headerSize, header.size - headerSize)
            if (n < 0) break
            headerSize += n
            if (RecordingCodec.isRecording(header.copyOf(headerSize))) {
                throw ImportException(ImportError.RAW_RECORDING)
            }
        }
        out.write(header, 0, headerSize)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > maxBytes) throw ImportException(ImportError.FILE_TOO_BIG)
        }
        return out.toByteArray()
    }
}
