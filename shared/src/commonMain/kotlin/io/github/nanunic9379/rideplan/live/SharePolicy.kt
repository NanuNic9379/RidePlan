package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.nav.RideMotion
import io.github.nanunic9379.rideplan.nav.MotionThresholds
import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PrivateZone
import kotlin.math.abs

/** Why position sharing ended (#199). */
enum class ShareStop {
    /** "Stop sharing", on the screen or in the notification. */
    BY_RIDER,
    /** The finish of the ride was reached. */
    ARRIVED,
    /** [SharePolicy.MAX_DURATION_MS] passed since sharing started. */
    MAX_TIME,
    /** Navigation ended (Exit, Stop in the notification, the app swiped away). */
    NAVIGATION_ENDED,
    /** Sharing in a room outside a ride reached its end time (#617). */
    EXPIRED,
    /** The switch in Settings was turned off while sharing (#617). */
    DISABLED,
}

/** What a sharing in progress does when navigation ends or the finish is reached (#972). */
enum class AfterNavigation {
    /** A room sharing (#617): it is not tied to navigation. */
    UNTOUCHED,
    /** A sharing started in navigation goes on as a timed room sharing. */
    CONVERT,
    /** The sharing ends. */
    STOP,
}

/**
 * The rules of live position sharing (#16, #199), without any I/O: how often a position goes out,
 * when sharing stops by itself, and where nothing may be sent.
 */
object SharePolicy {
    const val MIN_INTERVAL_MS = 15_000L
    const val MAX_INTERVAL_MS = 60_000L
    /** Sharing stops by itself after this long, also when the rider forgot about it. */
    const val MAX_DURATION_MS = 8 * 60 * 60_000L

    /** At or under this speed the bike counts as standing still: one position a minute. */
    const val SLOW_KMH = 10.0
    /** At or over this speed one position every [MIN_INTERVAL_MS]. */
    const val FAST_KMH = 90.0
    /** A change of course this large since the last position sent counts as a turn. */
    const val TURN_DEG = 45.0

    /**
     * Time to wait after the last position sent: [MAX_INTERVAL_MS] when slow or stopped,
     * [MIN_INTERVAL_MS] when fast, in between linearly. A turn of [TURN_DEG] or more since the
     * last position ([turnDeg]) also brings it to the minimum, so friends see the bike take the
     * junction. With no relay [connected], always the maximum: nothing would arrive anyway.
     * With the battery saver on ([saver], #172) also always the maximum.
     */
    fun intervalMs(speedKmh: Double?, turnDeg: Double?, connected: Boolean, saver: Boolean = false): Long {
        if (!connected || saver) return MAX_INTERVAL_MS
        if (turnDeg != null && turnDeg >= TURN_DEG && (speedKmh ?: 0.0) > SLOW_KMH) return MIN_INTERVAL_MS
        val v = speedKmh?.takeIf { it.isFinite() } ?: 0.0
        if (v <= SLOW_KMH) return MAX_INTERVAL_MS
        if (v >= FAST_KMH) return MIN_INTERVAL_MS
        val t = (v - SLOW_KMH) / (FAST_KMH - SLOW_KMH)
        return (MAX_INTERVAL_MS - t * (MAX_INTERVAL_MS - MIN_INTERVAL_MS)).toLong()
    }

    /** Sharing must stop now: at the finish, or [MAX_DURATION_MS] after it started. Null = go on. */
    fun stopReason(startedAtMs: Long, nowMs: Long, arrived: Boolean): ShareStop? = when {
        arrived -> ShareStop.ARRIVED
        nowMs - startedAtMs >= MAX_DURATION_MS -> ShareStop.MAX_TIME
        else -> null
    }

    /**
     * What to do with a sharing ([room]: a room sharing, #617) when it is asked to stop for [reason]:
     * only the end of navigation or the finish are special. A sharing started in navigation goes on
     * as a timed room sharing when [keep] ("Keep sharing after navigation", #972) is on.
     */
    fun afterNavigation(reason: ShareStop, room: Boolean, keep: Boolean): AfterNavigation = when {
        reason != ShareStop.NAVIGATION_ENDED && reason != ShareStop.ARRIVED -> AfterNavigation.STOP
        room -> AfterNavigation.UNTOUCHED
        keep -> AfterNavigation.CONVERT
        else -> AfterNavigation.STOP
    }

    /** False when [p] is inside one of the rider's private zones (#6): such a position never leaves the phone. */
    fun allowed(p: LatLon, zones: List<PrivateZone>): Boolean = zones.none { it.contains(p) }

    /** Smallest angle between two courses, 0-180 degrees. */
    fun turn(fromDeg: Double, toDeg: Double): Double {
        val d = abs(((toDeg - fromDeg) % 360 + 360) % 360)
        return if (d > 180) 360 - d else d
    }
}

/**
 * What live sharing sends while the rider is inside a private zone (#866): the approximate area
 * (the [SharePrecision.CITY] grid, nothing else) or nothing at all.
 */
@kotlinx.serialization.Serializable
enum class PrivateZoneShare { AREA, NOTHING }

/**
 * Decides, fix after fix, which position goes out (#199). The GPS gives a fix every second; this
 * lets one through every 15-60 s ([SharePolicy.intervalMs]). Inside a private zone only the approximate
 * area goes out ([PrivateZoneShare.AREA], #866): never anything finer than the [SharePrecision.CITY]
 * grid, with no speed, heading or stop state, whatever the chosen precision; or nothing at all.
 */
class ShareSchedule(private val precision: SharePrecision = SharePrecision.EXACT) {
    private var lastSentMs: Long? = null
    private var lastHeading: Double? = null

    /** The last fix was inside a private zone: its exact position was held back. */
    var inPrivateZone = false
        private set

    /** The last fix was inside a private zone and only the approximate area is being sent (#866). */
    var areaOnly = false
        private set

    /** The position to send for [fix] at [nowMs] (monotonic), or null to send nothing now. */
    fun next(
        fix: Fix,
        nowMs: Long,
        zones: List<PrivateZone>,
        connected: Boolean,
        saver: Boolean = false,
        motion: RideMotion = MotionThresholds.of(fix.speedMps),
        inZone: PrivateZoneShare = PrivateZoneShare.AREA,
    ): LiveFix? {
        if (!SharePolicy.allowed(fix.point, zones)) {
            val entering = !inPrivateZone
            inPrivateZone = true
            if (inZone != PrivateZoneShare.AREA) {
                areaOnly = false
                return null
            }
            areaOnly = true
            // The area moves slowly: the city interval at most, but right away on entering a zone, so the
            // others do not keep an exact position that is now stale.
            val last = lastSentMs
            if (!entering && last != null && nowMs - last < RoomSharePolicy.CITY_INTERVAL_MS) return null
            lastSentMs = nowMs
            return RoomSharePolicy.applyPrecision(LiveFix(lat = fix.point.lat, lon = fix.point.lon), SharePrecision.CITY)
        }
        inPrivateZone = false
        areaOnly = false
        val speedKmh = fix.speedMps?.takeIf { it.isFinite() && it >= 0 }?.times(3.6)
        val heading = fix.bearing?.takeIf { it.isFinite() }
        val turn = if (heading != null && lastHeading != null) SharePolicy.turn(lastHeading!!, heading) else null
        val last = lastSentMs
        val wait = RoomSharePolicy.intervalMs(SharePolicy.intervalMs(speedKmh, turn, connected, saver), precision)
        if (last != null && nowMs - last < wait) return null
        return build(fix, nowMs, speedKmh, heading, motion)
    }

    /**
     * The position to send right now for [fix], whatever the interval (#861: someone asked who is
     * there), or null when the normal rules withhold it (private zone). Counts as a send.
     */
    fun now(
        fix: Fix,
        nowMs: Long,
        zones: List<PrivateZone>,
        motion: RideMotion = MotionThresholds.of(fix.speedMps),
        inZone: PrivateZoneShare = PrivateZoneShare.AREA,
    ): LiveFix? {
        if (!SharePolicy.allowed(fix.point, zones)) {
            inPrivateZone = true
            areaOnly = inZone == PrivateZoneShare.AREA
            if (!areaOnly) return null
            lastSentMs = nowMs
            return RoomSharePolicy.applyPrecision(LiveFix(lat = fix.point.lat, lon = fix.point.lon), SharePrecision.CITY)
        }
        inPrivateZone = false
        areaOnly = false
        val speedKmh = fix.speedMps?.takeIf { it.isFinite() && it >= 0 }?.times(3.6)
        return build(fix, nowMs, speedKmh, fix.bearing?.takeIf { it.isFinite() }, motion)
    }

    private fun build(fix: Fix, nowMs: Long, speedKmh: Double?, heading: Double?, motion: RideMotion): LiveFix {
        lastSentMs = nowMs
        if (heading != null) lastHeading = heading
        return RoomSharePolicy.applyPrecision(
            LiveFix(
                lat = fix.point.lat,
                lon = fix.point.lon,
                speedKmh = speedKmh,
                headingDeg = heading,
                stopped = motion == RideMotion.STOPPED,
            ),
            precision,
        )
    }
}

/**
 * The newest position of each friend (#200), kept in arrival order: what [FriendsFeed] hands to the
 * map. An older position (by [FriendPosition.receivedAtMs]) never replaces a newer one.
 */
class LatestPositions(private val maxFriends: Int = 64) {
    private val latest = LinkedHashMap<String, FriendPosition>()

    fun add(p: FriendPosition): List<FriendPosition> {
        val old = latest[p.id]
        if (old == null || p.newerThan(old) || (p.sameFixAs(old) && p.ridingToMe != old.ridingToMe)) {
            latest.remove(p.id)
            latest[p.id] = p
            while (latest.size > maxFriends) latest.remove(latest.keys.first())
        }
        return latest.values.toList()
    }
}
