package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * The start/finish line of a circuit (#476): a short gate across the track through [lat], [lon],
 * square to the direction of travel [bearingDeg] (clockwise from north) and [halfWidthM] long on
 * each side. A lap is counted when the bike goes through it in that direction.
 *
 * The rider sets the point standing at the line (at the pit wall is fine); the direction is
 * learned on the first pass ([bearingDeg] null until then) and kept with the circuit.
 */
@Serializable
data class StartFinishLine(
    val lat: Double,
    val lon: Double,
    val bearingDeg: Double? = null,
    val halfWidthM: Double = DEFAULT_HALF_WIDTH_M,
) {
    val point: LatLon get() = LatLon(lat, lon)

    companion object {
        /** Wide enough for a track plus the pit wall, narrow enough to miss other parts of the circuit. */
        const val DEFAULT_HALF_WIDTH_M = 30.0
    }
}

/** Where a circuit comes from: set by the rider; from OpenStreetMap later (#479). */
@Serializable
enum class CircuitSource { RIDER, OSM }

/**
 * A circuit the rider rides on (#476): its name and start/finish line, checked against
 * OpenStreetMap when it was added ([CircuitCheck]). Kept on the phone and in the backup only.
 * [rideId]: the saved ride that holds its sessions as outings, so that they can be compared.
 */
@Serializable
data class Circuit(
    val id: String,
    val name: String,
    val line: StartFinishLine,
    val createdAt: Long,
    val source: CircuitSource = CircuitSource.RIDER,
    val rideId: String? = null,
)

/**
 * What a lap is: [OUT] from leaving the pits to the first time over the line, [TIMED] from line to
 * line, [IN] from the last time over the line back into the pits (or to the end of the session).
 */
@Serializable
enum class LapKind { OUT, TIMED, IN }

/**
 * One lap of a session. [startS] counts from the first point of the outing (the same time base as
 * [TrackPoint.t] and the curves), so per-lap figures (#477) can be cut from the recording.
 * [stint]: the run on track it belongs to, 1 for the first, one more after each pit stop.
 * [uncertain]: the GPS had gaps in it, or its length does not match the others (a missed or extra
 * crossing): shown with "≈" and never the best lap.
 */
@Serializable
data class Lap(
    val kind: LapKind,
    val stint: Int,
    val startS: Double,
    val seconds: Double,
    val km: Double,
    val uncertain: Boolean = false,
)

/**
 * The track session of an outing (#476): the circuit, its line as used (with the learned
 * direction) and the laps. It is never shared: no rankings, nothing leaves the phone (#475).
 */
@Serializable
data class CircuitSession(
    val circuitId: String,
    val circuitName: String,
    val line: StartFinishLine,
    val laps: List<Lap>,
    val pitStops: Int = 0,
) {
    val timed: List<Lap> get() = laps.filter { it.kind == LapKind.TIMED }

    /** The fastest timed lap whose time can be trusted; null when there is none. */
    val best: Lap? get() = timed.filterNot { it.uncertain }.minByOrNull { it.seconds }
}

/**
 * Splits a recording into laps (#476): pure, so it is tested with synthetic loops. Phone GPS gives
 * about one fix a second: the time over the line is interpolated between the two fixes around it,
 * so lap times are good to a few tenths of a second, not better.
 */
object LapSplit {
    /** Below this the bike is standing or pushed in the pits. */
    const val STILL_MPS = 2.5
    /** Standing still this long is a pit stop: the run on track ends there. */
    const val PIT_STOP_S = 20.0
    /** Two crossings closer than this are GPS noise, and a lap shorter than this is no lap. */
    const val MIN_LAP_S = 15.0
    /** Fixes farther apart than this: the time over the line, or the lap, is only approximate. */
    const val GAP_S = 3.0
    /** The direction of the line is learned only from a pass at least this fast. */
    const val LEARN_MPS = 8.0
    /** A timed lap this much longer or shorter than the usual one missed or added a crossing. */
    const val ODD_LENGTH = 1.4
    /** A gap in the GPS this long with the bike nearly where it was is a stop too (phone in the garage). */
    private const val STILL_GAP_M = 50.0

    data class Result(val line: StartFinishLine, val laps: List<Lap>, val pitStops: Int)

    /** One time over the line: [timeMs] interpolated, [approximate] when the fixes around it were far apart. */
    internal data class Crossing(val timeMs: Double, val approximate: Boolean)

    fun split(fixes: List<Fix>, line: StartFinishLine): Result {
        if (fixes.size < 2) return Result(line, emptyList(), 0)
        val speeds = speeds(fixes)
        val stints = stints(fixes, speeds)
        val learned = if (line.bearingDeg != null) line else learn(fixes, speeds, line) ?: return Result(line, emptyList(), (stints.size - 1).coerceAtLeast(0))
        val crossings = crossings(fixes, speeds, learned)
        val t0 = fixes.first().timeMs
        val laps = ArrayList<Lap>()
        stints.forEachIndexed { i, (from, to) ->
            // Times over the line in this run, with a little slack at the ends.
            val inside = crossings.filter { it.timeMs >= from - 1000 && it.timeMs <= to + 1000 }
            val marks = ArrayList<Crossing?>()
            marks += null
            marks += inside
            marks += null
            val times = ArrayList<Double>()
            times += from.toDouble()
            inside.forEach { times += it.timeMs }
            times += to.toDouble()
            // Over the line in the pit lane just after leaving or just before stopping: that bit is
            // part of the out or in lap, not a lap of its own.
            if (times.size > 2 && times[1] - times[0] < MIN_LAP_S * 1000) { times.removeAt(1); marks.removeAt(1) }
            if (times.size > 2 && times[times.lastIndex] - times[times.lastIndex - 1] < MIN_LAP_S * 1000) {
                times.removeAt(times.lastIndex - 1); marks.removeAt(marks.lastIndex - 1)
            }
            if (times.size < 3) return@forEachIndexed
            for (k in 0 until times.lastIndex) {
                val start = times[k]
                val end = times[k + 1]
                val kind = when (k) {
                    0 -> LapKind.OUT
                    times.lastIndex - 1 -> LapKind.IN
                    else -> LapKind.TIMED
                }
                val approx = marks[k]?.approximate == true || marks[k + 1]?.approximate == true || hasGap(fixes, start, end)
                laps += Lap(
                    kind = kind,
                    stint = i + 1,
                    startS = (start - t0) / 1000.0,
                    seconds = (end - start) / 1000.0,
                    km = lengthKm(fixes, start, end),
                    uncertain = approx,
                )
            }
        }
        return Result(learned, markOddLengths(laps), (stints.size - 1).coerceAtLeast(0))
    }

    /** "1:52.4": minutes, seconds and tenths, the precision the phone GPS allows. */
    fun format(seconds: Double): String {
        val tenths = (seconds * 10).roundToLong().coerceAtLeast(0)
        val m = tenths / 600
        val s = (tenths % 600) / 10
        return "$m:${s.toString().padStart(2, '0')}.${tenths % 10}"
    }

    /** The speed at each fix: the GPS one, else from the previous fix. */
    private fun speeds(fixes: List<Fix>): DoubleArray = DoubleArray(fixes.size) { i ->
        fixes[i].speedMps ?: if (i == 0) 0.0 else {
            val dt = (fixes[i].timeMs - fixes[i - 1].timeMs) / 1000.0
            if (dt > 0) distanceKm(fixes[i - 1].point, fixes[i].point) * 1000 / dt else 0.0
        }
    }

    /** The runs on track, in ms: from moving off to stopping for [PIT_STOP_S] or more, or to the end. */
    internal fun stints(fixes: List<Fix>, speeds: DoubleArray = speeds(fixes)): List<Pair<Long, Long>> {
        val out = ArrayList<Pair<Long, Long>>()
        var start: Long? = null
        var stillFrom: Long? = null
        var lastMoving: Long? = null
        for (i in fixes.indices) {
            val f = fixes[i]
            if (i > 0 && start != null) {
                val prev = fixes[i - 1]
                val gapS = (f.timeMs - prev.timeMs) / 1000.0
                if (gapS >= PIT_STOP_S && distanceKm(prev.point, f.point) * 1000 < STILL_GAP_M) {
                    out += start to (stillFrom ?: prev.timeMs)
                    start = null
                    stillFrom = null
                }
            }
            if (speeds[i] >= STILL_MPS) {
                if (start == null) start = f.timeMs
                stillFrom = null
                lastMoving = f.timeMs
            } else if (start != null) {
                val from = stillFrom ?: f.timeMs.also { stillFrom = it }
                if ((f.timeMs - from) / 1000.0 >= PIT_STOP_S) {
                    out += start to from
                    start = null
                    stillFrom = null
                }
            }
        }
        if (start != null) out += start to (lastMoving ?: fixes.last().timeMs)
        return out.filter { (a, b) -> b > a }
    }

    /** The line with its direction: the course of the first fast pass close to its point. */
    private fun learn(fixes: List<Fix>, speeds: DoubleArray, line: StartFinishLine): StartFinishLine? {
        val p = Plane(line)
        for (i in 1 until fixes.size) {
            if (maxOf(speeds[i - 1], speeds[i]) < LEARN_MPS) continue
            val (ax, ay) = p.xy(fixes[i - 1].point)
            val (bx, by) = p.xy(fixes[i].point)
            val dx = bx - ax
            val dy = by - ay
            val len2 = dx * dx + dy * dy
            if (len2 < 1.0) continue
            val f = -(ax * dx + ay * dy) / len2
            if (f < 0 || f >= 1) continue
            val cx = ax + f * dx
            val cy = ay + f * dy
            if (cx * cx + cy * cy > line.halfWidthM * line.halfWidthM) continue
            val deg = atan2(dx, dy) * 180 / PI
            return line.copy(bearingDeg = (deg + 360) % 360)
        }
        return null
    }

    /** Every pass through the gate in the direction of travel, at least [MIN_LAP_S] apart. */
    internal fun crossings(fixes: List<Fix>, speeds: DoubleArray, line: StartFinishLine): List<Crossing> {
        val bearing = line.bearingDeg ?: return emptyList()
        val p = Plane(line)
        val rad = bearing * PI / 180
        val dx = sin(rad)
        val dy = cos(rad)
        val out = ArrayList<Crossing>()
        for (i in 1 until fixes.size) {
            // Both standing: the position wanders, it does not cross anything.
            if (speeds[i - 1] < STILL_MPS && speeds[i] < STILL_MPS) continue
            val a = fixes[i - 1]
            val b = fixes[i]
            val (ax, ay) = p.xy(a.point)
            val (bx, by) = p.xy(b.point)
            val sa = ax * dx + ay * dy
            val sb = bx * dx + by * dy
            if (!(sa < 0 && sb >= 0)) continue
            val f = -sa / (sb - sa)
            val lateral = (ax + f * (bx - ax)) * dy - (ay + f * (by - ay)) * dx
            if (abs(lateral) > line.halfWidthM) continue
            val t = a.timeMs + f * (b.timeMs - a.timeMs)
            val last = out.lastOrNull()
            if (last != null && t - last.timeMs < MIN_LAP_S * 1000) continue
            out += Crossing(t, (b.timeMs - a.timeMs) / 1000.0 > GAP_S)
        }
        return out
    }

    private fun hasGap(fixes: List<Fix>, from: Double, to: Double): Boolean {
        for (i in 1 until fixes.size) {
            val a = fixes[i - 1].timeMs
            val b = fixes[i].timeMs
            if (b <= from || a >= to) continue
            if ((b - a) / 1000.0 > GAP_S) return true
        }
        return false
    }

    private fun lengthKm(fixes: List<Fix>, from: Double, to: Double): Double {
        var km = 0.0
        for (i in 1 until fixes.size) {
            val a = fixes[i - 1]
            val b = fixes[i]
            if (b.timeMs <= from || a.timeMs >= to) continue
            km += distanceKm(a.point, b.point)
        }
        return km
    }

    /**
     * A timed lap much longer or shorter than the usual one (the median) went round twice with a
     * crossing missed in a GPS gap, or was cut by an extra one: its time cannot be trusted.
     */
    private fun markOddLengths(laps: List<Lap>): List<Lap> {
        val lengths = laps.filter { it.kind == LapKind.TIMED }.map { it.km }.sorted()
        if (lengths.size < 3) return laps
        val median = lengths[lengths.size / 2]
        if (median <= 0) return laps
        return laps.map { l ->
            val odd = l.kind == LapKind.TIMED && (l.km > median * ODD_LENGTH || l.km < median / ODD_LENGTH)
            if (odd && !l.uncertain) l.copy(uncertain = true) else l
        }
    }

    /** Metres east and north of the line's point: flat is fine over a circuit. */
    private class Plane(line: StartFinishLine) {
        private val lat0 = line.lat
        private val lon0 = line.lon
        private val kx = 111_320.0 * cos(lat0 * PI / 180)
        private val ky = 110_540.0
        fun xy(p: LatLon): Pair<Double, Double> = (p.lon - lon0) * kx to (p.lat - lat0) * ky
    }
}
