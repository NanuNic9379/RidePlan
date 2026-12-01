package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.log.DirRecordingFiles
import io.github.nanunic9379.rideplan.log.RecordingCodec
import io.github.nanunic9379.rideplan.log.RideRecording
import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The ride recording on real files (#296 A6): created, appended, kept or deleted, cleaned at start. */
class DirRecordingFilesTest {
    private val root = Files.createTempDirectory("rideplan-rec").toFile()
    private val dir = File(root, "recording")
    private val files = DirRecordingFiles(dir)

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    private fun ride(rec: RideRecording, seconds: Int) {
        for (s in 0 until seconds) {
            rec.addFix(Fix(LatLon(45.0 + s * 0.0001, 9.0), s * 1000L, speedMps = 12.0, accuracyM = 4.0))
            for (k in 0 until 20) rec.add(s * 1000L + k * 50, 0.1f, 0.2f, 0.3f, 0f, 9.8f, 0f)
        }
    }

    @Test
    fun theTemporaryFileLivesOnlyDuringTheRide() {
        val rec = RideRecording(files)
        rec.begin()
        val temp = File(dir, RideRecording.TEMP)
        assertTrue(temp.isFile)
        // Long enough to fill the buffer: what is written is on disk at once.
        ride(rec, 120)
        assertTrue(temp.length() > 32 * 1024)
        assertFalse(rec.finish(keep = false))
        assertFalse(temp.exists())
        assertNull(files.size(RideRecording.LAST))
    }

    @Test
    fun theKeptRideReplacesThePreviousOne() {
        RideRecording(files).apply { begin(); ride(this, 5) }.finish(keep = true)
        RideRecording(files).apply { begin(); ride(this, 8) }.finish(keep = true)
        assertEquals(listOf(RideRecording.LAST), dir.list()!!.toList())
        val data = assertNotNull(RecordingCodec.decode(File(dir, RideRecording.LAST).readBytes()))
        assertEquals(8, data.fixes.size)
        assertEquals(160, data.motion.size)
        assertTrue(data.complete)
        RideRecording.deleteAll(files)
        assertTrue(dir.list()!!.isEmpty())
    }

    @Test
    fun aFileLeftByAKilledAppIsDeletedAtTheNextStart() {
        val killed = RideRecording(files)
        killed.begin()
        ride(killed, 120)
        // The app dies here: the file stays, cut wherever the last write ended. (Simulated by
        // copying it: Windows, where the tests also run, cannot delete a file that is still open.)
        val temp = File(dir, RideRecording.TEMP)
        val left = temp.readBytes()
        assertTrue(left.isNotEmpty())
        killed.discard()
        temp.writeBytes(left)
        val partial = RecordingCodec.decode(temp.readBytes())
        assertNotNull(partial)
        assertTrue(partial.fixes.isNotEmpty())
        RideRecording.discardStale(files)
        assertFalse(temp.exists())
    }
}
