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
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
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
import io.github.nanunic9379.rideplan.personal.RideDetectionStatus
import io.github.nanunic9379.rideplan.profile.emergencyPlace
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Shared process state: the service and the activity must update the same profile instance. */
object RideDetectionRuntime {
    private const val PREFS = "automatic_ride_detection"
    private const val ENABLED = "enabled"
    private const val CONSENTED = "consented"
    @Volatile private var profile: ProfileStore? = null
    @Volatile var actions: io.github.nanunic9379.rideplan.personal.RideDetectionActions? = null

    fun store(context: Context): ProfileStore = profile ?: synchronized(this) {
        profile ?: createStore(context.applicationContext).also { profile = it }
    }

    fun attach(store: ProfileStore) { profile = store }
    fun enabled(context: Context): Boolean = prefs(context).getBoolean(ENABLED, false)
    fun consented(context: Context): Boolean = prefs(context).getBoolean(CONSENTED, false)
    fun setConsented(context: Context) { prefs(context).edit().putBoolean(CONSENTED, true).apply() }
    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(ENABLED, enabled).apply()
        if (!enabled) actions?.update(false, RideDetectionStatus.OFF)
    }
    fun publish(active: Boolean, status: RideDetectionStatus) { actions?.update(active, status) }
    fun recordings(context: Context) = DirRecordingFiles(File(context.applicationContext.filesDir, "automatic_recording"))

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun createStore(context: Context): ProfileStore {
        val file = File(context.filesDir, "profile.json")
        return ProfileStore(
            read = { file.takeIf(File::exists)?.readText() },
            write = { text ->
                val tmp = File(context.filesDir, "profile.json.tmp")
                tmp.writeText(text)
                if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
            },
            backup = { text -> File(context.filesDir, "profile-rovinato-${System.currentTimeMillis()}.json").writeText(text) },
            now = System::currentTimeMillis,
        )
    }
}

/** Movement detector and GPS/sensor recorder. Location runs only while the rider enabled it. */
class AutomaticRideService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val location by lazy { getSystemService(LocationManager::class.java) }
    private val sensors by lazy { getSystemService(SensorManager::class.java) }
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val files by lazy { RideDetectionRuntime.recordings(this) }
    private var locationListener: LocationListener? = null
    private var motionListener: SensorEventListener? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var recorder: TrackRecorder? = null
    private var motion: MotionSamples? = null
    private var raw: RideRecording? = null
    private var crash: CrashDetector? = null
    private var emergency: io.github.nanunic9379.rideplan.profile.EmergencySettings? = null
    private var emergencyActions: EmergencyActions? = null
    private var crashJob: Job? = null
    private var lastFix: Fix? = null
    private var candidateAt: Long? = null
    private var candidatePoint: io.github.nanunic9379.rideplan.ride.LatLon? = null
    private var lastMovingAt: Long? = null
    private var recordingRide = false
    private var navigationPaused = false
    private var noSensors = false
    private var settings: io.github.nanunic9379.rideplan.profile.AppSettings? = null
    private var status = RideDetectionStatus.OFF
    private var started = false
    private val tick = object : Runnable {
        override fun run() {
            if (!RideDetectionRuntime.enabled(this@AutomaticRideService)) return
            syncNavigationState()
            if (!navigationPaused && recordingRide && lastMovingAt?.let { SystemClock.elapsedRealtime() - it >= STOP_AFTER_MS } == true) {
                scope.launch { finishRide() }
            }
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
                RideDetectionRuntime.setEnabled(this, false)
                started = false
                scope.launch { finishRide(); status = RideDetectionStatus.OFF; publish(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
                return START_NOT_STICKY
            }
            ACTION_NAVIGATION -> {
                navigationPaused = intent.getBooleanExtra(EXTRA_ACTIVE, false)
                syncNavigationState(force = true)
                return START_STICKY
            }
            ACTION_CRASH_CANCEL -> {
                crashJob?.cancel()
                emergencyActions?.close()
                crashJob = null
                return START_STICKY
            }
        }
        if (!RideDetectionRuntime.enabled(this)) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        // A second start (the shortcut, the You tab) must not reset a ride being recorded.
        // startForeground() is still due after every startForegroundService().
        if (started) {
            runCatching { startForegroundNow() }
            publish()
            return START_STICKY
        }
        try {
            startForegroundNow()
        } catch (_: Exception) {
            // Typically Android 14+ refusing a location service restarted from the background:
            // say so instead of stopping in silence (#398).
            RideDetectionRuntime.setEnabled(this, false)
            notifyStopped()
            stopSelf(startId)
            return START_NOT_STICKY
        }
        started = true
        settings = RideDetectionRuntime.store(this).data.settings
        emergency = settings?.emergency
        crash = emergency?.takeIf { it.active }?.let { CrashDetector() }
        RideRecording.discardStale(files)
        navigationPaused = NavigationService.navigationActive
        if (!navigationPaused) startLocation()
        status = if (navigationPaused) RideDetectionStatus.NAVIGATION else RideDetectionStatus.WAITING
        publish()
        mainHandler.removeCallbacks(tick)
        mainHandler.postDelayed(tick, STATUS_TICK_MS)
        return START_STICKY
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(tick)
        stopLocation()
        stopMotion()
        if (instance === this) instance = null
        emergencyActions?.close()
        scope.cancel()
        super.onDestroy()
    }

    private fun startForegroundNow() {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.auto_ride_channel), NotificationManager.IMPORTANCE_LOW))
        val type = if (Build.VERSION.SDK_INT >= 29) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
    }

    /** A plain notification: detection stopped and the rider has to start it again from the app. */
    private fun notifyStopped() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.auto_ride_channel), NotificationManager.IMPORTANCE_LOW))
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this, 0, it, flags) }
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.auto_ride_stopped))
            .setAutoCancel(true)
            .apply { if (open != null) setContentIntent(open) }
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, n) }
    }

    private fun publish() {
        RideDetectionRuntime.publish(RideDetectionRuntime.enabled(this), status)
        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification())
    }

    private fun notification(): Notification {
        val text = when (status) {
            RideDetectionStatus.OFF -> getString(R.string.auto_ride_notification_waiting)
            RideDetectionStatus.WAITING -> getString(R.string.auto_ride_notification_waiting)
            RideDetectionStatus.RECORDING -> getString(R.string.auto_ride_notification_recording)
            RideDetectionStatus.NAVIGATION -> getString(R.string.auto_ride_notification_navigation)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this, 0, it, flags) }
        val stop = PendingIntent.getService(this, 1, Intent(this, AutomaticRideService::class.java).setAction(ACTION_STOP), flags)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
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
        if (!hasLocationPermission() || location == null || locationListener != null) return
        val listener = LocationListener { loc -> if (usable(loc)) onFix(loc.toFix()) }
        locationListener = listener
        runCatching { location.requestLocationUpdates(LocationManager.GPS_PROVIDER, FIX_INTERVAL_MS, 0f, listener, Looper.getMainLooper()) }
            .onFailure { locationListener = null }
    }

    private fun stopLocation() {
        locationListener?.let { location?.removeUpdates(it) }
        locationListener = null
    }

    private fun hasLocationPermission() = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

    private fun onFix(fix: Fix) {
        val previous = lastFix
        val elapsed = (fix.timeMs - (previous?.timeMs ?: fix.timeMs)) / 1000.0
        val derived = if (previous != null && elapsed > 0) {
            io.github.nanunic9379.rideplan.ride.distanceKm(previous.point, fix.point) * 1000 / elapsed
        } else 0.0
        val speed = maxOf(fix.speedMps ?: 0.0, derived)
        lastFix = fix
        if (speed >= MOVING_MPS) {
            lastMovingAt = fix.timeMs
            if (!recordingRide) {
                if (candidateAt == null) {
                    candidateAt = fix.timeMs
                    candidatePoint = fix.point
                    prepareRide()
                }
                recorder?.add(fix)
                raw?.addFix(fix)
                crash?.onFix(fix)
                val elapsedMoving = fix.timeMs - (candidateAt ?: fix.timeMs)
                val distance = candidatePoint?.let { io.github.nanunic9379.rideplan.ride.distanceKm(it, fix.point) } ?: 0.0
                if (elapsedMoving >= START_CONFIRM_MS && distance >= START_DISTANCE_KM) {
                    recordingRide = true
                    setStatus(RideDetectionStatus.RECORDING)
                }
            } else {
                recorder?.add(fix)
                raw?.addFix(fix)
                crash?.onFix(fix)
            }
        } else if (recordingRide) {
            recorder?.add(fix)
            raw?.addFix(fix)
            crash?.onFix(fix)
        } else if (candidateAt != null) {
            discardCandidate()
        }
    }

    private fun prepareRide() {
        val s = settings ?: RideDetectionRuntime.store(this).data.settings.also { settings = it }
        recorder = TrackRecorder()
        motion = if (s.leanStats) MotionSamples() else null
        noSensors = false
        raw = if (s.leanStats || s.keepRawRide) RideRecording(files).also { it.begin() } else null
        val needsSensors = s.leanStats || emergency?.active == true
        if (needsSensors && !startMotion()) noSensors = s.leanStats
        lastMovingAt = SystemClock.elapsedRealtime()
    }

    private fun discardCandidate() {
        stopMotion()
        raw?.discard()
        recorder = null
        motion = null
        raw = null
        candidateAt = null
        candidatePoint = null
        lastMovingAt = null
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
                if (recordingRide) finishRide() else discardCandidate()
                stopLocation()
                stopMotion()
                setStatus(RideDetectionStatus.NAVIGATION)
            }
        } else {
            navigationPaused = false
            startLocation()
            setStatus(if (recordingRide) RideDetectionStatus.RECORDING else RideDetectionStatus.WAITING)
        }
    }

    private suspend fun finishRide() {
        if (recorder == null) { discardCandidate(); return }
        stopMotion()
        val currentRecorder = recorder
        val currentMotion = motion
        val currentRaw = raw
        val wasActive = recordingRide
        recorder = null
        motion = null
        raw = null
        recordingRide = false
        candidateAt = null
        candidatePoint = null
        lastMovingAt = null
        var stored: OutingTrack? = null
        if (wasActive && currentRecorder != null) {
            val sealed = currentRaw?.seal() == true
            val data = if (sealed) RideRecording.load(files) else null
            val leanMotion = if (settings?.leanStats == true) data?.motion?.takeIf { it.size > 0 } ?: currentMotion else null
            if (data?.complete == false) leanMotion?.markTruncated()
            val now = System.currentTimeMillis()
            stored = withContext(Dispatchers.Default) {
                buildRecordedTrack(currentRecorder, "", now, now, leanMotion, noSensors)
            }
            RideRecording.settle(files, settings?.keepRawRide == true)
        } else currentRaw?.discard()
        val track = stored
        if (track != null) persist(track)
        setStatus(if (navigationPaused || NavigationService.navigationActive) RideDetectionStatus.NAVIGATION else RideDetectionStatus.WAITING)
    }

    private fun persist(track: OutingTrack) {
        val now = System.currentTimeMillis()
        val points = track.decoded().map { it.point }
        if (points.size < 2) return
        val ride = Ride(
            name = getString(R.string.auto_ride_name, java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(track.startedAt))),
            track = points,
            stops = listOf(Stop(null, points.first()), Stop(null, points.last())),
            source = Ride.Source.GPX,
        )
        RideDetectionRuntime.store(this).update { data ->
            val (saved, id) = data.save(ride, null, now)
            val outing = track.copy(rideId = id, day = now)
            saved.markRidden(id, now, data.defaultBike?.name, track = outing, bikeId = data.defaultBikeId)
        }
    }

    private fun startMotion(): Boolean {
        val manager = sensors ?: return false
        val gyro = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) ?: return false
        val accel = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return false
        val listener = RideMotionListener(motionSink)
        val gyroOk = manager.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_GAME)
        val accelOk = manager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME)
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

    private fun onCrash() {
        if (crashJob?.isActive == true) return
        val config = emergency?.takeIf { it.active } ?: return
        crashJob = scope.launch {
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
                emergencyActions?.send(EmergencyRequest(config.contacts, sms, config.call))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                emergencyActions?.close()
                crashJob = null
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
        private const val CHANNEL = "automatic_ride_detection"
        private const val NOTIFICATION_ID = 391
        private const val ACTION_START = "io.github.nanunic9379.rideplan.START_AUTOMATIC_RIDE"
        private const val ACTION_STOP = "io.github.nanunic9379.rideplan.STOP_AUTOMATIC_RIDE"
        private const val ACTION_NAVIGATION = "io.github.nanunic9379.rideplan.NAVIGATION_STATE"
        private const val ACTION_CRASH_CANCEL = "io.github.nanunic9379.rideplan.CANCEL_AUTOMATIC_CRASH"
        private const val EXTRA_ACTIVE = "active"
        private const val FIX_INTERVAL_MS = 5_000L
        private const val START_CONFIRM_MS = 12_000L
        private const val START_DISTANCE_KM = 0.10
        private const val MOVING_MPS = 5.0
        private const val STOP_AFTER_MS = 10 * 60_000L
        private const val STATUS_TICK_MS = 30_000L
        private const val MAX_ACCURACY_M = 40f
        @Volatile private var instance: AutomaticRideService? = null

        fun start(context: Context) {
            val app = context.applicationContext
            RideDetectionRuntime.setEnabled(app, true)
            runCatching { ContextCompat.startForegroundService(app, Intent(app, AutomaticRideService::class.java).setAction(ACTION_START)) }
                .onFailure { RideDetectionRuntime.setEnabled(app, false) }
        }

        fun stop(context: Context) {
            val app = context.applicationContext
            RideDetectionRuntime.setEnabled(app, false)
            runCatching { app.startService(Intent(app, AutomaticRideService::class.java).setAction(ACTION_STOP)) }
        }

        fun navigationChanged(context: Context, active: Boolean) {
            val app = context.applicationContext
            if (!RideDetectionRuntime.enabled(app)) return
            runCatching {
                app.startService(Intent(app, AutomaticRideService::class.java).setAction(ACTION_NAVIGATION).putExtra(EXTRA_ACTIVE, active))
            }
            instance?.navigationPaused = active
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
