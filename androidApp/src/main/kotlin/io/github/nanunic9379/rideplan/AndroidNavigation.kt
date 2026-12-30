package io.github.nanunic9379.rideplan

import io.github.nanunic9379.rideplan.nav.EmergencyOutcome
import io.github.nanunic9379.rideplan.nav.EmergencyRequest
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.location.LocationManagerCompat
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import io.github.nanunic9379.rideplan.log.DirRecordingFiles
import io.github.nanunic9379.rideplan.log.MotionSamples
import io.github.nanunic9379.rideplan.log.MotionSink
import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.nav.NavNotice
import io.github.nanunic9379.rideplan.nav.NavigationPlatform
import io.github.nanunic9379.rideplan.nav.NowPlayingInfo
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.ZtlMemory
import kotlinx.coroutines.CompletableDeferred

/**
 * Navigation on Android (#5): GPS from LocationManager (no Google services, so the F-Droid
 * build works the same), the phone's TextToSpeech with navigation audio (it goes to a
 * Bluetooth intercom and lowers the music), screen kept on. With the screen off or another app
 * open, [NavigationService] keeps it going (#65); location stops at Exit.
 *
 * Create it in the activity's onCreate: the permission request must be registered there.
 */
class AndroidNavigation(
    private val activity: ComponentActivity,
    private val reroute: suspend (ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions, ztl: ZtlMemory) -> Ride?,
    /** The Stop action of the notification, or the app swiped away (#65). */
    private val onStopRequested: () -> Unit = {},
    /** The rider chose the offline voice model also where the phone has a recognizer (#227). */
    private val preferVoiceModel: () -> Boolean = { false },
    private val turnWords: (io.github.nanunic9379.rideplan.route.TurnSign, String?) -> String? = { _, _ -> null },
) : NavigationPlatform {
    override val nowPlaying get() = MediaSessionBridge.current
    override fun observeNowPlaying(enabled: Boolean) = MediaSessionBridge.navigationActive(enabled)
    override fun toggleNowPlaying() = RidePlanMediaSessionListener.togglePlayback()
    override fun skipNowPlaying() = RidePlanMediaSessionListener.skipNext()
    /** Voice commands (#227): recognition on the phone only; null when the phone has no on-device recognizer. */
    private var micAnswer: ((Boolean) -> Unit)? = null
    private val micRequest = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micAnswer?.invoke(granted)
        micAnswer = null
    }
    private val voiceLazy = lazy {
        AndroidVoiceInput(activity, preferVoiceModel) { answer -> micAnswer = answer; micRequest.launch(Manifest.permission.RECORD_AUDIO) }
    }
    private val voice by voiceLazy
    override val voiceInput: io.github.nanunic9379.rideplan.nav.VoiceInput? get() = if (AndroidVoiceInput.available(activity)) voice else null
    override fun listeningTone() = warningSound()

    override fun setVoiceButton(onPress: (() -> Unit)?, doublePress: Boolean) =
        NavigationService.setVoiceButton(onPress?.let { NavigationService.VoiceButtonConfig(it, doublePress) })

    override fun setStopSharing(onStop: (() -> Unit)?) {
        NavigationService.onStopSharingRequested = onStop
    }

    /** What to do when the voice finishes an utterance, by utterance id (#227). */
    private val whenDone = java.util.concurrent.ConcurrentHashMap<String, () -> Unit>()

    override fun speakThen(text: String, onDone: () -> Unit) {
        if (stoppedOutside) return
        if (tts == null) startVoice()
        val id = "nav-${System.nanoTime()}"
        whenDone[id] = onDone
        if (ttsReady) say(text, id) else { queued = text; queuedId = id }
    }
    private var pending: CompletableDeferred<Boolean>? = null
    private val permissionRequest = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.keys.any { it == Manifest.permission.ACCESS_FINE_LOCATION || it == Manifest.permission.ACCESS_COARSE_LOCATION }) {
            // A request that came back refused without the system saying "ask again" is a refusal for good (#846).
            val blocked = !granted() && !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION)
            activity.getSharedPreferences("navigation", Context.MODE_PRIVATE).edit().putBoolean("location_blocked", blocked).apply()
        }
        pending?.complete(granted())
        pending = null
    }
    // Lazy: system services are not available before the activity's onCreate.
    private val locations by lazy { activity.getSystemService(LocationManager::class.java) }
    private val audio by lazy { activity.getSystemService(AudioManager::class.java) }
    private val power by lazy { activity.getSystemService(PowerManager::class.java) }
    private val locationListeners = mutableMapOf<String, LocationListener>()
    private var lastLocationElapsedNanos = 0L
    private var receivedGpsFix = false
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var queued: String? = null
    private var queuedId: String? = null
    private var tone: ToneGenerator? = null

    override fun shouldExplainBatteryOptimization(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || power?.isIgnoringBatteryOptimizations(activity.packageName) == true) return false
        val preferences = activity.getSharedPreferences("navigation", Context.MODE_PRIVATE)
        if (preferences.getBoolean("battery_prompt_shown", false)) return false
        // Remember the offer even if the rider dismisses it; navigation remains usable either way.
        preferences.edit().putBoolean("battery_prompt_shown", true).apply()
        return true
    }

    override fun openBatteryOptimizationSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val requestExemption = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${activity.packageName}")
        }
        val settingsPage = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        runCatching { activity.startActivity(requestExemption) }
            .onFailure { runCatching { activity.startActivity(settingsPage) } }
    }

    override fun openBatteryHelp() {
        runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://dontkillmyapp.com/"))) }
    }

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val focus: AudioFocusRequest? = if (Build.VERSION.SDK_INT >= 26) {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build()
    } else null

    private fun granted(): Boolean = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(activity, it) == PackageManager.PERMISSION_GRANTED }

    override fun locationGranted(): Boolean = granted()

    override fun elapsedMs(): Long = SystemClock.elapsedRealtime()

    override fun locationServicesOn(): Boolean = locations?.let { LocationManagerCompat.isLocationEnabled(it) } ?: true

    // Only what the last request itself answered counts (#846): a dialog dismissed, an expired "Only this time" or a revoke in Settings leave it unset.
    override fun locationPermissionBlocked(): Boolean {
        val preferences = activity.getSharedPreferences("navigation", Context.MODE_PRIVATE)
        if (granted()) {
            if (preferences.getBoolean("location_blocked", false)) preferences.edit().putBoolean("location_blocked", false).apply()
            return false
        }
        return preferences.getBoolean("location_blocked", false)
    }

    // Plain settings page, no Google resolution dialog: the F-Droid flavour has no Play services.
    override fun openLocationSettings(): Boolean =
        runCatching { activity.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }.isSuccess

    override fun openAppSettings(): Boolean =
        runCatching { activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}"))) }.isSuccess

    /** Asked once per screen: on Android 13+ the navigation notification (#65) needs it. */
    private var askedNotifications = false

    private fun mustAskNotifications(): Boolean = Build.VERSION.SDK_INT >= 33 && !askedNotifications &&
        ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    override suspend fun requestLocation(): Boolean {
        val notifications = mustAskNotifications()
        if (granted() && !notifications) return true
        askedNotifications = true
        val asked = buildList {
            if (!granted()) addAll(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            // Without it guidance still works in the background, only the notification is hidden.
            if (notifications) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val wait = CompletableDeferred<Boolean>().also { pending = it }
        permissionRequest.launch(asked.toTypedArray())
        return wait.await()
    }

    @SuppressLint("MissingPermission")
    override fun lastKnownPosition(): LatLon? {
        if (!granted() || locations == null) return null
        return runCatching {
            locations.getProviders(true)
                .mapNotNull { locations.getLastKnownLocation(it) }
                .maxByOrNull { it.time }
                ?.let { LatLon(it.latitude, it.longitude) }
        }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    override fun startLocation(onFix: (Fix) -> Unit) {
        stopLocation()
        stoppedOutside = false
        if (!granted() || locations == null) return
        fixMs = 1000L
        val providers = locations.getProviders(true)
        val activeProviders = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { it in providers }
        if (activeProviders.isEmpty()) return

        lastLocationElapsedNanos = 0L
        receivedGpsFix = false
        val nowElapsedNanos = SystemClock.elapsedRealtimeNanos()
        // A recent accurate fix makes the map useful while the receiver obtains a new GNSS fix.
        val cached = activeProviders.mapNotNull { provider ->
            runCatching { locations.getLastKnownLocation(provider) }.getOrNull()
                ?.takeIf { isUsable(it) && nowElapsedNanos - it.elapsedRealtimeNanos in 0..MAX_CACHED_LOCATION_AGE_NANOS }
        }.maxByOrNull { it.elapsedRealtimeNanos }
        cached?.let {
            lastLocationElapsedNanos = it.elapsedRealtimeNanos
            onFix(it.toFix())
        }

        activeProviders.forEach { provider ->
            val l = LocationListener { loc ->
                if (!isUsable(loc, provider)) return@LocationListener
                // Network fixes help during acquisition only; once GNSS is ready, keep its
                // more precise updates and stop spending power on the network provider.
                if (provider == LocationManager.NETWORK_PROVIDER && receivedGpsFix) return@LocationListener
                if (loc.elapsedRealtimeNanos <= lastLocationElapsedNanos) return@LocationListener
                if (provider == LocationManager.GPS_PROVIDER) {
                    receivedGpsFix = true
                    locationListeners.remove(LocationManager.NETWORK_PROVIDER)?.let { networkListener ->
                        locations.removeUpdates(networkListener)
                    }
                }
                lastLocationElapsedNanos = loc.elapsedRealtimeNanos
                onFix(loc.toFix())
            }
            runCatching { locations.requestLocationUpdates(provider, fixMs, 0f, l, Looper.getMainLooper()) }
                .onSuccess { locationListeners[provider] = l }
        }
    }

    private var fixMs = 1000L

    /** Battery saver (#172): the same listener asked again replaces its request with the new interval. */
    @SuppressLint("MissingPermission")
    override fun setFixInterval(ms: Long) {
        if (ms == fixMs) return
        fixMs = ms
        if (locationListeners.isEmpty()) return
        if (!granted() || locations == null) return
        locationListeners.forEach { (provider, listener) ->
            runCatching { locations.requestLocationUpdates(provider, ms, 0f, listener, Looper.getMainLooper()) }
        }
    }

    override fun batteryLevel(): io.github.nanunic9379.rideplan.nav.BatteryLevel? {
        // A sticky broadcast: read without registering a receiver.
        val status = activity.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val level = status.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
        val scale = status.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        val plugged = status.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) != 0
        return io.github.nanunic9379.rideplan.nav.BatteryLevel(level * 100 / scale, plugged)
    }

    /** The battery saver lets the screen sleep: the navigation shows over the lock screen when it wakes (#172). */
    private var overLock = false

    override fun showOverLockScreen(on: Boolean) {
        overLock = on
        if (Build.VERSION.SDK_INT >= 27) activity.setShowWhenLocked(on)
    }

    @Suppress("DEPRECATION")
    override fun wakeScreen() {
        val pm = power ?: return
        if (pm.isInteractive) return
        // FLAG_KEEP_SCREEN_ON, set again by the session, keeps it on once the screen is lit.
        runCatching {
            pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "RidePlan:turn",
            ).apply { setReferenceCounted(false) }.acquire(WAKE_HOLD_MS)
        }
    }

    private val sensors by lazy { activity.getSystemService(SensorManager::class.java) }
    private var motion: MotionListener? = null

    override fun startMotion(into: MotionSink): Boolean {
        motion?.let { return it.into === into }
        val manager = sensors ?: return false
        val gyro = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) ?: return false
        val accel = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return false
        val l = MotionListener(into)
        manager.registerListener(l, gyro, MotionSamples.SENSOR_PERIOD_US)
        manager.registerListener(l, accel, MotionSamples.SENSOR_PERIOD_US)
        motion = l
        // The sensors keep reporting with the screen off only while the CPU is awake (#229).
        wake = power?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RidePlan:motion")?.apply {
            setReferenceCounted(false)
            acquire(12 * 60 * 60 * 1000L)
        }
        return true
    }

    /** The ride recording (#296 A6): filesDir/recording, private and outside every backup. */
    override val recordings by lazy { recordingFiles(activity) }

    override fun stopMotion() {
        motion?.let { sensors?.unregisterListener(it) }
        motion = null
        wake?.takeIf { it.isHeld }?.release()
        wake = null
    }

    private var wake: PowerManager.WakeLock? = null

    /** Crash alert (#229, #310): alarm, SMS and calls. */
    val emergency = EmergencyActions(activity)
    override fun emergencyAlarm(title: String?, text: String?) {
        emergency.alarm(title, text)
        // Stopping the alarm takes the lock-screen permission away: the battery saver still needs it (#172).
        if (title == null && overLock && Build.VERSION.SDK_INT >= 27) activity.setShowWhenLocked(true)
    }
    override suspend fun sendEmergency(request: EmergencyRequest): EmergencyOutcome = emergency.send(request)
    override fun stopEmergencyCalls() = emergency.stopCalls()
    override fun dial(number: String) = emergency.dial(number)

    /**
     * Turns the sensor events into one sample every 50 ms (#296): the mean turn rate (the
     * rotation summed over the window, divided by its length) and the mean specific force. Event
     * times are on the same clock as the fixes (elapsed realtime).
     */
    private class MotionListener(val into: MotionSink) : SensorEventListener {
        private val rot = DoubleArray(3)
        private val acc = DoubleArray(3)
        private var accN = 0
        private var lastGyroNs = 0L
        private var windowStartNs = 0L

        override fun onSensorChanged(event: SensorEvent) {
            val t = event.timestamp
            when (event.sensor.type) {
                Sensor.TYPE_GYROSCOPE -> {
                    if (lastGyroNs != 0L) {
                        val dt = (t - lastGyroNs) / 1e9
                        // A gap (sensor paused) is not a rotation.
                        if (dt in 0.0..0.2) for (k in 0..2) rot[k] += event.values[k] * dt
                    }
                    lastGyroNs = t
                    if (windowStartNs == 0L) windowStartNs = t
                    val span = (t - windowStartNs) / 1e9
                    if (span >= WINDOW_S) {
                        if (accN > 0) {
                            into.add(
                                t / 1_000_000,
                                (rot[0] / span).toFloat(), (rot[1] / span).toFloat(), (rot[2] / span).toFloat(),
                                (acc[0] / accN).toFloat(), (acc[1] / accN).toFloat(), (acc[2] / accN).toFloat(),
                            )
                        }
                        rot.fill(0.0); acc.fill(0.0); accN = 0
                        windowStartNs = t
                    }
                }
                Sensor.TYPE_ACCELEROMETER -> {
                    for (k in 0..2) acc[k] += event.values[k].toDouble()
                    accN++
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

        companion object {
            const val WINDOW_S = 1.0 / MotionSamples.RATE_HZ
        }
    }

    override fun stopLocation() {
        locationListeners.values.forEach { locations?.removeUpdates(it) }
        locationListeners.clear()
        lastLocationElapsedNanos = 0L
        receivedGpsFix = false
        tone?.release()
        tone = null
    }

    override fun speak(text: String) {
        if (stoppedOutside) return
        if (tts == null) startVoice()
        if (ttsReady) say(text) else { queued = text; queuedId = null }
    }

    override fun warningSound() {
        if (stoppedOutside) return
        if (tone == null) tone = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
        tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 250)
    }

    /** The last voice engine could not start; the system may say so before it is even created. */
    private var voiceFailed = false

    private fun startVoice() {
        voiceFailed = false
        val voice = createVoice()
        if (voiceFailed) runCatching { voice.shutdown() } else tts = voice
    }

    /** The voice engine starts asynchronously: the first text waits for it. */
    private fun createVoice(): TextToSpeech = TextToSpeech(activity) { status ->
        ttsReady = status == TextToSpeech.SUCCESS
        val text = queued
        val id = queuedId
        queued = null
        queuedId = null
        if (ttsReady) {
            tts?.setAudioAttributes(attributes)
            tts?.language = activity.resources.configuration.locales[0]
            text?.let { say(it, id ?: "nav-${System.nanoTime()}") }
        } else {
            id?.let { whenDone.remove(it) }
            // The next words try again.
            voiceFailed = true
            closeVoice()
        }
    }.apply {
        setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finished(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finished(utteranceId)
        })
    }

    private fun say(text: String, id: String = "nav-${System.nanoTime()}") {
        if (Build.VERSION.SDK_INT >= 26 && focus != null) audio?.requestAudioFocus(focus)
        if (tts?.speak(text, TextToSpeech.QUEUE_ADD, Bundle(), id) != TextToSpeech.ERROR) return
        // The engine is gone (closed by the system, or updated while riding) and does not come back by itself: a new one says it.
        releaseFocus()
        closeVoice()
        val now = SystemClock.elapsedRealtime()
        if (voiceLostMs.let { it != 0L && now - it < VOICE_RETRY_MS }) {
            whenDone.remove(id)
            return
        }
        voiceLostMs = now
        queued = text
        queuedId = id
        startVoice()
    }

    /** When a new voice engine was last started in place of one that was gone: not over and over on a phone whose engine is broken. */
    private var voiceLostMs = 0L

    private fun closeVoice() {
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
    }

    /** The voice is done with an utterance (the engine calls this off the main thread). */
    private fun finished(utteranceId: String?) {
        releaseFocus()
        val next = utteranceId?.let { id -> whenDone.remove(id) } ?: return
        activity.runOnUiThread(next)
    }

    private fun releaseFocus() {
        if (Build.VERSION.SDK_INT >= 26 && focus != null && tts?.isSpeaking != true) audio?.abandonAudioFocusRequest(focus)
    }

    override fun stopSpeaking() {
        // What was waiting for the end of the speech is dropped with it: nobody listens after a stop.
        whenDone.clear()
        tts?.stop()
        queued = null
        queuedId = null
        releaseFocus()
    }

    override fun keepScreenOn(on: Boolean) {
        if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /** Stopped from the notification: no new notification until navigation starts again. */
    private var stoppedOutside = false

    override fun background(notice: NavNotice?) {
        if (notice == null || stoppedOutside) {
            NavigationService.hide(activity)
        } else {
            NavigationService.onStopRequested = ::stopFromOutside
            NavigationService.show(activity, notice)
        }
    }

    /**
     * Stop in the notification: GPS and voice stop at once, as the screen may be in the
     * background, where Compose does not run until the app is opened again.
     */
    private fun stopFromOutside() {
        stoppedOutside = true
        stopLocation()
        stopSpeaking()
        NavigationService.hide(activity)
        onStopRequested()
    }

    override suspend fun reroute(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride? =
        reroute.invoke(ride, from, heading, stops, options, ztl)

    private var ztl = ZtlMemory()

    override fun ztlMemory(memory: ZtlMemory) {
        ztl = memory
    }

    override fun turnText(sign: io.github.nanunic9379.rideplan.route.TurnSign, street: String?): String? = turnWords(sign, street)

    /** Frees the voice engine; call it when the activity is destroyed. */
    fun close() {
        stopLocation()
        stopMotion()
        emergency.close()
        NavigationService.hide(activity)
        NavigationService.onStopRequested = null
        NavigationService.setVoiceButton(null)
        NavigationService.onStopSharingRequested = null
        // The microphone and the intercom route never outlive the screen (#227).
        if (voiceLazy.isInitialized()) voice.cancel()
        VoskModelCache.close()
        closeVoice()
    }

    private companion object {
        /** The wake lock only lights the screen; the window flag then keeps it on. */
        const val WAKE_HOLD_MS = 5_000L
        const val VOICE_RETRY_MS = 10_000L
        /** A cached fix only seeds the map: it has to be good. */
        const val MAX_LOCATION_ACCURACY_M = 40f
        /** GNSS fixes while navigating: urban canyons often give 40-100 m, still better than no fix. */
        const val MAX_GNSS_ACCURACY_M = 100f
        /** Until the first fix arrives anything this good (network included) is better than a blank map. */
        const val MAX_FIRST_FIX_ACCURACY_M = 200f
        const val MAX_CACHED_LOCATION_AGE_NANOS = 30_000_000_000L
    }

    private fun Location.toFix() = Fix(
        point = LatLon(latitude, longitude),
        // Monotonic clock: the wall clock can jump while riding.
        timeMs = elapsedRealtimeNanos / 1_000_000,
        speedMps = if (hasSpeed()) speed.toDouble() else null,
        bearing = if (hasBearing()) bearing.toDouble() else null,
        accuracyM = if (hasAccuracy()) accuracy.toDouble() else null,
        altitudeM = if (hasAltitude()) altitude else null,
    )

    private fun isUsable(location: Location): Boolean =
        location.hasAccuracy() && location.accuracy <= MAX_LOCATION_ACCURACY_M

    private fun isUsable(location: Location, provider: String): Boolean {
        if (!location.hasAccuracy()) return false
        val limit = when {
            lastLocationElapsedNanos == 0L -> MAX_FIRST_FIX_ACCURACY_M
            provider == LocationManager.GPS_PROVIDER -> MAX_GNSS_ACCURACY_M
            else -> MAX_LOCATION_ACCURACY_M
        }
        return location.accuracy <= limit
    }
}

/** The folder of the ride recording files (#296 A6, #344) in the app's private storage. */
fun recordingFiles(context: Context) = DirRecordingFiles(java.io.File(context.filesDir, "recording"))
