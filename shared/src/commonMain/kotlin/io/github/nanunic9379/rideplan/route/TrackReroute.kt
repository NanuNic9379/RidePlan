package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.distanceKm

/**
 * "Recompute on roads" (#76): an imported track that uses a road closed to the rider's bike becomes
 * a ride of stops (start, finish, the file's own stops that lie on the track and a few shaping
 * points along it), which the engine then routes with the bike's rules. The shaping points keep the
 * route close to the track, but never on or next to a banned stretch, so the engine is free to go
 * around it.
 */
object TrackReroute {
    /** One shaping point about every this many km of track. */
    const val SPACING_KM = 15.0

    /** At most this many shaping points: more would pin the route to the track's own mistakes. */
    const val MAX_SHAPING = 8

    /** Shaping points stay at least this far (along the track) from a banned stretch. */
    const val CLEAR_M = 300.0

    /** A stop of the file is kept when it is at most this far from the track. */
    const val STOP_NEAR_M = 250.0

    /** Two points of the new ride closer than this along the track: the shaping one goes. */
    const val MIN_GAP_M = 2000.0

    /** The ride to route instead of [ride]'s track, given the banned [stretches] of the track. */
    fun ride(ride: Ride, stretches: List<BanStretch>): Ride = ride.copy(
        track = emptyList(),
        stops = stops(ride, stretches),
        route = null,
        routeAlternatives = emptyList(),
        routeChoiceIndex = 0,
    )

    /** The stops of [ride] rebuilt along its track, see [TrackReroute]. */
    fun stops(ride: Ride, stretches: List<BanStretch>): List<Stop> {
        val track = ride.track
        require(track.size >= 2) { "No track to recompute" }
        val cum = DoubleArray(track.size)
        for (i in 1 until track.size) cum[i] = cum[i - 1] + distanceKm(track[i - 1], track[i]) * 1000
        val length = cum.last()
        val banned = zones(stretches)
        fun isBanned(m: Double) = banned.any { m in it }

        // Start and finish: the ends of the track, named after the file's first and last stop when close.
        val first = ride.stops.firstOrNull()?.takeIf { distanceKm(it.point, track.first()) * 1000 <= STOP_NEAR_M }
        val last = ride.stops.lastOrNull()?.takeIf { it !== first && distanceKm(it.point, track.last()) * 1000 <= STOP_NEAR_M }
        val start = Stop(first?.name, track.first(), Stop.Kind.STOP, plan = first?.plan)
        val finish = Stop(last?.name, track.last(), Stop.Kind.STOP, plan = last?.plan)

        // The file's other stops on the track, in track order (a stop off the track or behind the
        // previous one is left out: its place on the track is unknown).
        val kept = ArrayList<Pair<Double, Stop>>()
        var from = 0
        for (stop in ride.stops) {
            if (stop === first || stop === last) continue
            var best = -1
            var bestM = Double.MAX_VALUE
            for (j in from until track.size) {
                val d = distanceKm(stop.point, track[j]) * 1000
                if (d < bestM) { bestM = d; best = j }
            }
            if (best < 0 || bestM > STOP_NEAR_M) continue
            val at = cum[best]
            if (at <= MIN_GAP_M / 4 || at >= length - MIN_GAP_M / 4 || isBanned(at)) continue
            kept += at to stop
            from = best
        }

        // Shaping points, evenly spread, moved out of the banned zones (or dropped).
        val count = minOf(MAX_SHAPING, (length / 1000 / SPACING_KM + 1e-6).toInt())
        val spacing = length / (count + 1)
        val shaping = ArrayList<Double>()
        for (k in 1..count) {
            val target = spacing * k
            val zone = banned.firstOrNull { target in it }
            val at = if (zone == null) target else listOf(zone.start - 1, zone.endInclusive + 1)
                .filter { it > 0 && it < length && !isBanned(it) && kotlin.math.abs(it - target) <= spacing / 2 }
                .minByOrNull { kotlin.math.abs(it - target) } ?: continue
            if (at < MIN_GAP_M || at > length - MIN_GAP_M) continue
            if (kept.any { kotlin.math.abs(it.first - at) < MIN_GAP_M }) continue
            if (shaping.any { kotlin.math.abs(it - at) < MIN_GAP_M }) continue
            shaping += at
        }

        val middle = (kept + shaping.map { it to Stop(null, pointAt(track, cum, it), Stop.Kind.VIA) }).sortedBy { it.first }
        return listOf(start) + middle.map { it.second } + finish
    }

    /** The banned stretches widened by [CLEAR_M] and merged where they meet. */
    private fun zones(stretches: List<BanStretch>): List<ClosedFloatingPointRange<Double>> {
        val out = ArrayList<ClosedFloatingPointRange<Double>>()
        for (s in stretches.sortedBy { it.fromM }) {
            val from = s.fromM - CLEAR_M
            val to = s.toM + CLEAR_M
            val prev = out.lastOrNull()
            if (prev != null && from <= prev.endInclusive) out[out.lastIndex] = prev.start..maxOf(prev.endInclusive, to)
            else out += from..to
        }
        return out
    }

    /** The point [m] metres along [track]. */
    private fun pointAt(track: List<LatLon>, cum: DoubleArray, m: Double): LatLon {
        val i = cum.indexOfFirst { it >= m }
        if (i < 0) return track.last()
        if (i == 0) return track.first()
        val a = track[i - 1]
        val b = track[i]
        val span = cum[i] - cum[i - 1]
        val t = if (span <= 0) 0.0 else (m - cum[i - 1]) / span
        return LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
    }
}
