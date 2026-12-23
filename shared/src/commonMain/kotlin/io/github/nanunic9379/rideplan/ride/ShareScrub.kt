package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.RoadCondition

/**
 * The one place where every file that leaves the phone is scrubbed of the rider's private zones
 * (#6): the GPX of a ride, of a day, the "Export all rides" ZIP and the road reports file. The
 * share dialog and the live share use [SharePreview] / [PrivateZones] directly; the rest goes here,
 * so a new export has one obvious call to make.
 */
object ShareScrub {
    private const val DAY_MS = 86_400_000L

    /**
     * [ride] with the zones cut out of it, or null when nothing worth a file is left (the whole
     * ride is inside a zone). The first and last km are kept: only the zones are applied, as in the
     * report's GPX.
     */
    fun ride(ride: Ride, zones: List<PrivateZone>): Ride? =
        SharePreview.of(ride, zones, trimEnds = false).ride.takeIf { it.line.size >= 2 }

    /** True when [lat], [lon] is inside any of [zones]. */
    fun inside(lat: Double, lon: Double, zones: List<PrivateZone>): Boolean {
        if (zones.isEmpty()) return false
        val p = LatLon(lat, lon)
        return zones.any { it.contains(p) }
    }

    /**
     * Road reports as they may leave the phone: those inside a zone are left out, and the moments
     * (created, closed) are rounded down to the day, so a file cannot say when the rider was where.
     */
    fun conditions(all: List<RoadCondition>, zones: List<PrivateZone>): List<RoadCondition> =
        all.filterNot { inside(it.lat, it.lon, zones) }
            .map { it.copy(createdAt = day(it.createdAt), closedAt = it.closedAt?.let(::day)) }

    private fun day(ms: Long): Long = ms.floorDiv(DAY_MS) * DAY_MS
}
