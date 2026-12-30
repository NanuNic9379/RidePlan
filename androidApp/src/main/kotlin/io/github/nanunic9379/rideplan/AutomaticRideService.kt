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
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.nanunic9379.rideplan.log.DirRecordingFiles
import io.github.nanunic9379.rideplan.log.MotionSamples
import io.github.nanunic9379.rideplan.log.MotionSink
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.RideRecording
import io.github.nanunic9379.rideplan.log.TrackRecorder
import io.github.nanunic9379.rideplan.nav.CrashDetector
import io.github.nanunic9379.rideplan.nav.EmergencyRequest
import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.nav.buildRecordedTrack
import io.github.nanunic9379.rideplan.nav.emergencyTexts
import io.github.nanunic9379.rideplan.personal.BackgroundRestart
import io.github.nanunic9379.rideplan.personal.BackgroundRideRecord
import io.github.nanunic9379.rideplan.personal.DetectionNotice
import io.github.nanunic9379.rideplan.personal.DetectionPlan
import io.github.nanunic9379.rideplan.profile.countsOdometer
import io.github.nanunic9379.rideplan.profile.migrateOdometerOnly
import io.github.nanunic9379.rideplan.profile.withOdometerCounting
import io.github.nanunic9379.rideplan.profile.RideOdometer
import io.github.nanunic9379.rideplan.profile.countOdometer
import io.github.nanunic9379.rideplan.profile.countOdometerLive
import io.github.nanunic9379.rideplan.profile.liveRideNear
import io.github.nanunic9379.rideplan.profile.settleOdometerLive
import io.github.nanunic9379.rideplan.personal.DetectionPower
import io.github.nanunic9379.rideplan.personal.DetectionRestart
import io.github.nanunic9379.rideplan.personal.MovementEvent
import io.github.nanunic9379.rideplan.personal.FixPreRoll
import io.github.nanunic9379.rideplan.personal.RideMovement
import io.github.nanunic9379.rideplan.personal.groundSpeedMps
import io.github.nanunic9379.rideplan.personal.saveBackgroundOuting
import io.github.nanunic9379.rideplan.personal.RideDetectionStatus
import io.github.nanunic9379.rideplan.personal.SensingMode
import io.github.nanunic9379.rideplan.profile.EmergencyContact
import io.github.nanunic9379.rideplan.profile.emergencyPlace
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.widget.HomeWidgets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Shared process state: the service and the activity must update the same profile instance.
 *
 * The two always-on settings (#391) live here, in the app's private preferences and outside every
 * backup: automatic ride recording ([enabled]) and crash detection outside navigation
 * ([crashEnabled]). Each stays on, across swipes, process deaths and reboots, until the rider turns
 * it off.
 */
object RideDetectionRuntime {
    private const val PREFS = "automatic_ride_detection"
    private const val ENABLED = "enabled"
    private const val CRASH = "crash_enabled"
    private const val CONSENTED = "consented"
    @Volatile private var profile: ProfileStore? = null
    @Volatile var actions: io.github.nanunic9379.rideplan.personal.RideDetectionActions? = null

    fun store(context: Context): ProfileStore = profile ?: synchronized(this) {
        profile ?: createStore(context.applicationContext).also { profile = it }
    }

    fun attach(store: ProfileStore) { profile = store }
    fun enabled(context: Context): Boolean = prefs(context).getBoolean(ENABLED, false)
    fun crashEnabled(context: Context): Boolean = prefs(context).getBoolean(CRASH, false)
    fun consented(context: Context): Boolean = prefs(context).getBoolean(CONSENTED, false)
    fun setConsented(context: Context) { prefs(context).edit().putBoolean(CONSENTED, true).apply() }
    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(ENABLED, enabled).apply()
        if (!enabled) actions?.update(false, RideDetectionStatus.OFF)
        refreshNotice(context)
    }
    fun setCrashEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(CRASH, enabled).apply()
        actions?.updateCrash(enabled)
        refreshNotice(context)
    }

    /** What the background service has to do now: each setting on its own, crashes only with a contact to warn. */
    fun plan(context: Context): DetectionPlan {
        migrateOdometerOnly(context)
        val data = store(context).data
        // The odometer count is its own switch (#610); like the other settings it needs the consent first.
        return DetectionPlan.of(enabled(context), crashEnabled(context), data.settings.emergency, countOdometer = data.countsOdometer && consented(context))
    }

    /**
     * The removed "odometer only" setting (#573, #610): the odometer of the default bike stays on and
     * saving rides is turned off, as it behaved. Old backups restore the flag, so it runs every time.
     */
    private fun migrateOdometerOnly(context: Context) {
        val store = store(context)
        if (!store.data.settings.detectionOdometerOnly) return
        val wasOn = enabled(context)
        store.update { it.migrateOdometerOnly(wasOn) }
        if (wasOn) {
            prefs(context).edit().putBoolean(ENABLED, false).apply()
            actions?.update(false, RideDetectionStatus.OFF)
        }
    }

    fun hasLocation(context: Context): Boolean =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    /** "Allow all the time": before Android 10 every location permission was. */
    fun hasBackgroundLocation(context: Context): Boolean = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun notificationsAllowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** How the service may come back with nobody in the app (boot, update, killed). */
    fun restart(context: Context): DetectionRestart =
        BackgroundRestart.decide(plan(context).running, hasLocation(context), hasBackgroundLocation(context), Build.VERSION.SDK_INT)

    /** Says next to the switches what is missing (#391); the activity calls it again on every resume. */
    fun refreshNotice(context: Context) {
        val a = actions ?: return
        a.updateNotice(
            DetectionNotice.of(
                running = plan(context).running,
                location = hasLocation(context),
                notifications = notificationsAllowed(context),
                backgroundLocation = hasBackgroundLocation(context),
                sdk = Build.VERSION.SDK_INT,
            ),
        )
    }

    fun publish(active: Boolean, status: RideDetectionStatus) { actions?.update(active, status) }
    fun recordings(context: Context) = DirRecordingFiles(File(context.applicationContext.filesDir, "automatic_recording"))

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun createStore(context: Context): ProfileStore {
        val files = io.github.nanunic9379.rideplan.profile.ProfileFiles(context.filesDir)
        // One writer thread: the file is written off the main thread, the last state wins (#flush on the exits).
        val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "profile-writer").apply { isDaemon = true } }
        return ProfileStore(
            read = files::read,
            write = files::write,
            backup = { text -> files.setAside(text) },
            now = System::currentTimeMillis,
            fallbacks = files::fallbacks,
            executor = { task -> writer.execute(task) },
            afterWipe = files::deleteCopies,
            wipeExtras = { WipeLeftovers.clear(context) },
            wipePending = files::wipePending,
            markWipe = files::markWipe,
            extrasMarked = files::extrasPending,
            markExtras = files::markExtras,
        ).also { store ->
            // A later screen can tell the rider; for now the log is the only trace.
            store.recovery?.let { android.util.Log.w("ProfileStore", "profile file was damaged at start: $it") }
        }
    }
}

/**
 * The always-on background detection (#391): one foreground service, one GPS listener and one
 * sensor pipeline for two settings that can be switched on their own, the automatic ride recording
 * and the crash detection outside navigation.
 *
 * Battery: while the phone lies still it asks for a fix a minute and arms the significant-motion
 * sensor (a low-power hardware trigger); a fix at riding speed or the trigger ramps GPS up to every
 * 5 s ([DetectionPower]). The gyroscope and accelerometer run, at 20 Hz with a partial wake lock,
 * only during a movement, and only when crash detection or the lean statistics need them.
 *
 * While navigating, the navigation records and runs its own crash detector: this service rests, so
 * there is one detector at a time.
 *
 * Restarts: it is sticky and comes back after a reboot or an app update ([DetectionBootReceiver]).
 * Android 14+ throws when a location foreground service is started from the background without
 * ACCESS_BACKGROUND_LOCATION, and Android 11-13 starts it without location: BOOT_COMPLETED does not
 * lift that rule. With "Allow all the time" it starts by itself; otherwise a notification asks for
 * one tap, whose action starts it (a start from a notification is allowed). See [BackgroundRestart].
 */
class AutomaticRideService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val location by lazy { getSystemService(LocationManager::class.java) }
    private val sensors by lazy { getSystemService(SensorManager::class.java) }
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val files by lazy { RideDetectionRuntime.recordings(this) }
    private val sensing by lazy {
        DetectionPower(hasMotionTrigger = sensors?.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION) != null)
    }
    private var plan = DetectionPlan.OFF
    private var locationListener: LocationListener? = null
    private var listeningEveryMs = 0L
    private var listeningGps = true
    private var motionListener: SensorEventListener? = null
    private var motionTrigger: TriggerEventListener? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var recorder: TrackRecorder? = null
    private var motion: MotionSamples? = null
    private var raw: RideRecording? = null
    private var crash: CrashDetector? = null
    private var emergencyActions: EmergencyActions? = null
    private var crashJob: Job? = null
    /** Who was told of a crash in the alert going on: they are told too when the rider says to be fine. */
    private var warned: List<EmergencyContact> = emptyList()
    private var lastFix: Fix? = null
    /** The fixes just before a movement is detected: the road between leaving and the first fast fix (#609). */
    private val preRoll = FixPreRoll()
    /**
     * The life of the current movement (#502, #503): confirmed as a ride only at motorcycle-like
     * speed, ended and saved after a long stop, with the service armed again for the next ride.
     */
    private val movement = RideMovement()
    /** The movement was confirmed as riding: a ride is being recorded and/or watched for crashes. */
    private val confirmed get() = movement.phase == RideMovement.Phase.RIDING
    private var navigationPaused = false
    private var noSensors = false
    private var settings: io.github.nanunic9379.rideplan.profile.AppSettings? = null
    private var status = RideDetectionStatus.OFF
    private var started = false
    private val moving get() = movement.phase != RideMovement.Phase.STILL
    private val tick = object : Runnable {
        override fun run() {
            if (!started) return
            val next = RideDetectionRuntime.plan(this@AutomaticRideService)
            if (next != plan) {
                applyPlan(next)
                if (!next.running) return
            }
            syncNavigationState()
            val now = SystemClock.elapsedRealtime()
            if (!navigationPaused) handle(movement.onTick(now))
            if (!navigationPaused) applySensing(sensing.onTick(now, busy = moving || crashJob?.isActive == true))
            mainHandler.postDelayed(this, STATUS_TICK_MS)
        }
    }
    private val mainHandler by lazy { android.os.Handler(Looper.getMainLooper()) }
    private val motionSink = MotionSink { time, gx, gy, gz, ax, ay, az ->
        if (raw?.active == true) raw?.add(time, gx, gy, gz, ax, ay, az)
        else motion?.add(time, gx, gy, gz, ax, ay, az)
        if (crash?.onSample(time, gx, gy, gz, ax, ay, az) == true) onCrash()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        emergencyActions = EmergencyActions(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                // "Stop detection" in the notification: every setting off, until turned on again.
                RideDetectionRuntime.setEnabled(this, false)
                RideDetectionRuntime.store(this).update { it.withOdometerCounting(false) }
                RideDetectionRuntime.setCrashEnabled(this, false)
                if (!started) runCatching { startForegroundNow() }
                shutDown()
                return START_NOT_STICKY
            }
            ACTION_CRASH_CANCEL -> {
                crashJob?.cancel()
                emergencyActions?.close()
                crashJob = null
                val told = warned
                warned = emptyList()
                if (told.isNotEmpty()) scope.launch {
                    emergencyActions?.send(EmergencyRequest(told, emergencyTexts().allClear, call = false))
                }
                return START_STICKY
            }
        }
        val next = RideDetectionRuntime.plan(this)
        if (!next.running) {
            // A start through startForegroundService() still owes startForeground().
            if (!started && intent != null) runCatching { startForegroundNow() }
            plan = next
            shutDown()
            return START_NOT_STICKY
        }
        if (started) {
            runCatching { startForegroundNow() }
            applyPlan(next)
            return START_STICKY
        }
        // Restarted by the system after the process was killed: in the background, where Android
        // may refuse location (see the class comment). Ask for a tap instead of running blind.
        if (intent == null) {
            val decision = RideDetectionRuntime.restart(this)
            if (decision != DetectionRestart.START) {
                notifyPaused(this, decision)
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }
        try {
            startForegroundNow()
        } catch (_: Exception) {
            // Typically Android 14+ refusing a location service started from the background (#398):
            // the settings stay on, and the rider is told how to resume them.
            notifyPaused(this, RideDetectionRuntime.restart(this).takeIf { it != DetectionRestart.START } ?: DetectionRestart.TAP_TO_RESUME)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        getSystemService(NotificationManager::class.java)?.cancel(PAUSED_NOTIFICATION_ID)
        started = true
        // A ride the system cut short (service destroyed, app killed) is analysed and saved now.
        RideRecording.recoverPending(files)
        scope.launch { recoverPendingRide() }
        navigationPaused = NavigationService.navigationActive
        applyPlan(next)
        if (!navigationPaused) {
            sensing.start(SystemClock.elapsedRealtime())
            startLocation()
        }
        status = if (navigationPaused) RideDetectionStatus.NAVIGATION else RideDetectionStatus.WAITING
        publish()
        mainHandler.removeCallbacks(tick)
        mainHandler.postDelayed(tick, STATUS_TICK_MS)
        return START_STICKY
    }

    /** The app swiped away: navigation ends with it, so this service takes over again. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        mainHandler.postDelayed({
            if (started && navigationPaused && !NavigationService.navigationActive) {
                navigationPaused = false
                syncNavigationState(force = true)
            }
        }, 1_000L)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(tick)
        // The system stops the service in the middle of a ride: save what was recorded, do not lose the km (#609).
        if (confirmed && recorder != null) {
            // Only flush and seal the raw file here: building the track from up to ~430k samples is
            // too heavy for the main thread. The next service start finishes it (recoverPendingRide).
            val sealed = runCatching { raw?.seal() == true }.getOrDefault(false)
            if (!sealed) {
                // No raw file (little to analyse): save in memory data, but never wait long on main.
                runCatching { kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(DESTROY_WAIT_MS) { endMovement(wasRide = true) } } }
            }
        }
        stopLocation()
        RideDetectionRuntime.actions?.updateSpeed(null)
        stopMotion()
        disarmMotionTrigger()
        if (instance === this) instance = null
        emergencyActions?.close()
        scope.cancel()
        runCatching { RideDetectionRuntime.store(this).flush() }
        super.onDestroy()
    }

    /** Follows the settings: what to record, whether to watch for crashes, or nothing (then it stops). */
    private fun applyPlan(next: DetectionPlan) {
        val previous = plan
        plan = next
        movement.endAfterMs = next.restAfterMs
        settings = RideDetectionRuntime.store(this).data.settings
        crash = if (next.detectCrashes) crash ?: CrashDetector() else null
        if (!next.running) {
            shutDown()
            return
        }
        // Turned off during a ride: what was recorded is saved, the movement starts over.
        if (next.recordRides && recorder != null) keepRide = true
        val less = previous.recordRides && !next.recordRides || previous.followsRides && !next.followsRides
        if (less && recorder != null) {
            scope.launch { endMovement() }
        } else if (moving && !navigationPaused) {
            val wanted = next.needsSensors(settings?.leanStats == true)
            if (wanted && motionListener == null) startMotion()
            else if (!wanted && motionListener != null) stopMotion()
        }
        publish()
    }

    /**
     * "Delete all data": lets go of the ride in memory (recorder, raw file, motion samples) without
     * saving it, so nothing recorded before the wipe lands in the new profile.
     */
    private val saves = SaveGeneration()

    private fun discardRide() {
        saves.discard()
        stopMotion()
        val currentRaw = raw
        recorder = null
        motion = null
        raw = null
        movement.reset()
        runCatching { currentRaw?.discard() }
    }

    private fun shutDown() {
        started = false
        mainHandler.removeCallbacks(tick)
        scope.launch {
            endMovement()
            // A ride that ended just before may still be on its way to the profile: stopping would lose it.
            doneLock.withLock { }
            // Turned on again while the ride was being saved: the service goes on.
            if (started) {
                // Under a navigation that began meanwhile it rests: the GPS of before must not go on.
                if (navigationPaused) { stopLocation(); stopMotion(); disarmMotionTrigger() }
                return@launch
            }
            stopLocation()
            disarmMotionTrigger()
            status = RideDetectionStatus.OFF
            RideDetectionRuntime.publish(RideDetectionRuntime.enabled(this@AutomaticRideService), status)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startForegroundNow() {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.auto_ride_channel), NotificationManager.IMPORTANCE_LOW))
        val type = if (Build.VERSION.SDK_INT >= 29) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
    }

    private fun publish() {
        RideDetectionRuntime.publish(RideDetectionRuntime.enabled(this), if (plan.followsRides) status else RideDetectionStatus.OFF)
        if (started) getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification())
    }

    private fun notification(): Notification {
        val text = when {
            status == RideDetectionStatus.NAVIGATION ->
                getString(if (plan.followsRides) R.string.auto_ride_notification_navigation else R.string.detect_notification_navigation_crash)
            status == RideDetectionStatus.RECORDING -> getString(R.string.auto_ride_notification_recording)
            plan.followsRides && plan.detectCrashes -> getString(R.string.detect_notification_both)
            plan.detectCrashes -> getString(R.string.detect_notification_crash)
            else -> getString(R.string.auto_ride_notification_waiting)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this, 0, it, flags) }
        val stop = PendingIntent.getService(this, 1, Intent(this, AutomaticRideService::class.java).setAction(ACTION_STOP), flags)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .apply { if (open != null) setContentIntent(open) }
            .addAction(0, getString(R.string.auto_ride_notification_stop), stop)
            .build()
    }

    @SuppressLint("MissingPermission")
    private fun startLocation() {
        if (!RideDetectionRuntime.hasLocation(this) || location == null || locationListener != null) return
        listeningEveryMs = sensing.fixIntervalMs
        listeningGps = sensing.usesGps
        if (!listeningGps && startIdleWatch()) return
        listeningGps = true
        val listener = LocationListener { loc -> if (usable(loc)) onFix(loc.toFix()) }
        locationListener = listener
        runCatching { location.requestLocationUpdates(LocationManager.GPS_PROVIDER, listeningEveryMs, 0f, listener, Looper.getMainLooper()) }
            .onFailure { locationListener = null }
    }

    /**
     * Idle with the significant-motion sensor armed: no GPS. Passive fixes (other apps' GPS use) and
     * slow network fixes only watch for a riding speed; that, or the sensor, switches the GPS on.
     */
    @SuppressLint("MissingPermission")
    private fun startIdleWatch(): Boolean {
        val manager = location ?: return false
        val listener = LocationListener { loc ->
            if (loc.hasSpeed() && loc.speed >= DetectionPower.MOVING_MPS) {
                applySensing(sensing.onSpeed(SystemClock.elapsedRealtime(), loc.speed.toDouble()))
            }
        }
        val passive = runCatching {
            manager.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, DetectionPower.IDLE_FIX_MS, 0f, listener, Looper.getMainLooper())
        }.isSuccess
        val network = runCatching {
            manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, DetectionPower.IDLE_FIX_MS, 0f, listener, Looper.getMainLooper())
        }.isSuccess
        if (!passive && !network) {
            runCatching { manager.removeUpdates(listener) }
            return false
        }
        locationListener = listener
        return true
    }

    private fun stopLocation() {
        locationListener?.let { location?.removeUpdates(it) }
        locationListener = null
    }

    /** Slow while still, fast while something moves (#391). */
    private fun applySensing(mode: SensingMode) {
        if (navigationPaused || !started) return
        if (locationListener != null && (listeningGps != sensing.usesGps || (listeningGps && listeningEveryMs != sensing.fixIntervalMs))) {
            stopLocation()
            startLocation()
        }
        if (mode == SensingMode.IDLE) armMotionTrigger() else disarmMotionTrigger()
    }

    /** The significant-motion sensor: a one-shot hardware trigger that costs next to nothing while armed. */
    private fun armMotionTrigger() {
        if (motionTrigger != null) return
        val manager = sensors ?: return
        val sensor = manager.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION) ?: return
        val listener = object : TriggerEventListener() {
            override fun onTrigger(event: TriggerEvent?) {
                mainHandler.post {
                    motionTrigger = null
                    applySensing(sensing.onMotionTrigger(SystemClock.elapsedRealtime()))
                }
            }
        }
        if (runCatching { manager.requestTriggerSensor(listener, sensor) }.getOrDefault(false)) motionTrigger = listener
    }

    private fun disarmMotionTrigger() {
        val listener = motionTrigger ?: return
        motionTrigger = null
        val manager = sensors ?: return
        runCatching { manager.cancelTriggerSensor(listener, manager.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION)) }
    }

    private fun onFix(fix: Fix) {
        val speed = groundSpeedMps(lastFix, fix)
        lastFix = fix
        // The Ride Display editor stays locked while this says the bike moves (#641).
        RideDetectionRuntime.actions?.updateSpeed(speed.times(3.6))
        crash?.onFix(fix)
        applySensing(sensing.onSpeed(fix.timeMs, speed))
        val event = movement.onFix(fix)
        if (event == MovementEvent.STARTED) {
            prepareMovement()
            preRoll.before(fix).forEach { recorder?.add(it) }
        }
        // The fix that ends or drops a movement belongs to no ride.
        if (event != MovementEvent.ENDED && event != MovementEvent.DISCARDED && moving) {
            recorder?.add(fix)
            raw?.addFix(fix)
        }
        preRoll.add(fix)
        handle(event)
        countLive()
    }

    /** The current ride, by when it began (wall clock), and its km already on the odometer (#1006). */
    private var liveRide = 0L
    private var liveKm = 0

    /** Rides were being recorded when the current one began: it is saved also when the rider turns that off meanwhile. */
    private var keepRide = false

    /** The km of a confirmed ride go to the odometer while riding, a few at a time (#1006), and the reserve is looked at. */
    private fun countLive() {
        val km = recorder?.km?.toInt() ?: return
        if (!confirmed || km - liveKm < RideOdometer.LIVE_STEP_KM || !RideDetectionRuntime.consented(this)) return
        liveKm = km
        RideDetectionRuntime.store(this).update { it.countOdometerLive(liveRide, km.toDouble()) }
        FuelReserveNotifier.check(this)
        HomeWidgets.update(this)
    }

    /** Acts on what [RideMovement] decided: show the ride, drop what never became one, or save it. */
    private fun handle(event: MovementEvent) {
        when (event) {
            MovementEvent.CONFIRMED -> if (recorder != null) setStatus(RideDetectionStatus.RECORDING)
            MovementEvent.DISCARDED -> discardMovement()
            MovementEvent.ENDED -> scope.launch { endMovement(wasRide = true) }
            MovementEvent.NONE, MovementEvent.STARTED -> Unit
        }
    }

    /** A possible ride begins: the recorder when rides are recorded, the sensors when something needs them. */
    private fun prepareMovement() {
        // Read again at every movement: a lean setting changed while the service runs counts at once.
        val s = RideDetectionRuntime.store(this).data.settings.also { settings = it }
        if (plan.followsRides) {
            recorder = TrackRecorder()
            liveRide = System.currentTimeMillis()
            liveKm = 0
            keepRide = plan.recordRides
            // Counting km for the odometer needs the GPS only: no lean statistics, no raw recording.
            if (plan.recordRides) {
                motion = if (s.leanStats) MotionSamples() else null
                raw = if (s.leanStats || s.keepRawRide) RideRecording(files).also { it.begin() } else null
            }
        }
        noSensors = false
        if (plan.needsSensors(s.leanStats) && !startMotion()) noSensors = s.leanStats
    }

    private fun discardMovement() {
        stopMotion()
        raw?.discard()
        recorder = null
        motion = null
        raw = null
        movement.reset()
    }

    private fun setStatus(next: RideDetectionStatus) {
        if (status == next) return
        status = next
        publish()
    }

    private fun syncNavigationState(force: Boolean = false) {
        val shouldPause = navigationPaused || NavigationService.navigationActive
        if (!force && shouldPause == (status == RideDetectionStatus.NAVIGATION)) return
        if (shouldPause) {
            navigationPaused = true
            scope.launch {
                endMovement()
                // Navigation ended while the ride was being saved: detection is already back at work.
                if (!navigationPaused) return@launch
                stopLocation()
                stopMotion()
                disarmMotionTrigger()
                setStatus(RideDetectionStatus.NAVIGATION)
            }
        } else {
            navigationPaused = false
            sensing.start(SystemClock.elapsedRealtime())
            startLocation()
            setStatus(if (confirmed && recorder != null) RideDetectionStatus.RECORDING else RideDetectionStatus.WAITING)
        }
    }

    /** Guards the sealed recording ([RideRecording.DONE]): one analysis at a time, one file. Held until the ride is saved. */
    internal val doneLock = kotlinx.coroutines.sync.Mutex()

    /** Analyses and saves a ride left sealed by a service that was destroyed before it could (#609). */
    private suspend fun recoverPendingRide() = doneLock.withLock {
        if (files.size(RideRecording.DONE) == null) return@withLock
        val generation = saves.current()
        val s = RideDetectionRuntime.store(this).data.settings
        val ended = File(File(filesDir, "automatic_recording"), RideRecording.DONE).lastModified()
        val now = if (ended > 0) ended else System.currentTimeMillis()
        val stored = withContext(Dispatchers.Default) {
            val data = RideRecording.load(files) ?: return@withContext null
            val rec = TrackRecorder().also { r -> data.fixes.forEach(r::add) }
            val lean = if (s.leanStats) data.motion.takeIf { it.size > 0 }?.also { if (!data.complete) it.markTruncated() } else null
            buildRecordedTrack(rec, "", now, now, lean, noSensors = false, trimStillTail = true)
        }
        RideRecording.settle(files, s.keepRawRide)
        // Only a ride that was being recorded leaves a file.
        if (stored != null) persist(stored, generation, RideDetectionRuntime.store(this).data.liveRideNear(stored.startedAt), keep = true)
    }

    /** The movement is over: a confirmed recorded ride is saved, everything else is let go. */
    private suspend fun endMovement(wasRide: Boolean = confirmed) {
        stopMotion()
        val generation = saves.current()
        val currentRecorder = recorder
        val currentMotion = motion
        val currentRaw = raw
        val live = liveRide
        val keep = keepRide || plan.recordRides
        recorder = null
        motion = null
        raw = null
        movement.reset()
        if (wasRide && currentRecorder != null) doneLock.withLock {
            val sealed = currentRaw?.seal() == true
            val data = if (sealed) RideRecording.load(files) else null
            val leanMotion = if (settings?.leanStats == true) data?.motion?.takeIf { it.size > 0 } ?: currentMotion else null
            if (data?.complete == false) leanMotion?.markTruncated()
            val now = System.currentTimeMillis()
            val stored = withContext(Dispatchers.Default) {
                buildRecordedTrack(currentRecorder, "", now, now, leanMotion, noSensors, trimStillTail = true)
            }
            RideRecording.settle(files, settings?.keepRawRide == true)
            if (stored != null) persist(stored, generation, live, keep)
        } else currentRaw?.discard()
        if (started) setStatus(if (navigationPaused || NavigationService.navigationActive) RideDetectionStatus.NAVIGATION else RideDetectionStatus.WAITING)
    }

    /**
     * A save started before [discardRide] must not reach the profile: [generation] says when it started. [live]: the ride
     * whose km may already be on the odometer. [keep]: the ride itself is saved, not only its km.
     */
    private suspend fun persist(track: OutingTrack, generation: Int, live: Long?, keep: Boolean) {
        if (!saves.valid(generation)) return
        val now = System.currentTimeMillis()
        val points = track.decoded().map { it.point }
        if (points.size < 2) return
        // Only the odometer counts (#573, #610): the km go to the default bike, the ride itself is not kept.
        if (!keep) {
            if (!saves.valid(generation)) return
            RideDetectionRuntime.store(this).update(durable = true) { data -> data.settleOdometerLive(live) { it.countOdometer(track, null) } }
            MaintenanceNotifier.check(this)
            FuelReserveNotifier.check(this)
            HomeWidgets.update(this)
            return
        }
        // Only the figures by default: the road between planned rides is not kept unless the rider asks (#505).
        val keepRoute = RideDetectionRuntime.store(this).data.settings.keepBackgroundRoute
        val ride = Ride(
            name = getString(R.string.auto_ride_name, java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(track.startedAt))),
            track = BackgroundRideRecord.rideTrack(points, keepRoute),
            stops = listOf(Stop(null, points.first()), Stop(null, points.last())),
            source = Ride.Source.GPX,
            madeHere = true,
        )
        // Town of each end (#612), offline only; a failure just leaves the ride without places.
        val places = runCatching { withContext(Dispatchers.IO) { RouteServices.shared(applicationContext).placesNear(listOf(points.first(), points.last())) } }.getOrNull()
        if (!saves.valid(generation)) return
        RideDetectionRuntime.store(this).update(durable = true) { data ->
            // A road a saved ride already has is another time done of it, unless the rider turned that off (#577).
            data.settleOdometerLive(live) { it.saveBackgroundOuting(ride, track, keepRoute, now, places?.getOrNull(0), places?.getOrNull(1)) }
        }
        // The km of this ride may have brought a maintenance item close (#611).
        MaintenanceNotifier.check(this)
        FuelReserveNotifier.check(this)
        HomeWidgets.update(this)
    }

    private fun startMotion(): Boolean {
        if (motionListener != null) return true
        val manager = sensors ?: return false
        val gyro = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) ?: return false
        val accel = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return false
        val listener = RideMotionListener(motionSink)
        val gyroOk = manager.registerListener(listener, gyro, MotionSamples.SENSOR_PERIOD_US)
        val accelOk = manager.registerListener(listener, accel, MotionSamples.SENSOR_PERIOD_US)
        if (!gyroOk || !accelOk) { manager.unregisterListener(listener); return false }
        motionListener = listener
        wakeLock = power?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RidePlan:auto-recording")?.apply {
            setReferenceCounted(false)
            acquire(12 * 60 * 60 * 1000L)
        }
        return true
    }

    private fun stopMotion() {
        motionListener?.let { sensors?.unregisterListener(it) }
        motionListener = null
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    /** The same alert as during navigation (#229, #310): countdown with "I am OK", then the contacts. */
    private fun onCrash() {
        if (crashJob?.isActive == true || !plan.detectCrashes) return
        val config = RideDetectionRuntime.store(this).data.settings.emergency.takeIf { it.active } ?: return
        warned = emptyList()
        crashJob = scope.launch {
            // The one of the sensors goes when the movement ends: with the phone asleep the next contact would not be called.
            val awake = power?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RidePlan:crash-alert")?.apply {
                setReferenceCounted(false)
                acquire(CRASH_ALERT_MAX_MS)
            }
            val text = emergencyTexts()
            val cancel = PendingIntent.getService(
                this@AutomaticRideService, 7,
                Intent(this@AutomaticRideService, AutomaticRideService::class.java).setAction(ACTION_CRASH_CANCEL),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            emergencyActions?.alarm(text.title, getString(R.string.auto_ride_crash_message), cancel)
            try {
                repeat(config.countdownS.coerceAtLeast(5)) { delay(1000) }
                val place = lastFix?.point?.let { emergencyPlace(it.lat, it.lon) }
                val sms = if (config.sms) text.message(place, config.medicalNote.trim()) else null
                // The alarm would cover the call, on the speaker.
                emergencyActions?.silence()
                if (sms != null) warned = config.contacts
                emergencyActions?.send(EmergencyRequest(config.contacts, sms, config.call))
                // Closing below stops the calls: not before they are over.
                emergencyActions?.awaitCalls()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                emergencyActions?.close()
                // Cancelled by the rider, a new alert may already have begun.
                if (crashJob === coroutineContext[Job]) crashJob = null
                awake?.takeIf { it.isHeld }?.release()
            }
        }
    }

    private fun Location.toFix() = Fix(
        io.github.nanunic9379.rideplan.ride.LatLon(latitude, longitude),
        elapsedRealtimeNanos / 1_000_000L,
        speed.takeIf { hasSpeed() }?.toDouble(),
        bearing.takeIf { hasBearing() }?.toDouble(),
        accuracy.takeIf { hasAccuracy() }?.toDouble(),
        altitude.takeIf { hasAltitude() },
    )

    private fun usable(location: Location) = location.hasAccuracy() && location.accuracy <= MAX_ACCURACY_M

    companion object {
        /** The countdown, the messages and the calls to all the contacts, with room to spare. */
        private const val CRASH_ALERT_MAX_MS = 30 * 60_000L
        private const val CHANNEL = "automatic_ride_detection"
        private const val NOTIFICATION_ID = 391
        const val PAUSED_NOTIFICATION_ID = 392
        private const val ACTION_START = "io.github.nanunic9379.rideplan.START_AUTOMATIC_RIDE"
        private const val ACTION_STOP = "io.github.nanunic9379.rideplan.STOP_AUTOMATIC_RIDE"
        private const val ACTION_CRASH_CANCEL = "io.github.nanunic9379.rideplan.CANCEL_AUTOMATIC_CRASH"
        private const val STATUS_TICK_MS = 30_000L
        private const val MAX_ACCURACY_M = 40f
        /** Longest wait on the main thread for saving a ride in [onDestroy]. */
        private const val DESTROY_WAIT_MS = 3_000L
        @Volatile private var instance: AutomaticRideService? = null

        /** The service runs and holds its foreground notification. */
        val running: Boolean get() = instance?.started == true

        /** Automatic ride recording on: a setting that stays on until turned off. */
        fun start(context: Context) {
            val app = context.applicationContext
            RideDetectionRuntime.setEnabled(app, true)
            ensureRunning(app)
        }

        /** Counting km on the odometer on or off (#610): the service follows; the permissions are asked before. */
        fun odometerChanged(context: Context, on: Boolean) {
            val app = context.applicationContext
            if (on) ensureRunning(app) else settingsChanged(app)
        }

        /** Drops the ride being recorded, if any, without saving it ("Delete all data"). Main thread. */
        fun discardRide() { instance?.discardRide() }

        /** Automatic ride recording off; crash detection and the odometer, if on, go on. */
        fun stop(context: Context) {
            val app = context.applicationContext
            RideDetectionRuntime.setEnabled(app, false)
            settingsChanged(app)
        }

        /** Crash detection outside navigation on or off; the ride recording, if on, goes on. */
        fun setCrash(context: Context, on: Boolean) {
            val app = context.applicationContext
            RideDetectionRuntime.setCrashEnabled(app, on)
            if (on) ensureRunning(app) else settingsChanged(app)
        }

        /** Starts the service when a setting wants it; call it from the foreground or an allowed start. */
        fun ensureRunning(context: Context) {
            val app = context.applicationContext
            if (!RideDetectionRuntime.plan(app).running) return
            runCatching { ContextCompat.startForegroundService(app, Intent(app, AutomaticRideService::class.java).setAction(ACTION_START)) }
                .onFailure { notifyPaused(app, DetectionRestart.TAP_TO_RESUME) }
        }

        /** A setting changed: the running service follows it at once (and stops when nothing is left). */
        fun settingsChanged(context: Context) {
            val app = context.applicationContext
            val service = instance
            if (service != null && service.started) service.applyPlan(RideDetectionRuntime.plan(app))
            else if (RideDetectionRuntime.plan(app).running && RideDetectionRuntime.hasLocation(app)) ensureRunning(app)
            RideDetectionRuntime.refreshNotice(app)
        }

        /** Navigation records the ride and watches for crashes itself: one detector at a time. */
        fun navigationChanged(context: Context, active: Boolean) {
            val service = instance ?: return
            if (!service.started) return
            service.navigationPaused = active
            service.syncNavigationState(force = true)
        }

        /** After a reboot or an app update ([DetectionBootReceiver]): back on, or one tap away. */
        fun restoreAfterRestart(context: Context) {
            val app = context.applicationContext
            when (val decision = RideDetectionRuntime.restart(app)) {
                DetectionRestart.NOTHING -> Unit
                DetectionRestart.START -> ensureRunning(app)
                else -> notifyPaused(app, decision)
            }
        }

        /**
         * The settings are on but Android did not let the service start by itself: a notification
         * says so. Its tap starts the service directly (allowed from a notification) or, when the
         * location permission is gone, opens the app to ask for it again.
         */
        fun notifyPaused(context: Context, decision: DetectionRestart) {
            if (decision == DetectionRestart.NOTHING || decision == DetectionRestart.START) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.auto_ride_channel), NotificationManager.IMPORTANCE_LOW))
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val tap = if (decision == DetectionRestart.TAP_TO_RESUME) {
                PendingIntent.getForegroundService(context, 3, Intent(context, AutomaticRideService::class.java).setAction(ACTION_START), flags)
            } else {
                context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { PendingIntent.getActivity(context, 4, it, flags) }
            }
            val text = context.getString(if (decision == DetectionRestart.TAP_TO_RESUME) R.string.detect_resume_tap else R.string.detect_resume_open)
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_nav_notification)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .apply { if (tap != null) setContentIntent(tap) }
                .build()
            runCatching { manager.notify(PAUSED_NOTIFICATION_ID, n) }
        }
    }

    private class RideMotionListener(private val into: MotionSink) : SensorEventListener {
        private val rotation = DoubleArray(3)
        private val acceleration = DoubleArray(3)
        private var accelerometerSamples = 0
        private var lastGyroscopeNs = 0L
        private var windowStartNs = 0L

        override fun onSensorChanged(event: SensorEvent) {
            val time = event.timestamp
            when (event.sensor.type) {
                Sensor.TYPE_GYROSCOPE -> {
                    if (lastGyroscopeNs != 0L) {
                        val dt = (time - lastGyroscopeNs) / 1e9
                        if (dt in 0.0..0.2) for (axis in 0..2) rotation[axis] += event.values[axis] * dt
                    }
                    lastGyroscopeNs = time
                    if (windowStartNs == 0L) windowStartNs = time
                    val span = (time - windowStartNs) / 1e9
                    if (span >= 1.0 / MotionSamples.RATE_HZ) {
                        if (accelerometerSamples > 0) into.add(
                            time / 1_000_000,
                            (rotation[0] / span).toFloat(), (rotation[1] / span).toFloat(), (rotation[2] / span).toFloat(),
                            (acceleration[0] / accelerometerSamples).toFloat(), (acceleration[1] / accelerometerSamples).toFloat(),
                            (acceleration[2] / accelerometerSamples).toFloat(),
                        )
                        rotation.fill(0.0); acceleration.fill(0.0); accelerometerSamples = 0; windowStartNs = time
                    }
                }
                Sensor.TYPE_ACCELEROMETER -> {
                    for (axis in 0..2) acceleration[axis] += event.values[axis]
                    accelerometerSamples++
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
}

/**
 * Tells a save that started before "Delete all data" that its ride is gone: [discard] bumps the
 * generation, a save captures [current] when it starts and checks [valid] before it writes.
 */
class SaveGeneration {
    @Volatile private var generation = 0
    fun current(): Int = generation
    fun discard() { generation++ }
    fun valid(started: Int): Boolean = started == generation
}
