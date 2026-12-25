package io.github.nanunic9379.rideplan.live

import kotlinx.serialization.Serializable

/** How exactly a position is shared in a room (#617). */
@Serializable
enum class SharePrecision {
    /** The position as the other sharing modes send it (about 10 m). */
    EXACT,
    /** Only the area: the position snapped to a grid of about 5 km, nothing else (no speed, no heading). */
    CITY,
}

/** The choices of "for how long" when sharing in a room (#617). Always a limit: never open-ended. */
@Serializable
enum class RoomShareDuration { HALF_HOUR, ONE_HOUR, TONIGHT }

/**
 * The rules of sharing one's position in a room outside a ride (#617), without any I/O. The room
 * is the ride group; the rules of when a position goes out ([SharePolicy]) are the same.
 */
object RoomSharePolicy {
    const val HALF_HOUR_MS = 30 * 60_000L
    const val ONE_HOUR_MS = 60 * 60_000L
    /** No sharing outside a ride lasts longer than this, however often it is extended. */
    const val MAX_DURATION_MS = 24 * 60 * 60_000L
    /** "Prolong" adds this much (restarting from now, see [extendedEnd]). */
    const val EXTEND_STEPS_MS = ONE_HOUR_MS
    /** With [SharePrecision.CITY] a position goes out at most this often. */
    const val CITY_INTERVAL_MS = 5 * 60_000L
    /** [SharePrecision.CITY] snaps coordinates to a grid of this many degrees (about 5.5 km). */
    const val CITY_GRID_DEG = 0.05
    /** The rider is reminded this long before the sharing ends (#617), with a "+1 hour" action. */
    const val REMINDER_BEFORE_END_MS = 5 * 60_000L
    /** Radius of the dashed circle drawn for a member who shares only the area (about the grid size). */
    const val APPROX_RADIUS_M = 5_000.0
    /** Slack when recognising a snapped coordinate: positions travel in units of 1e-4 degrees. */
    private const val SNAP_TOLERANCE_DEG = 0.00015
    /** Never offer a "until tonight" shorter than this. */
    const val MIN_TONIGHT_MS = HALF_HOUR_MS
    private const val DAY_MS = 24 * 60 * 60_000L

    /** Milliseconds from [wallNowMs] (epoch) to 23:59 local time, [utcOffsetMin] being the local offset. */
    fun msToEndOfDay(wallNowMs: Long, utcOffsetMin: Int): Long {
        val local = wallNowMs + utcOffsetMin * 60_000L
        val sinceMidnight = ((local % DAY_MS) + DAY_MS) % DAY_MS
        return (DAY_MS - sinceMidnight - 60_000L).coerceAtLeast(0)
    }

    /** How long a sharing started now lasts for [duration]; "tonight" never under [MIN_TONIGHT_MS]. */
    fun durationMs(duration: RoomShareDuration, wallNowMs: Long, utcOffsetMin: Int): Long = when (duration) {
        RoomShareDuration.HALF_HOUR -> HALF_HOUR_MS
        RoomShareDuration.ONE_HOUR -> ONE_HOUR_MS
        RoomShareDuration.TONIGHT -> msToEndOfDay(wallNowMs, utcOffsetMin).coerceIn(MIN_TONIGHT_MS, MAX_DURATION_MS)
    }

    /** How long a sharing that goes on after navigation (#972) lasts: [duration], never over [MAX_DURATION_MS]. */
    fun continueDurationMs(duration: RoomShareDuration, msToDayEnd: Long): Long = when (duration) {
        RoomShareDuration.HALF_HOUR -> HALF_HOUR_MS
        RoomShareDuration.ONE_HOUR -> ONE_HOUR_MS
        RoomShareDuration.TONIGHT -> msToDayEnd.coerceIn(MIN_TONIGHT_MS, MAX_DURATION_MS)
    }

    /**
     * The end after "Prolong": [stepMs] from [nowMs] (it restarts from now, it does not pile up),
     * never earlier than [currentEndMs], never past the end of the day ([msToDayEnd] from now) and
     * never more than [MAX_DURATION_MS] from now. When the day is already over the end stays.
     */
    fun extendedEnd(currentEndMs: Long, nowMs: Long, stepMs: Long, msToDayEnd: Long): Long {
        val cap = maxOf(currentEndMs, nowMs + msToDayEnd).coerceAtMost(nowMs + MAX_DURATION_MS)
        return minOf(maxOf(nowMs + stepMs, currentEndMs), maxOf(cap, currentEndMs))
    }

    /** True when "Prolong" would change nothing: the sharing already ends at the cap. */
    fun canExtend(currentEndMs: Long, nowMs: Long, stepMs: Long, msToDayEnd: Long): Boolean =
        extendedEnd(currentEndMs, nowMs, stepMs, msToDayEnd) > currentEndMs

    /** [ShareStop.EXPIRED] once [nowMs] reached [endsAtMs]; null while it goes on. */
    fun stopReason(endsAtMs: Long?, nowMs: Long): ShareStop? =
        if (endsAtMs != null && nowMs >= endsAtMs) ShareStop.EXPIRED else null

    /**
     * Milliseconds from now until the reminder of the end is due, for a sharing with [remainingMs]
     * left; null when there is no time for one (the end is within [REMINDER_BEFORE_END_MS] already,
     * or past), so nothing is announced after the fact.
     */
    fun reminderDelayMs(remainingMs: Long): Long? =
        (remainingMs - REMINDER_BEFORE_END_MS).takeIf { it > 0 }

    /**
     * True when a received position looks like one shared as "only the area" (#617): no speed (the
     * area mode sends none) and both coordinates on the centre of a grid cell. No flag travels with
     * the position: an exact one lands on a cell centre by chance about 4 times in a million.
     */
    fun isApproximate(lat: Double, lon: Double, speedKmh: Int?): Boolean =
        speedKmh == null &&
            kotlin.math.abs(snap(lat) - lat) <= SNAP_TOLERANCE_DEG &&
            kotlin.math.abs(snap(lon) - lon) <= SNAP_TOLERANCE_DEG

    /**
     * The closed ring of a circle of [radiusM] around ([lat], [lon]) as (lon, lat) pairs, [steps]
     * points plus the closing one, for the dashed circle of an approximate member.
     */
    fun circleRing(lat: Double, lon: Double, radiusM: Double = APPROX_RADIUS_M, steps: Int = 48): List<Pair<Double, Double>> {
        val dLat = radiusM / METRES_PER_DEG
        val dLon = radiusM / (METRES_PER_DEG * kotlin.math.cos(lat * kotlin.math.PI / 180.0).coerceAtLeast(0.01))
        val ring = (0 until steps).map { i ->
            val a = 2 * kotlin.math.PI * i / steps
            (lon + dLon * kotlin.math.cos(a)) to (lat + dLat * kotlin.math.sin(a))
        }
        return ring + ring.first()
    }

    private const val METRES_PER_DEG = 111_320.0

    /** A coordinate snapped to the city grid: the same point for everything within about 5 km. */
    fun snap(value: Double): Double {
        val cell = kotlin.math.floor(value / CITY_GRID_DEG)
        // Round to the grid's own precision: the product of a float step is never exact.
        return kotlin.math.round((cell + 0.5) * CITY_GRID_DEG * 1e6) / 1e6
    }

    /** What leaves the phone for [fix] with [precision]: the whole fix, or only the area. */
    fun applyPrecision(fix: LiveFix, precision: SharePrecision): LiveFix = when (precision) {
        SharePrecision.EXACT -> fix
        SharePrecision.CITY -> LiveFix(lat = snap(fix.lat), lon = snap(fix.lon))
    }

    /** The wait between positions: the usual one, or at least [CITY_INTERVAL_MS] for the city. */
    fun intervalMs(usual: Long, precision: SharePrecision): Long =
        if (precision == SharePrecision.CITY) maxOf(usual, CITY_INTERVAL_MS) else usual
}

/**
 * What the platform needs to share the position outside navigation (#617): location updates fed to
 * [LiveShareHub.onFix] and a visible ongoing notice, both only while sharing. Null where the
 * platform cannot do it, which hides the feature.
 */
class RoomShareActions(
    /** Asks for the permissions sharing needs (location, notifications); false = not given. */
    val request: suspend () -> Boolean,
    /** The hub that sends the positions; the platform feeds its fixes and shows its notice. */
    val hub: LiveShareHub,
    /** Shows the riders who navigate to this rider as notifications (#967); null = no notifications on this platform. */
    val ridingNotices: RidingNoticeActions? = null,
)
