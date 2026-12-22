package io.github.nanunic9379.rideplan

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.nanunic9379.rideplan.social.DailyCheck
import io.github.nanunic9379.rideplan.social.NostrService
import io.github.nanunic9379.rideplan.social.RelayPool
import io.github.nanunic9379.rideplan.social.SocialData
import io.github.nanunic9379.rideplan.social.SocialStore
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The daily check of followed rides (#160), only after the rider turns it on in the Nostr
 * settings. WorkManager runs it about once a day on an unmetered network (Wi-Fi), at a random
 * time. It asks each relay once for all followed rides (#161), never changes a ride, and posts a
 * notice when a followed ride has a version it has not told about yet. The rules are in [DailyCheck].
 */
class FollowedRidesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        val social = socialStore(app)
        when (DailyCheck.decide(social.data, NavigationService.navigationActive, notificationsAllowed(app))) {
            DailyCheck.Decision.STOP -> { cancel(app); return Result.success() }
            DailyCheck.Decision.LATER -> return Result.retry()
            DailyCheck.Decision.RUN -> Unit
        }
        val profile = RideDetectionRuntime.store(app)
        val service = NostrService(social, profile, null, relayPool(social))
        val found = runCatching { service.checkFollowed() }.getOrElse { return Result.retry() }
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val notified = prefs.all.mapNotNull { (k, v) -> (v as? Int)?.let { k to it } }.toMap()
        val fresh = DailyCheck.toNotify(found, notified)
        if (fresh.isEmpty()) return Result.success()
        val names = fresh.mapNotNull { f -> profile.data.rides.firstOrNull { it.id == f.savedId }?.name }
        if (runCatching { post(app, fresh.size, names.firstOrNull()) }.isSuccess) {
            prefs.edit().apply { fresh.forEach { putInt(it.savedId, it.version) } }.apply()
        }
        return Result.success()
    }

    private fun post(context: Context, count: Int, name: String?) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.followed_rides_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val open = PendingIntent.getActivity(
            context, NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = if (count == 1 && name != null) context.getString(R.string.followed_rides_one, name)
        else context.getString(R.string.followed_rides_many, count)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle(context.getString(R.string.followed_rides_title))
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val WORK_NAME = "followed-rides-check"
        private const val PREFS = "followed_rides_notified"
        private const val CHANNEL = "followed_rides"
        private const val NOTIFICATION_ID = 161

        fun notificationsAllowed(context: Context): Boolean =
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        /** nostr.json read-only: the app writes it, the check only reads the settings and followed rides. */
        fun socialStore(context: Context): SocialStore {
            val file = File(context.filesDir, "nostr.json")
            return SocialStore(read = { file.takeIf { it.exists() }?.readText() }, write = { })
        }

        /** The pool for relay traffic: through the SOCKS proxy when the rider set one (#161). */
        fun relayPool(social: SocialStore): RelayPool = RelayPool(
            OkHttpRelayTransport(proxy = { proxyOf(social.data) }),
            proxied = { social.data.proxyEnabled },
        )

        /** Null when off; throws when on but unusable, so nothing is sent directly. */
        fun proxyOf(data: SocialData) = if (!data.proxyEnabled) null else checkNotNull(data.relayProxy) { "Relay proxy address is not valid" }

        /** Schedules or cancels the check to match the settings; safe to call often. */
        fun sync(context: Context, data: SocialData) {
            val work = WorkManager.getInstance(context.applicationContext)
            if (!data.dailyCheck || !data.enabled || !notificationsAllowed(context)) {
                work.cancelUniqueWork(WORK_NAME)
                return
            }
            val delay = DailyCheck.initialDelayMinutes(Math.random())
            val request = PeriodicWorkRequest.Builder(
                FollowedRidesWorker::class.java,
                DailyCheck.PERIOD_HOURS, TimeUnit.HOURS,
                DailyCheck.FLEX_HOURS, TimeUnit.HOURS,
            )
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .setInitialDelay(delay, TimeUnit.MINUTES)
                .build()
            work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        }
    }
}
