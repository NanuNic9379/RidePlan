package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.Maneuver
import io.github.nanunic9379.rideplan.route.TurnSign
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * What a GPX file carries (#93).
 * - [ROUTE]: a route for satnavs (Garmin Zūmo, TomTom), with shaping points along the road.
 * - [TRACK]: only the road as a track, plus the stops.
 * - [BOTH]: route and track, as before; the route now has shaping points too.
 */
enum class GpxMode { ROUTE, TRACK, BOTH }

/**
 * Shaping points for a satnav route (#93): a Zūmo or TomTom computes its own road between two
 * route points, so the route gets extra points on the RidePlan road. One right after each key
 * turn, and one every [SPACING_KM] where the road goes on with no turn.
 */
internal object GpxShaping {
    /** At most this far between two route points. */
    const val SPACING_KM = 5.0

    /** No two route points closer than this. */
    const val MIN_GAP_KM = 1.0

    /** A shaping point sits this far after the turn: the satnav knows which way the road leaves. */
    const val AFTER_TURN_KM = 0.15

    /** Garmin and TomTom slow down or split routes with many more points than this. */
    const val MAX_POINTS = 120

    /** Heading change, in degrees, that makes a turn when there are no turn instructions. */
    const val TURN_DEGREES = 50.0

    /** The heading is measured this far before and after a point. */
    private const val TURN_ARM_KM = 0.1

    /** Turns closer than this are one turn: the sharpest one counts. */
    private const val TURN_CLUSTER_KM = 0.3

    /**
     * Indices of [track] that become shaping points, in order. [stopKm]: where the stops sit
     * along the track (they are route points already). [maneuvers]: the turn instructions of a
     * road computed on the phone; without them the turns come from the shape of the track.
     */
    fun indices(
        track: List<LatLon>,
        stopKm: List<Double>,
        maneuvers: List<Maneuver> = emptyList(),
        spacingKm: Double = SPACING_KM,
        minGapKm: Double = MIN_GAP_KM,
        max: Int = MAX_POINTS,
    ): List<Int> {
        if (track.size < 2) return emptyList()
        val cum = cumulativeKm(track)
        val length = cum.last()
        val turns = turnKm(track, cum, maneuvers).map { (it + AFTER_TURN_KM).coerceAtMost(length) }
        var spacing = spacingKm
        var gap = minGapKm
        while (true) {
            val km = place(length, stopKm, turns, spacing, gap)
            if (km.size <= max) return km.map { indexAt(cum, it) }.distinct().filter { i -> stopKm.none { abs(cum[i] - it) < gap / 2 } }
            spacing *= 1.5
            gap *= 1.5
        }
    }

    /** Km of the shaping points: turns first, then fill the long stretches evenly. */
    private fun place(length: Double, stopKm: List<Double>, turns: List<Double>, spacing: Double, gap: Double): List<Double> {
        val fixed = (stopKm + listOf(0.0, length)).sorted().toMutableList()
        val kept = mutableListOf<Double>()
        for (t in turns.sorted()) {
            if (fixed.none { abs(it - t) < gap } && kept.none { abs(it - t) < gap }) kept += t
        }
        val anchors = (fixed + kept).sorted()
        val fill = mutableListOf<Double>()
        anchors.zipWithNext { a, b ->
            val n = ceil((b - a) / spacing - 1e-6).toInt() - 1
            for (k in 1..n) fill += a + (b - a) * k / (n + 1)
        }
        return (kept + fill).sorted()
    }

    /** Km along the track where the road turns. */
    internal fun turnKm(track: List<LatLon>, cum: DoubleArray, maneuvers: List<Maneuver>): List<Double> {
        val fromInstructions = maneuvers.filter { it.sign !in NOT_TURNS }
            .map { cum[it.beginIndex.coerceIn(0, cum.lastIndex)] }
        return if (maneuvers.isNotEmpty()) fromInstructions else sharpBends(track, cum)
    }

    /** Points where the heading changes by at least [TURN_DEGREES] within a short stretch. */
    internal fun sharpBends(track: List<LatLon>, cum: DoubleArray): List<Double> {
        val found = mutableListOf<Pair<Double, Double>>()
        var back = 0
        var ahead = 0
        for (i in 1 until track.lastIndex) {
            while (back + 1 < i && cum[back + 1] <= cum[i] - TURN_ARM_KM) back++
            if (ahead < i) ahead = i
            while (ahead < track.lastIndex && cum[ahead] < cum[i] + TURN_ARM_KM) ahead++
            if (cum[i] - cum[back] < TURN_ARM_KM / 2 || cum[ahead] - cum[i] < TURN_ARM_KM / 2) continue
            val change = headingChange(bearing(track[back], track[i]), bearing(track[i], track[ahead]))
            if (change >= TURN_DEGREES) found += cum[i] to change
        }
        // One turn per cluster: the sharpest point.
        val turns = mutableListOf<Pair<Double, Double>>()
        for (f in found) {
            val last = turns.lastOrNull()
            if (last != null && f.first - last.first < TURN_CLUSTER_KM) {
                if (f.second > last.second) turns[turns.lastIndex] = f
            } else turns += f
        }
        return turns.map { it.first }
    }

    internal fun cumulativeKm(track: List<LatLon>) = DoubleArray(track.size).also { c ->
        for (i in 1 until track.size) c[i] = c[i - 1] + distanceKm(track[i - 1], track[i])
    }

    /** First track index at or after [km]. */
    internal fun indexAt(cum: DoubleArray, km: Double): Int {
        var lo = 0
        var hi = cum.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (cum[mid] < km - 1e-9) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private fun headingChange(a: Double, b: Double): Double {
        val d = abs(a - b) % 360
        return if (d > 180) 360 - d else d
    }

    private fun bearing(a: LatLon, b: LatLon): Double {
        val la1 = a.lat * PI / 180
        val la2 = b.lat * PI / 180
        val dLon = (b.lon - a.lon) * PI / 180
        val y = sin(dLon) * cos(la2)
        val x = cos(la1) * sin(la2) - sin(la1) * cos(la2) * cos(dLon)
        return (atan2(y, x) * 180 / PI + 360) % 360
    }

    private val NOT_TURNS = setOf(TurnSign.DEPART, TurnSign.STRAIGHT, TurnSign.ARRIVE, TurnSign.FERRY)
}
