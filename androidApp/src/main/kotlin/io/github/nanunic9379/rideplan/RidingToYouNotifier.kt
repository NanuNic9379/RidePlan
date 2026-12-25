package io.github.nanunic9379.rideplan

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import io.github.nanunic9379.rideplan.live.NoticePhase
import io.github.nanunic9379.rideplan.live.RidingNotice
import io.github.nanunic9379.rideplan.live.RidingNoticeActions
import io.github.nanunic9379.rideplan.live.RidingToYou
import io.github.nanunic9379.rideplan.live.RidingToYouBus
import io.github.nanunic9379.rideplan.profile.Measures
import io.github.nanunic9379.rideplan.profile.unitsFor
import java.util.Locale

/**
 * One ongoing notification for each group member who navigates to this rider (#967): their name, the time and the
 * distance left, a bar for the part of the way covered. Sound and vibration only when it first appears; the updates are
 * silent. Not private: the text is what the rider chose to be told, but it holds no place, only a name and figures.
 */
object RidingToYouNotifier {
    const val CHANNEL = "riding_to_you"
    const val ACTION_SHOW = "io.github.nanunic9379.rideplan.SHOW_RIDING_TO_YOU"
    const val ACTION_MUTE = "io.github.nanunic9379.rideplan.MUTE_RIDING_TO_YOU"
    const val EXTRA_RIDER = "rider"

    /** Notification ids posted now, by rider key. */
    private val posted = HashMap<String, Int>()

    fun actions(context: Context): RidingNoticeActions {
        val app = context.applicationContext
        return RidingNoticeActions { notices -> runCatching { show(app, notices) } }
    }

    internal fun idOf(key: String): Int = 0x7d0000 or (key.hashCode() and 0xffff)

    private fun show(context: Context, notices: List<RidingNotice>) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val allowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val keep = if (allowed) notices.map { it.key }.toSet() else emptySet()
        posted.keys.filter { it !in keep }.forEach { manager.cancel(posted.remove(it)!!) }
        if (!allowed || notices.isEmpty()) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.ride_to_you_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val units = RideDetectionRuntime.store(context).data.settings.unitsFor(Locale.getDefault().country)
        val comma = Measures.decimalComma(Locale.getDefault().language)
        val icon = runCatching { ContextCompat.getDrawable(context, R.mipmap.ic_launcher)?.toBitmap(128, 128) }.getOrNull()
        for (n in notices) {
            val id = idOf(n.key)
            posted[n.key] = id
            val name = n.name
            val builder = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_nav_notification)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(showIntent(context, n.key, id))
            icon?.let(builder::setLargeIcon)
            if (n.phase == NoticePhase.ARRIVED) {
                builder.setContentTitle(context.getString(R.string.ride_to_you_arrived, name))
            } else {
                val minutes = RidingToYou.etaMinutes(n.etaSeconds)
                builder.setContentTitle(
                    if (minutes != null) context.getString(R.string.ride_to_you_title, name, minutes)
                    else context.getString(R.string.ride_to_you_title_no_eta, name),
                )
                builder.setContentText(context.getString(R.string.ride_to_you_text, Measures.shortDistance(n.distanceM.toDouble(), units, comma)))
                builder.setProgress(100, (n.progress * 100).toInt().coerceIn(0, 100), false)
                builder.addAction(0, context.getString(R.string.ride_to_you_show), showIntent(context, n.key, id))
                builder.addAction(0, context.getString(R.string.ride_to_you_mute), muteIntent(context, n.key, id))
            }
            manager.notify(id, builder.build())
        }
    }

    private fun showIntent(context: Context, key: String, id: Int): PendingIntent = PendingIntent.getActivity(
        context, id,
        Intent(context, MainActivity::class.java).setAction(ACTION_SHOW).putExtra(EXTRA_RIDER, key)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun muteIntent(context: Context, key: String, id: Int): PendingIntent = PendingIntent.getBroadcast(
        context, id,
        Intent(ACTION_MUTE).setComponent(ComponentName(context, RidingToYouMuteReceiver::class.java)).putExtra(EXTRA_RIDER, key),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** "Mute for this ride": silences the notification of that rider until they stop riding to this rider. Only the app can send it. */
class RidingToYouMuteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != RidingToYouNotifier.ACTION_MUTE) return
        val key = intent.getStringExtra(RidingToYouNotifier.EXTRA_RIDER) ?: return
        RidingToYouBus.mute(key)
        val id = RidingToYouNotifier.idOf(key)
        context.getSystemService(NotificationManager::class.java)?.cancel(id)
    }
}
