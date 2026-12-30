package io.github.nanunic9379.rideplan

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Build
import android.text.format.Formatter
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.nanunic9379.rideplan.route.AutoData
import io.github.nanunic9379.rideplan.route.PackProgress
import io.github.nanunic9379.rideplan.route.AreasDownload
import io.github.nanunic9379.rideplan.route.CellsDownload
import io.github.nanunic9379.rideplan.route.RegionDownload
import io.github.nanunic9379.rideplan.route.RoadDataStatus
import io.github.nanunic9379.rideplan.route.RouteError
import io.github.nanunic9379.rideplan.route.RouteException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext

/** The road data status of each saved ride (by ride id), for the route card. Not saved: it is rebuilt by the worker. */
object RoadDataBoard {
    val status = MutableStateFlow<Map<String, RoadDataStatus>>(emptyMap())

    /** The download that spoke last about each ride. */
    private val speakers = HashMap<String, Any>()

    /** [by]: the download that says it, when it may stop before the end (see [stopped]). */
    @Synchronized
    fun set(rideId: String, value: RoadDataStatus, by: Any? = null) {
        if (by == null) speakers.remove(rideId) else speakers[rideId] = by
        status.update { it + (rideId to value) }
    }

    /**
     * The download [by] stopped before the end: [then] is said instead, null for nothing, so the card offers the
     * download again and does not wait for one that is over. Not if something else was said about the ride since.
     */
    @Synchronized
    fun stopped(rideId: String, by: Any, then: RoadDataStatus?) {
        if (speakers[rideId] !== by) return
        speakers.remove(rideId)
        status.update { if (then == null) it - rideId else it + (rideId to then) }
    }
}

/**
 * Fetches the road data of a saved ride in the background, when it is saved, imported or changed.
 * The rules are in [AutoData.plan]: Wi-Fi always, mobile data up to the rider's limit, never
 * without room, and nothing at all while "Get road data automatically" is off. A download that has to
 * wait for Wi-Fi is queued with an unmetered-network constraint. The data is held for the ride
 * ([AutoData.savedHolder]) until its day has passed or the ride is deleted. A progress
 * notification shows while it downloads.
 */
class RoadDataWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        val rideId = inputData.getString(RIDE) ?: return Result.failure()
        val force = inputData.getBoolean(FORCE, false)
        val store = RideDetectionRuntime.store(app)
        val settings = store.data.settings
        val ride = store.data.rides.firstOrNull { it.id == rideId } ?: return Result.success()
        // Along the saved track when there is one (a GPX with two stops), else between the stops.
        val points = AutoData.planPoints(ride.toRide())
        if (points.size < 2) return Result.success()
        val fuel = AutoData.planFuel(ride.toRide())
        val router = RouteServices.shared(app)
        val holder = AutoData.savedHolder(rideId)
        // What is true about the ride if this run stops while downloading.
        var fallback: RoadDataStatus? = null
        try {
            val download = withContext(Dispatchers.IO) {
                router.publishedAreas(points, fuel)?.let { router.plan(it, points, fuel = fuel) }
                    // A new build of an area replaces it whole: with the data of the other rides, or it would be lost.
                    // "Download now" on mobile data fetches what the card said, and no more.
                    ?.let { if (force && metered(app)) it else router.keepingOthers(it) }
            }
            // No data for this ride, or a whole region (before grid cells): nothing to do in the background.
            if (download == null || download is RegionDownload) return Result.success()
            val missing = download.bytes
            // The ride has its roads already, only from an older build: the new one can wait for Wi-Fi, and nothing is said about it.
            val covered = withContext(Dispatchers.IO) { router.localData(points, fuel = fuel) != null }
            if (covered) fallback = RoadDataStatus.Ready
            if (missing <= 0) {
                withContext(Dispatchers.IO) { runCatching { router.hold(holder, points, fuel) } }
                RoadDataBoard.set(rideId, RoadDataStatus.Ready)
                return Result.success()
            }
            val free = router.freeBytes()
            // An earlier try may have brought a part of it. Never nothing: what is all there still has to be put in place.
            val left = withContext(Dispatchers.IO) { router.bytesLeft(download) }.coerceAtLeast(1)
            // "Download now" ignores the mobile-data limit, never the free-space check.
            val verdict = AutoData.plan(
                settings.autoRoadData || force, metered = !force && metered(app), settings.autoOnMobile,
                settings.wifiOnly && !force, left, free,
            )
            if (covered && (verdict != AutoData.Plan.DOWNLOAD || (!force && metered(app)))) {
                withContext(Dispatchers.IO) { runCatching { router.hold(holder, points, fuel) } }
                RoadDataBoard.set(rideId, RoadDataStatus.Ready)
                if (settings.autoRoadData && metered(app)) enqueue(app, rideId, force = false, unmetered = true)
                return Result.success()
            }
            when (verdict) {
                AutoData.Plan.READY -> RoadDataBoard.set(rideId, RoadDataStatus.Ready)
                AutoData.Plan.MANUAL -> RoadDataBoard.set(rideId, RoadDataStatus.Manual)
                AutoData.Plan.NO_SPACE -> RoadDataBoard.set(rideId, RoadDataStatus.NoSpace(left, free))
                AutoData.Plan.WAIT_WIFI -> {
                    RoadDataBoard.set(rideId, RoadDataStatus.WaitingForWifi(left))
                    enqueue(app, rideId, force = false, unmetered = true)
                }
                AutoData.Plan.DOWNLOAD -> {
                    val job = currentCoroutineContext().job
                    var last = -1
                    if (!covered && inputData.getBoolean(UNMETERED, false)) fallback = RoadDataStatus.WaitingForWifi(left)
                    fun say(done: Long) = RoadDataBoard.set(rideId, RoadDataStatus.Downloading(done, missing), by = this)
                    say(0)
                    val progress = { done: Long ->
                        val percent = (done * 100 / missing).toInt().coerceIn(0, 100)
                        if (percent != last) {
                            last = percent
                            say(done)
                            notify(app, ride.name, percent, done, missing)
                        }
                    }
                    withContext(Dispatchers.IO) {
                        when (download) {
                            is AreasDownload -> router.download(download, { job.isActive }, progress, holder, PackProgress.width(settings.parallelDownloads))
                            is CellsDownload -> router.download(download, { job.isActive }, progress, holder, PackProgress.width(settings.parallelDownloads))
                            is RegionDownload -> Unit
                        }
                    }
                    // Changed meanwhile: its request was dropped, as this one was running. The new road is looked at next, by the
                    // usual rules: "Download now" was said of the old one.
                    val now = store.data.rides.firstOrNull { it.id == rideId }?.let { AutoData.planPoints(it.toRide()) }
                    if (now != null && now != points) {
                        enqueue(app, rideId, after = true)
                        return Result.success()
                    }
                    RoadDataBoard.set(rideId, RoadDataStatus.Ready)
                }
            }
            return Result.success()
        } catch (e: RouteException) {
            if (e.error == RouteError.NO_SPACE) {
                RoadDataBoard.set(rideId, fallback?.takeIf { it is RoadDataStatus.Ready } ?: RoadDataStatus.NoSpace(0, router.freeBytes()))
                return Result.success()
            }
            if (runAttemptCount < MAX_ATTEMPTS) return Result.retry()
            // Nothing waits for Wi-Fi any more: the card offers the download.
            fallback = fallback?.takeIf { it is RoadDataStatus.Ready }
            return Result.success()
        } catch (e: java.io.IOException) {
            if (runAttemptCount < MAX_ATTEMPTS) return Result.retry()
            // Nothing waits for Wi-Fi any more: the card offers the download.
            fallback = fallback?.takeIf { it is RoadDataStatus.Ready }
            return Result.success()
        } finally {
            // Out of tries, no signal, or stopped by the system: the card must not wait for a download that is over.
            RoadDataBoard.stopped(rideId, this, fallback)
            cancelNotification(app)
        }
    }

    private fun notify(context: Context, rideName: String?, percent: Int, done: Long, total: Long) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.road_data_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
        val open = PendingIntent.getActivity(
            context, NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val sizes = context.getString(
            R.string.road_data_progress, Formatter.formatShortFileSize(context, done), Formatter.formatShortFileSize(context, total),
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle(context.getString(R.string.road_data_title, percent))
            .setContentText(rideName?.let { "$it · $sizes" } ?: sizes)
            .setContentIntent(open)
            .setProgress(100, percent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()
        // Without the notification permission the download still runs; only the notice is missing.
        if (FollowedRidesWorker.notificationsAllowed(context)) runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    private fun cancelNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }

    companion object {
        private const val RIDE = "ride"
        private const val FORCE = "force"
        private const val UNMETERED = "unmetered"
        private const val CHANNEL = "road_data"
        const val NOTIFICATION_ID = 418
        private const val MAX_ATTEMPTS = 3

        private fun metered(context: Context): Boolean =
            context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false

        /**
         * Fetches the road data of saved ride [rideId] now, or when the network allows. [force]
         * ("Download now"): whatever the network, still not without room. [unmetered]: only on Wi-Fi.
         * [after]: once the run going on now is over.
         */
        fun enqueue(context: Context, rideId: String, force: Boolean = false, unmetered: Boolean = false, after: Boolean = false) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (unmetered) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequest.Builder(RoadDataWorker::class.java)
                .setConstraints(constraints)
                .setInputData(Data.Builder().putString(RIDE, rideId).putBoolean(FORCE, force).putBoolean(UNMETERED, unmetered).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            val name = (if (unmetered) "road-data-wifi-" else "road-data-") + rideId
            // A forced run replaces the waiting one; otherwise a ride already queued is left alone.
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    name,
                    if (force) ExistingWorkPolicy.REPLACE else if (after) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP,
                    request,
                )
        }
    }
}
