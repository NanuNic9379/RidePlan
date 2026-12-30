package io.github.nanunic9379.rideplan

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.telecom.TelecomManager
import android.telephony.SmsManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.nanunic9379.rideplan.nav.EmergencyOutcome
import io.github.nanunic9379.rideplan.nav.EmergencyRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The phone side of the crash alert (#229, #310): the alarm, the SMS and the calls, all from this
 * phone, no server. Emergency numbers are only dialled for the rider to confirm: Android lets
 * ordinary apps call them only that way.
 */
class EmergencyActions(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: MediaPlayer? = null
    private var calls: Job? = null

    private fun has(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private val telephony get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    /** Loud alarm, vibration and a notification that opens the app over the lock screen; null stops it. */
    fun alarm(title: String?, text: String?, cancelAction: PendingIntent? = null) {
        stopAlarm()
        if (title == null) return
        if (Build.VERSION.SDK_INT >= 27) {
            (context as? Activity)?.setShowWhenLocked(true)
            (context as? Activity)?.setTurnScreenOn(true)
        }
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        player = uri?.let { u ->
            runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    setDataSource(context, u)
                    isLooping = true
                    prepare()
                    start()
                }
            }.getOrNull()
        }
        vibrator()?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 400), 0))
        notify(title, text, cancelAction)
    }

    /** The sound and the vibration stop, the notification with its cancel button stays: it stops the calls too. */
    fun silence() {
        player?.runCatching { stop(); release() }
        player = null
        vibrator()?.cancel()
    }

    private fun stopAlarm() {
        silence()
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        if (Build.VERSION.SDK_INT >= 27) {
            (context as? Activity)?.setShowWhenLocked(false)
            (context as? Activity)?.setTurnScreenOn(false)
        }
    }

    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)

    private fun notify(title: String, text: String?, cancelAction: PendingIntent?) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, title, NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
        val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(context, 7, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(pending)
            .setFullScreenIntent(pending, true)
            .apply { if (cancelAction != null) addAction(0, context.getString(R.string.auto_ride_crash_cancel), cancelAction) }
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, n) }
    }

    /**
     * Texts everyone at once, then calls them in order on speaker until one answers. One after the other, each message
     * with no signal would hold back the first call by half a minute. The calls go on by themselves: see [awaitCalls].
     */
    suspend fun send(request: EmergencyRequest): EmergencyOutcome {
        val text = request.sms
        val results = if (text == null) emptyList() else coroutineScope { request.contacts.map { c -> async { texted(c.phone, text) } }.awaitAll() }
        val calling = request.call && telephony && has(Manifest.permission.CALL_PHONE) && request.contacts.isNotEmpty()
        if (calling) {
            calls?.cancel()
            calls = scope.launch { callInTurn(request.contacts.map { it.phone }) }
        }
        return EmergencyOutcome(results.count { it }, results.count { !it }, calling)
    }

    /** Until the calls of the last [send] are over: whoever closes this before stops them. */
    suspend fun awaitCalls() {
        calls?.join()
    }

    fun stopCalls() {
        calls?.cancel()
        calls = null
    }

    fun dial(number: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** How a message is sent; another way in the tests. */
    internal var texting: suspend (phone: String, text: String) -> Boolean = ::sms

    /** A message the phone cannot send at all is one that failed: the others and the calls go on. */
    private suspend fun texted(phone: String, text: String): Boolean = try {
        texting(phone, text)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private suspend fun sms(phone: String, text: String): Boolean {
        if (!telephony || !has(Manifest.permission.SEND_SMS)) return false
        val manager = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java)
        else @Suppress("DEPRECATION") SmsManager.getDefault()
        manager ?: return false
        val parts = manager.divideMessage(text)
        val action = "${context.packageName}.EMERGENCY_SMS_SENT.${java.util.UUID.randomUUID()}"
        val results = CompletableDeferred<Boolean>()
        var left = parts.size
        var ok = true
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (resultCode != Activity.RESULT_OK) ok = false
                if (--left == 0) results.complete(ok)
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        return try {
            val sentIntents = ArrayList(parts.indices.map { i ->
                PendingIntent.getBroadcast(context, i, Intent(action).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE)
            })
            runCatching { manager.sendMultipartTextMessage(phone, null, parts, sentIntents, null) }.getOrElse { return false }
            // No answer from the radio: count it as sent, it may still go.
            withTimeoutOrNull(30_000) { results.await() } ?: true
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    /**
     * One call at a time: on the Bluetooth intercom when one is connected, otherwise on speaker
     * (the phone is on the handlebar, out of reach of the ear). Android does not tell an app when the other side answers:
     * a call that ends within [SHORT_CALL_MS] (refused, unreachable, nobody there) moves on to
     * the next contact, a longer one is taken as answered.
     */
    @SuppressLint("MissingPermission")
    private suspend fun callInTurn(numbers: List<String>) {
        val telecom = context.getSystemService(TelecomManager::class.java) ?: return
        val canWatch = has(Manifest.permission.READ_PHONE_STATE)
        // Without READ_PHONE_STATE the end of a call cannot be seen: only the first contact is called (#907).
        for (number in EmergencyCallPlan.numbers(numbers, canWatch)) {
            val extras = Bundle().apply { putBoolean(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, !intercom()) }
            if (runCatching { telecom.placeCall(Uri.fromParts("tel", number, null), extras) }.isFailure) continue
            val started = withTimeoutOrNull(START_MS) { while (!inCall(telecom)) delay(250) } != null
            if (!started) continue
            if (!canWatch) return
            val from = SystemClock.elapsedRealtime()
            while (inCall(telecom)) delay(500)
            if (SystemClock.elapsedRealtime() - from >= SHORT_CALL_MS) return
            delay(2000)
        }
    }

    /** A Bluetooth headset or intercom that can carry a call: Android sends the call there. */
    private fun intercom(): Boolean {
        val audio = context.getSystemService(AudioManager::class.java) ?: return false
        val types = buildSet {
            add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
            if (Build.VERSION.SDK_INT >= 31) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
        return audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in types }
    }

    @SuppressLint("MissingPermission")
    private fun inCall(telecom: TelecomManager): Boolean =
        if (has(Manifest.permission.READ_PHONE_STATE)) runCatching { telecom.isInCall }.getOrDefault(false) else false

    fun close() {
        stopCalls()
        stopAlarm()
    }

    companion object {
        private const val CHANNEL = "emergency"
        private const val NOTIFICATION_ID = 7229
        private const val START_MS = 10_000L
        private const val SHORT_CALL_MS = 25_000L

        /** What the alert needs: calls, SMS, knowing when a call ends; the notification on 13+. */
        val PERMISSIONS: Array<String> = buildList {
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()
        val REQUIRED = listOf(Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE)
    }
}
