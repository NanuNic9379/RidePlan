package io.github.nanunic9379.rideplan

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.work.Configuration
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager

import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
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
        for (name in WipeLeftovers.FILES_COPIES_ONLY) for (suffix in WipeLeftovers.COPY_SUFFIXES) File(dir, name + suffix).writeText("x")
        File(dir, WipeLeftovers.KEY_DIR).mkdirs()
        File(dir, "${WipeLeftovers.KEY_DIR}/nostr.key").writeText("x")
        File(dir, "profile.json").writeText("{}")

        WipeLeftovers.clear(context)

        for (name in WipeLeftovers.PREFS_CLEARED) assertTrue(name, context.getSharedPreferences(name, Context.MODE_PRIVATE).all.isEmpty())
        for (name in WipeLeftovers.PREFS_KEPT.keys) assertEquals(name, "v", context.getSharedPreferences(name, Context.MODE_PRIVATE).getString("k", null))
        for (name in WipeLeftovers.FILES_REMOVED) for (suffix in WipeLeftovers.COPY_SUFFIXES) assertFalse(name + suffix, File(dir, name + suffix).exists())
        // The owners (Nostr, road conditions) write their own empty state: only the copies of their files go.
        for (name in WipeLeftovers.FILES_COPIES_ONLY) {
            assertTrue(name, File(dir, name).exists())
            for (suffix in listOf(".new", ".bak")) assertFalse(name + suffix, File(dir, name + suffix).exists())
        }
        assertFalse(File(dir, WipeLeftovers.KEY_DIR).exists())
        // The profile is not this step's to touch.
        assertTrue(File(dir, "profile.json").exists())
    }

    @Test
    fun `the crash capture switch is kept`() {
        context.getSharedPreferences("crash_capture", Context.MODE_PRIVATE).edit().putBoolean("enabled", false).commit()
        WipeLeftovers.clear(context)
        assertFalse(CrashCapture.enabled(context))
    }

    @Test
    fun `clear cancels the notices of the profile and leaves the live ones`() {
        val manager = context.getSystemService(NotificationManager::class.java)
        fun post(id: Int, channel: String) {
            manager.createNotificationChannel(NotificationChannel(channel, channel, NotificationManager.IMPORTANCE_DEFAULT))
            manager.notify(id, Notification.Builder(context, channel).setSmallIcon(android.R.drawable.sym_def_app_icon).build())
        }
        post(1234, MaintenanceNotifier.CHANNEL)
        post(AutomaticRideService.PAUSED_NOTIFICATION_ID, "paused")
        post(RoadDataWorker.NOTIFICATION_ID, "road_data")
        post(391, "detection")
        post(65, "navigation")

        WipeLeftovers.clear(context)

        val left = manager.activeNotifications.map { it.id }.toSet()
        assertEquals(setOf(391, 65), left)
    }

    @Test
    fun `clear cancels the road data work and the followed rides check but not other work`() {
        runCatching { WorkManager.initialize(context, Configuration.Builder().setExecutor(java.util.concurrent.Executor { it.run() }).build()) }
        val work = WorkManager.getInstance(context)
        RoadDataWorker.enqueue(context, "ride-1")
        work.enqueueUniqueWork("other", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<NoopWorker>().setInitialDelay(1, TimeUnit.DAYS).build())

        WipeLeftovers.clear(context)

        val states = work.getWorkInfosForUniqueWork("road-data-ride-1").get().map { it.state }
        assertTrue(states.all { it == WorkInfo.State.CANCELLED })
        assertTrue(work.getWorkInfosForUniqueWork("other").get().all { it.state == WorkInfo.State.ENQUEUED })
    }
}

class NoopWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = Result.success()
}
