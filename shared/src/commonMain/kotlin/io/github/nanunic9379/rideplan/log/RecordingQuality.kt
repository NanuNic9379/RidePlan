package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * How good the recording of one outing was (#296 A4): the GPS signal and the motion sensors. It
 * says how much the figures can be trusted; it never says anything about the riding. Saved with
 * the outing, beside its lean summary, in a few dozen bytes. Older outings have none.
 */
@Serializable
data class RecordingQuality(
    /** GPS accuracy of the positions kept, metres: the median and the 90th percentile. Null when the phone gave none. */
    val accM: Int? = null,
    val acc90M: Int? = null,
    /** Positions left out because they were less accurate than [TrackRecorder.MAX_ACCURACY_M]. */
    val badFixes: Int = 0,
    /** Positions left out because they jumped further than a motorcycle can go. */
    val jumps: Int = 0,
    /** Stretches of more than [GAP_S] s with no position (tunnel, weak signal, navigation paused), and their total seconds. */
    val gaps: Int = 0,
    val gapS: Int = 0,
    /** The positions stopped at the limit of [TrackRecorder.MAX_FIXES]. */
    val fixesCut: Boolean = false,
    /** Share of the outing covered by motion samples, %; null when the sensors were not recorded. */
    val sensorPct: Int? = null,
    /** Motion samples per second actually received where there were some. */
    val sensorHz: Int? = null,
    /** Mount detection: how much the phone's "up" scattered and moved during the ride, degrees (over 8° = not fixed). */
    val mountDeg: Int? = null,
    val mountMovedDeg: Int? = null,
    /** The bike's forward direction was found; without it the side of the lean comes from the turn. */
    val forward: Boolean? = null,
) {
    /** The GPS part, for an outing of [totalS] seconds; null when the phone gave no accuracy at all. */
    fun gpsLevel(totalS: Int): QualityLevel? {
        val acc = accM ?: return null
        val gapShare = if (totalS > 0) gapS.toDouble() / totalS else 0.0
        return when {
            acc > 15 || gapShare > 0.10 || fixesCut -> QualityLevel.LIMITED
            acc > 8 || (acc90M ?: 0) > 15 || gapShare > 0.02 || badFixes + jumps > 60 -> QualityLevel.FAIR
            else -> QualityLevel.GOOD
        }
    }

    /** The sensor part; null when the sensors were not recorded. */
    fun sensorLevel(status: LeanStatus?): QualityLevel? {
        val pct = sensorPct ?: return null
        return when {
            pct < 80 || status == LeanStatus.NOT_MOUNTED -> QualityLevel.LIMITED
            pct < 97 || (sensorHz ?: RATE) < MIN_GOOD_HZ || forward == false || (mountDeg ?: 0) > 4 -> QualityLevel.FAIR
            else -> QualityLevel.GOOD
        }
    }

    companion object {
        const val GAP_S = 5
        private const val RATE = MotionSamples.RATE_HZ
        /** Below this many samples a second the lean is still found but coarser; 17 (a 50 Hz phone) is fine (#399). */
        private const val MIN_GOOD_HZ = 10

        /** The quality of a recording: [fixes] are the positions kept, [counters] what was left out. */
        internal fun of(fixes: List<Fix>, counters: GpsCounters, sensor: SensorQuality?): RecordingQuality {
            val acc = fixes.mapNotNull { it.accuracyM }.sorted()
            var gaps = 0
            var gapMs = 0L
            for (i in 1 until fixes.size) {
                val dt = fixes[i].timeMs - fixes[i - 1].timeMs
                if (dt > GAP_S * 1000L) { gaps++; gapMs += dt }
            }
            return RecordingQuality(
                accM = acc.percentile(0.5),
                acc90M = acc.percentile(0.9),
                badFixes = counters.inaccurate,
                jumps = counters.jumps,
                gaps = gaps,
                gapS = (gapMs / 1000).toInt(),
                fixesCut = counters.cut,
                sensorPct = sensor?.pct,
                sensorHz = sensor?.hz,
                mountDeg = sensor?.mountDeg,
                mountMovedDeg = sensor?.movedDeg,
                forward = sensor?.forward,
            )
        }

        private fun List<Double>.percentile(p: Double): Int? =
            if (isEmpty()) null else this[((size - 1) * p).roundToInt()].roundToInt()

        /**
         * Coverage of the motion samples over the outing (first to last fix): the time between
         * consecutive samples counts when they are at most 1 s apart (the lean filter starts again
         * after a longer gap). Returns the share in % and the samples per second where covered.
         */
        internal fun coverage(m: MotionSamples, fixes: List<Fix>): Pair<Int, Int?> {
            if (fixes.size < 2) return 0 to null
            val from = fixes.first().timeMs
            val to = fixes.last().timeMs
            val span = to - from
            if (span <= 0) return 0 to null
            var covered = 0L
            var steps = 0
            for (i in 1 until m.size) {
                val a = maxOf(m.timeMs(i - 1), from)
                val b = minOf(m.timeMs(i), to)
                val dt = m.timeMs(i) - m.timeMs(i - 1)
                if (dt > 1000 || b <= a) continue
                covered += b - a
                steps++
            }
            val pct = (covered * 100.0 / span).roundToInt().coerceIn(0, 100)
            val hz = if (covered >= 1000) (steps * 1000.0 / covered).roundToInt() else null
            return pct to hz
        }
    }
}

enum class QualityLevel { GOOD, FAIR, LIMITED }

/** What the track recorder left out, counted while riding. */
internal data class GpsCounters(val inaccurate: Int = 0, val jumps: Int = 0, val cut: Boolean = false)

/** The sensor side of [RecordingQuality], from the lean analysis. */
internal data class SensorQuality(
    val pct: Int,
    val hz: Int?,
    val mountDeg: Int? = null,
    val movedDeg: Int? = null,
    val forward: Boolean? = null,
)
