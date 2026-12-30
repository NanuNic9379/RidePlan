package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.StopTag
import io.github.nanunic9379.rideplan.ride.StopPlan
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.distanceKm
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.route.ZtlMemory
import io.github.nanunic9379.rideplan.route.FuelRange
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.TurnSign
import io.github.nanunic9379.rideplan.route.StationOnRide
import io.github.nanunic9379.rideplan.log.LeanAnalysis
import io.github.nanunic9379.rideplan.log.LeanResult
import io.github.nanunic9379.rideplan.log.LeanStatus
import io.github.nanunic9379.rideplan.log.LeanSummary
import io.github.nanunic9379.rideplan.log.MotionSamples
import io.github.nanunic9379.rideplan.log.MotionSink
import io.github.nanunic9379.rideplan.log.RecordingFiles
import io.github.nanunic9379.rideplan.log.RideRecording
import io.github.nanunic9379.rideplan.log.SensorQuality
import io.github.nanunic9379.rideplan.profile.BatterySaverMode
import io.github.nanunic9379.rideplan.profile.EmergencyContact
import io.github.nanunic9379.rideplan.profile.EmergencySettings
import io.github.nanunic9379.rideplan.profile.emergencyPlace
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.TrackRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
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

    /**
     * Speech recognition on the phone (#227); null when the phone cannot do it offline. Never a
     * cloud recognizer: the audio must not leave the phone.
     */
    val voiceInput: VoiceInput? get() = null

    /** A short tone: the microphone is open (#227). */
    fun listeningTone() {}

    /**
     * The headset or intercom media button (#227): [onPress] is called on a press ([doublePress]: on
     * a double press) while navigating; null releases the button. Only while navigating, never
     * when the rider turned it off.
     */
    fun setVoiceButton(onPress: (() -> Unit)?, doublePress: Boolean = true) {}

    /**
     * What the "Stop sharing" action of the background notification does (#199); null while the
     * position is not shared.
     */
    fun setStopSharing(onStop: (() -> Unit)?) {}

    /** Says [text], then calls [onDone] once the voice has finished it. */
    fun speakThen(text: String, onDone: () -> Unit) {
        speak(text)
        onDone()
    }

    /** Asks for the foreground location permission if needed; true when granted. */
    suspend fun requestLocation(): Boolean

    /** The location permission is already given (#846); no prompt. */
    fun locationGranted(): Boolean = true

    /** The phone's own location switch is on (#846); where it cannot be told, true. */
    fun locationServicesOn(): Boolean = true

    /** The permission was refused for good, so the system will not ask again (#846). */
    fun locationPermissionBlocked(): Boolean = false

    /** Opens the phone's location settings (#846), where the switch is; true when the page opened. */
    fun openLocationSettings(): Boolean = false

    /** Opens the settings page of the app (#846), where the permission can be given again; true when the page opened. */
    fun openAppSettings(): Boolean = false

    /**
     * The last position the phone already knows, without asking for permission or starting the
     * GPS; null when there is none or the permission was not given. Used for the map colours.
     */
    fun lastKnownPosition(): LatLon? = null

    /** Milliseconds that go on while the phone sleeps, as with the screen off between two fixes; null: the plain monotonic clock. */
    fun elapsedMs(): Long? = null

    /** GPS fixes, about one per second, until [stopLocation]. */
    fun startLocation(onFix: (Fix) -> Unit)

    fun stopLocation()

    /** Says [text] with the phone's voice (also over a Bluetooth intercom). */
    fun speak(text: String)

    /** A short nonverbal navigation cue. */
    fun warningSound() {}

    fun stopSpeaking()

    fun keepScreenOn(on: Boolean)

    /** The battery now (#172); null where the platform cannot tell. */
    fun batteryLevel(): BatteryLevel? = null

    /**
     * Asks the GPS for a fix every [ms] milliseconds (#172) while [startLocation] runs; it starts at
     * one a second. Best effort: the receiver may deliver more often.
     */
    fun setFixInterval(ms: Long) {}

    /**
     * Battery saver (#172): [on] lets the navigation show over the lock screen, so that
     * [wakeScreen] shows the road and not the lock screen.
     */
    fun showOverLockScreen(on: Boolean) {}

    /** Turns the screen on if it is off (#172), before a maneuver. */
    fun wakeScreen() {}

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

    /** What the navigation now running has learned about restricted zones (#287): [reroute] uses it. */
    fun ztlMemory(memory: ZtlMemory) {}

    /** The words for a turn onto a street that no engine described (#1041); null: the engine's words for leaving there. */
    fun turnText(sign: TurnSign, street: String?): String? = null

    /**
     * Gyroscope and accelerometer into [into] (#296), only while navigating and only when the
     * rider turned the lean statistics on. False when the phone lacks the sensors.
     */
    fun startMotion(into: MotionSink): Boolean = false

    fun stopMotion() {}

    /**
     * Where the full recording of a navigation goes (#296, #344): a folder of app-private storage,
     * outside every backup. Null where the platform has none: nothing is written.
     */
    val recordings: RecordingFiles? get() = null

    /**
     * Crash alarm (#229): loud sound, vibration, the screen on over the lock screen and a
     * notification with [title] and [text]; null [title] stops it.
     */
    fun emergencyAlarm(title: String?, text: String?) {}

    /** Sends the messages and starts the calls (#310); null where the phone cannot do it. */
    suspend fun sendEmergency(request: EmergencyRequest): EmergencyOutcome? = null

    /** Stops calling the next contact. */
    fun stopEmergencyCalls() {}

    /** Opens the dialer with [number]: an emergency number needs the rider's own tap. */
    fun dial(number: String) {}
}

/** One-shot speech recognition that runs on the phone (#227). The microphone is open only during [listen]. */
interface VoiceInput {
    /** Listens once, in [language] (an app language code), and reports the result on the main thread. */
    fun listen(language: String, onResult: (VoiceResult) -> Unit)

    /** Closes the microphone now. */
    fun cancel()
}

sealed interface VoiceResult {
    data class Heard(val text: String) : VoiceResult
    /** Nothing was said, or nothing understood. */
    data object NoSpeech : VoiceResult
    /** The rider did not allow the microphone. */
    data object PermissionDenied : VoiceResult
    /** The offline speech pack for the language is not installed. */
    data object LanguageMissing : VoiceResult
}

/** What the voice answers to a command (#227); the screen turns it into words in the app language. */
sealed interface VoiceReply {
    data class NextStop(val name: String?, val tag: StopTag, val distanceM: Double, val seconds: Double?) : VoiceReply
    data object NoNextStop : VoiceReply
    data class NearestFuel(val label: String?, val distanceM: Double) : VoiceReply
    data object NoFuel : VoiceReply
    data class HowFar(val remainingM: Double, val seconds: Double?) : VoiceReply
    data class Skipped(val name: String?, val tag: StopTag) : VoiceReply
    data object VoiceOn : VoiceReply
    /** The position is now sent to the ride group (#199). */
    data object SharingOn : VoiceReply
    /** The position is not sent (any more). */
    data object SharingOff : VoiceReply
    /** This ride has no group, or no relay to reach it: nothing can be shared. */
    data object NoSharing : VoiceReply
    data object ConfirmEnd : VoiceReply
    data object Ending : VoiceReply
    data object NotEnding : VoiceReply
    data object NotUnderstood : VoiceReply
    data object NoPosition : VoiceReply
    data object PermissionDenied : VoiceReply
    data object LanguageMissing : VoiceReply
}

/** What to send after a crash (#310): [sms] null = no message, [call] = call the contacts in order. */
class EmergencyRequest(val contacts: List<EmergencyContact>, val sms: String?, val call: Boolean)

/** What the phone did: messages sent and failed, whether it is calling. */
data class EmergencyOutcome(val smsSent: Int, val smsFailed: Int, val calling: Boolean)

/** A crash alert (#229): the countdown, then the contacts warned. */
data class EmergencyAlert(val secondsLeft: Int, val sent: Boolean = false, val outcome: EmergencyOutcome? = null)

/** The words of the alert, in the app language. */
class EmergencyTexts(
    val title: String,
    val notice: String,
    /** Said during the countdown, with the seconds left. */
    val countdown: suspend (Int) -> String,
    /** The message: place (link and coordinates) or null, and the medical note. */
    val message: suspend (String?, String) -> String,
    val allClear: String,
    val cancelled: String,
)

/** What navigation recorded (#299, #296), turned into the outing's track when it is marked as done. */
/**
 * The lean of the outing: null when the setting was off. With it on the outing always says
 * something about lean, also when the sensors were missing or silent.
 */
internal fun leanOf(samples: MotionSamples?, noSensors: Boolean, fixes: List<Fix>): LeanResult? = when {
    samples == null -> null
    samples.size > 0 -> LeanAnalysis.analyze(samples, fixes)
    noSensors -> LeanResult(LeanSummary(LeanStatus.NO_SENSORS), null)
    else -> LeanResult(LeanSummary(LeanStatus.NO_DATA), null, SensorQuality(pct = 0, hz = null))
}

/** Builds the same GPS, curve and lean summary for a recording made outside navigation. */
fun buildRecordedTrack(
    recorder: io.github.nanunic9379.rideplan.log.TrackRecorder,
    rideId: String,
    day: Long,
    now: Long,
    motion: MotionSamples?,
    noSensors: Boolean,
    trimStillTail: Boolean = false,
): io.github.nanunic9379.rideplan.log.OutingTrack? {
    val fixes = recorder.all.toList()
    return recorder.build(rideId, day, now, leanOf(motion, noSensors, fixes), trimStillTail)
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
    /** The album cover, small and square, kept in memory only while the track plays (#638); null when the player has none. */
    val artwork: androidx.compose.ui.graphics.ImageBitmap? = null,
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
    private val clock: () -> Long = TimeSource.Monotonic.markNow().let { start -> { platform.elapsedMs() ?: start.elapsedNow().inWholeMilliseconds } },
    breakReminderMinutes: Int = 0,
    /** Record the sensors for the lean statistics (#296): the rider's opt-in. */
    recordLean: Boolean = false,
    /**
     * Keep the raw data of this ride when it is marked as done (#296 A6), replacing the previous
     * one: the rider's second opt-in. Without it the recording file is deleted at the end.
     */
    private val keepRawRide: Boolean = false,
    /** Crash detection and the contacts to warn (#229, #310). */
    private val emergency: EmergencySettings = EmergencySettings(),
    private val emergencyTexts: suspend () -> EmergencyTexts? = { null },
    /** The bike whose fuel is counted down (#109, #878), see [FuelRange.rangeLeft]; null, or no usable range (unknown, electric) = no low-range warning. */
    rangeBike: Bike? = null,
    /** Words of the answers to voice commands (#227), in the app language; null = say nothing. */
    private val voiceSay: suspend (VoiceReply) -> String? = { null },
    /** The app language, for the voice grammar (#227). */
    private val voiceLanguage: String = "en",
    /** The rider confirmed "end navigation" by voice (#227). */
    private val onVoiceEnd: () -> Unit = {},
    /**
     * Position sharing with the ride group (#199); null when the ride has no group. The fixes go
     * there; the hub decides whether the rider shares and what is sent.
     */
    private val sharing: io.github.nanunic9379.rideplan.live.LiveShareHub? = null,
    /** The saved ride being navigated, for "share my position" by voice (#227); null when not saved. */
    private val shareId: String? = null,
    /** Battery saver (#172): off, automatic at low battery, or always. */
    private val batterySaver: BatterySaverMode = BatterySaverMode.OFF,
    /** The ride was not ridden before this navigation (#988), see [Navigator]. */
    notBegun: Boolean = false,
    /** By a stop but not on its point, it counts as reached after a countdown (#1001). */
    private val autoNextStop: Boolean = false,
    /** Seconds by a stop before going on to the next one. */
    private val nextStopWaitS: Int = 60,
    /** Enough of the ride was ridden to call it begun (#988), see [BegunMeter]. Once per navigation. */
    private val onBegun: () -> Unit = {},
) {
    /** The road really ridden (#299): in memory until the ride is marked as done. */
    private val recorder = TrackRecorder()
    /** The speed limit of the road along the ride, noted when it changes (#508); null = unknown or off the route. */
    private val limitsRidden = ArrayList<io.github.nanunic9379.rideplan.log.UrbanCorners.Limit>()
    private val motion: MotionSamples? = if (recordLean) MotionSamples() else null
    /** The temporary recording file (#296 A6, #344): only with the lean statistics on. */
    private val recording: RideRecording? = if (recordLean) platform.recordings?.let(::RideRecording) else null
    /** The lean recording was asked for but the phone lacks the sensors. */
    private var noSensors = false
    private val crash: CrashDetector? = if (emergency.active) CrashDetector() else null
    /** The sensors feed the lean recording and the crash detection, whichever is on. */
    private val sink: MotionSink? = if (motion == null && crash == null) null else MotionSink { t, gx, gy, gz, ax, ay, az ->
        // The samples go to the file (no time limit, read back at the end); to memory only without it.
        if (recording?.active == true) recording.add(t, gx, gy, gz, ax, ay, az)
        else motion?.add(t, gx, gy, gz, ax, ay, az)
        if (crash?.onSample(t, gx, gy, gz, ax, ay, az) == true) onCrash()
    }
    /** A crash alert in progress; null otherwise. */
    var alert by mutableStateOf<EmergencyAlert?>(null)
        private set
    private var alertJob: Job? = null
    private val begun = BegunMeter()
    private val nearCountdown = NearStopCountdown(nextStopWaitS * 1000L)
    /** The countdown by a stop (#1001); null when there is none. */
    var nearStop by mutableStateOf<NearStop?>(null)
        private set
    var navigator by mutableStateOf(Navigator(NavRoute(original), notBegun = notBegun, turnText = platform::turnText))
        private set
    var update by mutableStateOf<NavUpdate?>(null)
        private set
    /** The road ridden before the current one was joined (#1003). */
    internal var riddenBefore by mutableStateOf(RiddenBefore.NONE)
        private set
    /** The positions since the rider left the road. */
    private val offRoad = mutableListOf<LatLon>()
    var muted by mutableStateOf(false)
    /** Every spoken line goes through here; its once-per-ride keys live as long as the session, re-routes included. */
    val voice = VoiceBus(
        speaker = object : VoiceSpeaker {
            override fun speak(text: String) = platform.speak(text)
            override fun speakThen(text: String, onDone: () -> Unit) = platform.speakThen(text, onDone)
        },
        clock = clock,
        alongM = { update?.alongM },
        muted = { muted },
    )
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
    /** Off a GPX track (#108): the road back to it, from where the rider is. Null when none is known. */
    var guide by mutableStateOf<Navigator?>(null)
        private set
    var guideUpdate by mutableStateOf<NavUpdate?>(null)
        private set
    private var guideJob: Job? = null
    private var lastGuideMs: Long? = null
    private var rerouteJob: Job? = null
    /** The stops of the road [rerouteJob] computes, or computed last: only for a job still active. */
    private var reroutingTo: List<Stop>? = null
    /** The road being computed is to the beginning of the ride: see [reroute]. */
    private var joining = false
    /** Areas the rider asked to go around while riding (#287): every later reroute keeps them out. */
    private var avoidedWhileRiding: List<io.github.nanunic9379.rideplan.route.AvoidedRoad> = emptyList()
    private val ztlMemory = ZtlMemory()
    private val rerouteBase: Ride get() = if (avoidedWhileRiding.isEmpty()) original else original.copy(avoid = original.avoid + avoidedWhileRiding)
    private var idleJob: Job? = null
    private var lastFix: Fix? = null
    /** Session clock at the last fix, for [fixAgeMs]. */
    private var lastFixAtMs: Long? = null
    private val idle = IdleWatch()
    private var idleCheckedAtMs: Long? = null
    /** The last check found the rider idle but waited for a position. */
    private var idleWaited = false
    private var texts: NoticeTexts? = null
    private var lastNotice: NavNotice? = null
    private val motionTracker = MotionTracker()

    /** How the bike moves now, computed once per fix: every consumer reads this. */
    var rideMotion by mutableStateOf(RideMotion.STOPPED)
        private set

    /** How long the bike has been STOPPED, in ms (0 when it is not). */
    fun stoppedForMs(): Long = motionTracker.stoppedForMs(clock())

    private val breakReminder = BreakReminder(breakReminderMinutes.takeIf { it > 0 }?.times(60_000L) ?: Long.MAX_VALUE)
    var breakReminderDue by mutableStateOf(false)
        private set
    private val range = FuelRange.rangeLeft(rangeBike)

    /** Km left in the tank (#109), counted from the start or "Refueled"; null when the bike's range is unknown. */
    var rangeLeftKm by mutableStateOf(range?.leftKm)
        private set

    /** The fuel stations along the road (#109), for "nearest fuel" (#227); empty when none are known. */
    var fuelStations: List<StationOnRide> = emptyList()

    /** The planned fuel stops of the Ride plan, and the km of range the reserve takes: "nearest fuel" prefers a planned stop in the reserve window. */
    var plannedFuel: List<StationOnRide> = emptyList()
    var reserveKm: Double = 0.0

    /** The microphone is open (#227). */
    var listening by mutableStateOf(false)
        private set
    /** What the voice said last, for "repeat" (#227). */
    private var lastSpoken: String? = null
    /** "End navigation?" was asked and waits for a yes until this time (clock ms). */
    private var endAskedAt: Long? = null

    /** The battery saver is on for this ride (#172): automatic at low battery, or always. */
    var saving by mutableStateOf(false)
        private set
    /** The rider turned the saver off for this ride, from the navigation screen. */
    private var saverDeclined = false
    /** Whether the screen is wanted on now; with the saver off always true. */
    var screenWanted by mutableStateOf(true)
        private set
    private var fixIntervalMs = BatterySaver.FIX_MS
    private var batteryAtStart: Pair<BatteryLevel, Long>? = null
    /** Battery at the last check, to tell the rider what the ride used (#172). */
    var batteryUse by mutableStateOf<BatteryUse?>(null)
        private set

    /**
     * Hairpins and speed cameras on the road, metres along it (#172): the screen wakes before
     * them too, as their warnings are drawn and said by the screen. Set by the screen.
     */
    var alertPointsM: List<Double> = emptyList()

    /** The road being followed: the ride's, or the one computed after leaving it. */
    val ride: Ride get() = navigator.route.ride

    /** A detour from the group's route in progress (#407); null while on the planned route. */
    var detour by mutableStateOf<Detour?>(null)
        private set
    /** The last detour could not be computed (no road data here): the planned route goes on. */
    var detourFailed by mutableStateOf(false)
        private set
    /**
     * The member this ride is going to by "Go there" (#974), whose trip already leads to them: no second road is
     * computed, so the "riding to you" link must not depend on one. Cleared when navigation ends.
     */
    var ridingTo by mutableStateOf<RideTarget?>(null)
        private set
    /** The planned route, on hold while a [detour] is followed. */
    private var held: Navigator? = null
    /** Where the rider left it, in metres. */
    private var heldAtM = 0.0
    private var detourJob: Job? = null
    /** Where the road of a detour to a rider was computed to, and when (fix time). */
    private var detourRoutedTo: LatLon? = null
    private var detourRoutedAtMs = 0L

    /** The planned route, also while a detour is followed: for the group's gaps along it. */
    val plannedRoute: NavRoute get() = held?.route ?: navigator.route

    /** Milliseconds since the last GPS fix arrived, on the session clock; null before the first fix. Read only (#637). */
    fun fixAgeMs(): Long? = lastFixAtMs?.let { (clock() - it).coerceAtLeast(0L) }

    /** Starts navigation, also again after the permission was refused or after the idle pause. */
    fun start() {
        platform.ztlMemory(ztlMemory)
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
        sharing?.onChange = onSharingChange
        platform.keepScreenOn(true)
        platform.showOverLockScreen(saving)
        screenWanted = true
        recording?.begin()
        platform.startLocation(::onFix)
        fixIntervalMs = BatterySaver.FIX_MS
        sink?.let { if (!platform.startMotion(it)) { motion?.clear(); noSensors = true } }
        idle.start(clock())
        if (texts == null) texts = noticeTexts()
        inBackground = update?.finished != true
        publishNotice()
        sharingChanged()
        idleJob?.cancel()
        checkBattery()
        idleJob = scope.launch {
            while (isActive) {
                delay(IDLE_CHECK_MS)
                checkIdle()
                checkBattery()
            }
        }
    }

    fun stop() {
        ridingTo = null
        rerouteJob?.cancel()
        detourJob?.cancel()
        // The pause may come while a road is computed: nothing says it is over any more.
        rerouting = false
        idleJob?.cancel()
        stopBackground()
        platform.stopLocation()
        platform.stopMotion()
        platform.stopSpeaking()
        platform.keepScreenOn(false)
        platform.showOverLockScreen(false)
        // Leaving navigation during the countdown: the rider is fine.
        if (alert?.sent == false) {
            alertJob?.cancel()
            platform.emergencyAlarm(null, null)
            alert = null
        }
    }

    /** Pauses when the bike has not moved for a long time: GPS, voice and notification stop. */
    fun checkIdle() {
        val now = clock()
        // The phone just woke up: it may be coming off a ferry, so the next position is waited for first. Only once in a row.
        val woke = !idleWaited && idleCheckedAtMs.let { it != null && now - it > IDLE_CHECK_MS * 3 }
        idleCheckedAtMs = now
        if (paused || alert != null || permission != true || !idle.idle(now)) { idleWaited = false; return }
        if (woke && lastFixAtMs.let { it == null || now - it > IDLE_CHECK_MS }) { idleWaited = true; return }
        idleWaited = false
        paused = true
        stop()
    }

    fun toggleMute() {
        muted = !muted
        if (muted) { voice.clear(); platform.stopSpeaking() }
    }

    /**
     * "Reroute around" a restricted zone ahead (#287): a new route from here to the stops still
     * ahead with [area] kept out. Does nothing when the ride cannot be routed again or a new
     * route is already being computed.
     */
    fun rerouteAround(area: io.github.nanunic9379.rideplan.route.AvoidedRoad) {
        val fix = lastFix ?: return
        val current = update ?: return
        if (!navigator.route.canReroute || rerouting) return
        // By the whole area: a large zone is kept out one entrance at a time.
        avoidedWhileRiding = avoidedWhileRiding.filterNot { it == area } + area
        reroute(fix, current)
    }

    /** Skip the next real stop: reroute without it when road data is available, otherwise pass it on the track. */
    fun skipNextStop() {
        val mark = navigator.nextStop ?: return
        val fix = lastFix ?: return
        val current = update ?: return
        if (navigator.route.canReroute) {
            // A road already being computed may have a stop this one has not, as a fuel stop just added.
            val ahead = navigator.remainingStops(excludingStopIndex = mark.index)
            val stops = reroutingTo?.takeIf { rerouteJob?.isActive == true }
                ?.filter { it in ahead || it !in navigator.route.ride.stops }?.minus(mark.stop)?.ifEmpty { null } ?: ahead
            // Passed at once: without a new road guidance goes on along this one, and must not lead back to it.
            navigator.skipNextStop()
            update = navigator.refreshed(current)
            reroute(fix, current, stops, joinIfNone = joining && rerouteJob?.isActive == true)
        } else {
            navigator.skipNextStop()
            update = navigator.refreshed(current)
        }
    }

    /**
     * The countdown by the next stop (#1001): at every fix, and every second from the screen, as a parked
     * phone may give few fixes. Never on a detour, nor for the finish.
     */
    fun checkNearStop() {
        if (!autoNextStop) return
        val fix = lastFix
        val u = update
        val moving = rideMotion != RideMotion.STOPPED
        if (rerouting || (moving && (fixAgeMs() ?: 0L) > NEAR_STOP_FIX_MS)) return
        val mark = navigator.nextStop?.takeIf { fix != null && u != null && detour == null && !arrived && !paused }
        val distance = if (mark == null || fix == null) 0.0 else distanceKm(fix.point, mark.stop.point) * 1000
        val road = if (mark == null || u == null || !u.onRoute) null else mark.along - u.alongM
        val left = nearCountdown.update(clock(), mark?.stop?.point, distance, road, moving)
        // Said too: the phone may be in a pocket or behind another app.
        if (nearStop == null && mark != null && left != null && left > 0) speak(Announcement.NearStop(mark, nextStopWaitS))
        nearStop = if (mark == null || left == null) null else NearStop(mark, distance, left, navigator.stopAfter(mark)?.stop?.name, nextStopWaitS)
        if (left == 0) leaveNearStop()
    }

    /** "Not yet": the rider still wants to get to the stop. */
    fun keepNearStop() {
        nearCountdown.notYet(clock())
        nearStop = null
    }

    /** The stop counts as reached: on to the next one, now or at the end of the countdown. */
    fun leaveNearStop() {
        val mark = nearStop?.mark ?: return
        nearStop = null
        val after = navigator.stopsAfter(mark)
        // Passed at once: also without a new road guidance does not lead back to it.
        while (navigator.nextStop?.index == mark.index) navigator.skipNextStop(reached = true) ?: break
        speak(Announcement.Arrived(mark))
        // A road being computed still leads to this stop.
        rerouteJob?.cancel()
        rerouting = false
        val fix = lastFix ?: return
        val current = update ?: return
        if (navigator.route.canReroute && after.isNotEmpty()) reroute(fix, current, after)
    }

    fun dismissArrival() {
        arrived = false
    }

    fun dismissBreakReminder() {
        breakReminder.dismiss()
        breakReminderDue = false
    }

    /** When the ride began, as it was said at the first refuelling: its recording must say the same, or its km count twice. */
    private var countedRide: Long? = null

    /**
     * The rider filled the tank (#109): the range counts from a full tank again. Returns when this ride began (wall
     * clock, [now]) and its km so far, for the odometer: they were ridden on the fuel before. Null with none yet.
     */
    fun refueled(now: Long = kotlin.time.Clock.System.now().toEpochMilliseconds()): Pair<Long, Double>? {
        range?.refuel()
        openBefore = gap to lastGood
        gap = null
        lastGood = null
        justRefueled = true
        rangeLeftKm = range?.leftKm
        val fixes = recorder.all
        if (fixes.isEmpty()) return null
        val began = countedRide ?: (now - (fixes.last().timeMs - fixes.first().timeMs)).also { countedRide = it }
        return began to recorder.km
    }

    /**
     * The rider took the last fill-up back: the range is again the one of the tank before it. [bike] as saved now, for a
     * fill-up made just before this ride. With no position since, a gap is open again: its km are ridden on that tank too.
     */
    fun undoRefueled(bike: Bike?) {
        if (justRefueled) openBefore?.let { (open, good) -> gap = open; lastGood = good; justRefueled = false }
        openBefore = null
        range?.undoRefuel(FuelRange.startLeft(bike))
        rangeLeftKm = range?.leftKm
    }

    /** When this ride began and its km, if the tank was filled on the way; see [refueled]. */
    val refuelledRide: Pair<Long, Double>? get() = countedRide?.let { it to recorder.km }

    /** Re-routes through [at] (#109), on the road data on the phone; no change if the ride cannot be re-routed. */
    fun addFuelStop(at: StationOnRide) {
        val fix = lastFix ?: return
        val current = update ?: return
        // The station is placed along the planned road: not on a detour.
        if (!navigator.route.canReroute || rerouting || detour != null) return
        val stop = Stop(at.station.label, at.station.point, Stop.Kind.STOP, plan = StopPlan(StopPlan.Purpose.FUEL))
        reroute(fix, current, navigator.remainingStopsWith(stop, at.km * 1000))
    }

    fun onFix(fix: Fix) {
        if (paused) return
        voice.pump()
        recorder.add(fix)
        recording?.addFix(fix)
        crash?.onFix(fix)
        val previousFix = lastFix
        lastFix = fix
        lastFixAtMs = clock()
        rideMotion = motionTracker.update(clock(), GroundSpeed.of(fix, previousFix))
        breakReminderDue = breakReminder.update(
            clock(), rideMotion != RideMotion.STOPPED, previousFix?.let { distanceKm(it.point, fix.point) * 1000 } ?: 0.0,
        )
        idle.onFix(fix, clock())
        // A place along another road, as the detour just left, says nothing on this one.
        val before = update.takeIf { updateRoute === navigator.route }
        val u = navigator.update(fix)
        update = u
        updateRoute = navigator.route
        if (range != null) {
            range.add(riddenKm(previousFix, fix, before, u))
            rangeLeftKm = range.leftKm
        }
        if (limitsRidden.lastOrNull()?.kmh != u.speedLimitKmh || limitsRidden.isEmpty()) {
            limitsRidden += io.github.nanunic9379.rideplan.log.UrbanCorners.Limit(fix.timeMs, u.speedLimitKmh)
        }
        if (u.onRoute) rerouteFailed = false
        if (u.onRoute) offRoad.clear() else if (offRoad.lastOrNull()?.let { distanceKm(it, fix.point) * 1000 > OFF_ROAD_STEP_M } != false) offRoad += fix.point
        if (begun.onUpdate(u.alongM.takeIf { u.onRoute && detour == null }, navigator.route.line.length)) onBegun()
        var finished = false
        // On the way to a rider (#407) their place is not the finish: reaching them brings the group route back.
        val toRider = detour as? Detour.ToRider
        var reachedRider = toRider != null && GroupDetour.reached(fix.point, toRider.target)
        for (a in u.announcements) {
            if (a is Announcement.Arrived && a.stop.finish) {
                if (toRider != null) {
                    reachedRider = true
                    continue
                }
                arrived = true
                finished = true
                ridingTo = null
            }
            speak(a)
        }
        if (toRider != null && reachedRider) {
            speak(Announcement.Arrived(StopMark(0, Stop(toRider.nickname, toRider.target), u.alongM, arrival = true, finish = false)))
            endDetour()
        } else if (u.reroute && rerouteJob?.isActive != true && detourJob?.isActive != true) reroute(fix, u, joinIfNone = true)
        checkNearStop()
        followGuide(fix, u)
        applySaver()
        // Sharing stops at the finish (#199); the fix that reached it is not sent.
        if (finished) sharing?.arrived() else sharing?.onFix(fix, rideMotion, ridingToMember(u))
        // At the finish guidance is over: the screen stays, the background service goes.
        if (finished) stopBackground() else publishNotice()
    }

    /** A good position [fix], [onRoad] or not, the last place on [route] at [alongM]; [km] counted since. */
    private class Gap(val fix: Fix, val alongM: Double, val onRoad: Boolean, val route: NavRoute, var km: Double = 0.0)
    /** Set while a step too long to be ridden road by itself waits for a position on the road again. */
    private var gap: Gap? = null
    /** The last good position: a gap begins there, not at a coarse one at the mouth of a tunnel. */
    private var lastGood: Gap? = null
    /** The road [update] is on. */
    private var updateRoute: NavRoute? = null
    /** Refueled since the last fix: a long step to the next one is road ridden before the fill-up. */
    private var justRefueled = false
    /** [gap] and [lastGood] as they were at the last fill-up, for [undoRefueled]. */
    private var openBefore: Pair<Gap?, Gap?>? = null

    /**
     * Km burned between two fixes (#1040). A step over [MAX_STEP_KM] is a glitch or a tunnel: once the position is on
     * the road again (the first one after a tunnel is often beside it), the road ridden meanwhile counts, if it can be
     * ridden in that time.
     */
    private fun riddenKm(previous: Fix?, fix: Fix, before: NavUpdate?, now: NavUpdate): Double {
        // The last fix again, on a road just computed: nothing ridden, and a fill-up still waits for the next one.
        if (fix === previous) return 0.0
        val route = navigator.route
        val good = (fix.accuracyM ?: 0.0) <= GAP_ACCURACY_M
        val step = if (previous == null) 0.0 else distanceKm(previous.point, fix.point)
        val long = step >= MAX_STEP_KM
        val counted = if (long) 0.0 else step
        if (justRefueled) lastGood = null
        justRefueled = false
        if (long && gap == null) gap = lastGood
        val open = gap
        val km = when {
            // Aboard with the GPS on: moving, but not on fuel.
            // Also where the ship sails beside its line on the map.
            open == null -> if (before != null && route.ferryM(before.alongM, maxOf(now.alongM, before.alongM + 1)) > 0 && (now.onRoute || besideFerry(fix, before.alongM))) 0.0 else counted
            // Beside the road for a while: it goes on along another one, and the planned road says nothing.
            !good || (open.route === route && open.onRoad && !now.onRoute && open.km < BESIDE_KM) -> counted
            else -> closeGap(open, fix, now, counted).also { gap = null }
        }
        // The same object as an open gap: counted once.
        gap?.takeIf { it !== lastGood }?.let { it.km += km }
        if (good) {
            if (gap === lastGood) gap?.let { it.km += km }
            lastGood = Gap(fix, now.alongM, now.onRoute, route)
        } else lastGood?.let { it.km += km }
        return km
    }

    /** Off the line of the crossing at [alongM], but not on a road that leaves the port. */
    private fun besideFerry(fix: Fix, alongM: Double): Boolean {
        val route = navigator.route
        val end = route.maneuvers.firstOrNull { it.along > alongM }?.along ?: route.line.length
        return (route.line.snap(fix.point, alongM, end)?.offset ?: Double.MAX_VALUE) <= SHIP_M
    }

    /** The km ridden since [open], less the ones counted; at least [counted], the ones of the last step. */
    private fun closeGap(open: Gap, fix: Fix, now: NavUpdate, counted: Double): Double {
        val straight = distanceKm(open.fix.point, fix.point)
        val most = straight * MAX_GAP_BEND
        // A road computed again in between, or left: only the straight line is known, less the ferries of the old road up to here.
        val same = open.onRoad && open.route === navigator.route && now.onRoute
        val road = if (same) (now.alongM - open.alongM) / 1000 else straight
        // Much longer than the straight line: a shortcut was taken, not that road, nor its ferry.
        // The straight line between two raw positions may be a little longer than the road they are placed on.
        val taken = road in straight * 0.95 - 0.1..most
        val ridden = if (taken) road else straight
        val end = if (open.route === navigator.route && now.onRoute) now.alongM else open.route.line.snap(fix.point, open.alongM, open.alongM + most * 1000)?.along ?: open.alongM
        val ferry = if (taken) open.route.ferryM(open.alongM, end) / 1000 else 0.0
        val seconds = (fix.timeMs - open.fix.timeMs) / 1000.0
        if (ridden * 1000 > seconds * MAX_GAP_MPS) return counted
        return (ridden - ferry - open.km).coerceAtLeast(if (ferry > 0) 0.0 else counted)
    }

    /**
     * Reads the battery (#172), every minute: what the ride used so far, and in automatic mode
     * whether the saver goes on or off.
     */
    fun checkBattery() {
        val level = platform.batteryLevel()
        val now = clock()
        if (level != null) {
            val start = batteryAtStart
            // Charged on the way: the count starts again from here.
            if (start == null || level.percent > start.first.percent) batteryAtStart = level to now
            else batteryUse = BatteryUse(start.first.percent, level.percent, ((now - start.second) / 60_000).toInt())
        }
        val on = !saverDeclined && BatterySaver.active(batterySaver, level, saving)
        if (on != saving) {
            saving = on
            sharing?.batterySaver = on
            platform.showOverLockScreen(on)
            applySaver()
        }
    }

    /** "Battery saver: turn off" on the navigation screen (#172): the screen stays on for the rest of the ride. */
    fun declineSaver() {
        saverDeclined = true
        checkBattery()
    }

    /** Off the road, re-routing or alarmed: the rider must see the screen. */
    private val needsAttention: Boolean get() = rerouting || rerouteFailed || alert != null || arrived || guide != null || nearStop != null

    /** Screen and GPS rate for where the rider is now (#172); with the saver off, screen on and a fix a second. */
    private fun applySaver() {
        if (paused || permission != true) return
        val u = update
        val next = u?.let { BatterySaver.nextEventM(it, navigator.route.stops.map { s -> s.along }, alertPointsM) }
        val attention = needsAttention
        val screen = !saving || BatterySaver.screenOn(u, next, attention, screenWanted)
        if (screen != screenWanted) {
            screenWanted = screen
            platform.keepScreenOn(screen)
            if (screen) platform.wakeScreen()
        }
        val everyFix = crash != null || motion != null
        val interval = if (saving) BatterySaver.fixIntervalMs(u, next, attention, everyFix) else BatterySaver.FIX_MS
        if (interval != fixIntervalMs) {
            fixIntervalMs = interval
            platform.setFixInterval(interval)
        }
    }

    /** A crash was detected (#229): countdown, then the contacts are warned unless the rider is OK. */
    internal fun onCrash() {
        if (alert != null || !emergency.active) return
        val total = emergency.countdownS.coerceAtLeast(5)
        alert = EmergencyAlert(total)
        alertJob = scope.launch {
            val t = emergencyTexts()
            platform.emergencyAlarm(t?.title ?: "RidePlan", t?.notice)
            var left = total
            while (left > 0) {
                // Also when muted: the voice may be the only thing the rider hears.
                if (t != null && (left == total || left % 15 == 0 || left == 10 || left == 5)) voice.say(t.countdown(left), VoiceKind.EMERGENCY)
                delay(1000)
                left--
                alert = alert?.copy(secondsLeft = left)
            }
            sendAlert(t)
        }
    }

    /** "Warn them now": skips the rest of the countdown. */
    fun alertNow() {
        if (alert?.sent != false) return
        alertJob?.cancel()
        alertJob = scope.launch { sendAlert(emergencyTexts()) }
    }

    private suspend fun sendAlert(t: EmergencyTexts?) {
        platform.emergencyAlarm(null, null)
        alert = alert?.copy(secondsLeft = 0, sent = true)
        val place = lastFix?.point?.let { emergencyPlace(it.lat, it.lon) }
        val sms = if (emergency.sms) t?.message?.invoke(place, emergency.medicalNote.trim()) else null
        val outcome = platform.sendEmergency(EmergencyRequest(emergency.contacts, sms, emergency.call))
        alert = alert?.copy(outcome = outcome ?: EmergencyOutcome(0, if (sms != null) emergency.contacts.size else 0, false))
    }

    /** "I'm OK": stops the countdown, or after the alert stops the calls and says it was a false alarm. */
    fun imOk() {
        val a = alert ?: return
        alertJob?.cancel()
        alert = null
        platform.emergencyAlarm(null, null)
        scope.launch {
            val t = emergencyTexts()
            if (a.sent) {
                platform.stopEmergencyCalls()
                if (emergency.sms && t != null) platform.sendEmergency(EmergencyRequest(emergency.contacts, t.allClear, call = false))
            }
            t?.cancelled?.let { voice.say(it, VoiceKind.EMERGENCY) }
        }
    }

    /**
     * Stops the sensors and hands over what was recorded, for "Mark as done". The recording file
     * is closed here and read back by [RecordedRide.build], which then keeps it as the raw data of
     * the last ride if the rider asked for it, else deletes it.
     */
    fun recorded(): RecordedRide {
        platform.stopMotion()
        val files = platform.recordings
        val sealed = recording?.seal() == true && files != null
        val cut = recording?.truncated == true
        val fixes = recorder.all.toList()
        val limits = limitsRidden.toList()
        val counters = recorder.counters()
        val memory = motion
        val missing = noSensors
        val keep = keepRawRide
        val counted = countedRide
        return RecordedRide { now ->
            withContext(Dispatchers.Default) {
                // The samples of the whole ride, read back from the file (#344); the memory ones
                // only where there was no file.
                val samples = if (sealed && files != null) {
                    val fromFile = RideRecording.load(files)?.motion?.also { if (cut) it.markTruncated() }
                    RideRecording.settle(files, keep)
                    fromFile?.takeIf { it.size > 0 } ?: memory
                } else memory
                val lean = io.github.nanunic9379.rideplan.log.UrbanCorners.tag(
                    leanOf(samples, missing, fixes), limits, fixes.firstOrNull()?.timeMs ?: 0L,
                )
                TrackRecorder.build(fixes, rideId = "", day = now, now = now, lean = lean, counters = counters)
                    ?.let { if (counted != null) it.copy(startedAt = counted) else it }
            }
        }
    }

    /**
     * Navigation is over (the screen is gone): stops everything and deletes the recording file
     * unless [recorded] already decided about it.
     */
    fun close() {
        // Sharing itself goes on: the screen is also rebuilt when the activity is recreated. The
        // app stops it when navigation really ends.
        if (sharing?.onChange === onSharingChange) sharing.onChange = null
        platform.setStopSharing(null)
        sharing?.batterySaver = false
        stop()
        recording?.discard()
    }

    private fun publishNotice() {
        if (!inBackground) return
        val t = texts ?: return
        val n = navNotice(update, rerouting, t, distance, sharing = sharing?.status != null)
        if (n == lastNotice) return
        lastNotice = n
        platform.background(n)
    }

    private val onSharingChange: () -> Unit = { sharingChanged() }

    /** Sharing started or stopped: the notification shows "Stop sharing" only while it runs. */
    private fun sharingChanged() {
        publishNotice()
        platform.setStopSharing(if (sharing?.status != null) ::stopSharing else null)
    }

    /** "Stop sharing", on the screen or in the notification (#199). */
    fun stopSharing() {
        sharing?.stopSharing(io.github.nanunic9379.rideplan.live.ShareStop.BY_RIDER)
    }

    private fun stopBackground() {
        if (!inBackground) return
        inBackground = false
        lastNotice = null
        platform.background(null)
    }

    private fun speak(a: Announcement) {
        scope.launch {
            val text = say(a) ?: return@launch
            lastSpoken = text
            voice.say(text, VoiceKind.TURN)
        }
    }

    /**
     * Opens the microphone for one command (#227), only when the rider asks for it: the button on the
     * screen. Pressing again closes it. Recognition runs on the phone ([NavigationPlatform.voiceInput]).
     */
    fun listen() {
        val input = platform.voiceInput ?: return
        if (listening) {
            input.cancel()
            listening = false
            return
        }
        platform.stopSpeaking()
        listening = true
        platform.listeningTone()
        input.listen(voiceLanguage) { result ->
            listening = false
            scope.launch { onVoice(result) }
        }
    }

    internal suspend fun onVoice(result: VoiceResult) {
        when (result) {
            is VoiceResult.Heard -> {
                val asked = endAskedAt?.let { clock() - it <= CONFIRM_MS } == true
                endAskedAt = null
                if (asked) {
                    when (VoiceCommands.parseAnswer(result.text, voiceLanguage)) {
                        VoiceAnswer.YES -> { reply(VoiceReply.Ending); onVoiceEnd(); return }
                        VoiceAnswer.NO -> { reply(VoiceReply.NotEnding); return }
                        null -> {}
                    }
                }
                val command = VoiceCommands.parse(result.text, voiceLanguage)
                if (command == null) reply(VoiceReply.NotUnderstood) else run(command)
            }
            VoiceResult.NoSpeech -> reply(VoiceReply.NotUnderstood)
            VoiceResult.PermissionDenied -> reply(VoiceReply.PermissionDenied)
            VoiceResult.LanguageMissing -> reply(VoiceReply.LanguageMissing)
        }
    }

    /** Runs [command] on the existing navigation actions and says the answer (#227). */
    internal suspend fun run(command: VoiceCommand) {
        val u = update
        when (command) {
            VoiceCommand.REPEAT -> lastSpoken?.let { voice.say(it, VoiceKind.REPLY) } ?: reply(VoiceReply.NotUnderstood)
            VoiceCommand.NEXT_STOP -> {
                val mark = navigator.nextStop
                if (u == null) reply(VoiceReply.NoPosition)
                else if (mark == null) reply(VoiceReply.NoNextStop)
                else reply(VoiceReply.NextStop(mark.stop.name, navigator.tagOf(mark), (mark.along - u.alongM).coerceAtLeast(0.0), navigator.secondsBetween(u.alongM, mark.along)))
            }
            VoiceCommand.HOW_FAR -> if (u == null) reply(VoiceReply.NoPosition) else reply(VoiceReply.HowFar(u.remainingM, navigator.etaSecondsToFinish(u.alongM)))
            VoiceCommand.NEAREST_FUEL -> {
                // Ahead on the road: a station just passed is not worth turning back for.
                val nearest = fuelStations.filter { it.km * 1000 > (u?.alongM ?: 0.0) - 50 }.minByOrNull { it.km }
                val planned = if (u == null || plannedFuel.isEmpty()) null else rangeLeftKm?.let { left ->
                    io.github.nanunic9379.rideplan.route.RidePlanAdvisor.nextPlanned(plannedFuel, u.alongM / 1000, u.alongM / 1000 + left - reserveKm)
                }
                val next = planned ?: nearest
                if (u == null) reply(VoiceReply.NoPosition)
                else if (next == null) reply(VoiceReply.NoFuel)
                else reply(VoiceReply.NearestFuel(next.station.label, (next.km * 1000 - u.alongM).coerceAtLeast(0.0)))
            }
            VoiceCommand.SKIP_STOP -> {
                val mark = navigator.nextStop
                if (mark == null) reply(VoiceReply.NoNextStop)
                else {
                    val tag = navigator.tagOf(mark)
                    skipNextStop()
                    reply(VoiceReply.Skipped(mark.stop.name, tag))
                }
            }
            // The silence is the answer: a spoken "muted" would break the silence asked for.
            VoiceCommand.MUTE -> if (!muted) toggleMute()
            VoiceCommand.UNMUTE -> { muted = false; reply(VoiceReply.VoiceOn) }
            // Asked for out loud, like the switch on the screen: the group sees only what the switch would send.
            VoiceCommand.SHARE_START -> {
                val id = shareId
                if (sharing == null || id == null) reply(VoiceReply.NoSharing)
                else reply(if (sharing.startSharing(id)) VoiceReply.SharingOn else VoiceReply.NoSharing)
            }
            VoiceCommand.SHARE_STOP -> {
                stopSharing()
                reply(VoiceReply.SharingOff)
            }
            VoiceCommand.END_NAVIGATION -> {
                endAskedAt = clock()
                // The answer is one tap away: the microphone reopens by itself once the question is spoken.
                val text = voiceSay(VoiceReply.ConfirmEnd)
                if (text == null) reopenForAnswer() else voice.sayThen(text) { reopenForAnswer() }
            }
        }
    }

    /** Listens for the answer to "End navigation?", only once and only while the question is open (#227). */
    private fun reopenForAnswer() {
        val asked = endAskedAt?.let { clock() - it <= CONFIRM_MS } == true
        if (asked && !listening) listen()
    }

    /** An answer to the rider's command: spoken even when guidance is muted, since it was asked for. */
    private suspend fun reply(r: VoiceReply) {
        val text = voiceSay(r) ?: return
        voice.say(text, VoiceKind.REPLY)
    }

    /**
     * Off a GPX track that cannot be re-routed (#108): a road route to the nearest point ahead on the
     * track, from the road data on the phone, followed turn by turn until the track is reached.
     * Without data only [NavUpdate.rejoin] (arrow and distance) is available. The track is never changed.
     */
    private fun followGuide(fix: Fix, u: NavUpdate) {
        val target = u.rejoin
        if (navigator.route.canReroute || !u.offRoute || target == null) {
            guideJob?.cancel()
            guide = null
            guideUpdate = null
            return
        }
        guide?.let { g ->
            val gu = g.update(fix)
            guideUpdate = gu
            for (a in gu.announcements) if (a is Announcement.Turn || a is Announcement.Continue) speak(a)
            // Arrived or off the guide road: compute it again, from here.
            if (gu.finished || gu.reroute) {
                guide = null
                guideUpdate = null
            }
        }
        val last = lastGuideMs
        if (guide == null && guideJob?.isActive != true && (last == null || fix.timeMs - last >= GUIDE_RETRY_MS)) {
            lastGuideMs = fix.timeMs
            guideJob = scope.launch {
                val options = original.route?.options ?: RouteOptions()
                val fresh = runCatching {
                    platform.reroute(rerouteBase, fix.point, u.bearing ?: fix.bearing, listOf(Stop(null, target.point)), options)
                }.getOrNull()
                if (fresh == null || fresh.straightLines || fresh.line.size < 2) return@launch
                val g = Navigator(NavRoute(fresh), turnText = platform::turnText)
                guide = g
                guideUpdate = g.update(lastFix ?: fix)
            }
        }
    }

    /**
     * "Go to this rider" (#407): the planned route is put on hold and the road leads to [target],
     * the rider's last known place; it follows them as they move ([moveDetourTarget]).
     */
    fun goToRider(id: String, nickname: String, target: LatLon) = startDetour(Detour.ToRider(id, nickname, target))

    /** "Go there" (#974): the trip already leads to this member, so only the "riding to you" link is set. */
    fun ridingToMember(id: String, nickname: String) {
        ridingTo = RideTarget(id, nickname)
    }

    /** "Take the fastest way" (#407): the planned route is put on hold, the fastest road leads to the finish. */
    fun takeFastestWay() = startDetour(Detour.Fastest)

    /** "Back to group route" (#407): the planned route again, rejoined from where the rider is. */
    fun resumeGroupRoute() {
        if (detourJob?.isActive == true) {
            detourJob?.cancel()
            rerouting = false
        }
        if (held == null) return
        endDetour()
        lastFix?.let(::onFix)
    }

    fun dismissDetourFailed() {
        detourFailed = false
    }

    /**
     * The rider being reached moved (#407): the road is computed again when they moved far enough
     * and the last road is old enough ([GroupDetour.shouldFollow]).
     */
    fun moveDetourTarget(id: String, target: LatLon) {
        val d = detour as? Detour.ToRider ?: return
        if (d.id != id || d.target == target) return
        val moved = d.copy(target = target)
        detour = moved
        val fix = lastFix ?: return
        if (detourJob?.isActive == true || !GroupDetour.shouldFollow(detourRoutedTo, target, detourRoutedAtMs, fix.timeMs)) return
        detourJob = scope.launch {
            val fresh = routeDetour(fix, moved) ?: return@launch
            if (detour != moved) return@launch
            follow(Navigator(NavRoute(fresh), turnText = platform::turnText))
            lastFix?.let(::onFix)
        }
    }

    private fun startDetour(next: Detour) {
        val fix = lastFix
        detourJob?.cancel()
        detourFailed = false
        if (fix == null) {
            detourFailed = !(next is Detour.ToRider && ridingTo?.id == next.id)
            return
        }
        rerouteJob?.cancel()
        rerouting = true
        publishNotice()
        detourJob = scope.launch {
            val fresh = routeDetour(fix, next)
            rerouting = false
            if (fresh == null) {
                // Go there (#974): the trip already leads to the member, so no road for the detour is no failure.
                detourFailed = !(next is Detour.ToRider && ridingTo?.id == next.id)
                publishNotice()
                return@launch
            }
            if (held == null) {
                held = navigator
                heldAtM = update?.alongM ?: 0.0
            }
            detour = next
            rerouteFailed = false
            follow(Navigator(NavRoute(fresh), turnText = platform::turnText))
            lastFix?.let(::onFix)
        }
    }

    /** The road of [d] from [fix], on the road data on the phone; null when there is none. */
    private suspend fun routeDetour(fix: Fix, d: Detour): Ride? {
        val planned = held?.route?.ride ?: navigator.route.ride
        if (d is Detour.ToRider) {
            detourRoutedTo = d.target
            detourRoutedAtMs = fix.timeMs
        }
        val options = GroupDetour.options(original.route?.options ?: RouteOptions())
        val fresh = runCatching {
            platform.reroute(rerouteBase, fix.point, update?.bearing ?: fix.bearing, GroupDetour.stops(d, planned.stops), options)
        }
            // Given up by the rider, for the group's road or another rider: not a road that is missing.
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            .getOrNull()
        return fresh?.takeIf { !it.straightLines && it.line.size >= 2 }
    }

    /** The member this rider is going to by "Go to this rider" (#967), with the time and distance left on that road; null otherwise. */
    internal fun ridingToMember(u: NavUpdate): io.github.nanunic9379.rideplan.live.RidingTo? {
        val raw = ridingTo?.id ?: (detour as? Detour.ToRider)?.id ?: return null
        val id = io.github.nanunic9379.rideplan.live.RidingToYou.memberOf(raw)
        return io.github.nanunic9379.rideplan.live.RidingTo(
            memberId = id,
            etaSeconds = navigator.etaSecondsToFinish(u.alongM)?.takeIf { it.isFinite() && it >= 0 }?.roundToInt(),
            distanceM = u.remainingM.takeIf { it.isFinite() && it >= 0 }?.roundToInt() ?: 0,
        )
    }

    /** The planned route comes back; the next fix rejoins it (off it, a new road to the stops ahead). */
    private fun endDetour() {
        val planned = held ?: return
        // A road being computed for the detour must not replace the planned route afterwards.
        if (rerouteJob?.isActive == true) {
            rerouteJob?.cancel()
            rerouting = false
        }
        held = null
        detour = null
        detourRoutedTo = null
        follow(planned, heldAtM)
    }

    /** Guidance goes on along the road of [next], joined at its metre [atM]; the road ridden so far is kept for the map. */
    private fun follow(next: Navigator, atM: Double = 0.0) {
        riddenBefore = riddenBefore.then(navigator.route.line, update?.alongM ?: 0.0, offRoad, atM)
        offRoad.clear()
        navigator = next
    }

    /** [joinIfNone]: without a road to the beginning of a ride not begun, follow the ride's own road from here. */
    private fun reroute(fix: Fix, u: NavUpdate, stops: List<Stop>? = null, joinIfNone: Boolean = false) {
        val d = detour
        // Off the road of a detour: a new one to the same place, with the detour's options.
        val to = stops ?: d?.let { GroupDetour.stops(it, held?.route?.ride?.stops ?: original.stops) } ?: navigator.remainingStops()
        val options = (original.route?.options ?: RouteOptions()).let { if (d != null) GroupDetour.options(it) else it }
        // One at a time: a road still being computed is to the old stops.
        rerouteJob?.cancel()
        rerouting = true
        reroutingTo = to
        joining = joinIfNone
        publishNotice()
        rerouteJob = scope.launch {
            val fresh = runCatching { platform.reroute(rerouteBase, fix.point, u.bearing ?: fix.bearing, to, options) }
                // A cancelled reroute (reset, new fix) is not a failure: leave without touching the state.
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                .getOrNull()
            rerouting = false
            if (fresh == null || fresh.straightLines) {
                rerouteFailed = true
                // No road to the beginning of the ride (#988): better its own road from here than no guidance.
                if (joinIfNone && d == null) navigator.joinHere()
                publishNotice()
                return@launch
            }
            rerouteFailed = false
            follow(Navigator(NavRoute(fresh), turnText = platform::turnText))
            // On the way to the start nothing of the ride is ridden yet.
            val start = original.stops.firstOrNull()?.point
            begun.newRoad(if (d == null && to.size > 1 && to.first().point == start) navigator.route.stops.firstOrNull()?.along ?: 0.0 else 0.0)
            lastFix?.let(::onFix)
        }
    }

    private companion object {
        const val IDLE_CHECK_MS = 60_000L
        const val MAX_STEP_KM = 1.0
        /** Ridden this far beside the road after a gap: it was left. */
        const val BESIDE_KM = 1.0
        /** A ship sails at most this far from its line on the map. */
        const val SHIP_M = 300.0
        /** A pass with hairpins is this many times the straight line at most; a road still longer was not ridden. */
        const val MAX_GAP_BEND = 3.0
        /** A coarse position, as from the phone network, does not end a gap: the next good one does. */
        const val GAP_ACCURACY_M = 50.0
        /** About 180 km/h: a gap crossed faster than this was not ridden. */
        const val MAX_GAP_MPS = 50.0
        const val OFF_ROAD_STEP_M = 15.0
        /** Moving without a position for longer (a tunnel): the countdown by a stop waits. */
        const val NEAR_STOP_FIX_MS = 10_000L
        const val GUIDE_RETRY_MS = 10_000L
        /** How long a spoken "End navigation?" waits for the yes. */
        const val CONFIRM_MS = 20_000L
    }
}

/** The member a "Go there" ride is going to (#974). */
data class RideTarget(val id: String, val nickname: String)
