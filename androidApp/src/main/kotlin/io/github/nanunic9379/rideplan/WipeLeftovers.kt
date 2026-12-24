package io.github.nanunic9379.rideplan

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.work.WorkManager
import io.github.nanunic9379.rideplan.personal.CrashReportActions
import io.github.nanunic9379.rideplan.widget.RidePlanWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * What "Delete all data" removes outside the profile (#909): small app files, preference files,
 * scheduled data work, notices and what the home-screen widgets show. It is the profile store's
 * `wipeExtras` step: it runs in the wipe itself, and at the next start (in the background) when the
 * process died first, because the wipe marker stays until it has finished. It never runs from the
 * deferred cleanup of a failed write, which could delete state the rider created in the meantime.
 * It touches only files, preferences and the system services, never the profile store.
 */
object WipeLeftovers {
    /** Set by the activity: the crash report entry in the settings, which must not keep showing a deleted report. */
    @Volatile var crashReport: CrashReportActions? = null

    /** Preference files cleared by the wipe, by name. */
    val PREFS_CLEARED: List<String> = listOf(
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
        "crash_capture" to "only the rider's switch (its default is on): clearing it would turn crash capture back on; the report itself is a file and goes",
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
        // A damaged road condition file kept aside.
        "road_conditions.corrupt.json",
    )

    /**
     * Files whose current content is not removed here, only their `.new` and `.bak` copies. Their owners
     * (`nostr.store.wipe()`, `roadConditions.clear()`) are cleared earlier in the wipe and write the empty
     * state themselves, through DurableFile, which also pushes the old content into `.bak`: that copy goes.
     * Deleting the file itself would be undone by the owner's next write from its in-memory copy, and at the
     * start after an interrupted wipe the owners are not loaded yet or already hold the empty state.
     */
    val FILES_COPIES_ONLY: List<String> = listOf("nostr.json", "road_conditions.json")

    /** The wrapped Nostr secret key lives here ([AndroidKeyVault]); the Keystore entry goes with it. */
    const val KEY_DIR = "keys"

    /** Names a file may also have next to it. */
    val COPY_SUFFIXES: List<String> = listOf("", ".new", ".bak")

    /** Channels whose notices are about the profile (maintenance items, the tank), whatever their id. */
    val NOTIFICATION_CHANNELS: List<String> = listOf(MaintenanceNotifier.CHANNEL, FuelReserveNotifier.CHANNEL)

    /**
     * Notices with a fixed id that name a ride or a file: followed rides, the saved report, the paused detection one and
     * the road data one. The live foreground-service notices (detection 391, navigation 65, room share 617, emergency 7229)
     * are not here: their services follow the cleared settings by themselves.
     */
    val NOTIFICATION_IDS: List<Int> = listOf(
        FollowedRidesWorker.NOTIFICATION_ID,
        AndroidRideReports.NOTIFICATION_ID,
        AutomaticRideService.PAUSED_NOTIFICATION_ID,
        RoadDataWorker.NOTIFICATION_ID,
        FuelReserveNotifier.ID,
    )

    fun clear(context: Context) {
        val app = context.applicationContext
        // Work first: nothing queued may write after the files are gone. Only the app's own data work is cancelled, by the
        // class-name tag WorkManager gives every request and by the unique name; Glance's widget work and the fuel widget
        // undo job are left alone. The followed rides check is scheduled again when the rider follows rides (sync).
        runCatching { WorkManager.getInstance(app).cancelAllWorkByTag(RoadDataWorker::class.java.name) }
        runCatching { FollowedRidesWorker.cancel(app) }
        releaseFolders(app)
        PREFS_CLEARED.forEach { name -> runCatching { app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() } }
        removeFiles(app.filesDir)
        runCatching { AndroidKeyVault(app).delete() }
        cancelNotifications(app)
        // The widgets drew the old summary: draw them again from the cleared preferences.
        CoroutineScope(Dispatchers.Default).launch { runCatching { RidePlanWidget.refresh(app) } }
        // Memory follows the preferences, only after they are cleared: the detection switches and the consent, the
        // service that ran on them, and the crash report entry.
        Handler(Looper.getMainLooper()).post {
            RideDetectionRuntime.actions?.forgetDetection()
            crashReport?.forget()
            runCatching { AutomaticRideService.settingsChanged(app) }
        }
    }

    private fun cancelNotifications(context: Context) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.activeNotifications
                .filter { it.notification.channelId in NOTIFICATION_CHANNELS }
                .forEach { manager.cancel(it.tag, it.id) }
            NOTIFICATION_IDS.forEach { manager.cancel(it) }
        }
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
        for (name in FILES_COPIES_ONLY) for (suffix in COPY_SUFFIXES.drop(1)) runCatching { File(filesDir, name + suffix).delete() }
        runCatching { File(filesDir, KEY_DIR).deleteRecursively() }
    }
}
