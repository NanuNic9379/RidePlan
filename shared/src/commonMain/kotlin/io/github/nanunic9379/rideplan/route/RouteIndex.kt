package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon

/** Where a point falls on a route: [alongM] metres along the polyline, [offKm] from the road. */
data class RouteProjection(val alongM: Double, val offKm: Double)

/**
 * One route, one distance convention: **metres along the polyline, unscaled** (the same as
 * `RouteLine.along`, the navigator and the rider's `alongM`). Fuel stations, cameras, ZTL and road
 * conditions are all measured with it, so they compare with the rider's position without a
 * router-versus-polyline ratio in between. Build it once per route (`remember(line)`), not per frame.
 *
 * The plan sheet still shows km scaled to the computed route length: [scaledToKm] (internal) builds
 * that legacy flavour for it. Navigation always uses the unscaled one.
 */
class RouteIndex internal constructor(val line: List<LatLon>, scaledToKm: Double?) {
    constructor(line: List<LatLon>) : this(line, null)

    internal val geo = FuelAlong.Geometry(line, scaledToKm)

    /** The scale asked for, null when unscaled; passed on to matchers that scale on their own. */
    internal val scaledToKm: Double? = scaledToKm

    internal val grid: FuelAlong.SegmentGrid by lazy(LazyThreadSafetyMode.PUBLICATION) { FuelAlong.SegmentGrid(line) }

    /** Length along the polyline in metres (scaled only for the plan-sheet flavour). */
    val lengthM: Double get() = geo.total * 1000

    val lengthKm: Double get() = geo.total

    /** Metres from the start at each vertex of the line: never decreasing. */
    val cumulativeM: DoubleArray by lazy(LazyThreadSafetyMode.PUBLICATION) { DoubleArray(line.size) { geo.cumKm(it) * 1000 } }

    /**
     * The closest point of the route to [p]: its metres along and its distance. Null for a route
     * of fewer than two points or when nothing is within [maxOffKm].
     */
    fun alongOf(p: LatLon, maxOffKm: Double = Double.MAX_VALUE): RouteProjection? {
        if (line.size < 2) return null
        var segments: Iterable<Int> = grid.near(p)
        if (segments.none()) segments = line.indices.take(line.size - 1)
        var best: RouteProjection? = null
        for (i in segments) {
            val (km, off) = geo.project(p, i)
            if (best == null || off < best.offKm) best = RouteProjection(km * 1000, off)
        }
        return best?.takeIf { it.offKm <= maxOffKm }
    }

    /** The point at [alongM] metres along the route, clamped to its ends. */
    fun pointAt(alongM: Double): LatLon? {
        if (line.isEmpty()) return null
        if (line.size == 1) return line[0]
        val cum = cumulativeM
        val m = alongM.coerceIn(0.0, cum.last())
        var lo = 0
        var hi = line.size - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (cum[mid] <= m) lo = mid else hi = mid
        }
        val span = cum[hi] - cum[lo]
        val t = if (span <= 0.0) 0.0 else (m - cum[lo]) / span
        val a = line[lo]
        val b = line[hi]
        return LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
    }

    /** [alongM] shown as km of the computed route (the number the rider sees as the ride's length). */
    fun displayKm(alongM: Double, routeKm: Double?): Double {
        val len = lengthM
        return if (routeKm != null && routeKm > 0 && len > 0) alongM / len * routeKm else alongM / 1000
    }

    internal companion object {
        /** The flavour of the plan sheet: km scaled to the computed route's [totalKm]. */
        fun scaledTo(line: List<LatLon>, totalKm: Double?): RouteIndex = RouteIndex(line, totalKm)
    }
}
