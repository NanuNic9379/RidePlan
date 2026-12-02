package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.profile.BatterySaverMode
import kotlin.math.max
import kotlin.math.roundToInt

/** The phone's battery: [percent] 0-100, [charging] also on a USB or wireless charger. */
data class BatteryLevel(val percent: Int, val charging: Boolean)

/**
 * The battery used by one navigation (#172): from [startPercent] to [endPercent] in [minutes].
 * [perHour] is null when the ride was too short to say, or the phone was charged on the way.
 */
data class BatteryUse(val startPercent: Int, val endPercent: Int, val minutes: Int) {
    val used: Int get() = (startPercent - endPercent).coerceAtLeast(0)
    val perHour: Int?
        get() = if (minutes < MIN_MINUTES || endPercent > startPercent) null else (used * 60.0 / minutes).roundToInt()

    companion object {
        /** Under this the rate per hour is mostly rounding. */
        const val MIN_MINUTES = 15
    }
}

/**
 * Battery saver during navigation (#172), without any platform: when it is on, and what it may
 * turn down. Where the power goes while navigating, biggest first:
 *
 * 1. The screen, kept on for the whole ride: the saver lets it sleep on long stretches with no
 *    turn ahead and wakes it about a kilometre before the next maneuver ([screenOn]).
 * 2. The map drawn at the display rate: between two fixes the rider glides frame by frame
 *    ([RiderPose]). The saver moves the rider once per fix and caps the map at [MAP_FPS].
 * 3. The GPS and the work done on each fix: one fix a second. On long stretches the saver asks
 *    for one every [FIX_LONG_MS] ([fixIntervalMs]), back to one a second well before the next turn.
 * 4. Position sharing (#199): the saver sends at the longest interval of the sharing policy.
 *
 * What it never turns down: the voice (every maneuver is still announced, also with the screen
 * off, #65), the crash detection (#229: it keeps its sensors and needs a fix a second, so the GPS
 * stays at one a second while it is on) and the lean statistics the rider opted into (#296, same).
 */
object BatterySaver {
    /** Automatic mode: on at or under this charge, while not charging. */
    const val AUTO_ON_PERCENT = 20
    /** Automatic mode: off again only over this charge, so it does not flicker around 20%. */
    const val AUTO_OFF_PERCENT = 25

    /** The screen wakes at least this far before a maneuver, as the issue asks. */
    const val WAKE_M = 1000.0
    /** ...and at least this long before it on fast roads (at 130 km/h 1 km is under 30 s). */
    const val WAKE_S = 40.0
    /** Once awake the screen stays on until the next event is this much farther than the wake distance. */
    const val SLEEP_MARGIN_M = 300.0

    const val FIX_MS = 1000L
    const val FIX_LONG_MS = 3000L
    /**
     * The long interval only while the first voice announcement of the next event is at least
     * this far ahead in time: the GPS is back to one fix a second long before the announcement.
     */
    const val LONG_FIX_LEAD_S = 30.0
    /** Under this speed (about 30 km/h: towns, junctions close together) the GPS stays at a fix a second. */
    const val LONG_FIX_MIN_MPS = 8.0

    /** The map frame rate cap while the saver is on. */
    const val MAP_FPS = 20

    /** Whether the saver is on for [mode] at [level]; [wasActive] keeps automatic mode steady. */
    fun active(mode: BatterySaverMode, level: BatteryLevel?, wasActive: Boolean): Boolean = when (mode) {
        BatterySaverMode.OFF -> false
        BatterySaverMode.ON -> true
        BatterySaverMode.AUTO -> when {
            level == null || level.charging -> false
            wasActive -> level.percent <= AUTO_OFF_PERCENT
            else -> level.percent <= AUTO_ON_PERCENT
        }
    }

    /** How far before an event the screen wakes at [speedMps]. */
    fun wakeDistanceM(speedMps: Double?): Double = max(WAKE_M, (speedMps?.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0) * WAKE_S)

    /**
     * Whether the screen must be on with the saver active. [nextEventM]: metres to the next thing
     * the rider must see (a maneuver, a stop, a hairpin or a speed camera), null when nothing is
     * ahead. Off the route, re-routing, before the first fix and at the finish it is always on.
     */
    fun screenOn(update: NavUpdate?, nextEventM: Double?, needsAttention: Boolean, wasOn: Boolean): Boolean {
        if (update == null || needsAttention || update.offRoute || !update.onRoute || update.finished) return true
        val ahead = nextEventM ?: return false
        val wake = wakeDistanceM(update.speedMps)
        return ahead <= if (wasOn) wake + SLEEP_MARGIN_M else wake
    }

    /**
     * The GPS interval with the saver active: [FIX_LONG_MS] on a long stretch on the route at speed,
     * [FIX_MS] otherwise. [everyFix]: a feature that needs a fix a second is on (crash detection,
     * lean statistics).
     */
    fun fixIntervalMs(update: NavUpdate?, nextEventM: Double?, needsAttention: Boolean, everyFix: Boolean): Long {
        if (everyFix || needsAttention || update == null || !update.onRoute || update.offRoute || update.finished) return FIX_MS
        val speed = update.speedMps?.takeIf { it.isFinite() } ?: return FIX_MS
        if (speed < LONG_FIX_MIN_MPS) return FIX_MS
        val ahead = nextEventM ?: return FIX_LONG_MS
        // The first announcement of a maneuver comes this far before it.
        val announced = max(AnnounceDistances.forSpeed(speed).far, wakeDistanceM(speed))
        val leadS = (ahead - announced) / speed
        return if (leadS >= LONG_FIX_LEAD_S) FIX_LONG_MS else FIX_MS
    }

    /**
     * Metres from [alongM] to the nearest event ahead: [update]'s next maneuver, the next [stops]
     * and the [points] (hairpins, speed cameras), all in metres along the route. Null when none.
     */
    fun nextEventM(update: NavUpdate, stops: List<Double>, points: List<Double>): Double? {
        val along = update.alongM
        var best = update.distanceToNextM?.takeIf { update.next != null }
        for (p in stops) if (p >= along) best = minOf(best ?: Double.MAX_VALUE, p - along)
        // A point just passed still counts for a moment: its warning may be on screen.
        for (p in points) if (p >= along - PASSED_M) best = minOf(best ?: Double.MAX_VALUE, (p - along).coerceAtLeast(0.0))
        return best
    }

    private const val PASSED_M = 50.0
}
