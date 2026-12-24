package io.github.nanunic9379.rideplan

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class WipeLeftoversTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `no preference file is both cleared and kept`() {
        assertTrue(WipeLeftovers.PREFS_CLEARED.intersect(WipeLeftovers.PREFS_KEPT.keys).isEmpty())
        assertEquals(WipeLeftovers.PREFS_CLEARED.size, WipeLeftovers.PREFS_CLEARED.toSet().size)
        assertTrue(WipeLeftovers.PREFS_KEPT.values.all { it.isNotBlank() })
    }

    @Test
    fun `every preference file the app opens is decided`() {
        // Each name is a getSharedPreferences("...") literal or a PREFS constant in the sources.
        val known = WipeLeftovers.PREFS_CLEARED.toSet() + WipeLeftovers.PREFS_KEPT.keys
        for (name in listOf("crash_capture", "road_data_arrivals", "followed_rides_notified", "home_widgets", "automatic_ride_detection", "ride_report", "map_usage", "navigation", "shortcut_entry", "whats_new")) {
            assertTrue("$name is not decided", name in known)
        }
    }

    @Test
    fun `clear empties the preference files and removes the files and the key folder`() {
        for (name in WipeLeftovers.PREFS_CLEARED) context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().putString("k", "v").commit()
        for (name in WipeLeftovers.PREFS_KEPT.keys) context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().putString("k", "v").commit()
        val dir = context.filesDir
        for (name in WipeLeftovers.FILES_REMOVED) for (suffix in WipeLeftovers.COPY_SUFFIXES) File(dir, name + suffix).writeText("x")
        File(dir, WipeLeftovers.KEY_DIR).mkdirs()
        File(dir, "${WipeLeftovers.KEY_DIR}/nostr.key").writeText("x")
        File(dir, "profile.json").writeText("{}")

        WipeLeftovers.clear(context)

        for (name in WipeLeftovers.PREFS_CLEARED) assertTrue(name, context.getSharedPreferences(name, Context.MODE_PRIVATE).all.isEmpty())
        for (name in WipeLeftovers.PREFS_KEPT.keys) assertEquals(name, "v", context.getSharedPreferences(name, Context.MODE_PRIVATE).getString("k", null))
        for (name in WipeLeftovers.FILES_REMOVED) for (suffix in WipeLeftovers.COPY_SUFFIXES) assertFalse(name + suffix, File(dir, name + suffix).exists())
        assertFalse(File(dir, WipeLeftovers.KEY_DIR).exists())
        // The profile is not this step's to touch.
        assertTrue(File(dir, "profile.json").exists())
    }
}
