package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm

/**
 * What a ride needs for the stretches without signal (#521) is fetched by itself while the
 * rider navigates, and goes when the navigation ends. This holds the decisions, with no I/O:
 * the road is cut into stretches, the stretch nearest to the rider is fetched first and the
 * rest follow in order, so the data stays ahead of the rider while there is signal. The phone
 * does the fetching (road data cells, map tiles) and the deleting.
 */
object BackgroundData {
    /** About this long a stretch of the road: one map download and a cell or two of road data. */
    const val STRETCH_KM = 40.0

    /** On mobile data the data is fetched at most this far ahead of the rider, so it costs only what is soon needed. */
    const val AHEAD_MOBILE_KM = 120.0

    /** Between two looks at what to fetch next when nothing can be fetched yet. */
    const val IDLE_MS = 30_000L

    /** The rider is looked for this far ahead of the last known progress (a loop passes its start twice). */
    private const val PROGRESS_WINDOW_KM = 50.0

    private const val FIRST_RETRY_MS = 15_000L
    private const val MAX_RETRY_MS = 120_000L

    /** One part of the road. [kms]: the distance from the start of the road at each of [points]. */
    class Stretch(val index: Int, val points: List<LatLon>, val kms: List<Double>) {
        val fromKm: Double get() = kms.first()
        val toKm: Double get() = kms.last()
    }

    /**
     * The road in consecutive stretches of about [lengthKm], each starting where the one before
     * ends. A short rest at the end joins the last stretch. Empty for a road of fewer than two points.
     */
    fun stretches(route: List<LatLon>, lengthKm: Double = STRETCH_KM): List<Stretch> {
        if (route.size < 2) return emptyList()
        val km = ArrayList<Double>(route.size)
        km += 0.0
        for (i in 1 until route.size) km += km[i - 1] + distanceKm(route[i - 1], route[i])
        val total = km.last()
        val out = ArrayList<Stretch>()
        var start = 0
        for (i in 1 until route.size) {
            val last = i == route.lastIndex
            if (last || (km[i] - km[start] >= lengthKm && total - km[i] >= lengthKm / 4)) {
                out += Stretch(out.size, route.subList(start, i + 1), km.subList(start, i + 1))
                start = i
            }
        }
        return out
    }

    /**
     * How far along the road the rider is, in km: the nearest point of the road within
     * [PROGRESS_WINDOW_KM] of the last known [from], so a road that comes back to its start (a
     * loop) is not taken for finished. Without a position, [from] stays.
     */
    fun progressKm(stretches: List<Stretch>, position: LatLon?, from: Double = 0.0): Double {
        if (position == null) return from
        var best = from
        var bestDistance = Double.MAX_VALUE
        for (s in stretches) {
            if (s.toKm < from - 1.0 || s.fromKm > from + PROGRESS_WINDOW_KM) continue
            for (i in s.points.indices) {
                val km = s.kms[i]
                if (km < from - 1.0 || km > from + PROGRESS_WINDOW_KM) continue
                val d = distanceKm(position, s.points[i])
                if (d < bestDistance) {
                    bestDistance = d
                    best = km
                }
            }
        }
        return maxOf(best, from)
    }

    /**
     * The next stretch to fetch: the first one not [done] that the rider has not passed yet, so
     * the stretch they are on comes first and the others in order. Null when there is nothing to
     * fetch now: all done, or on mobile data ([metered]) with the switch off ([onMobile]), or
     * the next stretch is further than [AHEAD_MOBILE_KM] ahead on mobile data, or past [windowEndKm]
     * (see [LazyPieces.windowEndKm]; asked again later).
     */
    fun next(stretches: List<Stretch>, done: Set<Int>, progressKm: Double, metered: Boolean, onMobile: Boolean, windowEndKm: Double? = null): Stretch? {
        if (metered && !onMobile) return null
        val mobileLimit = if (metered) progressKm + AHEAD_MOBILE_KM else Double.MAX_VALUE
        // One piece at a time (#955): nothing beyond the window the details are wanted for.
        val limit = minOf(mobileLimit, windowEndKm ?: Double.MAX_VALUE)
        return stretches.firstOrNull { it.index !in done && it.toKm >= progressKm && it.fromKm <= limit }
    }

    /** Nothing is left to fetch: every stretch is done or already behind the rider. */
    fun finished(stretches: List<Stretch>, done: Set<Int>, progressKm: Double): Boolean =
        stretches.none { it.index !in done && it.toKm >= progressKm }

    /** How long to wait before trying a stretch again after [failures] failures in a row (no signal). */
    fun retryMs(failures: Int): Long {
        if (failures <= 0) return 0
        val shift = (failures - 1).coerceAtMost(8)
        return (FIRST_RETRY_MS shl shift).coerceAtMost(MAX_RETRY_MS)
    }

    /**
     * A map pack made by RidePlan that can go. At the start of the app ([atStart]) nothing is
     * navigating, so every pack goes: the temporary ones of a killed navigation, and the maps an
     * older version saved for rides. When a navigation ends, the temporary ones.
     */
    fun removableMap(info: RideMapInfo, atStart: Boolean): Boolean = atStart || info.temporary
}
