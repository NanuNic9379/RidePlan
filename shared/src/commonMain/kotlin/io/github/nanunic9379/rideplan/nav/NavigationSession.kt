package io.github.nanunic9379.rideplan.nav

import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.distanceKm
import io.github.nanunic9379.rideplan.route.RangeLeft
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.StationOnRide
import io.github.nanunic9379.rideplan.log.LeanAnalysis
import io.github.nanunic9379.rideplan.log.LeanResult
import io.github.nanunic9379.rideplan.log.LeanStatus
import io.github.nanunic9379.rideplan.log.LeanSummary
import io.github.nanunic9379.rideplan.log.MotionSamples
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.TrackRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

/**
 * What navigation needs from the phone (#5). Android: LocationManager, TextToSpeech and the
 * offline engine; iOS will bring its own. Location is used only while navigating: with the
 * screen off or another app open too (#65), never after Exit.
 */
interface NavigationPlatform {
    /** Current generic Android media session; null when disabled or no session is active. */
    val nowPlaying: State<NowPlayingInfo?>? get() = null
    /** Starts/stops observing media sessions; implementations must honor the opt-in setting. */
    fun observeNowPlaying(enabled: Boolean) {}
    fun toggleNowPlaying() {}
    fun skipNowPlaying() {}
    /** Whether this is the first navigation on a phone that restricts background battery use. */
    fun shouldExplainBatteryOptimization(): Boolean = false

    /** Opens the phone's battery settings for RidePlan when navigation may be stopped in background. */
    fun openBatteryOptimizationSettings() {}

    /** Opens vendor-specific steps for allowing background navigation. */
    fun openBatteryHelp() {}

    /** Asks for the foreground location permission if needed; true when granted. */
    suspend fun requestLocation(): Boolean

    /** GPS fixes, about one per second, until [stopLocation]. */
    fun startLocation(onFix: (Fix) -> Unit)

    fun stopLocation()

    /** Says [text] with the phone's voice (also over a Bluetooth intercom). */
    fun speak(text: String)

    /** A short nonverbal navigation cue. */
    fun warningSound() {}

    fun stopSpeaking()

    fun keepScreenOn(on: Boolean)

    /**
     * Keeps guidance running with the screen off or the app in the background (#65), showing
     * [notice] as an ongoing notification; null stops it. Called again at every change of text.
     */
    fun background(notice: NavNotice?) {}

    /**
     * Offline route from [from] through [stops] with [options], on the road data already on
     * the phone; null if it cannot be computed (no data there, no road).
     */
    suspend fun reroute(ride: Ride, from: LatLon, heading: Double?, stops: List<Stop>, options: RouteOptions): Ride?

    /**
     * Gyroscope and accelerometer into [into] (#296), only while navigating and only when the
     * rider turned the lean statistics on. False when the phone lacks the sensors.
     */
    fun startMotion(into: MotionSamples): Boolean = false

    fun stopMotion() {}
}

/** What navigation recorded (#299, #296), turned into the outing's track when it is marked as done. */
/**
 * The lean of the outing: null when the setting was off. With it on the outing always says
 * something about lean, also when the sensors were missing or silent.
 */
internal fun leanOf(samples: MotionSamples?, noSensors: Boolean, fixes: List<Fix>): LeanResult? = when {
    samples == null -> null
    samples.size > 0 -> LeanAnalysis.analyze(samples, fixes)
    else -> LeanResult(LeanSummary(if (noSensors) LeanStatus.NO_SENSORS else LeanStatus.NO_DATA), null)
}

fun interface RecordedRide {
    /** [now]: wall clock. Runs the analysis off the main thread; null when too little was recorded. */
    suspend fun build(now: Long): OutingTrack?
}

/** Small, transient subset of a media session shown on the navigation map. */
data class NowPlayingInfo(
    val title: String,
    val artist: String?,
    val isPlaying: Boolean,
    val canToggle: Boolean = true,
    val canSkipNext: Boolean = true,
)

/** State of one navigation, from "Navigate" to "Exit". The screen reads it. */
@Stable
class NavigationSession(
    val original: Ride,
    private val platform: NavigationPlatform,
    private val scope: CoroutineScope,
    /** Turns an announcement into the text to say, in the app language. */
    private val say: suspend (Announcement) -> String?,
    /** Words of the background notification (#65); null = no notification. */
    private val noticeTexts: suspend () -> NoticeTexts? = { null },
    /** Metres as shown in the notification, in the unit of the settings. */
    private val distance: (Double) -> String = { "${it.toInt()} m" },
    /** Monotonic milliseconds, for the idle pause. */
    private val clock: () -> Long = TimeSource.Monotonic.markNow().let { start -> { start.elapsedNow().inWholeMilliseconds } },
    breakReminderMinutes: Int = 0,
    /** Record the sensors for the lean statistics (#296): the rider's opt-in. */
    recordLean: Boolean = false,
    /** Range of the bike on a full tank (#109); null = unknown, no low-range warning. */
    bikeRangeKm: Int? = null,
) {
    /** The road really ridden (#299): in memory until the ride is marked as done. */
    private val recorder = TrackRecorder()
    private val motion: MotionSamples? = if (recordLean) MotionSamples() else null
    /** The lean recording was asked for but the phone lacks the sensors. */
    private var noSensors = false
    var navigator by mutableStateOf(Navigator(NavRoute(original)))
        private set
    var update by mutableStateOf<NavUpdate?>(null)
        private set
    var muted by mutableStateOf(false)
    var permission by mutableStateOf<Boolean?>(null)
        private set
    var batteryPrompt by mutableStateOf(false)
        private set
    var rerouting by mutableStateOf(false)
        private set
    /** The last re-route attempt failed: ride back to the road. */
    var rerouteFailed by mutableStateOf(false)
        private set
    /** Arrived at the finish: the screen asks whether to mark the ride as done. */
    var arrived by mutableStateOf(false)
        private set
    /** Paused after a long stop to save the battery (#65): the screen offers to resume. */
    var paused by mutableStateOf(false)
        private set
    /** The background service is wanted: from the start until Exit, the finish or the idle pause. */
    var inBackground = false
        private set
    private var rerouteJob: Job? = null
    private var idleJob: Job? = null
    private var lastFix: Fix? = null
    private val idle = IdleWatch()
    private var texts: NoticeTexts? = null
    private var lastNotice: NavNotice? = null
    private val breakReminder = BreakReminder(breakReminderMinutes.takeIf { it > 0 }?.times(60_000L) ?: Long.MAX_VALUE)
    var breakReminderDue by mutableStateOf(false)
        private set
    private val range = bikeRangeKm?.takeIf { it > 0 }?.let { RangeLeft(it.toDouble()) }

    /** Km left in the tank (#109), counted from the start or "Refueled"; null when the bike's range is unknown. */
    var rangeLeftKm by mutableStateOf(range?.leftKm)
        private set

    /** The road being followed: the ride's, or the one computed after leaving it. */
    val ride: Ride get() = navigator.route.ride

    /** Starts navigation, also again after the permission was refused or after the idle pause. */
    fun start() {
        scope.launch {
            val granted = platform.requestLocation()
            permission = granted
            if (!granted) return@launch
            if (platform.shouldExplainBatteryOptimization()) {
                batteryPrompt = true
            } else startGuidance()
        }
    }

    /** The prompt is informational; navigation still works if the rider skips system settings. */
    fun continueAfterBatteryPrompt(openSettings: Boolean) {
        batteryPrompt = false
        if (openSettings) platform.openBatteryOptimizationSettings()
        scope.launch { startGuidance() }
    }

    fun openBatteryHelp() = platform.openBatteryHelp()

    private suspend fun startGuidance() {
        paused = false
        platform.keepScreenOn(true)
        platform.startLocation(::onFix)
        motion?.let { if (!platform.startMotion(it)) { it.clear(); noSensors = true } }
        idle.start(clock())
        if (texts == null) texts = noticeTexts()
        inBackground = update?.finished != true
        publishNotice()
        idleJob?.cancel()
        idleJob = scope.launch {
            while (isActive) {
                delay(IDLE_CHECK_MS)
                checkIdle()
            }
        }
    }

    fun stop() {
        rerouteJob?.cancel()
        idleJob?.cancel()
        stopBackground()
        platform.stopLocation()
        platform.stopMotion()
        platform.stopSpeaking()
        platform.keepScreenOn(false)
    }

    /** Pauses when the bike has not moved for a long time: GPS, voice and notification stop. */
    fun checkIdle() {
        if (paused || permission != true || !idle.idle(clock())) return
        paused = true
        stop()
    }

    fun toggleMute() {
        muted = !muted
        if (muted) platform.stopSpeaking()
    }

    /** Skip the next real stop: reroute without it when road data is available, otherwise pass it on the track. */
    fun skipNextStop() {
        val mark = navigator.nextStop ?: return
        val fix = lastFix ?: return
        val current = update ?: return
        if (navigator.route.canReroute) {
            reroute(fix, current, navigator.remainingStops(excludingStopIndex = mark.index))
        } else {
            navigator.skipNextStop()
        }
    }

    fun dismissArrival() {
        arrived = false
    }

    fun dismissBreakReminder() {
        breakReminder.dismiss()
        breakReminderDue = false
    }

    /** The rider filled the tank (#109): the range counts from a full tank again. */
    fun refueled() {
        range?.refuel()
        rangeLeftKm = range?.leftKm
    }

    /** Re-routes through [at] (#109), on the road data on the phone; no change if the ride cannot be re-routed. */
    fun addFuelStop(at: StationOnRide) {
        val fix = lastFix ?: return
        val current = update ?: return
        if (!navigator.route.canReroute || rerouting) return
        val stop = Stop(at.station.label, at.station.point, Stop.Kind.STOP)
        reroute(fix, current, navigator.remainingStopsWith(stop, at.km * 1000))
    }

    fun speakBreakReminder(text: String) {
        if (!muted) platform.speak(text)
    }

    fun onFix(fix: Fix) {
        if (paused) return
        recorder.add(fix)
        val previousFix = lastFix
        lastFix = fix
        if (range != null && previousFix != null) {
            // A jump (a GPS gap) is not ridden road: skip it rather than burn the tank.
            val step = distanceKm(previousFix.point, fix.point)
            if (step < MAX_STEP_KM) range.add(step)
            rangeLeftKm = range.leftKm
        }
        val derivedSpeed = previousFix?.let {
            val seconds = (fix.timeMs - it.timeMs) / 1000.0
            if (seconds > 0) distanceKm(it.point, fix.point) * 1000 / seconds else 0.0
        } ?: 0.0
        breakReminderDue = breakReminder.update(clock(), (fix.speedMps ?: derivedSpeed) >= 2.0)
        idle.onFix(fix, clock())
        val u = navigator.update(fix)
        update = u
        if (u.onRoute) rerouteFailed = false
        var finished = false
        for (a in u.announcements) {
            if (a is Announcement.Arrived && a.stop.finish) {
                arrived = true
                finished = true
            }
            speak(a)
        }
        if (u.reroute && rerouteJob?.isActive != true) reroute(fix, u)
        // At the finish guidance is over: the screen stays, the background service goes.
        if (finished) stopBackground() else publishNotice()
    }

    /** Stops the sensors and hands over what was recorded, for "Mark as done". */
    fun recorded(): RecordedRide {
        platform.stopMotion()
        val fixes = recorder.all.toList()
        val samples = motion
        val missing = noSensors
        return RecordedRide { now ->
            withContext(Dispatchers.Default) {
                val lean = leanOf(samples, missing, fixes)
                TrackRecorder.build(fixes, rideId = "", day = now, now = now, lean = lean)
            }
        }
    }

    private fun publishNotice() {
        if (!inBackground) return
        val t = texts ?: return
        val n = navNotice(update, rerouting, t, distance)
        if (n == lastNotice) return
        lastNotice = n
        platform.background(n)
    }

    private fun stopBackground() {
        if (!inBackground) return
        inBackground = false
        lastNotice = null
        platform.background(null)
    }

    private fun speak(a: Announcement) {
        if (muted) return
        scope.launch { say(a)?.let(platform::speak) }
    }

    private fun reroute(fix: Fix, u: NavUpdate, stops: List<Stop> = navigator.remainingStops()) {
        val options = original.route?.options ?: RouteOptions()
        rerouting = true
        publishNotice()
        rerouteJob = scope.launch {
            val fresh = runCatching { platform.reroute(original, fix.point, u.bearing ?: fix.bearing, stops, options) }.getOrNull()
            rerouting = false
            if (fresh == null || fresh.straightLines) {
                rerouteFailed = true
                publishNotice()
                return@launch
            }
            rerouteFailed = false
            navigator = Navigator(NavRoute(fresh))
            lastFix?.let(::onFix)
        }
    }

    private companion object {
        const val IDLE_CHECK_MS = 60_000L
        const val MAX_STEP_KM = 1.0
    }
}
