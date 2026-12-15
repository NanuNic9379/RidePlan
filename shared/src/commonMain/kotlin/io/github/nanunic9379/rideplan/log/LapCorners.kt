package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm

/**
 * One corner as ridden on one lap (#477). [slot] is the corner's number on the circuit (the same
 * on every lap), [atS] seconds from the start of the lap to the corner's entry.
 */
data class LapCorner(
    val slot: Int,
    val curve: CurveStat,
    val atS: Double,
    /** Versus the best lap on the same corner; null on the best lap itself or when it has no such corner. */
    val vsBest: CornerDelta?,
) {
    val entryKmh: Int get() = curve.entryKmh
    val minKmh: Int get() = curve.apexKmh
    val exitKmh: Int get() = curve.exitKmh
    val maxLean: Int get() = curve.absLean
    /** Strongest deceleration into the corner, m/s². */
    val brake: Double get() = curve.brake
    /** When the braking was strongest, seconds from the entry (negative = before); null if unknown. */
    val brakeAt: Double? get() = curve.brakeAt
}

/**
 * This lap's corner minus the best lap's. Positive speed and lean: more than the best lap; positive
 * [atS]: later in the lap, the time lost up to there. Descriptive only.
 */
data class CornerDelta(
    val minKmh: Int,
    val exitKmh: Int,
    val maxLean: Int,
    val brake: Double,
    val atS: Double,
)

/**
 * One timed lap of the session: its [number] (1 = first timed lap), the lap and its corners in
 * order. [behindBestS]: seconds slower than the best lap; null on the best lap or when there is none.
 */
data class LapCorners(
    val number: Int,
    val lap: Lap,
    val corners: List<LapCorner>,
    val isBest: Boolean,
    val behindBestS: Double?,
)

/** A corner of the circuit across the laps: where it is and which lap rode it best. */
data class CircuitCorner(
    val slot: Int,
    val right: Boolean,
    val lat: Double,
    val lon: Double,
    /** The lap number with the highest exit speed on this corner (then the highest slowest speed); null if no lap has it. */
    val bestLap: Int?,
    /** How many laps went through it. */
    val laps: Int,
)

/** The analysis of a finished track session (#477). */
data class SessionAnalysis(
    val laps: List<LapCorners>,
    val corners: List<CircuitCorner>,
    /** The number of the fastest lap whose time can be trusted ([CircuitSession.best]); null when there is none. */
    val bestLap: Int?,
)

/**
 * The lap and corner analysis of a track session, after the ride (#477). Pure: it cuts the curves
 * of the recording (#296) into the timed laps and lines the corners up from lap to lap by where
 * they are, so it is tested with synthetic loops. Nothing here is shown while riding.
 */
object LapAnalysis {
    /** Two curves of different laps this close, metres, on the same side, are the same corner. */
    const val SAME_CORNER_M = 40.0

    /**
     * Analyses [session] with the [curves] of its recording (times from the start of the outing, as
     * the laps). Only timed laps count; curves without a place are left out as they cannot be matched.
     */
    fun analyse(session: CircuitSession, curves: List<CurveStat>): SessionAnalysis {
        val timed = session.timed
        val best = session.best
        val bestNumber = best?.let { timed.indexOf(it) + 1 }
        val perLap = timed.map { lap -> curves.filter { it.hasPlace && it.t >= lap.startS && it.t < lap.startS + lap.seconds }.sortedBy { it.t } }

        // Slots come from the best lap first, then any corner the other laps have on top.
        val slots = ArrayList<Slot>()
        val order = timed.indices.sortedBy { if (it + 1 == bestNumber) 0 else 1 }
        val slotOf = Array(timed.size) { IntArray(perLap[it].size) }
        for (i in order) {
            val taken = HashSet<Int>()
            for ((k, c) in perLap[i].withIndex()) {
                val here = LatLon(c.lat, c.lon)
                val found = slots.indices
                    .filter { it !in taken && slots[it].right == c.right && distanceKm(slots[it].point, here) * 1000 <= SAME_CORNER_M }
                    .minByOrNull { distanceKm(slots[it].point, here) }
                val slot = found ?: slots.size.also { slots += Slot(c.right, here) }
                taken += slot
                slotOf[i][k] = slot
            }
        }

        // The slots are numbered in the order the corners come on a lap.
        val fraction = DoubleArray(slots.size)
        val count = IntArray(slots.size)
        timed.forEachIndexed { i, lap ->
            for ((k, c) in perLap[i].withIndex()) {
                val s = slotOf[i][k]
                fraction[s] += (c.t - lap.startS) / lap.seconds
                count[s]++
            }
        }
        val rank = slots.indices.sortedBy { fraction[it] / count[it] }
        val number = IntArray(slots.size)
        rank.forEachIndexed { n, s -> number[s] = n + 1 }

        val bestCorners = bestNumber?.let { n -> perLap[n - 1].withIndex().associate { (k, c) -> number[slotOf[n - 1][k]] to c } } ?: emptyMap()
        val laps = timed.mapIndexed { i, lap ->
            val isBest = i + 1 == bestNumber
            val corners = perLap[i].mapIndexed { k, c ->
                val n = number[slotOf[i][k]]
                val at = c.t - lap.startS
                val ref = bestCorners[n]?.takeIf { !isBest }
                val delta = ref?.let {
                    CornerDelta(c.apexKmh - it.apexKmh, c.exitKmh - it.exitKmh, c.absLean - it.absLean, c.brake - it.brake, at - (it.t - best!!.startS))
                }
                LapCorner(n, c, at, delta)
            }.sortedBy { it.slot }
            LapCorners(i + 1, lap, corners, isBest, if (best != null && !isBest) lap.seconds - best.seconds else null)
        }

        val circuit = rank.map { s ->
            val ridden = laps.flatMap { l -> l.corners.filter { it.slot == number[s] }.map { l.number to it } }
            val top = ridden.maxWithOrNull(compareBy({ it.second.exitKmh }, { it.second.minKmh }))
            CircuitCorner(number[s], slots[s].right, slots[s].point.lat, slots[s].point.lon, top?.first, ridden.size)
        }
        return SessionAnalysis(laps, circuit, bestNumber)
    }

    private class Slot(val right: Boolean, val point: LatLon)
}
