package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Makes a raw ride recording safe to put in the repository as a test fixture (#296 A6): the real
 * place and day can no longer be found, while everything the analysis looks at stays the same.
 *
 * - Positions: the whole track is turned as a rigid body on the sphere, so that its first fix lands
 *   on a random point between 60° S and 60° N and the track is spun around it by a random angle.
 *   A rotation of the sphere keeps every distance and every angle between two directions, so the
 *   shape, the lengths and the curves are the same; only where it is and which way it points change.
 *   GPS bearings are turned with it.
 * - Times: shifted so that the first record is at 0 ms. Only the gaps between records matter; the
 *   recording clock is monotonic anyway, never wall-clock time.
 * - Altitude: made relative to the first known one (it would help find the place).
 * - Motion samples are in the phone's own axes and say nothing about the place: kept as they are.
 *
 * The random origin and angle are not stored anywhere.
 */
object RecordingAnonymizer {
    /** Furthest latitude of the new origin, degrees, to stay clear of the poles. */
    const val MAX_ORIGIN_LAT = 60.0

    fun anonymize(data: RecordedData, random: Random = Random.Default): RecordedData {
        val fixes = data.fixes
        val motion = data.motion
        val t0 = listOfNotNull(fixes.firstOrNull()?.timeMs, if (motion.size > 0) motion.timeMs(0) else null).minOrNull() ?: 0L
        val out = MotionSamples(capacity = Int.MAX_VALUE, initial = motion.size.coerceAtLeast(16))
        for (i in 0 until motion.size) {
            out.add(
                motion.timeMs(i) - t0,
                motion.gyro(i, 0).toFloat(), motion.gyro(i, 1).toFloat(), motion.gyro(i, 2).toFloat(),
                motion.accel(i, 0).toFloat(), motion.accel(i, 1).toFloat(), motion.accel(i, 2).toFloat(),
            )
        }
        if (motion.truncated) out.markTruncated()
        if (fixes.isEmpty()) return RecordedData(emptyList(), out, data.complete)
        val originLat = (random.nextDouble() * 2 - 1) * MAX_ORIGIN_LAT
        val originLon = random.nextDouble() * 360 - 180
        val spin = random.nextDouble() * 360
        val r = rotation(fixes.first().point, LatLon(originLat, originLon), spin)
        val alt0 = fixes.firstNotNullOfOrNull { it.altitudeM }
        val moved = fixes.map { f ->
            val p = unit(f.point)
            val q = r.apply(p)
            Fix(
                point = toLatLon(q),
                timeMs = f.timeMs - t0,
                speedMps = f.speedMps,
                bearing = f.bearing?.let { b -> turnBearing(r, p, q, b) },
                accuracyM = f.accuracyM,
                altitudeM = f.altitudeM?.let { a -> a - (alt0 ?: 0.0) },
            )
        }
        return RecordedData(moved, out, data.complete)
    }

    /**
     * The rotation taking [from] to [to], with the direction north of [from] going to the direction
     * [spinDeg] clockwise from north at [to].
     */
    internal fun rotation(from: LatLon, to: LatLon, spinDeg: Double): Rotation {
        val p0 = unit(from)
        val e0 = east(from)
        val n0 = north(from)
        val p1 = unit(to)
        val e1 = east(to)
        val n1 = north(to)
        val a = spinDeg * RAD
        val e = DoubleArray(3) { cos(a) * e1[it] - sin(a) * n1[it] }
        val n = DoubleArray(3) { cos(a) * n1[it] + sin(a) * e1[it] }
        // R = p1·p0ᵀ + e·e0ᵀ + n·n0ᵀ
        val m = Array(3) { row -> DoubleArray(3) { col -> p1[row] * p0[col] + e[row] * e0[col] + n[row] * n0[col] } }
        return Rotation(m)
    }

    internal class Rotation(private val m: Array<DoubleArray>) {
        fun apply(v: DoubleArray) = DoubleArray(3) { row -> m[row][0] * v[0] + m[row][1] * v[1] + m[row][2] * v[2] }
    }

    /** The bearing [deg] at [p], seen at [q] = R·[p] after the rotation. */
    private fun turnBearing(r: Rotation, p: DoubleArray, q: DoubleArray, deg: Double): Double {
        val ll = toLatLon(p)
        val b = deg * RAD
        val dir = DoubleArray(3) { cos(b) * north(ll)[it] + sin(b) * east(ll)[it] }
        val moved = r.apply(dir)
        val at = toLatLon(q)
        val out = atan2(dot(moved, east(at)), dot(moved, north(at))) / RAD
        return (out + 360) % 360
    }

    private fun unit(p: LatLon): DoubleArray {
        val la = p.lat * RAD
        val lo = p.lon * RAD
        return doubleArrayOf(cos(la) * cos(lo), cos(la) * sin(lo), sin(la))
    }

    private fun east(p: LatLon): DoubleArray {
        val lo = p.lon * RAD
        return doubleArrayOf(-sin(lo), cos(lo), 0.0)
    }

    private fun north(p: LatLon): DoubleArray {
        val la = p.lat * RAD
        val lo = p.lon * RAD
        return doubleArrayOf(-sin(la) * cos(lo), -sin(la) * sin(lo), cos(la))
    }

    private fun toLatLon(v: DoubleArray) =
        LatLon(asin(v[2].coerceIn(-1.0, 1.0)) / RAD, atan2(v[1], v[0]) / RAD)

    private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

    private const val RAD = PI / 180
}
