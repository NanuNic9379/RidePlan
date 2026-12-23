package io.github.nanunic9379.rideplan

import android.content.Context
import android.net.Uri
import io.github.nanunic9379.rideplan.ride.ImportError
import io.github.nanunic9379.rideplan.ride.ImportException
import io.github.nanunic9379.rideplan.ride.RideArchive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.io.InputStream

/** #129: the error paths of reading a file or a link the rider shares. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class RideIntakeTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun errorOf(block: () -> Unit): ImportError {
        try {
            block()
        } catch (e: ImportException) {
            return e.error
        }
        fail("expected an ImportException")
        error("unreachable")
    }

    private fun open(name: String, stream: InputStream): Uri =
        Uri.parse("content://rideplan.test/$name").also { shadowOf(context.contentResolver).registerInputStream(it, stream) }

    @Test
    fun `a file past the size cap is refused`() {
        var left = RideArchive.MAX_BYTES + 1L
        val endless = object : InputStream() {
            override fun read(): Int = if (left-- > 0) 'a'.code else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (left <= 0) return -1
                val n = minOf(len.toLong(), left).toInt()
                left -= n
                return n
            }
        }
        val uri = open("big", endless)
        assertEquals(ImportError.FILE_TOO_BIG, errorOf { RideIntake.fromUri(context, uri) })
    }

    @Test
    fun `a stream that breaks while reading is an unreadable file`() {
        val broken = object : InputStream() {
            override fun read(): Int = throw IOException("disk gone")
        }
        val uri = open("broken", broken)
        assertEquals(ImportError.FILE_UNREADABLE, errorOf { RideIntake.fromUri(context, uri) })
    }

    @Test
    fun `a file of an unknown format is refused`() {
        val uri = open("junk", "just some words".byteInputStream())
        assertEquals(ImportError.UNKNOWN_FORMAT, errorOf { RideIntake.fromUri(context, uri) })
    }

    @Test
    fun `a short link to another host is never requested`() {
        assertEquals(ImportError.LINK_NO_ROUTE, errorOf { RideIntake.expand("https://evil.example/goo.gl") })
        assertEquals(ImportError.LINK_NO_ROUTE, errorOf { RideIntake.expand("http://maps.app.goo.gl/abc") })
    }

    @Test
    fun `shared text without a link or route is refused`() {
        assertTrue(errorOf { RideIntake.fromText("hello") } in setOf(ImportError.UNKNOWN_FORMAT, ImportError.NO_STOPS))
    }

    @Test
    fun `file links and this apps own providers are refused`() {
        val own = "io.github.nanunic9379.rideplan"
        assertFalse(RideIntake.mayRead(Uri.parse("file:///data/data/$own/files/profile.json"), own))
        assertFalse(RideIntake.mayRead(Uri.parse("content://$own.files/shared/ride.gpx"), own))
        assertFalse(RideIntake.mayRead(Uri.parse("content://$own.debug.files/shared/ride.gpx"), own))
        assertFalse(RideIntake.mayRead(Uri.parse("content://$own/x"), own))
        assertFalse(RideIntake.mayRead(Uri.parse("content://user@$own.files/x"), own))
        assertFalse(RideIntake.mayRead(Uri.parse("https://example.org/x.gpx"), own))
        assertTrue(RideIntake.mayRead(Uri.parse("content://com.android.providers.downloads.documents/document/1"), own))
        assertTrue(RideIntake.mayRead(Uri.parse("content://media/external/file/12"), own))
    }

    @Test
    fun `reading a file link throws instead of opening it`() {
        val uri = Uri.parse("file:///data/local/tmp/x.gpx")
        assertEquals(ImportError.FILE_UNREADABLE, errorOf { RideIntake.fromUri(context, uri) })
    }
}
