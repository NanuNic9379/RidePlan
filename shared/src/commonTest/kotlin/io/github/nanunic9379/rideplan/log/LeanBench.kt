package io.github.nanunic9379.rideplan.log

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The validation bench of the lean analysis (#296 A6), pure part: what a recording is expected to
 * give, and how far the analysis is from it. The file part (finding fixtures, writing sidecars) is
 * `LeanFixtureBenchTest` in androidHostTest. See docs/handbook/lean-validation.md.
 */
@Serializable
data class LeanExpectation(
    val status: LeanStatus,
    /** A curve's max lean may move this much, degrees, before it counts as a change. */
    val leanToleranceDeg: Int = 2,
    /** A curve's start may move this much, seconds. */
    val timeToleranceS: Int = 3,
    /**
     * With a reference CSV next to the fixture: the least share (0..1) of curves whose max lean is
     * within [LeanReference.WITHIN_DEG] of the reference. Null = only report it.
     */
    val referenceMinWithin: Double? = null,
    val curves: List<ExpectedCurve> = emptyList(),
) {
    companion object {
        val json = Json { prettyPrint = true; encodeDefaults = true; ignoreUnknownKeys = true }

        /** What [summary] gives today, keeping the tolerances of [previous]. */
        fun of(summary: LeanSummary, previous: LeanExpectation? = null) = LeanExpectation(
            status = summary.status,
            leanToleranceDeg = previous?.leanToleranceDeg ?: 2,
            timeToleranceS = previous?.timeToleranceS ?: 3,
            referenceMinWithin = previous?.referenceMinWithin,
            curves = summary.curves.map { ExpectedCurve(it.t, if (it.right) "R" else "L", it.maxLean) },
        )
    }
}

/** One expected curve: start, seconds from the first GPS fix; side L or R; max lean, degrees (signed). */
@Serializable
data class ExpectedCurve(val t: Int, val side: String, val maxLean: Int)

object LeanBench {
    /**
     * The differences between [expected] and what the analysis gave ([actual]); empty when they
     * match: same status, same number of curves, same sides in the same order, and each curve's
     * start and max lean within the tolerances.
     */
    fun compare(expected: LeanExpectation, actual: LeanSummary): List<String> {
        val out = ArrayList<String>()
        if (expected.status != actual.status) out += "status ${actual.status}, expected ${expected.status}"
        val sides = actual.curves.joinToString("") { if (it.right) "R" else "L" }
        val wantSides = expected.curves.joinToString("") { it.side }
        if (actual.curves.size != expected.curves.size) out += "${actual.curves.size} curves, expected ${expected.curves.size}"
        if (sides != wantSides) {
            out += "sides $sides, expected $wantSides"
            return out
        }
        expected.curves.zip(actual.curves).forEachIndexed { i, (want, got) ->
            if (abs(got.t - want.t) > expected.timeToleranceS) out += "curve ${i + 1}: starts at ${got.t} s, expected ${want.t} s"
            if (abs(got.maxLean - want.maxLean) > expected.leanToleranceDeg) {
                out += "curve ${i + 1}: max lean ${got.maxLean}°, expected ${want.maxLean}° ± ${expected.leanToleranceDeg}°"
            }
        }
        return out
    }
}

/**
 * Comparison with a lean series from another app or a datalogger (#296 A6).
 *
 * CSV format: one sample per line, `time_s,lean_deg`. `time_s` is seconds from the first GPS fix of
 * the recording (the zero of [CurveStat.t]); `lean_deg` is degrees, positive to the right. An
 * optional header line (`time_s,lean_deg`), empty lines and lines starting with `#` are skipped.
 * Decimal point, comma or semicolon as separator. Lines must be in time order. Any rate works;
 * 10 Hz or more is best.
 */
object LeanReference {
    /** A curve's max lean within this many degrees of the reference counts as a match. */
    const val WITHIN_DEG = 5.0

    class Sample(val timeS: Double, val leanDeg: Double)

    fun parse(text: String): List<Sample> {
        val out = ArrayList<Sample>()
        text.lineSequence().forEachIndexed { n, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
            val cells = line.split(',', ';', '\t').map { it.trim() }
            val t = cells.getOrNull(0)?.toDoubleOrNull()
            val lean = cells.getOrNull(1)?.toDoubleOrNull()
            if (t == null || lean == null) {
                if (out.isEmpty() && cells.getOrNull(0)?.toDoubleOrNull() == null) return@forEachIndexed // header
                throw IllegalArgumentException("line ${n + 1}: expected time_s,lean_deg, got \"$raw\"")
            }
            require(out.isEmpty() || t > out.last().timeS) { "line ${n + 1}: time $t is not after ${out.last().timeS}" }
            out += Sample(t, lean)
        }
        return out
    }

    /** One curve against the reference; [reference] is null when the reference has no sample in it. */
    class CurveError(val index: Int, val t: Int, val maxLean: Int, val reference: Double?) {
        /** |ours| − |reference|, degrees; positive = we say the bike leaned more. */
        val error: Double? get() = reference?.let { abs(maxLean) - abs(it) }
    }

    class Report(val curves: List<CurveError>) {
        val covered: List<CurveError> get() = curves.filter { it.reference != null }
        /** Share (0..1) of the covered curves within ±[WITHIN_DEG]; null when none is covered. */
        val withinShare: Double? get() = covered.takeIf { it.isNotEmpty() }?.let { c -> c.count { abs(it.error!!) <= WITHIN_DEG }.toDouble() / c.size }
        val meanAbsError: Double? get() = covered.takeIf { it.isNotEmpty() }?.let { c -> c.sumOf { abs(it.error!!) } / c.size }

        override fun toString() = buildString {
            appendLine("curve  start  ours  reference  error")
            for (c in curves) {
                val ref = c.reference?.let { fmt(it) } ?: "-"
                val err = c.error?.let { fmt(it) } ?: "-"
                appendLine("${c.index.toString().padStart(5)}  ${c.t.toString().padStart(4)} s  ${c.maxLean.toString().padStart(3)}°  ${ref.padStart(8)}°  ${err.padStart(5)}°")
            }
            val share = withinShare?.let { "${(it * 100).roundToInt()} %" } ?: "-"
            append("within ±${WITHIN_DEG.roundToInt()}°: $share of ${covered.size} covered curves (${curves.size - covered.size} without reference)")
            meanAbsError?.let { append(", mean |error| ${fmt(it)}°") }
        }

        private fun fmt(v: Double) = ((v * 10).roundToInt() / 10.0).toString()
    }

    /**
     * Each curve of [summary] against [reference]: the reference's largest |lean| (with its sign)
     * from the curve's start to its end, plus one second because [CurveStat.t] is rounded down.
     * [offsetS] is added to the reference times first, when its clock was not aligned.
     */
    fun compare(summary: LeanSummary, reference: List<Sample>, offsetS: Double = 0.0): Report {
        val curves = summary.curves.mapIndexed { i, c ->
            val from = c.t.toDouble()
            val to = c.t + c.durS + 1.0
            val inside = reference.filter { it.timeS + offsetS in from..to }
            CurveError(i + 1, c.t, c.maxLean, inside.maxByOrNull { abs(it.leanDeg) }?.leanDeg)
        }
        return Report(curves)
    }

    /**
     * The shift of the reference clock, seconds (within ±[maxShiftS], 0.1 s steps), that best lines
     * it up with our 10 Hz lean series (least mean squared difference): a help to align a series
     * whose zero is not the first GPS fix. Null when they never overlap.
     */
    internal fun bestOffsetS(result: LeanResult, firstFixMs: Long, reference: List<Sample>, maxShiftS: Double = 30.0): Double? {
        val s = result.series ?: return null
        if (reference.isEmpty()) return null
        var best: Double? = null
        var bestErr = Double.MAX_VALUE
        val steps = (maxShiftS * 10).roundToInt()
        for (k in -steps..steps) {
            val shift = k / 10.0
            var sum = 0.0
            var n = 0
            for (r in reference) {
                val ours = s.leanAt(firstFixMs + ((r.timeS + shift) * 1000).roundToInt()) ?: continue
                val d = ours - r.leanDeg
                sum += d * d
                n++
            }
            if (n < reference.size / 2 || n == 0) continue
            val err = sum / n
            if (err < bestErr) { bestErr = err; best = shift }
        }
        return best
    }
}
