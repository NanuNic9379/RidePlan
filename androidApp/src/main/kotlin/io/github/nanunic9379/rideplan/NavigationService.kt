package io.github.nanunic9379.rideplan

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.nanunic9379.rideplan.nav.NavNotice

/**
 * Keeps navigation going with the screen off or another app open (#65). A foreground service of
 * type location with an ongoing notification (next turn, what is left, Stop): while it runs,
 * Android keeps delivering GPS fixes to the navigation and lets the voice speak. It does not read
 * the position itself, and it runs only from Navigate to Exit, the finish or the idle pause.
 * No Google services: the F-Droid build is the same.
 *
 * It also holds the media button of a headset or intercom while navigating, when the rider turned
 * voice commands on (#227): a press opens the microphone, also with the screen off. The button is
 * held only while this service runs and released as soon as it stops.
 */
class NavigationService : Service() {
    private var buttons: MediaSession? = null
    private val main = Handler(Looper.getMainLooper())
    private var waitingSecondPress: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onDestroy() {
        releaseButton()
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** Holds the media button when a press is wanted, lets it go otherwise. */
    private fun applyButton() {
        if (voiceButton == null) {
            releaseButton()
            return
        }
        if (buttons != null) return
        val session = MediaSession(this, "RidePlan voice")
        session.setCallback(object : MediaSession.Callback() {
            override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean = onKey(mediaButtonIntent)
        })
        // Playing, so that the system sends the button here and not to a stopped player.
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT)
                .setState(PlaybackState.STATE_PLAYING, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build(),
        )
        session.isActive = true
        buttons = session
    }

    private fun releaseButton() {
        waitingSecondPress?.let(main::removeCallbacks)
        waitingSecondPress = null
        buttons?.let { runCatching { it.isActive = false }; runCatching { it.release() } }
        buttons = null
    }

    private fun onKey(intent: Intent): Boolean {
        val config = voiceButton ?: return false
        val key = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        if (key == null) return false
        val toggle = key.keyCode == KeyEvent.KEYCODE_HEADSETHOOK || key.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
            key.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY || key.keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE
        if (!toggle && key.keyCode != KeyEvent.KEYCODE_MEDIA_NEXT) return false
        // Both the press and the release arrive: act on the press only, once.
        if (key.action != KeyEvent.ACTION_DOWN || key.repeatCount > 0) return true
        when {
            key.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT -> RidePlanMediaSessionListener.skipNext()
            !config.doublePress -> config.onPress()
            waitingSecondPress != null -> {
                main.removeCallbacks(waitingSecondPress!!)
                waitingSecondPress = null
                config.onPress()
            }
            else -> {
                // A single press stays with the music; the second one within the window is ours.
                val single = Runnable {
                    waitingSecondPress = null
                    RidePlanMediaSessionListener.togglePlayback()
                }
                waitingSecondPress = single
                main.postDelayed(single, DOUBLE_PRESS_MS)
            }
        }
        return true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            onStopRequested?.invoke()
            hide(this)
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP_SHARING) {
            // Only sharing stops (#199): navigation and the notification go on.
            onStopSharingRequested?.invoke()
            return START_NOT_STICKY
        }
        val notice = current
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        try {
            // Always called after startForegroundService, also when the notice is already gone.
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(this, notice ?: NavNotice("", "", "", "")), type)
        } catch (e: Exception) {
            // Location permission withdrawn, or started from the background: navigation goes on
            // while the app is on screen, as before #65.
            stopSelf()
            return START_NOT_STICKY
        }
        if (notice == null) {
            navigationActive = false
            stopSelf()
        } else {
            navigationActive = true
            applyButton()
        }
        return START_NOT_STICKY
    }

    /** The app was swiped away from the recent apps: navigation ends with it. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        onStopRequested?.invoke()
        hide(this)
        super.onTaskRemoved(rootIntent)
    }

    /** What a press of the headset media button does (#227). */
    class VoiceButtonConfig(val onPress: () -> Unit, val doublePress: Boolean)

    companion object {
        private const val DOUBLE_PRESS_MS = 450L
        private const val CHANNEL = "navigation"
        private const val NOTIFICATION_ID = 65
        private const val ACTION_STOP = "io.github.nanunic9379.rideplan.STOP_NAVIGATION"
        private const val ACTION_STOP_SHARING = "io.github.nanunic9379.rideplan.STOP_SHARING"

        /** What the notification shows; null when navigation is not running in the background. */
        @Volatile
        private var current: NavNotice? = null

        /** Lets automatic ride detection pause GPS and sensors while navigation records the ride. */
        @Volatile
        var navigationActive: Boolean = false
            private set

        /** The headset media button while navigating; null when it is off or navigation is not running (#227). */
        @Volatile
        private var voiceButton: VoiceButtonConfig? = null
        private var instance: NavigationService? = null

        /** Holds (or lets go of) the headset media button, now if the service already runs. */
        fun setVoiceButton(config: VoiceButtonConfig?) {
            voiceButton = config
            instance?.applyButton()
        }

        /** The Stop action of the notification, or the app swiped away. */
        @Volatile
        var onStopRequested: (() -> Unit)? = null

        /** The "Stop sharing" action of the notification (#199); null while the position is not shared. */
        @Volatile
        var onStopSharingRequested: (() -> Unit)? = null

        /** Starts the service, or updates its notification when it already runs. */
        fun show(context: Context, notice: NavNotice) {
            val app = context.applicationContext
            val running = current != null
            current = notice
            navigationActive = true
            if (running) {
                app.getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification(app, notice))
            } else {
                runCatching { ContextCompat.startForegroundService(app, Intent(app, NavigationService::class.java)) }
                    .onFailure { current = null }
            }
        }

        fun hide(context: Context) {
            val app = context.applicationContext
            val wasRunning = current != null
            current = null
            navigationActive = false
            if (!wasRunning) return
            app.stopService(Intent(app, NavigationService::class.java))
            app.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }

        private fun notification(context: Context, notice: NavNotice): Notification {
            val manager = context.getSystemService(NotificationManager::class.java)
            // Low importance: no sound and no pop-up, the voice already speaks. Creating it again
            // only renames it, so it follows the app language.
            manager?.createNotificationChannel(NotificationChannel(CHANNEL, notice.channel.ifEmpty { "Navigation" }, NotificationManager.IMPORTANCE_LOW))
            val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val stop = PendingIntent.getService(
                context, 1, Intent(context, NavigationService::class.java).setAction(ACTION_STOP), flags,
            )
            return NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_nav_notification)
                .setContentTitle(notice.title)
                .setContentText(notice.text.ifEmpty { null })
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setShowWhen(false)
                .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .apply { if (open != null) setContentIntent(PendingIntent.getActivity(context, 0, open, flags)) }
                .addAction(0, notice.stop.ifEmpty { "Stop" }, stop)
                .apply {
                    // While the position is shared with the ride group (#199): always one tap away.
                    notice.stopSharing?.let { label ->
                        val stopSharing = PendingIntent.getService(
                            context, 2, Intent(context, NavigationService::class.java).setAction(ACTION_STOP_SHARING), flags,
                        )
                        addAction(0, label, stopSharing)
                    }
                }
                .build()
        }
    }
}
