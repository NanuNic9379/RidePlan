package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon

/**
 * Files of the ride recording (#296, #344), in a folder of the app's private storage that is never
 * part of a backup. The platform gives plain file operations; [RideRecording] decides what is kept.
 */
interface RecordingFiles {
    /** A new empty file [name] (replacing one with that name); null when it cannot be created. */
    fun create(name: String): RecordingOutput?

    fun read(name: String): ByteArray?

    /** Size in bytes; null when there is no such file. */
    fun size(name: String): Long?

    fun delete(name: String)

    /** Renames [from] to [to], replacing [to]; false when it failed. */
    fun replace(from: String, to: String): Boolean
}

/** Bytes appended to a recording file. */
interface RecordingOutput {
    fun write(bytes: ByteArray, length: Int)
    fun close()
}

/**
 * The full recording of one navigation (#296 A6, #344): every GPS fix and every motion sample
 * (20 Hz), written to a temporary file in app-private storage while riding.
 *
 * - The file exists only during navigation. When the ride is marked as done it is [seal]ed
 *   ([DONE]), read once for the analysis of curves and lean ([load]), then [settle]d: deleted,
 *   unless the rider turned on "Keep the raw data of the last ride": then it replaces the copy of
 *   the previous ride ([LAST]). Nothing else is ever kept.
 * - The samples are not kept in memory while riding: the analysis reads them back from here, so
 *   a ride has no 6 hour limit any more (about 2.5 MB per hour, up to [MAX_BYTES]).
 * - If the app is killed, the temporary file is left behind: [discardStale] removes it at the next
 *   start, and [begin] does it again before every navigation.
 * - Writing never breaks navigation: a failing disk just ends the recording.
 */
class RideRecording(
    private val files: RecordingFiles,
    private val maxBytes: Long = MAX_BYTES,
) : MotionSink {
    private var out: RecordingOutput? = null
    private val buffer = ByteArray(BUFFER_BYTES)
    private var used = 0
    private var written = 0L
    private var finished = false
    private var begun = false

    /** True once something was not written: the file reached [maxBytes] or the disk failed. */
    var truncated = false
        private set

    /** While this is true, fixes and samples go to the file. */
    val active: Boolean get() = out != null

    /** Deletes what an earlier navigation left and starts a new temporary file. */
    fun begin() {
        if (out != null || finished) return
        runCatching { files.delete(TEMP) }
        begun = true
        out = runCatching { files.create(TEMP) }.getOrNull() ?: return
        put(RecordingCodec.header())
    }

    fun addFix(fix: Fix) {
        if (out == null) return
        val b = scratch
        val n = RecordingCodec.encodeFix(fix, b)
        put(b, n)
    }

    override fun add(timeMs: Long, gx: Float, gy: Float, gz: Float, ax: Float, ay: Float, az: Float) {
        if (out == null) return
        val b = scratch
        val n = RecordingCodec.encodeMotion(timeMs, gx, gy, gz, ax, ay, az, b)
        put(b, n)
    }

    /**
     * The end-of-ride choice: [keep] = the rider wants the raw data of this ride kept (it replaces
     * the previous one); otherwise the file is deleted. True when it was kept.
     */
    fun finish(keep: Boolean): Boolean {
        if (!seal()) return false
        return settle(files, keep)
    }

    /**
     * Ends the recording and hands it over for the analysis: the file becomes [DONE], which
     * [discard] and a new navigation's [begin] leave alone until [settle] (or the next start of the
     * app) removes it. False when nothing was recorded.
     */
    fun seal(): Boolean {
        if (finished) return false
        finished = true
        if (!begun) return false
        out?.let { o ->
            flush()
            out = null
            runCatching { o.close() }
        }
        // After a failed write the file is incomplete but still valid: it is used as it is.
        if (written > RecordingCodec.HEADER_BYTES && runCatching { files.replace(TEMP, DONE) }.getOrDefault(false)) return true
        runCatching { files.delete(TEMP) }
        return false
    }

    /** Navigation ended without a choice (or left): nothing is kept. */
    fun discard() {
        finish(keep = false)
    }

    private val scratch = ByteArray(RecordingCodec.MAX_RECORD_BYTES)

    private fun put(bytes: ByteArray, length: Int = bytes.size) {
        if (written + used + length > maxBytes) { truncated = true; return }
        if (used + length > buffer.size) flush()
        if (out == null) return
        bytes.copyInto(buffer, used, 0, length)
        used += length
    }

    private fun flush() {
        val o = out ?: return
        if (used == 0) return
        val ok = runCatching { o.write(buffer, used) }.isSuccess
        if (ok) written += used
        else {
            // The disk is full or gone: stop here, keep what was written.
            truncated = true
            runCatching { o.close() }
            out = null
        }
        used = 0
    }

    companion object {
        /** The recording of the navigation in progress. */
        const val TEMP = "ride.tmp"
        /** A finished recording waiting for its analysis: seconds, then it is settled. */
        const val DONE = "ride.done"
        /** The raw data of the last ride, only when the rider asked to keep it. */
        const val LAST = "last-ride.rec"
        /** About 30 MB for 12 hours, 19 hours in all; past this nothing more is written. */
        const val MAX_BYTES = 48L * 1024 * 1024
        private const val BUFFER_BYTES = 32 * 1024

        /** A temporary file left by a navigation that never ended (the app was killed). */
        fun discardStale(files: RecordingFiles) {
            runCatching { files.delete(TEMP) }
            runCatching { files.delete(DONE) }
        }

        /**
         * A recording a ride left behind because the service was destroyed before its analysis (#609):
         * an unsealed temporary file is sealed too (incomplete but valid), so [load] finds it. True
         * when there is a recording to finish. Call it only when no recording is in progress.
         */
        fun recoverPending(files: RecordingFiles): Boolean {
            if (files.size(DONE) == null) {
                val temp = runCatching { files.size(TEMP) }.getOrNull() ?: return false
                if (temp <= RecordingCodec.HEADER_BYTES || !runCatching { files.replace(TEMP, DONE) }.getOrDefault(false)) {
                    runCatching { files.delete(TEMP) }
                    return false
                }
            }
            runCatching { files.delete(TEMP) }
            return true
        }

        /** The sealed recording, read back for the analysis; null when there is none. */
        fun load(files: RecordingFiles): RecordedData? =
            runCatching { files.read(DONE)?.let(RecordingCodec::decode) }.getOrNull()

        /**
         * The end-of-ride choice about the raw data: [keep] = it replaces the previous ride's
         * ([LAST]), otherwise it is deleted. True when it was kept.
         */
        fun settle(files: RecordingFiles, keep: Boolean): Boolean {
            if (keep && runCatching { files.replace(DONE, LAST) }.getOrDefault(false)) return true
            runCatching { files.delete(DONE) }
            return false
        }

        /** "Delete" on the kept raw data, turning the setting off, or "Delete all data". */
        fun deleteAll(files: RecordingFiles) {
            runCatching { files.delete(TEMP) }
            runCatching { files.delete(DONE) }
            runCatching { files.delete(LAST) }
        }
    }
}

/** What a recording file holds, read back for validation and tests. */
class RecordedData(val fixes: List<Fix>, val motion: MotionSamples, val complete: Boolean)

/**
 * The recording file format, little-endian. Header: "RPRC", format version (1 byte). Then records:
 * - fix (tag 1): time ms (i64, monotonic), lat, lon (f64), speed m/s, bearing °, accuracy m,
 *   altitude m (f32 each, NaN = unknown);
 * - motion (tag 2): time ms (i64), gyroscope x, y, z (rad/s), accelerometer x, y, z (m/s²), f32 each,
 *   in the phone's own axes.
 * Times are on the same monotonic clock and are not wall-clock times.
 */
object RecordingCodec {
    const val VERSION: Byte = 1
    const val HEADER_BYTES = 5
    private const val FIX: Byte = 1
    private const val MOTION: Byte = 2
    private const val FIX_BYTES = 1 + 8 + 16 + 16
    private const val MOTION_BYTES = 1 + 8 + 24
    const val MAX_RECORD_BYTES = FIX_BYTES
    private val MAGIC = byteArrayOf('R'.code.toByte(), 'P'.code.toByte(), 'R'.code.toByte(), 'C'.code.toByte())

    /** Identifies this private telemetry format without decoding or allocating its contents. */
    fun isRecording(bytes: ByteArray): Boolean =
        bytes.size >= MAGIC.size && (0 until MAGIC.size).all { bytes[it] == MAGIC[it] }

    fun header(): ByteArray = MAGIC + VERSION

    fun encodeFix(fix: Fix, into: ByteArray): Int {
        var o = 0
        into[o++] = FIX
        o = putLong(into, o, fix.timeMs)
        o = putLong(into, o, fix.point.lat.toRawBits())
        o = putLong(into, o, fix.point.lon.toRawBits())
        o = putFloat(into, o, fix.speedMps)
        o = putFloat(into, o, fix.bearing)
        o = putFloat(into, o, fix.accuracyM)
        o = putFloat(into, o, fix.altitudeM)
        return o
    }

    fun encodeMotion(timeMs: Long, gx: Float, gy: Float, gz: Float, ax: Float, ay: Float, az: Float, into: ByteArray): Int {
        var o = 0
        into[o++] = MOTION
        o = putLong(into, o, timeMs)
        for (v in floatArrayOf(gx, gy, gz, ax, ay, az)) o = putInt(into, o, v.toRawBits())
        return o
    }

    /**
     * Writes [data] as a recording file, fixes and motion samples merged in time order (a fix
     * before a sample with the same time), as [RideRecording] writes them. For test fixtures.
     */
    fun encode(data: RecordedData): ByteArray {
        val m = data.motion
        val out = ByteArray(HEADER_BYTES + data.fixes.size * FIX_BYTES + m.size * MOTION_BYTES)
        header().copyInto(out)
        var o = HEADER_BYTES
        val scratch = ByteArray(MAX_RECORD_BYTES)
        var f = 0
        var s = 0
        while (f < data.fixes.size || s < m.size) {
            val n = if (f < data.fixes.size && (s >= m.size || data.fixes[f].timeMs <= m.timeMs(s))) {
                encodeFix(data.fixes[f++], scratch)
            } else {
                val k = s++
                encodeMotion(
                    m.timeMs(k),
                    m.gyro(k, 0).toFloat(), m.gyro(k, 1).toFloat(), m.gyro(k, 2).toFloat(),
                    m.accel(k, 0).toFloat(), m.accel(k, 1).toFloat(), m.accel(k, 2).toFloat(),
                    scratch,
                )
            }
            scratch.copyInto(out, o, 0, n)
            o += n
        }
        return out
    }

    /**
     * Reads a recording; null when it is not one. A file cut in the middle of a record (the app
     * was killed) gives everything before the cut, with [RecordedData.complete] false.
     */
    fun decode(bytes: ByteArray): RecordedData? {
        if (bytes.size < HEADER_BYTES || !isRecording(bytes) || bytes[4] != VERSION) return null
        val fixes = ArrayList<Fix>()
        val motion = MotionSamples(capacity = Int.MAX_VALUE, initial = (bytes.size / MOTION_BYTES).coerceIn(1024, 1 shl 23))
        var o = HEADER_BYTES
        var complete = true
        while (o < bytes.size) {
            when (bytes[o]) {
                FIX -> {
                    if (o + FIX_BYTES > bytes.size) { complete = false; break }
                    var p = o + 1
                    val t = getLong(bytes, p); p += 8
                    val lat = Double.fromBits(getLong(bytes, p)); p += 8
                    val lon = Double.fromBits(getLong(bytes, p)); p += 8
                    val f = FloatArray(4) { k -> Float.fromBits(getInt(bytes, p + 4 * k)) }
                    fixes += Fix(
                        point = LatLon(lat, lon),
                        timeMs = t,
                        speedMps = f[0].orNull(),
                        bearing = f[1].orNull(),
                        accuracyM = f[2].orNull(),
                        altitudeM = f[3].orNull(),
                    )
                    o += FIX_BYTES
                }
                MOTION -> {
                    if (o + MOTION_BYTES > bytes.size) { complete = false; break }
                    val t = getLong(bytes, o + 1)
                    val v = FloatArray(6) { k -> Float.fromBits(getInt(bytes, o + 9 + 4 * k)) }
                    motion.add(t, v[0], v[1], v[2], v[3], v[4], v[5])
                    o += MOTION_BYTES
                }
                else -> { complete = false; break }
            }
        }
        return RecordedData(fixes, motion, complete)
    }

    private fun Float.orNull(): Double? = if (isNaN()) null else toDouble()

    private fun putFloat(b: ByteArray, o: Int, v: Double?): Int = putInt(b, o, (v?.toFloat() ?: Float.NaN).toRawBits())

    private fun putInt(b: ByteArray, o: Int, v: Int): Int {
        for (k in 0 until 4) b[o + k] = (v ushr (8 * k)).toByte()
        return o + 4
    }

    private fun putLong(b: ByteArray, o: Int, v: Long): Int {
        for (k in 0 until 8) b[o + k] = (v ushr (8 * k)).toByte()
        return o + 8
    }

    private fun getInt(b: ByteArray, o: Int): Int {
        var v = 0
        for (k in 0 until 4) v = v or ((b[o + k].toInt() and 0xff) shl (8 * k))
        return v
    }

    private fun getLong(b: ByteArray, o: Int): Long {
        var v = 0L
        for (k in 0 until 8) v = v or ((b[o + k].toLong() and 0xff) shl (8 * k))
        return v
    }
}
