package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Phase 1 of the riding telemetry (#296): the recording quality saved with an outing (A4) and the
 * temporary recording file that lives only during navigation (A6).
 */
class RecordingTest {
    /** Files in memory, like the folder in the app's private storage. */
    private class MemoryFiles : RecordingFiles {
        val files = HashMap<String, ByteArray>()
        var failWrites = false

        override fun create(name: String): RecordingOutput {
            files[name] = ByteArray(0)
            return object : RecordingOutput {
                override fun write(bytes: ByteArray, length: Int) {
                    if (failWrites) error("disk full")
                    files[name] = files.getValue(name) + bytes.copyOf(length)
                }

                override fun close() {}
            }
        }

        override fun read(name: String) = files[name]
        override fun size(name: String) = files[name]?.size?.toLong()
        override fun delete(name: String) { files.remove(name) }
        override fun replace(from: String, to: String): Boolean {
            val bytes = files.remove(from) ?: return false
            files[to] = bytes
            return true
        }
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun fix(s: Int, acc: Double? = 5.0, lat: Double = 45.0 + s * 0.0001) =
        Fix(LatLon(lat, 9.0), s * 1000L, speedMps = 12.5, bearing = 90.0, accuracyM = acc, altitudeM = 210.0)

    private fun ride(rec: RideRecording, seconds: Int) {
        for (s in 0 until seconds) {
            rec.addFix(fix(s))
            for (k in 0 until 20) rec.add(s * 1000L + k * 50, 0.1f, -0.2f, 0.3f, 0.5f, 9.7f, 1.1f)
        }
    }

    // --- Quality (A4) ---

    @Test
    fun qualityCountsAccuracyAndGaps() {
        val fixes = (0 until 100).map { fix(it, acc = if (it < 80) 4.0 else 12.0) } +
            // A tunnel: 20 s without positions.
            (120 until 150).map { fix(it, acc = 4.0) }
        val q = RecordingQuality.of(fixes, GpsCounters(inaccurate = 3, jumps = 1), sensor = null)
        assertEquals(4, q.accM)
        assertEquals(12, q.acc90M)
        assertEquals(3, q.badFixes)
        assertEquals(1, q.jumps)
        assertEquals(1, q.gaps)
        assertEquals(21, q.gapS)
        assertFalse(q.fixesCut)
        assertNull(q.sensorPct)
        assertNull(q.sensorLevel(LeanStatus.OK))
    }

    @Test
    fun gpsLevelSaysHowFarTheTrackCanBeTrusted() {
        assertEquals(QualityLevel.GOOD, RecordingQuality(accM = 4, acc90M = 8).gpsLevel(3600))
        assertEquals(QualityLevel.FAIR, RecordingQuality(accM = 10, acc90M = 14).gpsLevel(3600))
        assertEquals(QualityLevel.FAIR, RecordingQuality(accM = 4, acc90M = 20).gpsLevel(3600))
        assertEquals(QualityLevel.LIMITED, RecordingQuality(accM = 20, acc90M = 25).gpsLevel(3600))
        // Six minutes of an hour without position.
        assertEquals(QualityLevel.LIMITED, RecordingQuality(accM = 4, acc90M = 8, gaps = 3, gapS = 400).gpsLevel(3600))
        assertEquals(QualityLevel.LIMITED, RecordingQuality(accM = 4, fixesCut = true).gpsLevel(3600))
        assertNull(RecordingQuality().gpsLevel(3600))
    }

    @Test
    fun sensorLevelFollowsCoverageAndMount() {
        assertEquals(QualityLevel.GOOD, RecordingQuality(sensorPct = 99, sensorHz = 20, mountDeg = 2, forward = true).sensorLevel(LeanStatus.OK))
        assertEquals(QualityLevel.FAIR, RecordingQuality(sensorPct = 90, sensorHz = 20, forward = true).sensorLevel(LeanStatus.OK))
        assertEquals(QualityLevel.FAIR, RecordingQuality(sensorPct = 99, sensorHz = 20, forward = false).sensorLevel(LeanStatus.OK))
        assertEquals(QualityLevel.LIMITED, RecordingQuality(sensorPct = 50, sensorHz = 20).sensorLevel(LeanStatus.OK))
        assertEquals(QualityLevel.LIMITED, RecordingQuality(sensorPct = 99, sensorHz = 20, mountDeg = 12).sensorLevel(LeanStatus.NOT_MOUNTED))
    }

    @Test
    fun coverageCountsOnlyTimeWithSamples() {
        val fixes = (0..100).map { fix(it) }
        val m = MotionSamples()
        // Samples for the first 50 s only, at 20 Hz.
        for (i in 0..1000) m.add(i * 50L, 0f, 0f, 0f, 0f, 0f, 9.81f)
        val (pct, hz) = RecordingQuality.coverage(m, fixes)
        assertEquals(50, pct)
        assertEquals(20, hz)
        assertEquals(0 to null, RecordingQuality.coverage(MotionSamples(), fixes))
    }

    @Test
    fun anOutingWithoutSensorsHasOnlyTheGpsPart() {
        val fixes = (0 until 300).map { fix(it) }
        val track = TrackRecorder.build(fixes, "r", 1, 1_000_000, counters = GpsCounters())!!
        val q = assertNotNull(track.quality)
        assertEquals(5, q.accM)
        assertNull(q.sensorPct)
        // And without counters nothing is invented.
        assertNull(TrackRecorder.build(fixes, "r", 1, 1_000_000)!!.quality)
    }

    @Test
    fun theRecorderCountsWhatItLeavesOut() {
        val recorder = TrackRecorder()
        for (s in 0 until 60) recorder.add(fix(s))
        recorder.add(fix(60, acc = 80.0))
        recorder.add(fix(61, lat = 46.0))
        val q = recorder.build("r", 1, 1_000_000)!!.quality!!
        assertEquals(1, q.badFixes)
        assertEquals(1, q.jumps)
    }

    @Test
    fun qualityAddsLessThan200Bytes() {
        val worst = RecordingQuality(
            accM = 123, acc90M = 456, badFixes = 12345, jumps = 1234, gaps = 999, gapS = 99999,
            fixesCut = true, sensorPct = 100, sensorHz = 20, mountDeg = 12, mountMovedDeg = 15, forward = false,
        )
        val text = json.encodeToString(RecordingQuality.serializer(), worst)
        assertTrue(text.encodeToByteArray().size < 200, "${text.length}: $text")
    }

    @Test
    fun outingsSavedBeforeQualityStillRead() {
        val fixes = (0 until 300).map { fix(it) }
        val track = TrackRecorder.build(fixes, "r", 1, 1_000_000, counters = GpsCounters())!!
        val old = json.encodeToString(OutingTrack.serializer(), track.copy(quality = null)).replace(""","quality":null""", "")
        assertFalse(old.contains("quality"))
        assertNull(json.decodeFromString(OutingTrack.serializer(), old).quality)
        // A new one survives the round trip, and an older app ignores the field it does not know.
        val back = json.decodeFromString(OutingTrack.serializer(), json.encodeToString(OutingTrack.serializer(), track))
        assertEquals(track.quality, back.quality)
        val partial = json.decodeFromString(RecordingQuality.serializer(), """{"accM":6,"future":1}""")
        assertEquals(RecordingQuality(accM = 6), partial)
    }

    // --- Recording file (A6) ---

    @Test
    fun fixesAndSamplesRoundTrip() {
        val files = MemoryFiles()
        val rec = RideRecording(files)
        rec.begin()
        rec.addFix(fix(0))
        rec.addFix(Fix(LatLon(-33.5, 151.25), 1000L))
        rec.add(25L, 1f, 2f, 3f, 4f, 5f, 6f)
        assertTrue(rec.finish(keep = true))
        val data = assertNotNull(RecordingCodec.decode(files.read(RideRecording.LAST)!!))
        assertTrue(data.complete)
        assertEquals(fix(0), data.fixes[0])
        // Unknown values stay unknown.
        assertEquals(Fix(LatLon(-33.5, 151.25), 1000L), data.fixes[1])
        assertEquals(1, data.motion.size)
        assertEquals(25L, data.motion.timeMs(0))
        assertEquals(listOf(1.0, 2.0, 3.0), (0..2).map { data.motion.gyro(0, it) })
        assertEquals(listOf(4.0, 5.0, 6.0), (0..2).map { data.motion.accel(0, it) })
    }

    @Test
    fun aFileCutByAKilledAppGivesEverythingBeforeTheCut() {
        val files = MemoryFiles()
        val rec = RideRecording(files)
        rec.begin()
        ride(rec, 10)
        rec.finish(keep = true)
        val bytes = files.read(RideRecording.LAST)!!
        val cut = RecordingCodec.decode(bytes.copyOf(bytes.size - 7))!!
        assertFalse(cut.complete)
        assertEquals(10, cut.fixes.size)
        assertEquals(199, cut.motion.size)
        assertNull(RecordingCodec.decode("not a recording".encodeToByteArray()))
    }

    @Test
    fun theTemporaryFileIsDeletedAtTheEndUnlessTheRiderKeepsIt() {
        val files = MemoryFiles()
        val rec = RideRecording(files)
        rec.begin()
        assertTrue(rec.active)
        ride(rec, 5)
        // A second begin() (navigation resumed after a pause) keeps the same file.
        rec.begin()
        assertTrue(rec.active)
        assertNotNull(files.read(RideRecording.TEMP))
        assertFalse(rec.finish(keep = false))
        assertTrue(files.files.isEmpty())
        assertFalse(rec.active)
        // After the end nothing more is written and nothing starts again.
        rec.addFix(fix(9))
        rec.begin()
        assertTrue(files.files.isEmpty())
    }

    @Test
    fun keptDataReplacesThePreviousRide() {
        val files = MemoryFiles()
        val first = RideRecording(files).apply { begin(); ride(this, 3) }
        assertTrue(first.finish(keep = true))
        val second = RideRecording(files).apply { begin(); ride(this, 7) }
        assertTrue(second.finish(keep = true))
        assertEquals(setOf(RideRecording.LAST), files.files.keys)
        assertEquals(7, RecordingCodec.decode(files.read(RideRecording.LAST)!!)!!.fixes.size)
        // A ride not kept leaves the previous kept one alone; deleting removes everything.
        RideRecording(files).apply { begin(); ride(this, 2); discard() }
        assertEquals(setOf(RideRecording.LAST), files.files.keys)
        RideRecording.deleteAll(files)
        assertTrue(files.files.isEmpty())
    }

    @Test
    fun aStaleFileIsDeletedAtTheNextStart() {
        val files = MemoryFiles()
        // A navigation that never ended: the app was killed.
        RideRecording(files).apply { begin(); ride(this, 4) }
        assertNotNull(files.read(RideRecording.TEMP))
        RideRecording.discardStale(files)
        assertNull(files.read(RideRecording.TEMP))
        // And begin() does it too, before the new recording.
        files.files[RideRecording.TEMP] = byteArrayOf(9, 9, 9)
        val rec = RideRecording(files)
        rec.begin()
        rec.finish(keep = true)
        assertNull(files.read(RideRecording.TEMP))
        // Nothing was recorded, so nothing is kept: the stale bytes are gone.
        assertNull(files.read(RideRecording.LAST))
    }

    @Test
    fun anEmptyRideIsNotKept() {
        val files = MemoryFiles()
        val rec = RideRecording(files)
        rec.begin()
        assertFalse(rec.finish(keep = true))
        assertTrue(files.files.isEmpty())
    }

    @Test
    fun aFullDiskEndsTheRecordingWithoutBreakingNavigation() {
        val files = MemoryFiles()
        val rec = RideRecording(files)
        rec.begin()
        files.failWrites = true
        ride(rec, 60)
        assertTrue(rec.truncated)
        assertFalse(rec.active)
        assertFalse(rec.finish(keep = false))
        assertNull(files.read(RideRecording.TEMP))
    }

    @Test
    fun theFileStopsGrowingAtItsLimit() {
        val files = MemoryFiles()
        val rec = RideRecording(files, maxBytes = 2_000)
        rec.begin()
        ride(rec, 20)
        assertTrue(rec.truncated)
        assertTrue(rec.finish(keep = true))
        assertTrue(files.size(RideRecording.LAST)!! <= 2_000)
        assertTrue(RecordingCodec.decode(files.read(RideRecording.LAST)!!)!!.complete)
    }

    // --- Analysis from the file, no 6 hour limit (#344) ---

    @Test
    fun aSealedRideWaitsForItsAnalysisThenGoes() {
        val files = MemoryFiles()
        val rec = RideRecording(files).apply { begin(); ride(this, 6) }
        assertTrue(rec.seal())
        assertEquals(setOf(RideRecording.DONE), files.files.keys)
        // The navigation closing right after, or a new one starting, leaves it for the analysis.
        rec.discard()
        RideRecording(files).apply { begin(); discard() }
        assertEquals(setOf(RideRecording.DONE), files.files.keys)
        val data = assertNotNull(RideRecording.load(files))
        assertEquals(6, data.fixes.size)
        assertEquals(120, data.motion.size)
        // The end-of-ride choice: not kept, so it is deleted.
        assertFalse(RideRecording.settle(files, keep = false))
        assertTrue(files.files.isEmpty())
        assertNull(RideRecording.load(files))
    }

    @Test
    fun aSealedRideKeptReplacesTheLastOne() {
        val files = MemoryFiles()
        files.files[RideRecording.LAST] = byteArrayOf(1, 2, 3)
        RideRecording(files).apply { begin(); ride(this, 3); assertTrue(seal()) }
        assertTrue(RideRecording.settle(files, keep = true))
        assertEquals(setOf(RideRecording.LAST), files.files.keys)
        assertEquals(3, RecordingCodec.decode(files.read(RideRecording.LAST)!!)!!.fixes.size)
        // Sealing twice, or an empty ride, hands nothing over.
        val empty = RideRecording(files).apply { begin() }
        assertFalse(empty.seal())
        assertFalse(empty.seal())
        assertNull(files.read(RideRecording.DONE))
    }

    @Test
    fun aSealedRideLeftByAKilledAppGoesAtTheNextStart() {
        val files = MemoryFiles()
        RideRecording(files).apply { begin(); ride(this, 4); seal() }
        assertNotNull(files.read(RideRecording.DONE))
        RideRecording.discardStale(files)
        assertTrue(files.files.isEmpty())
    }

    @Test
    fun moreThanSixHoursOfSamplesComeBackFromTheFile() {
        // Seven hours at 20 Hz, past the old in-memory limit.
        val n = 20 * 3600 * 7
        assertTrue(n > MotionSamples.MAX_SAMPLES)
        val header = RecordingCodec.header()
        val record = ByteArray(RecordingCodec.MAX_RECORD_BYTES)
        val one = RecordingCodec.encodeMotion(0, 0f, 0f, 0f, 0f, 0f, 0f, record)
        val bytes = header.copyOf(header.size + n * one)
        var o = header.size
        for (i in 0 until n) {
            RecordingCodec.encodeMotion(i * 50L, 0.01f, 0f, 0f, 0f, 0f, 9.81f, record)
            record.copyInto(bytes, o, 0, one)
            o += one
        }
        val data = assertNotNull(RecordingCodec.decode(bytes))
        assertTrue(data.complete)
        assertEquals(n, data.motion.size)
        assertFalse(data.motion.truncated)
        assertEquals((n - 1) * 50L, data.motion.timeMs(n - 1))
        // The in-memory fallback still stops at six hours and says so.
        val memory = MotionSamples()
        for (i in 0..MotionSamples.MAX_SAMPLES) memory.add(i * 50L, 0f, 0f, 0f, 0f, 0f, 9.81f)
        assertEquals(MotionSamples.MAX_SAMPLES, memory.size)
        assertTrue(memory.truncated)
    }

    @Test
    fun aRideSealedByADestroyedServiceIsRecoveredWithAllItsData() {
        val files = MemoryFiles()
        val rec = RideRecording(files)
        rec.begin()
        ride(rec, 30)
        assertTrue(rec.seal())
        assertTrue(RideRecording.recoverPending(files))
        val data = assertNotNull(RideRecording.load(files))
        assertEquals(30, data.fixes.size)
        assertEquals(600, data.motion.size)
    }

    @Test
    fun aRideKilledBeforeTheSealIsRecoveredToo() {
        val files = MemoryFiles()
        val rec = RideRecording(files)
        rec.begin()
        ride(rec, 10)
        // As if the process died after the file was flushed but before it was renamed.
        rec.seal()
        files.files[RideRecording.TEMP] = files.files.remove(RideRecording.DONE)!!
        assertTrue(RideRecording.recoverPending(files))
        assertNull(files.read(RideRecording.TEMP))
        assertEquals(10, assertNotNull(RideRecording.load(files)).fixes.size)
    }

    @Test
    fun nothingToRecoverWhenThereIsNoRecordingOrOnlyAHeader() {
        val files = MemoryFiles()
        assertFalse(RideRecording.recoverPending(files))
        val rec = RideRecording(files)
        rec.begin()
        files.files[RideRecording.TEMP] = files.files.getValue(RideRecording.TEMP).copyOf(RecordingCodec.HEADER_BYTES)
        assertFalse(RideRecording.recoverPending(files))
        assertNull(files.read(RideRecording.TEMP))
    }
}
