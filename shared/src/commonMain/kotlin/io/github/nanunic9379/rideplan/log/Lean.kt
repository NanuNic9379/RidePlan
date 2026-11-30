package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Motion samples in the phone's own axes (#296): mean rotation rate (rad/s, gyroscope) and
 * specific force (m/s², accelerometer) over a short window, on the same monotonic clock as the
 * GPS fixes. Kept in memory only while navigating, in flat arrays (about 12 MB for 6 hours).
 */
/** Where the platform puts the motion samples, 20 per second, on the main thread. */
fun interface MotionSink {
    fun add(timeMs: Long, gx: Float, gy: Float, gz: Float, ax: Float, ay: Float, az: Float)
}

class MotionSamples(private val capacity: Int = MAX_SAMPLES) : MotionSink {
    private var time = LongArray(1024)
    private var values = FloatArray(1024 * 6)
    var size = 0
        private set

    override fun add(timeMs: Long, gx: Float, gy: Float, gz: Float, ax: Float, ay: Float, az: Float) {
        if (size >= capacity) return
        if (size > 0 && timeMs <= time[size - 1]) return
        if (size == time.size) {
            time = time.copyOf(size * 2)
            values = values.copyOf(size * 12)
        }
        time[size] = timeMs
        val o = size * 6
        values[o] = gx; values[o + 1] = gy; values[o + 2] = gz
        values[o + 3] = ax; values[o + 4] = ay; values[o + 5] = az
        size++
    }

    fun timeMs(i: Int): Long = time[i]
    fun gyro(i: Int, axis: Int): Double = values[i * 6 + axis].toDouble()
    fun accel(i: Int, axis: Int): Double = values[i * 6 + 3 + axis].toDouble()

    fun clear() { size = 0 }

    companion object {
        /** Six hours at 20 Hz. */
        const val MAX_SAMPLES = 20 * 3600 * 6
        const val RATE_HZ = 20
    }
}

/** Why there are no lean figures, or that there are. */
@Serializable
enum class LeanStatus {
    OK, NOT_MOUNTED, TOO_SHORT,
    /** The phone has no gyroscope or accelerometer. */
    NO_SENSORS,
    /** The setting was on but the sensors sent nothing, e.g. paused by the system with the screen off. */
    NO_DATA,
}

/**
 * Curves and lean of one outing (#296), computed on the phone after the ride. Lean angles are
 * degrees, positive to the right. They are estimates: see [LeanAnalysis].
 */
@Serializable
data class LeanSummary(
    val status: LeanStatus,
    val curves: List<CurveStat> = emptyList(),
    /** Seconds riding with a lean of 0–10°, 10–20°, 20–30°, 30–40° and over 40°. */
    val bucketsS: List<Int> = emptyList(),
    /** The lean at each point of the recorded track, for the coloured line. */
    val leanAt: String = "",
) {
    val left: List<CurveStat> get() = curves.filter { !it.right }
    val right: List<CurveStat> get() = curves.filter { it.right }
}

/** One curve of the outing. Times in seconds from the start of the track. */
@Serializable
data class CurveStat(
    val t: Int,
    val durS: Double,
    /** Where the lean was greatest. */
    val lat: Double,
    val lon: Double,
    val right: Boolean,
    val maxLean: Int,
    val meanLean: Int,
    /** The lean that speed and turn rate alone call for: atan(v²/(g·r)). */
    val physicsLean: Int,
    val entryKmh: Int,
    val apexKmh: Int,
    val exitKmh: Int,
    /** Strongest deceleration from 4 s before the curve to its slowest point, m/s². */
    val brake: Double,
    /** When it happened, seconds from the curve entry (negative = before). */
    val brakeAt: Double?,
    /** Still braking while leaned over. */
    val trailBraking: Boolean,
    /** Seconds from the slowest point to speed picking up again; null if it never did. */
    val reopenS: Double?,
    /** Changes of lean direction mid-curve: fewer is smoother. */
    val corrections: Int,
    /** Lean and km/h at 5 Hz, from 2 s before to 2 s after the curve, for its chart. */
    val leanSeries: String,
    val kmhSeries: String,
) {
    val absLean: Int get() = abs(maxLean)
}

/** The analysis plus the 10 Hz lean series, which is not stored. */
class LeanResult internal constructor(val summary: LeanSummary, internal val series: LeanSeries?)

/** Lean (degrees) and speed (m/s) every 100 ms; [yaw] is the turn rate, rad/s, positive to the right. */
internal class LeanSeries(val timeMs: LongArray, val lean: FloatArray, val speed: FloatArray, val yaw: FloatArray) {
    fun leanAt(t: Long): Float? {
        if (timeMs.isEmpty() || t < timeMs.first() - 1000 || t > timeMs.last() + 1000) return null
        var lo = 0
        var hi = timeMs.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (timeMs[mid] < t) lo = mid + 1 else hi = mid
        }
        return lean[lo]
    }
}

/** Adds the lean at each track point (seconds from [startMs]). */
internal fun LeanResult.withLeanAt(points: List<TrackPoint>, startMs: Long): LeanSummary {
    val s = series ?: return summary
    val values = points.map { p -> s.leanAt(startMs + p.t * 1000L)?.roundToInt() ?: 0 }
    return summary.copy(leanAt = TrackCodec.encodeInts(values))
}

/**
 * Lean angle from the phone's sensors (#296), for a phone fixed to the bike.
 *
 * 1. Mount: while riding straight at a steady speed the accelerometer points along the bike's
 *    vertical axis; its average is the bike's "up" in the phone's axes. If that direction moves
 *    during the ride, or scatters, the phone was not fixed (a pocket): no figures.
 * 2. Forward: the push felt when speeding up or braking (sign from the GPS speed) gives the
 *    bike's forward axis, to keep pitch (hills, braking) out of the lean.
 * 3. A complementary filter turns the gyroscope into the true vertical, corrected by the
 *    accelerometer only when there is no turning force (it would hide the lean in a curve).
 * 4. Lean is the angle between the true vertical and the bike's axis, around the forward axis.
 *
 * Every step works on numbers only, so it is the same on Android and iOS.
 */
object LeanAnalysis {
    const val G = 9.81
    /** A curve: at least this lean, at riding speed. */
    const val CURVE_LEAN = 8.0
    const val EDGE_LEAN = 3.0
    const val MIN_CURVE_S = 1.5
    const val MIN_CURVE_MAX = 10.0
    const val CURVE_SPEED = 5.0
    private const val SERIES_HZ = 10
    private const val CHART_HZ = 5

    fun analyze(m: MotionSamples, fixes: List<Fix>): LeanResult {
        if (m.size < MotionSamples.RATE_HZ * 60 || fixes.size < 30) return LeanResult(LeanSummary(LeanStatus.TOO_SHORT), null)
        val gps = GpsSpeed(fixes)
        val calm = calmness(m)
        val up = mountUp(m, gps, calm) ?: return LeanResult(LeanSummary(LeanStatus.TOO_SHORT), null)
        if (!up.fixed) return LeanResult(LeanSummary(LeanStatus.NOT_MOUNTED), null)
        val b = up.axis
        val forward = forwardAxis(m, gps, b, calm)
        val right = forward?.let { normalize(cross(it, b)) }
        val series = filter(m, gps, b, right, calm)
        val t0 = fixes.first().timeMs
        val curves = curves(series, gps, fixes, t0)
        val buckets = IntArray(5)
        val tenths = DoubleArray(5)
        for (i in series.lean.indices) {
            if (series.speed[i] < CURVE_SPEED) continue
            val k = (abs(series.lean[i]) / 10).toInt().coerceAtMost(4)
            tenths[k] += 1.0 / SERIES_HZ
        }
        for (k in 0 until 5) buckets[k] = tenths[k].roundToInt()
        return LeanResult(LeanSummary(LeanStatus.OK, curves, buckets.toList()), series)
    }

    internal class Mount(val axis: DoubleArray, val fixed: Boolean)

    /** The bike's vertical in the phone's axes, from straight steady riding. */
    internal fun mountUp(m: MotionSamples, gps: GpsSpeed, calm: Smoothed): Mount? {
        val chosen = ArrayList<DoubleArray>()
        for (i in 0 until m.size) {
            val t = m.timeMs(i)
            val a = accel(m, i)
            val v = gps.speed(t)
            if (v < 8 || calm.rate(i) > 0.1 || abs(v * gps.yawRate(t)) > 0.5 || abs(gps.accel(t)) > 0.6 || abs(norm(a) - G) > 1.0) continue
            chosen += normalize(a)
        }
        if (chosen.size < MotionSamples.RATE_HZ * 5) return null
        val axis = normalize(mean(chosen))
        val scatter = chosen.sumOf { angle(it, axis) } / chosen.size
        // The phone must point the same way at the start, middle and end of the ride.
        val thirds = chosen.chunked((chosen.size + 2) / 3).map { normalize(mean(it)) }
        val moved = thirds.maxOf { a -> thirds.maxOf { angle(a, it) } }
        return Mount(axis, scatter < MAX_SCATTER_DEG && moved < MAX_MOVED_DEG)
    }

    /** The bike's forward axis, from speeding up and braking in a straight line; null if unclear. */
    internal fun forwardAxis(m: MotionSamples, gps: GpsSpeed, up: DoubleArray, calm: Smoothed): DoubleArray? {
        val sum = DoubleArray(3)
        var n = 0
        for (i in 0 until m.size) {
            val t = m.timeMs(i)
            val acc = gps.accel(t)
            if (gps.speed(t) < 4 || abs(acc) < 0.8 || calm.rate(i) > 0.1) continue
            val a = accel(m, i)
            val along = dot(a, up)
            val h = DoubleArray(3) { a[it] - along * up[it] }
            for (k in 0..2) sum[k] += sign(acc) * h[k]
            n++
        }
        if (n < MotionSamples.RATE_HZ) return null
        if (norm(sum) / n < 0.4) return null
        val f = normalize(sum)
        // Exactly at right angles to the vertical.
        val along = dot(f, up)
        return normalize(DoubleArray(3) { f[it] - along * up[it] })
    }

    /** The complementary filter, giving lean at [SERIES_HZ]. */
    internal fun filter(m: MotionSamples, gps: GpsSpeed, bike: DoubleArray, right: DoubleArray?, calm: Smoothed): LeanSeries {
        val step = 1000L / SERIES_HZ
        val times = ArrayList<Long>()
        val leans = ArrayList<Float>()
        val speeds = ArrayList<Float>()
        val yaws = ArrayList<Float>()
        var u = bike.copyOf()
        val bias = DoubleArray(3)
        var next = m.timeMs(0)
        for (i in 0 until m.size) {
            val t = m.timeMs(i)
            val a = accel(m, i)
            val raw = gyro(m, i)
            val v = gps.speed(t)
            val dt = if (i == 0) 0.0 else (t - m.timeMs(i - 1)) / 1000.0
            // At a standstill the gyroscope should read zero: what it reads is its bias.
            if (v < 0.3 && abs(norm(a) - G) < 0.3 && norm(raw) < 0.05) for (k in 0..2) bias[k] += 0.02 * (raw[k] - bias[k])
            val w = DoubleArray(3) { raw[it] - bias[it] }
            if (dt > 1.0) {
                if (abs(norm(a) - G) < 0.5) u = normalize(a)
            } else if (dt > 0) {
                // A direction fixed in the world, seen from the turning phone.
                val c = cross(w, u)
                u = normalize(DoubleArray(3) { u[it] - dt * c[it] })
                val turning = abs(v * dot(calm.at(i), u))
                if (turning < 0.4 && calm.rate(i) < 0.3 && abs(gps.accel(t)) < 0.8 && abs(norm(a) - G) < 0.8) {
                    val k = (dt / if (v < 1) 0.3 else 1.0).coerceAtMost(1.0)
                    val n = normalize(a)
                    u = normalize(DoubleArray(3) { u[it] + k * (n[it] - u[it]) })
                }
            }
            if (t >= next) {
                times += t
                leans += lean(u, bike, right, dot(w, u)).toFloat()
                speeds += v.toFloat()
                yaws += (-dot(w, u)).toFloat()
                next = t + step
            }
        }
        return LeanSeries(times.toLongArray(), leans.toFloatArray(), speeds.toFloatArray(), yaws.toFloatArray())
    }

    /**
     * How fast the phone turns, averaged over a second (rad/s): engine vibration makes single
     * gyroscope readings jumpy.
     */
    internal fun calmness(m: MotionSamples): Smoothed {
        val out = FloatArray(m.size * 3)
        val half = MotionSamples.RATE_HZ / 2
        val sum = DoubleArray(3)
        var from = 0
        var to = -1
        for (i in 0 until m.size) {
            while (to < minOf(m.size - 1, i + half)) { to++; for (k in 0..2) sum[k] += m.gyro(to, k) }
            while (from < i - half) { for (k in 0..2) sum[k] -= m.gyro(from, k); from++ }
            val n = to - from + 1
            for (k in 0..2) out[i * 3 + k] = (sum[k] / n).toFloat()
        }
        return Smoothed(out)
    }

    /** The rotation rate averaged over a second, per sample. */
    internal class Smoothed(private val v: FloatArray) {
        fun at(i: Int) = DoubleArray(3) { v[i * 3 + it].toDouble() }
        fun rate(i: Int): Double = norm(at(i))
    }

    /** Degrees, positive to the right. */
    internal fun lean(u: DoubleArray, bike: DoubleArray, right: DoubleArray?, yawRate: Double): Double {
        if (right != null) return atan2(-dot(u, right), dot(u, bike)) * DEG
        // No forward axis: the size of the tilt, to the side the bike is turning.
        val tilt = acos(dot(u, bike).coerceIn(-1.0, 1.0)) * DEG
        return if (yawRate > 0) -tilt else tilt
    }

    /** Cuts the lean series into curves and measures each one. */
    internal fun curves(s: LeanSeries, gps: GpsSpeed, fixes: List<Fix>, t0: Long): List<CurveStat> {
        val n = s.lean.size
        val out = ArrayList<CurveStat>()
        var i = 0
        var prevEnd = -1
        val spans = ArrayList<IntArray>()
        while (i < n) {
            if (abs(s.lean[i]) < CURVE_LEAN || s.speed[i] < CURVE_SPEED) { i++; continue }
            val side = sign(s.lean[i])
            var from = i
            while (from > 0 && from > prevEnd + 1 && sign(s.lean[from - 1]) == side && abs(s.lean[from - 1]) >= EDGE_LEAN) from--
            var to = i
            while (to + 1 < n && sign(s.lean[to + 1]) == side && abs(s.lean[to + 1]) >= EDGE_LEAN) to++
            // A short dip in the middle of a long curve is the same curve.
            val last = spans.lastOrNull()
            if (last != null && last[2] == side.toInt() && (s.timeMs[from] - s.timeMs[last[1]]) < 1000) last[1] = to
            else spans += intArrayOf(from, to, side.toInt())
            prevEnd = to
            i = to + 1
        }
        for ((from, to, side) in spans) {
            val durS = (s.timeMs[to] - s.timeMs[from]) / 1000.0
            var maxAt = from
            var sum = 0.0
            for (k in from..to) {
                if (abs(s.lean[k]) > abs(s.lean[maxAt])) maxAt = k
                sum += abs(s.lean[k])
            }
            if (durS < MIN_CURVE_S || abs(s.lean[maxAt]) < MIN_CURVE_MAX) continue
            out += measure(s, gps, fixes, t0, from, to, maxAt, side > 0, sum / (to - from + 1))
        }
        return out
    }

    private fun measure(
        s: LeanSeries, gps: GpsSpeed, fixes: List<Fix>, t0: Long,
        from: Int, to: Int, maxAt: Int, right: Boolean, mean: Double,
    ): CurveStat {
        val start = s.timeMs[from]
        val end = s.timeMs[to]
        var apex = from
        for (k in from..to) if (s.speed[k] < s.speed[apex]) apex = k
        val apexT = s.timeMs[apex]
        // Braking: from 4 s before the entry to the slowest point.
        var brake = 0.0
        var brakeT: Long? = null
        var t = start - 4000
        while (t <= apexT) {
            val d = -gps.accel(t)
            if (d > brake) { brake = d; brakeT = t }
            t += 100
        }
        var trail = 0
        for (k in from..to) if (abs(s.lean[k]) > 10 && -gps.accel(s.timeMs[k]) > 1.0) trail++
        var reopen: Double? = null
        t = apexT
        while (t <= end + 3000) {
            if (gps.accel(t) > 0.3) { reopen = (t - apexT) / 1000.0; break }
            t += 100
        }
        // A correction: the lean was coming off and goes in again (in, then out, is just a curve).
        var corrections = 0
        var lastRate = 0.0
        for (k in from + 1..to) {
            val rate = (abs(s.lean[k]) - abs(s.lean[k - 1])).toDouble() * SERIES_HZ
            if (abs(rate) < 3) continue
            if (lastRate < 0 && rate > 0) corrections++
            lastRate = rate
        }
        // The physical lean at the tightest moment.
        var physics = 0.0
        for (k in from..to) {
            val v = s.speed[k].toDouble()
            val yaw = s.yaw[k].toDouble()
            val p = atan(v * yaw / G) * DEG
            if (abs(p) > abs(physics)) physics = p
        }
        val where = gps.pointAt(s.timeMs[maxAt])
        val chart = ArrayList<Int>()
        val chartKmh = ArrayList<Int>()
        var c = start - 2000
        while (c <= end + 2000) {
            chart += (s.leanAt(c) ?: 0f).roundToInt()
            chartKmh += (gps.speed(c) * 3.6).roundToInt()
            c += 1000L / CHART_HZ
        }
        return CurveStat(
            t = ((start - t0) / 1000).toInt(),
            durS = ((end - start) / 100) / 10.0,
            lat = where.first,
            lon = where.second,
            right = right,
            maxLean = s.lean[maxAt].roundToInt(),
            meanLean = mean.roundToInt(),
            // Turning right the GPS heading grows: lean to the right, positive.
            physicsLean = physics.roundToInt(),
            entryKmh = (gps.speed(start) * 3.6).roundToInt(),
            apexKmh = (gps.speed(apexT) * 3.6).roundToInt(),
            exitKmh = (gps.speed(end) * 3.6).roundToInt(),
            brake = (brake * 10).roundToInt() / 10.0,
            brakeAt = brakeT?.let { ((it - start) / 100) / 10.0 },
            trailBraking = trail >= 5,
            reopenS = reopen,
            corrections = corrections,
            leanSeries = TrackCodec.encodeInts(chart),
            kmhSeries = TrackCodec.encodeInts(chartKmh),
        )
    }

    private fun accel(m: MotionSamples, i: Int) = DoubleArray(3) { m.accel(i, it) }
    private fun gyro(m: MotionSamples, i: Int) = DoubleArray(3) { m.gyro(i, it) }

    private const val MAX_SCATTER_DEG = 8.0
    private const val MAX_MOVED_DEG = 8.0
    private const val DEG = 180 / PI
}

/**
 * Speed, acceleration, heading change and position from the GPS fixes, at any time: the
 * sensors run faster than the GPS.
 */
internal class GpsSpeed(fixes: List<Fix>) {
    private val t = LongArray(fixes.size) { fixes[it].timeMs }
    private val lat = DoubleArray(fixes.size) { fixes[it].point.lat }
    private val lon = DoubleArray(fixes.size) { fixes[it].point.lon }
    private val v = DoubleArray(fixes.size) { i ->
        fixes[i].speedMps ?: if (i == 0) 0.0 else {
            val dt = (fixes[i].timeMs - fixes[i - 1].timeMs) / 1000.0
            if (dt > 0) distanceKm(fixes[i - 1].point, fixes[i].point) * 1000 / dt else 0.0
        }
    }
    /** Acceleration over two seconds, centred: single fixes are noisy. */
    private val a = DoubleArray(fixes.size) { i ->
        val lo = maxOf(0, i - 1)
        val hi = minOf(fixes.lastIndex, i + 1)
        val dt = (t[hi] - t[lo]) / 1000.0
        if (dt > 0) (v[hi] - v[lo]) / dt else 0.0
    }
    /** Heading change, rad/s, positive turning right (clockwise seen from above). */
    private val yaw = DoubleArray(fixes.size) { i ->
        val lo = maxOf(0, i - 1)
        val hi = minOf(fixes.lastIndex, i + 1)
        if (hi - lo < 2) 0.0 else {
            val h1 = heading(lo, lo + 1)
            val h2 = heading(hi - 1, hi)
            val dt = (t[hi] - t[lo]) / 2000.0
            var d = h2 - h1
            while (d > PI) d -= 2 * PI
            while (d < -PI) d += 2 * PI
            if (dt > 0 && v[i] > 3) d / dt else 0.0
        }
    }

    private fun heading(i: Int, j: Int): Double {
        val dy = lat[j] - lat[i]
        val dx = (lon[j] - lon[i]) * kotlin.math.cos(lat[i] * PI / 180)
        return atan2(dx, dy)
    }

    private fun at(time: Long, values: DoubleArray): Double {
        if (t.isEmpty()) return 0.0
        if (time <= t.first()) return values.first()
        if (time >= t.last()) return values.last()
        var lo = 0
        var hi = t.lastIndex
        while (hi - lo > 1) {
            val mid = (lo + hi) / 2
            if (t[mid] <= time) lo = mid else hi = mid
        }
        val f = (time - t[lo]).toDouble() / (t[hi] - t[lo])
        return values[lo] + (values[hi] - values[lo]) * f
    }

    fun speed(time: Long) = at(time, v)
    fun accel(time: Long) = at(time, a)
    fun yawRate(time: Long) = at(time, yaw)
    fun pointAt(time: Long) = at(time, lat) to at(time, lon)
}

private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
private fun cross(a: DoubleArray, b: DoubleArray) =
    doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
private fun norm(a: DoubleArray) = sqrt(dot(a, a))
private fun normalize(a: DoubleArray): DoubleArray {
    val n = norm(a)
    return if (n == 0.0) a else DoubleArray(3) { a[it] / n }
}
private fun mean(list: List<DoubleArray>) = DoubleArray(3) { k -> list.sumOf { it[k] } / list.size }
private fun angle(a: DoubleArray, b: DoubleArray) = acos((dot(a, b) / (norm(a) * norm(b))).coerceIn(-1.0, 1.0)) * 180 / PI
