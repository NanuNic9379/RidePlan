package io.github.nanunic9379.rideplan.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.nanunic9379.rideplan.MainActivity
import io.github.nanunic9379.rideplan.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit

/** A user-requested APK download that survives the app UI and process going away. */
class UpdateDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val requested = inputData.toRelease() ?: return Result.failure(errorData(UpdateError.OTHER, "missing release"))
        return try {
            ensureChannel(applicationContext)
            setForeground(foregroundInfo(applicationContext, null))
            val newest = withContext(Dispatchers.IO) { runCatching { GithubUpdater.latestNewer(applicationContext, UpdateStore.channel(applicationContext)) }.getOrNull() } ?: requested
            var lastProgress = -1
            val apk = withContext(Dispatchers.IO) {
                GithubUpdater.download(applicationContext, newest) { progress ->
                    if (progress != null && progress != lastProgress) {
                        lastProgress = progress
                        setProgressAsync(workDataOf(KEY_PROGRESS to progress))
                        runCatching {
                            NotificationManagerCompat.from(applicationContext).notify(
                                PROGRESS_NOTIFICATION_ID,
                                progressNotification(applicationContext, progress),
                            )
                        }
                    }
                }
            }
            UpdateStore.saveDownloaded(applicationContext, newest, apk)
            runCatching { showReadyNotification(applicationContext, newest) }
            Result.success(workDataOf(KEY_APK_PATH to apk.absolutePath, KEY_TAG to newest.tag))
        } catch (error: UpdateException) {
            failed(error.reason, error.detail)
        } catch (error: IOException) {
            if (runAttemptCount < MAX_NETWORK_ATTEMPTS) Result.retry()
            else failed(UpdateError.NETWORK, error.javaClass.simpleName)
        } catch (error: Exception) {
            failed(UpdateError.OTHER, error.message ?: error.javaClass.simpleName)
        }
    }

    private fun failed(reason: UpdateError, detail: String?): Result {
        runCatching { showFailureNotification(applicationContext) }
        return Result.failure(errorData(reason, detail))
    }

    private fun foregroundInfo(context: Context, progress: Int?): ForegroundInfo {
        val notification = progressNotification(context, progress)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                PROGRESS_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(PROGRESS_NOTIFICATION_ID, notification)
        }
    }

    private fun progressNotification(context: Context, progress: Int?): android.app.Notification =
        NotificationCompat.Builder(context, UpdateCheckWorker.CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle(context.getString(R.string.update_download_title))
            .setContentText(
                progress?.let { context.getString(R.string.update_download_progress, it) }
                    ?: context.getString(R.string.update_download_text),
            )
            .setProgress(100, progress ?: 0, progress == null)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .build()

    private fun showReadyNotification(context: Context, release: ReleaseInfo) {
        ensureChannel(context)
        val openApp = PendingIntent.getActivity(
            context,
            READY_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, UpdateCheckWorker.CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle(context.getString(R.string.update_ready_title, release.versionName))
            .setContentText(context.getString(R.string.update_ready_text))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .addAction(R.drawable.ic_nav_notification, context.getString(R.string.update_ready_action), openApp)
            .build()
        NotificationManagerCompat.from(context).cancel(PROGRESS_NOTIFICATION_ID)
        NotificationManagerCompat.from(context).cancel(FAILURE_NOTIFICATION_ID)
        NotificationManagerCompat.from(context).notify(READY_NOTIFICATION_ID, notification)
    }

    private fun showFailureNotification(context: Context) {
        ensureChannel(context)
        val openApp = PendingIntent.getActivity(
            context,
            FAILURE_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, UpdateCheckWorker.CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle(context.getString(R.string.update_download_failed))
            .setContentText(context.getString(R.string.update_download_retry))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .addAction(R.drawable.ic_nav_notification, context.getString(R.string.update_ready_action), openApp)
            .build()
        NotificationManagerCompat.from(context).notify(FAILURE_NOTIFICATION_ID, notification)
    }

    companion object {
        const val UNIQUE_WORK = "download-app-update"
        const val KEY_PROGRESS = "progress"
        const val KEY_APK_PATH = "apk_path"
        const val KEY_TAG = "release_tag"
        internal const val ACTION_DOWNLOAD = "io.github.nanunic9379.rideplan.action.DOWNLOAD_UPDATE"
        internal const val KEY_RELEASE_TAG = "release_tag"
        internal const val KEY_APK_NAME = "apk_name"
        internal const val KEY_APK_URL = "apk_url"
        internal const val KEY_SHA256 = "sha256"
        internal const val KEY_SIZE = "size"
        internal const val KEY_VERSION_CODE = "version_code"
        internal const val KEY_CHANNEL = "channel"
        private const val PROGRESS_NOTIFICATION_ID = 35
        internal const val READY_NOTIFICATION_ID = 36
        private const val FAILURE_NOTIFICATION_ID = 37
        private const val MAX_NETWORK_ATTEMPTS = 3

        fun enqueue(context: Context, release: ReleaseInfo) {
            val request = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
                .setInputData(release.toData())
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_WORK, ExistingWorkPolicy.KEEP, request)
        }

        internal fun ReleaseInfo.toData(): Data = Data.Builder()
            .putString(KEY_RELEASE_TAG, tag)
            .putString(KEY_APK_NAME, apkName)
            .putString(KEY_APK_URL, apkUrl)
            .putString(KEY_SHA256, sha256)
            .putLong(KEY_SIZE, size)
            .putInt(KEY_VERSION_CODE, versionCode)
            .putString(KEY_CHANNEL, channel.name)
            .build()

        private fun Data.toRelease(): ReleaseInfo? {
            val tag = getString(KEY_RELEASE_TAG) ?: return null
            val name = getString(KEY_APK_NAME) ?: return null
            val url = getString(KEY_APK_URL) ?: return null
            val sha = getString(KEY_SHA256) ?: return null
            val size = getLong(KEY_SIZE, -1L)
            val code = getInt(KEY_VERSION_CODE, 0).takeIf { it > 0 } ?: UpdateRules.versionCodeFromTag(tag) ?: return null
            return ReleaseInfo(tag, name, url, sha, size, versionCode = code, channel = UpdateChannel.parse(getString(KEY_CHANNEL)) ?: UpdateChannel.BETA)
        }

        internal fun intent(context: Context, release: ReleaseInfo): Intent =
            Intent(context, UpdateDownloadReceiver::class.java).setAction(ACTION_DOWNLOAD).apply {
                putExtra(KEY_RELEASE_TAG, release.tag)
                putExtra(KEY_APK_NAME, release.apkName)
                putExtra(KEY_APK_URL, release.apkUrl)
                putExtra(KEY_SHA256, release.sha256)
                putExtra(KEY_SIZE, release.size)
                putExtra(KEY_VERSION_CODE, release.versionCode)
                putExtra(KEY_CHANNEL, release.channel.name)
            }

        private fun errorData(error: UpdateError, detail: String?): Data = workDataOf(
            KEY_ERROR to error.name,
            KEY_ERROR_DETAIL to detail,
        )

        internal const val KEY_ERROR = "error"
        internal const val KEY_ERROR_DETAIL = "error_detail"

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                    NotificationChannel(
                        UpdateCheckWorker.CHANNEL,
                        context.getString(R.string.update_notification_channel),
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ),
                )
            }
        }
    }
}

/** Starts the durable download directly from the update-available notification. */
class UpdateDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != UpdateDownloadWorker.ACTION_DOWNLOAD) return
        val tag = intent.getStringExtra(UpdateDownloadWorker.KEY_RELEASE_TAG) ?: return
        val release = ReleaseInfo(
            tag = tag,
            apkName = intent.getStringExtra(UpdateDownloadWorker.KEY_APK_NAME) ?: return,
            apkUrl = intent.getStringExtra(UpdateDownloadWorker.KEY_APK_URL) ?: return,
            sha256 = intent.getStringExtra(UpdateDownloadWorker.KEY_SHA256) ?: return,
            size = intent.getLongExtra(UpdateDownloadWorker.KEY_SIZE, -1L),
            versionCode = intent.getIntExtra(UpdateDownloadWorker.KEY_VERSION_CODE, 0).takeIf { it > 0 } ?: UpdateRules.versionCodeFromTag(tag) ?: return,
            channel = UpdateChannel.parse(intent.getStringExtra(UpdateDownloadWorker.KEY_CHANNEL)) ?: UpdateChannel.BETA,
        )
        NotificationManagerCompat.from(context).cancel(UpdateCheckWorker.NOTIFICATION_ID)
        UpdateDownloadWorker.enqueue(context, release)
    }
}
