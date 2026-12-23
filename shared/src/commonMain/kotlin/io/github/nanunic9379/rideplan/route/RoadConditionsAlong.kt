package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.PI
import kotlin.math.cos

/** A reported condition matched to the route: [m] metres from the start, [offM] metres from the line, travelling [bearingDeg]. */
data class ConditionOnRide(val condition: RoadCondition, val m: Double, val offM: Double, val bearingDeg: Double)

/** One row of the per-route "Road condition" list (#734): reports, unpaved stretches and banned stretches together. */
sealed interface RoadConditionItem {
    /** Metres from the route start where it begins (a point report: [fromM] == [toM]). */
    val fromM: Double
    val toM: Double

    data class Report(val onRide: ConditionOnRide) : RoadConditionItem {
        override val fromM: Double get() = onRide.m
        override val toM: Double get() = onRide.m
    }

    /** An unpaved stretch known from the road data (OpenStreetMap surface tags). */
    data class Unpaved(val stretch: RoughStretch) : RoadConditionItem {
        override val fromM: Double get() = stretch.fromM
        override val toM: Double get() = stretch.toM
    }

    /** A stretch the rider may not use (imported track check). */
    data class Banned(val stretch: BanStretch) : RoadConditionItem {
        override val fromM: Double get() = stretch.fromM
        override val toM: Double get() = stretch.toM
    }
}

/**
 * Offline matching of stored [RoadCondition]s to a route (#734), the same way as
 * [RoadNotesAlong.cameras]: a condition counts when it lies within [NEAR_M] of the route line and
 * its direction of travel fits the way the route passes it. Pure, no network, does not touch routing.
 */
object RoadConditionsAlong {
    /** A report is on the route within this distance of the line (GPS error and lane width). */
    const val NEAR_M = 30.0

    /** A report for one direction is for the route when its heading is within this of the route bearing. */
    const val DIRECTION_TOLERANCE_DEG = RoadNotesAlong.DIRECTION_TOLERANCE_DEG

    /**
     * Live reports ([RoadCondition.isLive] at [nowMs]) that the [line] passes, in order along the
     * route. A report with no heading counts in both directions; one passed twice (out and back)
     * appears for each pass whose direction fits. [totalKm]: the route's length, to scale metres
     * like the surface data ([FuelAlong.report]).
     */
    fun match(line: List<LatLon>, conditions: List<RoadCondition>, nowMs: Long, totalKm: Double? = null): List<ConditionOnRide> =
        match(RouteIndex.scaledTo(line, totalKm), conditions, nowMs)

    fun match(route: RouteIndex, conditions: List<RoadCondition>, nowMs: Long): List<ConditionOnRide> {
        val line = route.line
        if (line.size < 2 || conditions.isEmpty()) return emptyList()
        val live = RoadCondition.liveAt(conditions, nowMs)
        if (live.isEmpty()) return emptyList()
        val geo = route.geo
        val grid = route.grid
        val box = bounds(line)
        val out = ArrayList<ConditionOnRide>()
        for (c in live) {
            val p = LatLon(c.lat, c.lon)
            if (p.lat !in box[0]..box[2] || p.lon !in box[1]..box[3]) continue
            var best: ConditionOnRide? = null
            var lastKm = -1.0
            fun keep() {
                val b = best ?: return
                if (headingFits(c.headingDeg, b.bearingDeg)) out += b
            }
            for (i in grid.near(p)) {
                val (km, off) = geo.project(p, i)
                val offM = off * 1000
                if (offM > NEAR_M) continue
                if (best != null && km - lastKm > RoadNotesAlong.NEW_PASS_KM) {
                    keep()
                    best = null
                }
                if (best == null || offM < best.offM) {
                    best = ConditionOnRide(c, km * 1000, offM, RoadNotesAlong.bearing(line[i], line[i + 1]))
                }
                lastKm = km
            }
            keep()
        }
        return out.sortedBy { it.m }
    }

    /** Whether a report for [heading] (null = both ways) fits a route passing at [bearing]. */
    fun headingFits(heading: Double?, bearing: Double): Boolean =
        heading == null || RoadNotesAlong.angleDiff(heading, bearing) <= DIRECTION_TOLERANCE_DEG

    /**
     * The one "Road condition" list of a route: matched reports, the unpaved [surfaces] and the
     * [bans] of an imported track, ordered by where they begin. Everything beyond the route's
     * [routeLengthM] is dropped. Reports stay separate rows even inside an unpaved stretch: the
     * rider reads both.
     */
    fun merge(
        reports: List<ConditionOnRide>,
        surfaces: RoadSurfaces = RoadSurfaces.NONE,
        bans: TrackBans? = null,
        routeLengthM: Double = Double.MAX_VALUE,
    ): List<RoadConditionItem> {
        val items = reports.map { RoadConditionItem.Report(it) } +
            surfaces.stretches.map { RoadConditionItem.Unpaved(it) } +
            bans?.stretches.orEmpty().map { RoadConditionItem.Banned(it) }
        // Stable order: start, then reports before stretches that start at the same place (the point is the sharper news).
        return items.filter { it.fromM <= routeLengthM }.sortedWith(compareBy({ it.fromM }, { if (it is RoadConditionItem.Report) 0 else 1 }))
    }

    /** Convenience: [match] then [merge]. */
    fun forRoute(
        line: List<LatLon>,
        conditions: List<RoadCondition>,
        nowMs: Long,
        surfaces: RoadSurfaces = RoadSurfaces.NONE,
        bans: TrackBans? = null,
        totalKm: Double? = null,
    ): List<RoadConditionItem> {
        val matched = match(line, conditions, nowMs, totalKm)
        val length = (totalKm ?: line.zipWithNext { a, b -> io.github.nanunic9379.rideplan.ride.distanceKm(a, b) }.sum()) * 1000
        return merge(matched, surfaces, bans, length)
    }

    /** minLat, minLon, maxLat, maxLon of the line grown by the corridor. */
    private fun bounds(line: List<LatLon>): DoubleArray {
        val maxAbsLat = line.maxOf { kotlin.math.abs(it.lat) }.coerceAtMost(85.0)
        val dLat = NEAR_M / 1000 / FuelData.KM_PER_DEG_LAT
        val dLon = NEAR_M / 1000 / (FuelData.KM_PER_DEG_LON * cos(maxAbsLat * PI / 180))
        return doubleArrayOf(line.minOf { it.lat } - dLat, line.minOf { it.lon } - dLon, line.maxOf { it.lat } + dLat, line.maxOf { it.lon } + dLon)
    }
}
