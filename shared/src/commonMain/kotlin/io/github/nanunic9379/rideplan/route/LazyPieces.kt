package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm

/**
 * Navigation details one ride piece at a time (#955). A ride is cut into pieces at its stops
 * (the legs between stops). The local roads (level 2 packs, #898) of a piece are fetched when its
 * turn comes, and the ones already ridden are freed. Decisions only, with no I/O: the phone does
 * the fetching ([BackgroundData]) and the deleting (the area locks of the downloads).
 */
object LazyPieces {
    /** The details are kept ready at least this far ahead of the rider, along the route. */
    const val LOOKAHEAD_KM = 150.0

    /** A first piece shorter than this is not enough to leave with: the second one comes too. */
    const val SHORT_PIECE_KM = 150.0

    /** Details of cells further behind the rider than this, along the route, may be freed. */
    const val BEHIND_KM = 50.0

    /** On an unmetered network while charging, this far ahead is fetched in full. */
    const val PREFETCH_KM = 400.0

    /** Distance along [track] of each point, from the start. */
    fun kms(track: List<LatLon>): List<Double> {
        val out = ArrayList<Double>(track.size)
        for (i in track.indices) out += if (i == 0) 0.0 else out[i - 1] + distanceKm(track[i - 1], track[i])
        return out
    }

    /**
     * Where each of [stops] falls along [track], in km: the nearest point of the track at or after
     * the previous stop, so a loop that returns to its start keeps the order. Empty for no track.
     */
    fun stopKms(track: List<LatLon>, stops: List<LatLon>): List<Double> {
        if (track.isEmpty()) return emptyList()
        val km = kms(track)
        var from = 0
        return stops.map { s ->
            var best = from
            var bestD = Double.MAX_VALUE
            for (i in from until track.size) {
                val d = distanceKm(s, track[i])
                if (d < bestD) { bestD = d; best = i }
            }
            from = best
            km[best]
        }
    }

    /** The km at which each piece ends: the stops after the first, the last one at the end of the track. */
    fun pieceEnds(stopKms: List<Double>, totalKm: Double): List<Double> {
        val ends = stopKms.drop(1).filter { it > 0.0 && it < totalKm }.distinct().sorted()
        return ends + totalKm
    }

    /**
     * Where the details are needed before departure: the end of the first piece, and of the second
     * when the first is shorter than [SHORT_PIECE_KM]. Zero without pieces.
     */
    fun departureEndKm(ends: List<Double>): Double = when {
        ends.isEmpty() -> 0.0
        ends.size == 1 || ends[0] >= SHORT_PIECE_KM -> ends[0]
        else -> ends[1]
    }

    /**
     * The km along the route up to which the details are wanted now, for a rider at [progressKm]:
     * the departure pieces, or [LOOKAHEAD_KM] ahead, whichever is further. [prefetch] (unmetered
     * network while charging): [PREFETCH_KM] ahead.
     */
    fun windowEndKm(progressKm: Double, ends: List<Double>, prefetch: Boolean = false): Double {
        val ahead = progressKm + if (prefetch) PREFETCH_KM else LOOKAHEAD_KM
        return maxOf(ahead, departureEndKm(ends))
    }

    /** The last km at which the route passes within the details band of [pack]; null if it never does. */
    fun lastKmIn(route: List<LatLon>, kms: List<Double>, pack: RoutingPack): Double? {
        for (i in route.lastIndex - 1 downTo 0) {
            if (Corridor.near(route[i], route[i + 1], pack.bbox, RoutingCells.DETAIL_BAND_KM)) return kms[i + 1]
        }
        return null
    }

    /**
     * Whether the details of a cell may be freed (#955). [lastKm]: the last km of the route in the
     * cell (null: the route never touches it). It stays when [shared] (another saved ride, or the
     * return leg of this one, needs it) or [pinned] (an area the rider downloaded or pinned), and
     * while the rider is not more than [BEHIND_KM] past it; when the ride has [ended] all ridden cells go.
     */
    fun freeable(lastKm: Double?, progressKm: Double, ended: Boolean, shared: Boolean, pinned: Boolean): Boolean {
        if (shared || pinned || lastKm == null) return false
        return ended || lastKm < progressKm - BEHIND_KM
    }

    /**
     * The level 2 packs of [cells] that this ride's navigation may let go, given the packs it
     * [held] and the ones [keep] needs by others ([AutoData.keep] of the other saved rides and the
     * return leg). Packs of areas the rider adopted are not in [held], so they are never listed.
     */
    fun ridden(
        cells: RoutingCells,
        route: List<LatLon>,
        held: Set<String>,
        keep: Set<String>,
        progressKm: Double,
        ended: Boolean,
        pinned: Set<String> = emptySet(),
    ): List<RoutingPack> {
        if (route.size < 2) return emptyList()
        val km = kms(route)
        return cells.packs.filter { it.level == 2 && it.id in held }.filter { p ->
            freeable(lastKmIn(route, km, p), progressKm, ended, shared = p.id in keep, pinned = p.id in pinned)
        }
    }
}
