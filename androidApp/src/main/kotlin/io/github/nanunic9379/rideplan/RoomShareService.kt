package io.github.nanunic9379.rideplan

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon

/**
 * Sharing the position with a ride group outside navigation (#617): a foreground service of type
 * location with an ongoing notification (room, end time, Stop, Prolong). It reads the position
 * only while the rider is sharing, hands each fix to the app's hub (which decides what leaves the
 * phone: nothing in a private zone, the area only for the rider who chose it) and stops with the
 * sharing. It never restarts by itself: a killed app ends the sharing. No Google services.
 */
class RoomShareService : Service() {
    private val locations by lazy { getSystemService(LocationManager::class.java) }
    private val listeners = mutableListOf<LocationListener>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { onStopRequested?.invoke(); return finish() }
            ACTION_EXTEND -> { onExtendRequested?.invoke(); return START_NOT_STICKY }
        }
        val notice = current ?: return finish()
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(this, notice), type)
        } catch (e: Exception) {
            // Location permission withdrawn, or started from the background: nothing is shared.
            onStartFailed?.invoke()
            return finish()
        }
        listen()
        return START_NOT_STICKY
    }

    private fun finish(): Int {
        stopListening()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        return START_NOT_STICKY
    }

    /** The app was swiped away: sharing ends with it, nothing keeps sending in the dark. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        onStopRequested?.invoke()
        finish()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        stopListening()
        super.onDestroy()
    }

    @SuppressLint("MissingPermission")
    private fun listen() {
        if (listeners.isNotEmpty()) return
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            val listener = LocationListener { loc -> if (loc.hasAccuracy() && loc.accuracy <= MAX_ACCURACY_M) onFix?.invoke(loc.toFix()) }
            if (runCatching { locations.requestLocationUpdates(provider, UPDATE_MS, 0f, listener, Looper.getMainLooper()) }.isSuccess) {
                listeners += listener
            }
        }
    }

    private fun stopListening() {
        listeners.forEach { l -> runCatching { locations.removeUpdates(l) } }
        listeners.clear()
    }

    private fun Location.toFix() = Fix(
        LatLon(latitude, longitude),
        elapsedRealtimeNanos / 1_000_000L,
        speed.takeIf { hasSpeed() }?.toDouble(),
        bearing.takeIf { hasBearing() }?.toDouble(),
        accuracy.takeIf { hasAccuracy() }?.toDouble(),
        altitude.takeIf { hasAltitude() },
    )

    /** What the notification says: the room and the wall-clock time the sharing ends. */
    class Notice(val room: String, val endsAtWallMs: Long)

    companion object {
        private const val CHANNEL = "room_share"
        private const val NOTIFICATION_ID = 617
        private const val REMINDER_CHANNEL = "room_share_reminder"
        private const val REMINDER_ID = 618
        private const val ACTION_STOP = "io.github.nanunic9379.rideplan.ROOM_SHARE_STOP"
        private const val ACTION_EXTEND = "io.github.nanunic9379.rideplan.ROOM_SHARE_EXTEND"
        private const val UPDATE_MS = 15_000L
        private const val MAX_ACCURACY_M = 200f

        @Volatile
        private var current: Notice? = null

        /** A fix to hand to the hub. */
        @Volatile
        var onFix: ((Fix) -> Unit)? = null

        /** The Stop action of the notification, or the app swiped away. */
        @Volatile
        var onStopRequested: (() -> Unit)? = null

        /** The Prolong action of the notification. */
        @Volatile
        var onExtendRequested: (() -> Unit)? = null

        /** The system refused to start the service: the app ends the sharing it had begun. */
        @Volatile
        var onStartFailed: (() -> Unit)? = null

        /** Starts the service, or updates its notification (also after a prolong). */
        fun show(context: Context, notice: Notice) {
            val app = context.applicationContext
            val running = current != null
            current = notice
            // A prolonged sharing no longer ends soon: the reminder goes away with the old end time.
            app.getSystemService(NotificationManager::class.java)?.cancel(REMINDER_ID)
            if (running) {
                app.getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification(app, notice))
            } else {
                runCatching { ContextCompat.startForegroundService(app, Intent(app, RoomShareService::class.java)) }
                    .onFailure { current = null; onStartFailed?.invoke() }
            }
        }

        fun hide(context: Context) {
            val app = context.applicationContext
            val wasRunning = current != null
            current = null
            if (!wasRunning) return
            app.stopService(Intent(app, RoomShareService::class.java))
            app.getSystemService(NotificationManager::class.java)?.apply { cancel(NOTIFICATION_ID); cancel(REMINDER_ID) }
        }

        /**
         * "Your sharing ends in 5 minutes" (#617), with "+1 hour" while the rule allows it. It gives
         * itself up after the 5 minutes, when the sharing has ended anyway.
         */
        fun remind(context: Context, room: String, canExtend: Boolean) {
            val app = context.applicationContext
            val manager = app.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(REMINDER_CHANNEL, app.getString(R.string.room_share_reminder_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val open = app.packageManager.getLaunchIntentForPackage(app.packageName)?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val extend = PendingIntent.getService(app, 12, Intent(app, RoomShareService::class.java).setAction(ACTION_EXTEND), flags)
            val builder = NotificationCompat.Builder(app, REMINDER_CHANNEL)
                .setSmallIcon(R.drawable.ic_nav_notification)
                .setContentTitle(app.getString(R.string.room_share_reminder_title))
                .setContentText(app.getString(R.string.room_share_reminder_text, room))
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setTimeoutAfter(io.github.nanunic9379.rideplan.live.RoomSharePolicy.REMINDER_BEFORE_END_MS)
                .apply { if (open != null) setContentIntent(PendingIntent.getActivity(app, 10, open, flags)) }
            if (canExtend) builder.addAction(0, app.getString(R.string.room_share_notification_extend), extend)
            runCatching { manager.notify(REMINDER_ID, builder.build()) }
        }

        private fun notification(context: Context, notice: Notice): Notification {
            val manager = context.getSystemService(NotificationManager::class.java)
            // Creating it again only renames it, so it follows the app language.
            manager?.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.room_share_channel), NotificationManager.IMPORTANCE_LOW),
            )
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val stop = PendingIntent.getService(context, 11, Intent(context, RoomShareService::class.java).setAction(ACTION_STOP), flags)
            val extend = PendingIntent.getService(context, 12, Intent(context, RoomShareService::class.java).setAction(ACTION_EXTEND), flags)
            val ends = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(notice.endsAtWallMs))
            return NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_nav_notification)
                .setContentTitle(context.getString(R.string.room_share_notification_title))
                .setContentText(context.getString(R.string.room_share_notification_text, notice.room, ends))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setShowWhen(false)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .apply { if (open != null) setContentIntent(PendingIntent.getActivity(context, 10, open, flags)) }
                .addAction(0, context.getString(R.string.room_share_notification_stop), stop)
                .addAction(0, context.getString(R.string.room_share_notification_extend), extend)
                .build()
        }
    }
}
