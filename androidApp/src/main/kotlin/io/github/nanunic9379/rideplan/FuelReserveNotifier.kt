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
import io.github.nanunic9379.rideplan.profile.pendingReserveNotices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The notice that the tank is probably at the reserve (#878). Off until the rider turns it on for the bike; sent once
 * per tank; looked for after a ride is recorded and when the app opens, never while navigating. The text has no
 * figures and no place: a notice on a lock screen is seen by others. Everything is computed on the phone.
 */
object FuelReserveNotifier {
    private const val CHANNEL = "fuel_reserve"
    private const val ID = 0x7e5e
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun check(context: Context) {
        val app = context.applicationContext
        scope.launch {
            val store = RideDetectionRuntime.store(app)
            if (store.data.bikes.none { it.reserveNotification }) return@launch
            if (NavigationService.navigationActive) return@launch
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return@launch
            var due = false
            store.update { data ->
                val (ids, updated) = data.pendingReserveNotices()
                due = ids.isNotEmpty()
                updated
            }
            if (due) runCatching { post(app) }
        }
    }

    private fun post(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.fuel_reserve_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = context.getString(R.string.fuel_reserve_text)
        manager.notify(
            ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_nav_notification)
                .setContentTitle(context.getString(R.string.fuel_reserve_title))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .build(),
        )
    }
}
