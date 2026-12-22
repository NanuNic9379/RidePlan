package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm

/**
 * An average-speed ("Tutor") section the ride goes through (#155), from km [fromKm] to km [toKm].
 * [stretch]: the section's start gantry, the ride's own points between the two gantries and the end
 * gantry, to draw the section on the map. [limit] is null when OpenStreetMap does not tag one.
 */
data class AverageSpeedOnRide(
    val section: AverageSpeedSection,
    val fromKm: Double,
    val toKm: Double,
    val stretch: List<LatLon>,
) {
    val limit: Int? get() = section.maxspeedKmh
}

object AverageSpeedAlong {
    /** A gantry counts as on the ride when it is this close to the ride's line (they stand at the roadside). */
    const val NEAR_M = 40.0

    /** Two passes of the ride over the same gantry (out and back) are apart by more than this. */
    const val NEW_PASS_KM = 1.0

    /** A section longer than this is not a Tutor section: more likely a wrong pairing of two gantries. */
    const val MAX_SECTION_KM = 80.0

    /**
     * The sections the [line] goes through in the direction they are measured (the `to` gantry after
     * the `from` one), in order along the ride. [totalKm]: as in [FuelAlong.report]. Only where speed
     * warnings are allowed ([countryOf] is [Countries.at] outside tests): Italy.
     */
    fun onRide(
        line: List<LatLon>,
        sections: List<AverageSpeedSection>,
        totalKm: Double? = null,
        countryOf: (LatLon) -> String? = Countries::at,
    ): List<AverageSpeedOnRide> {
        if (line.size < 2 || sections.isEmpty()) return emptyList()
        val geo = FuelAlong.Geometry(line, totalKm)
        val grid = FuelAlong.SegmentGrid(line)
        val cum = DoubleArray(line.size).also { c -> for (i in 1 until line.size) c[i] = c[i - 1] + distanceKm(line[i - 1], line[i]) }
        val scale = if (totalKm != null && totalKm > 0 && cum.last() > 0) totalKm / cum.last() else 1.0
        val out = ArrayList<AverageSpeedOnRide>()
        for (s in sections) {
            val starts = passes(s.from, geo, grid)
            if (starts.isEmpty()) continue
            val ends = passes(s.to, geo, grid)
            if (ends.isEmpty() || !CountryRules.speedCameraWarningsAllowed(countryOf(s.from))) continue
            for (start in starts) {
                val end = ends.firstOrNull { it > start + MIN_SECTION_KM } ?: continue
                if (end - start > MAX_SECTION_KM) continue
                val inner = line.indices.filter { cum[it] * scale in start..end }.map { line[it] }
                out += AverageSpeedOnRide(s, start, end, listOf(s.from) + inner + s.to)
            }
        }
        return out.sortedBy { it.fromKm }
    }

    /** The km of each pass of the ride over [p], the closest point of each, in order. */
    private fun passes(p: LatLon, geo: FuelAlong.Geometry, grid: FuelAlong.SegmentGrid): List<Double> {
        val hits = grid.near(p).map { geo.project(p, it) }.filter { it.second * 1000 <= NEAR_M }.sortedBy { it.first }
        val out = ArrayList<Double>()
        var best: Pair<Double, Double>? = null
        var last = -1.0
        for (h in hits) {
            if (best != null && h.first - last > NEW_PASS_KM) {
                out += best.first
                best = null
            }
            if (best == null || h.second < best.second) best = h
            last = h.first
        }
        best?.let { out += it.first }
        return out
    }

    /** Gantries closer than this along the ride are one point, not a section. */
    private const val MIN_SECTION_KM = 0.05
}

/**
 * Average-speed warnings while navigating (#155): the next section within [warnM] ahead ("starts in
 * 300 m"), then, once inside, how far its end is; the voice says the start once per section when it
 * comes within [warnM], and the end once when it is within [warnM] (or half the section, if shorter).
 * Positions in metres along the navigated line ([AverageSpeedOnRide.fromKm] computed without
 * scaling, like [CameraWatch]).
 */
class AverageSpeedWatch(sections: List<AverageSpeedOnRide>, private val warnM: Double = WARN_M) {
    private val ahead = sections.sortedBy { it.fromKm }
    private val announcedStart = HashSet<Int>()
    private val announcedEnd = HashSet<Int>()

    /** [distanceM]: to the start while [inside] is false, to the end once inside. [announce]: the voice says it now. */
    data class Ahead(val section: AverageSpeedOnRide, val inside: Boolean, val distanceM: Double, val announce: Boolean)

    fun update(alongM: Double): Ahead? {
        for ((i, s) in ahead.withIndex()) {
            val start = s.fromKm * 1000
            val end = s.toKm * 1000
            if (alongM > end + PASSED_M) continue
            val toStart = start - alongM
            if (toStart > warnM) return null
            if (toStart > 0) return Ahead(s, inside = false, distanceM = toStart, announce = announcedStart.add(i))
            val toEnd = end - alongM
            val endWarn = minOf(warnM, (end - start) / 2)
            val first = toEnd in 0.0..endWarn && announcedEnd.add(i)
            // The start of a section the voice never said (the ride began inside it) is not announced late.
            announcedStart += i
            return Ahead(s, inside = true, distanceM = toEnd.coerceAtLeast(0.0), announce = first)
        }
        return null
    }

    companion object {
        const val WARN_M = 500.0
        const val PASSED_M = 15.0
    }
}
