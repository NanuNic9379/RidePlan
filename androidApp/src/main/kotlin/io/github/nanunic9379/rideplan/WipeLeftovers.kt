package io.github.nanunic9379.rideplan

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.work.WorkManager
import io.github.nanunic9379.rideplan.widget.RidePlanWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * What "Delete all data" removes outside the profile (#909): small app files, preference files,
 * scheduled work and what the home-screen widgets show. It runs as the profile store's
 * `afterWipe` step, so the wipe marker covers it: an interrupted wipe finishes it at the next
 * start. It touches only files, preferences and the system services, never the profile store
 * or the detection plan (it can run while the store is still being created).
 */
object WipeLeftovers {
    /** Preference files cleared by the wipe, by name. */
    val PREFS_CLEARED: List<String> = listOf(
        // Last stack trace and device info are in crash-report.txt; the switch goes back to its default.
        "crash_capture",
        // Ride ids with the day they were last fetched or skipped.
        "road_data_arrivals",
        // Ride ids with the version already notified.
        "followed_rides_notified",
        // Widget set-up, the saved summary (ride and bike figures) and the "Go to" place names.
        "home_widgets",
        // The consent and the recording / crash detection switches: a fresh start asks again.
        "automatic_ride_detection",
        // The chosen report folder (its permission is released too).
        "ride_report",
        // When each downloaded map was last used (also cleared with the road data).
        "map_usage",
        // The last map view and the routing preferences (also cleared by the activity).
        "map",
        "route",
    )

    /**
     * Preference files kept, with why. Only used by tests and as documentation: a file in neither
     * list is a file nobody decided about.
     */
    val PREFS_KEPT: Map<String, String> = mapOf(
        "navigation" to "two device flags (location refused for good, battery offer shown): nothing personal, and they describe the phone, not the rider",
        "shortcut_entry" to "a one-time migration flag of pinned shortcuts: no data",
        "whats_new" to "the last version of What's New seen: no data",
        "prices" to "cleared by the prices store itself in the same wipe",
        "station_prices" to "cleared by the station prices store itself in the same wipe",
    )

    /** Files in filesDir removed by the wipe; each also with its `.new` and `.bak` copies. */
    val FILES_REMOVED: List<String> = listOf(
        // The last crash: stack trace, app, Android and phone model.
        "crash-report.txt",
        // Nostr settings, relays and followed rides: the store resets its data, the file and its copies go.
        "nostr.json",
        // Road condition reports with their author id and places; a damaged copy is kept aside as .corrupt.json.
        "road_conditions.json",
        "road_conditions.corrupt.json",
    )

    /** The wrapped Nostr secret key lives here ([AndroidKeyVault]); the Keystore entry goes with it. */
    const val KEY_DIR = "keys"

    /** Names a file may also have next to it. */
    val COPY_SUFFIXES: List<String> = listOf("", ".new", ".bak")

    /** Notices that name a ride or a file: the followed rides one and the saved report one. */
    private val NOTIFICATIONS: List<Int> = listOf(FollowedRidesWorker.NOTIFICATION_ID, AndroidRideReports.NOTIFICATION_ID)

    fun clear(context: Context) {
        val app = context.applicationContext
        // Work first: nothing queued may write after the files are gone.
        runCatching { WorkManager.getInstance(app).cancelAllWork() }
        releaseFolders(app)
        PREFS_CLEARED.forEach { name -> runCatching { app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() } }
        removeFiles(app.filesDir)
        runCatching { AndroidKeyVault(app).delete() }
        runCatching {
            val manager = app.getSystemService(NotificationManager::class.java)
            NOTIFICATIONS.forEach { manager?.cancel(it) }
        }
        // The widgets drew the old summary: draw them again from the cleared preferences.
        CoroutineScope(Dispatchers.Default).launch { runCatching { RidePlanWidget.refresh(app) } }
    }

    /** The rider's report folder is the only permission the app keeps on someone else's files. */
    private fun releaseFolders(context: Context) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.persistedUriPermissions.forEach { runCatching { context.contentResolver.releasePersistableUriPermission(it.uri, flags) } }
        }
    }

    internal fun removeFiles(filesDir: File) {
        for (name in FILES_REMOVED) for (suffix in COPY_SUFFIXES) runCatching { File(filesDir, name + suffix).delete() }
        runCatching { File(filesDir, KEY_DIR).deleteRecursively() }
    }
}
