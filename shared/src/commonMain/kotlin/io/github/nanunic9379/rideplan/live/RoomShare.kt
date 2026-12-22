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
)
