package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm

/**
 * Where to rejoin a GPX track from [point] (#108): [alongM] metres from the start of the track,
 * [distanceM] in a straight line and [bearing] from the rider, degrees from north.
 */
data class Rejoin(val point: LatLon, val alongM: Double, val distanceM: Double, val bearing: Double)

/** Guidance back to a GPX track (#108). The track itself is never altered: only where to join it is chosen. */
object TrackGuide {
    /**
     * The nearest point of [line] ahead of the last place ridden on it ([lastAlong]); before that,
     * and when nothing lies ahead, the nearest point anywhere (the start of the day).
     * A short stretch behind is allowed, so a detour that rejoins just before the point where the
     * track was left is not sent forwards.
     */
    fun rejoin(line: RouteLine, from: LatLon, lastAlong: Double?): Rejoin? {
        val snap = (lastAlong?.let { line.snap(from, (it - BEHIND_M).coerceAtLeast(0.0)) } ?: line.snap(from)) ?: return null
        return Rejoin(
            point = snap.point,
            alongM = snap.along,
            distanceM = distanceKm(from, snap.point) * 1000,
            bearing = RouteLine.bearing(from, snap.point),
        )
    }

    /** Direction of [rejoin] relative to the way the rider faces ([heading]), degrees clockwise, -180..180. */
    fun relativeBearing(rejoin: Rejoin, heading: Double?): Double {
        val d = (rejoin.bearing - (heading ?: 0.0) + 540) % 360 - 180
        return d
    }

    /** Behind the last point on the track still counts as "ahead" within this distance. */
    const val BEHIND_M = 50.0
}
