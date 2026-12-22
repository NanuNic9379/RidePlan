package io.github.nanunic9379.rideplan

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.nanunic9379.rideplan.personal.maintenanceNoticeText
import io.github.nanunic9379.rideplan.profile.MaintenanceNotice
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.ReminderLevel
import io.github.nanunic9379.rideplan.profile.pendingMaintenanceNotices
import io.github.nanunic9379.rideplan.profile.snoozeMaintenance
import io.github.nanunic9379.rideplan.profile.unitsFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Notices of the maintenance list (#611). They are looked for when a ride has been recorded and
 * when the app opens, never while navigating, and only if the rider turned them on. Everything is
 * computed on the phone; each notice is sent once per item and starting point (see
 * pendingMaintenanceNotices in the profile code), and "Remind me after 500 km" quiets one item.
 */
object MaintenanceNotifier {
    private const val CHANNEL = "maintenance"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun check(context: Context) {
        val app = context.applicationContext
        scope.launch {
            val store = RideDetectionRuntime.store(app)
            if (!store.data.settings.maintenanceNotifications) return@launch
            if (NavigationService.navigationActive) return@launch
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return@launch
            var notices = emptyList<MaintenanceNotice>()
            store.update { data ->
                val (found, updated) = data.pendingMaintenanceNotices(store.time())
                notices = found
                updated
            }
            if (notices.isEmpty()) return@launch
            val units = store.data.settings.unitsFor(java.util.Locale.getDefault().country)
            notices.forEach { runCatching { post(app, it, maintenanceNoticeText(it, units)) } }
        }
    }

    private fun post(context: Context, notice: MaintenanceNotice, text: io.github.nanunic9379.rideplan.personal.MaintenanceNoticeText) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.maintenance_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val id = ("${notice.bikeId}:${notice.task.name}").hashCode()
        val immutable = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            immutable,
        )
        val snooze = PendingIntent.getBroadcast(
            context, id,
            Intent(context, MaintenanceActionReceiver::class.java)
                .setAction(MaintenanceActionReceiver.SNOOZE)
                .putExtra(MaintenanceActionReceiver.BIKE, notice.bikeId)
                .putExtra(MaintenanceActionReceiver.TASK, notice.task.name)
                .putExtra(MaintenanceActionReceiver.NOTIFICATION, id),
            immutable,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle(text.title)
            .setContentText(text.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(if (notice.level == ReminderLevel.DUE) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_LOW)
            .addAction(0, context.getString(R.string.maintenance_open), open)
            .addAction(0, text.snooze, snooze)
            .build()
        manager.notify(id, n)
    }
}

/** "Remind me after 500 km" on a maintenance notice: the item stays quiet until the odometer moves that far. */
class MaintenanceActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SNOOZE) return
        val bike = intent.getStringExtra(BIKE) ?: return
        val task = runCatching { MaintenanceTask.valueOf(intent.getStringExtra(TASK).orEmpty()) }.getOrNull() ?: return
        RideDetectionRuntime.store(context).update { it.snoozeMaintenance(bike, task) }
        context.getSystemService(NotificationManager::class.java)?.cancel(intent.getIntExtra(NOTIFICATION, 0))
    }

    companion object {
        const val SNOOZE = "io.github.nanunic9379.rideplan.MAINTENANCE_SNOOZE"
        const val BIKE = "bike"
        const val TASK = "task"
        const val NOTIFICATION = "notification"
    }
}
