package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.Outing
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The rider's pace against the map's (#819): 1.06 means the rider needs 6 % more moving time than
 * the routing estimate for the same roads. Pure, from the rider's own recorded outings, computed
 * and kept on the phone only.
 *
 * Each outing that has both a recorded moving time and the routing estimate of its planned ride
 * gives one ratio. The ratios are combined by a distance-weighted median, so a jam, a photo stop
 * counted as moving or one very fast day cannot move it much. Nothing applies before
 * [MIN_KM] recorded km over at least [MIN_OUTINGS] outings.
 */
object RiderPace {
    /** Recorded km needed before the pace is used. */
    const val MIN_KM = 150.0
    const val MIN_OUTINGS = 3

    /** An outing shorter than this says little about pace. */
    const val MIN_OUTING_KM = 10.0

    /** The recorded km must be within this share of the planned km, else it was not the same roads. */
    private const val KM_TOLERANCE = 0.15

    /** A ratio outside this band is a recording or routing fault, not a pace. */
    private const val MIN_RATIO = 0.5
    private const val MAX_RATIO = 2.0

    /** The factor stays in this band however the data looks. */
    const val MIN_FACTOR = 0.7
    const val MAX_FACTOR = 1.5

    /** One outing: [km] ridden, [movingS] with the bike moving, [plannedS] the routing estimate for the same km. */
    data class Sample(val km: Double, val movingS: Double, val plannedS: Double)

    /** [factor] from [outings] outings and [km] recorded km. */
    data class Result(val factor: Double, val outings: Int, val km: Double) {
        /** Whole percent slower (positive) or faster (negative) than the map. */
        val percent: Int get() = ((factor - 1.0) * 100).roundToInt()
    }

    /** The usable samples of the rider's outings. */
    fun samples(outings: List<Outing>): List<Sample> = outings.mapNotNull { o ->
        val summary = o.track?.summary ?: return@mapNotNull null
        val plannedS = o.ride.seconds?.toDouble() ?: return@mapNotNull null
        if (o.ride.km <= 0 || plannedS <= 0 || summary.movingS <= 0 || summary.km < MIN_OUTING_KM) return@mapNotNull null
        if (abs(summary.km - o.ride.km) / o.ride.km > KM_TOLERANCE) return@mapNotNull null
        // The estimate is for the whole planned ride; scale it to the km really ridden.
        Sample(summary.km, summary.movingS.toDouble(), plannedS * summary.km / o.ride.km)
    }

    /** The pace of [samples], or null when there are too few km or outings to say anything. */
    fun of(samples: List<Sample>): Result? {
        val usable = samples.filter { s ->
            s.km.isFinite() && s.km > 0 && s.movingS > 0 && s.plannedS > 0 && (s.movingS / s.plannedS) in MIN_RATIO..MAX_RATIO
        }
        val km = usable.sumOf { it.km }
        if (usable.size < MIN_OUTINGS || km < MIN_KM) return null
        // Distance-weighted median of the ratios.
        val sorted = usable.map { it.movingS / it.plannedS to it.km }.sortedBy { it.first }
        var acc = 0.0
        val median = sorted.first { (_, w) -> acc += w; acc >= km / 2 }.first
        val factor = (median.coerceIn(MIN_FACTOR, MAX_FACTOR) * 100).roundToInt() / 100.0
        return Result(factor, usable.size, km)
    }

    /** The pace of the rider's [outings]. */
    fun ofOutings(outings: List<Outing>): Result? = of(samples(outings))

    /** The factor to apply: 1 when the rider turned the pace off or there is not enough data. */
    fun factor(enabled: Boolean, outings: List<Outing>): Double =
        if (!enabled) 1.0 else ofOutings(outings)?.factor ?: 1.0
}
