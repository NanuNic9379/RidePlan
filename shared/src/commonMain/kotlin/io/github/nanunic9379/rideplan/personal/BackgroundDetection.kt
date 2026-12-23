package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.profile.EmergencySettings
import io.github.nanunic9379.rideplan.ride.LatLon

/**
 * What the background ride recording keeps of a ride between planned rides (#505): by default only
 * the figures (distance, time, speed, lean bands), not the road driven; the rider can ask to keep it.
 * Rides started from a plan or by hand are not touched by this.
 */
object BackgroundRideRecord {
    fun outing(track: OutingTrack, keepRoute: Boolean): OutingTrack =
        if (keepRoute) track else track.copy(
            points = "",
            // The curves stay, so the rides still count in the riding trends (#504), but without the
            // place they are in; the lean series has one value per dropped point.
            storedLean = track.storedLean?.copy(
                storedCurves = track.storedLean.storedCurves.map { it.copy(lat = 0.0, lon = 0.0) },
                leanAt = "",
                leanGaps = "",
            ),
        )

    /** The road of the saved ride: empty when only the figures are kept. */
    fun rideTrack(points: List<LatLon>, keepRoute: Boolean): List<LatLon> = if (keepRoute) points else emptyList()
}

/**
 * What the always-on background detection does (#391): record rides for the statistics, watch for
 * crashes outside navigation, or both. Each is its own setting and stays on, also after the app is
 * swiped away or the phone restarts, until the rider turns it off. Both share one foreground
 * service, one GPS listener and one sensor pipeline, so having both costs no more than one.
 */
data class DetectionPlan(val recordRides: Boolean, val detectCrashes: Boolean, val countOdometer: Boolean = false) {
    /** The background service has something to do. */
    val running: Boolean get() = recordRides || detectCrashes || countOdometer

    /**
     * Rides are followed from the GPS: kept in the log ([recordRides]), counted for the odometer of
     * the default bike ([countOdometer], #610), or both. The two are independent switches.
     */
    val followsRides: Boolean get() = recordRides || countOdometer

    /**
     * Gyroscope and accelerometer while moving: crash detection always needs them, the ride
     * recording only for the lean statistics.
     */
    fun needsSensors(leanStats: Boolean): Boolean = detectCrashes || (recordRides && leanStats)

    /**
     * Stillness after which a movement is over. A recorded ride waits for a long stop (fuel, a
     * coffee) before it is saved; crash watching alone lets the sensors rest sooner.
     */
    val restAfterMs: Long get() = if (followsRides) RIDE_END_AFTER_MS else SENSORS_REST_AFTER_MS

    /**
     * While navigating, the navigation records the ride and runs its own crash detector: the
     * background pipeline rests, so a crash is never detected (and reported) twice.
     */
    fun whileNavigating(navigating: Boolean): DetectionPlan = if (navigating) OFF else this

    companion object {
        val OFF = DetectionPlan(recordRides = false, detectCrashes = false)
        const val RIDE_END_AFTER_MS = 10 * 60_000L
        const val SENSORS_REST_AFTER_MS = 3 * 60_000L

        /** Crash watching needs someone to warn: the crash alert on and with at least one contact. */
        fun of(
            rideDetection: Boolean,
            crashDetection: Boolean,
            emergency: EmergencySettings,
            countOdometer: Boolean = false,
        ): DetectionPlan = DetectionPlan(
            // Rides are kept only when the rider asks for it; the odometer counts on its own (#610).
            recordRides = rideDetection,
            detectCrashes = crashDetection && emergency.active,
            countOdometer = countOdometer,
        )
    }
}

/** How hard the background detection listens. */
enum class SensingMode {
    /** Still for a while: a GPS fix now and then, and the low-power motion trigger where the phone has one. */
    IDLE,
    /** Something moves: GPS every few seconds, ready to confirm a ride and start the motion sensors. */
    ALERT,
}

/**
 * Battery care for the always-on detection: listen slowly while the phone lies still, ramp up as
 * soon as a fix shows riding speed or the phone's significant-motion sensor fires, and slow down
 * again after [idleAfterMs] without riding. The clock is the monotonic one of the fixes.
 */
class DetectionPower(
    private val idleAfterMs: Long = IDLE_AFTER_MS,
    /** The phone has a significant-motion sensor: it wakes the detection, so no GPS is needed while idle. */
    val hasMotionTrigger: Boolean = false,
) {
    var mode: SensingMode = SensingMode.ALERT
        private set
    private var lastMovementMs: Long? = null

    /** GPS interval for the current [mode]. */
    val fixIntervalMs: Long get() = if (mode == SensingMode.ALERT) ALERT_FIX_MS else IDLE_FIX_MS

    /**
     * Whether the GPS chip must be listening. While idle on a phone with the significant-motion
     * sensor it is not: passive and network fixes plus the sensor wake it (battery, #B1). Phones
     * without the sensor keep the slow [IDLE_FIX_MS] GPS fallback.
     */
    val usesGps: Boolean get() = mode == SensingMode.ALERT || !hasMotionTrigger

    /** Starts alert: the rider may be setting off right now (the phone just restarted at the bike). */
    fun start(nowMs: Long): SensingMode {
        lastMovementMs = nowMs
        mode = SensingMode.ALERT
        return mode
    }

    /** A GPS fix with its ground speed. */
    fun onSpeed(nowMs: Long, speedMps: Double): SensingMode {
        if (speedMps >= MOVING_MPS) moved(nowMs)
        return mode
    }

    /** The significant-motion sensor fired: the phone is being carried or ridden. */
    fun onMotionTrigger(nowMs: Long): SensingMode {
        moved(nowMs)
        return mode
    }

    /**
     * Periodic check. [busy]: a ride or a possible ride is being followed, or a crash alert is
     * counting down; then the detection never slows down.
     */
    fun onTick(nowMs: Long, busy: Boolean): SensingMode {
        if (busy) moved(nowMs)
        else if (mode == SensingMode.ALERT && nowMs - (lastMovementMs ?: nowMs) >= idleAfterMs) mode = SensingMode.IDLE
        return mode
    }

    private fun moved(nowMs: Long) {
        lastMovementMs = nowMs
        mode = SensingMode.ALERT
    }

    companion object {
        const val MOVING_MPS = 5.0
        const val ALERT_FIX_MS = 5_000L
        /** One fix a minute while still: the GNSS chip sleeps between them. */
        const val IDLE_FIX_MS = 60_000L
        const val IDLE_AFTER_MS = 3 * 60_000L
    }
}

/** What to do when the background detection has to come back without the rider in the app. */
enum class DetectionRestart {
    /** Both settings off: nothing. */
    NOTHING,
    /** Android lets the location service start from the background: start it. */
    START,
    /** Android needs a tap: a notification resumes the service from its action (an allowed start). */
    TAP_TO_RESUME,
    /** The location permission is gone: a notification opens the app, which asks for it again. */
    OPEN_APP,
}

/**
 * Coming back after a reboot, an app update or the system killing the service (#391).
 *
 * Android 11+ gives a location foreground service started from the background no location, and
 * Android 14+ refuses to start it at all (SecurityException), unless the app holds
 * ACCESS_BACKGROUND_LOCATION. BOOT_COMPLETED lifts the general background-start limit but not this
 * one. So: with "Allow all the time" the service starts by itself; without it a notification
 * asks for one tap, since a start from a notification is allowed. Nothing ever fails in silence.
 */
object BackgroundRestart {
    /** First Android version (11) where a background start gets no while-in-use location. */
    const val WHILE_IN_USE_LIMIT_SDK = 30

    fun decide(running: Boolean, location: Boolean, backgroundLocation: Boolean, sdk: Int): DetectionRestart = when {
        !running -> DetectionRestart.NOTHING
        !location -> DetectionRestart.OPEN_APP
        backgroundLocation || sdk < WHILE_IN_USE_LIMIT_SDK -> DetectionRestart.START
        else -> DetectionRestart.TAP_TO_RESUME
    }
}

/** A permission the always-on detection lacks, said next to its switch instead of failing silently. */
enum class DetectionNotice {
    /** No location: nothing can be detected until it is allowed again. */
    LOCATION,
    /** No notifications: Android hides the status and the crash alert's "I am OK" button. */
    NOTIFICATIONS,
    /** Works, but after a restart it waits for one tap unless location is allowed all the time. */
    RESTART_NEEDS_TAP,

    ;

    companion object {
        /** The most important missing piece first; null when nothing is missing or both settings are off. */
        fun of(running: Boolean, location: Boolean, notifications: Boolean, backgroundLocation: Boolean, sdk: Int): DetectionNotice? = when {
            !running -> null
            !location -> LOCATION
            !notifications -> NOTIFICATIONS
            BackgroundRestart.decide(running = true, location = true, backgroundLocation = backgroundLocation, sdk = sdk) ==
                DetectionRestart.TAP_TO_RESUME -> RESTART_NEEDS_TAP
            else -> null
        }
    }
}
