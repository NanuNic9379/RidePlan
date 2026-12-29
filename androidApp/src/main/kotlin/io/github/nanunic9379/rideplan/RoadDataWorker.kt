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

    fun set(rideId: String, value: RoadDataStatus) = status.update { it + (rideId to value) }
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
        try {
            val download = withContext(Dispatchers.IO) {
                // After a restart of the phone this may run before the app is opened (#1031).
                runCatching { router.removeDamaged() }
                router.publishedAreas(points, fuel)?.let { router.plan(it, points, fuel = fuel) }
            }
            // No data for this ride, or a whole region (before grid cells): nothing to do in the background.
            if (download == null || download is RegionDownload) return Result.success()
            val missing = download.bytes
            if (missing <= 0) {
                withContext(Dispatchers.IO) { runCatching { router.hold(holder, points, fuel) } }
                RoadDataBoard.set(rideId, RoadDataStatus.Ready)
                return Result.success()
            }
            val free = router.freeBytes()
            // "Download now" ignores the mobile-data limit, never the free-space check.
            val verdict = AutoData.plan(
                settings.autoRoadData || force, metered = !force && metered(app), settings.autoOnMobile,
                settings.wifiOnly && !force, missing, free,
            )
            when (verdict) {
                AutoData.Plan.READY -> RoadDataBoard.set(rideId, RoadDataStatus.Ready)
                AutoData.Plan.MANUAL -> RoadDataBoard.set(rideId, RoadDataStatus.Manual)
                AutoData.Plan.NO_SPACE -> RoadDataBoard.set(rideId, RoadDataStatus.NoSpace(missing, free))
                AutoData.Plan.WAIT_WIFI -> {
                    RoadDataBoard.set(rideId, RoadDataStatus.WaitingForWifi(missing))
                    enqueue(app, rideId, force = false, unmetered = true)
                }
                AutoData.Plan.DOWNLOAD -> {
                    val job = currentCoroutineContext().job
                    var last = -1
                    RoadDataBoard.set(rideId, RoadDataStatus.Downloading(0, missing))
                    val progress = { done: Long ->
                        val percent = (done * 100 / missing).toInt().coerceIn(0, 100)
                        if (percent != last) {
                            last = percent
                            RoadDataBoard.set(rideId, RoadDataStatus.Downloading(done, missing))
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
                    RoadDataBoard.set(rideId, RoadDataStatus.Ready)
                }
            }
            return Result.success()
        } catch (e: RouteException) {
            if (e.error == RouteError.NO_SPACE) {
                RoadDataBoard.set(rideId, RoadDataStatus.NoSpace(0, router.freeBytes()))
                return Result.success()
            }
            return if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.success()
        } catch (e: java.io.IOException) {
            return if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.success()
        } finally {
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
        private const val CHANNEL = "road_data"
        const val NOTIFICATION_ID = 418
        private const val MAX_ATTEMPTS = 3

        private fun metered(context: Context): Boolean =
            context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false

        /**
         * Fetches the road data of saved ride [rideId] now, or when the network allows. [force]
         * ("Download now"): whatever the network, still not without room. [unmetered]: only on Wi-Fi.
         */
        fun enqueue(context: Context, rideId: String, force: Boolean = false, unmetered: Boolean = false) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (unmetered) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequest.Builder(RoadDataWorker::class.java)
                .setConstraints(constraints)
                .setInputData(Data.Builder().putString(RIDE, rideId).putBoolean(FORCE, force).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            val name = (if (unmetered) "road-data-wifi-" else "road-data-") + rideId
            // A forced run replaces the waiting one; otherwise a ride already queued is left alone.
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(name, if (force) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
        }
    }
}
