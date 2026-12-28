package io.github.nanunic9379.rideplan.ride

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.round

private const val METRES_PER_DEGREE = 111_320.0

/** Tolerance used to draw a road on the map: well under a pixel at the closest zoom, so nothing visibly changes (#173). */
internal const val DRAW_TOLERANCE_M = 1.0

/**
 * Douglas-Peucker: drops the points that lie within [toleranceM] metres of the line between the
 * points kept. First and last point are always kept. Iterative, so a 100,000-point track cannot
 * overflow the stack.
 */
internal fun simplifyLine(points: List<LatLon>, toleranceM: Double): List<LatLon> {
    val n = points.size
    if (n <= 2 || toleranceM <= 0.0) return points
    val lat0 = points[n / 2].lat
    val kx = METRES_PER_DEGREE * cos(lat0 * PI_OVER_180)
    val xs = DoubleArray(n) { points[it].lon * kx }
    val ys = DoubleArray(n) { points[it].lat * METRES_PER_DEGREE }
    val keep = BooleanArray(n)
    keep[0] = true
    keep[n - 1] = true
    val stack = ArrayDeque<IntArray>()
    stack.addLast(intArrayOf(0, n - 1))
    while (stack.isNotEmpty()) {
        val (a, b) = stack.removeLast()
        if (b <= a + 1) continue
        var far = -1
        var farD = toleranceM
        val dx = xs[b] - xs[a]
        val dy = ys[b] - ys[a]
        val len2 = dx * dx + dy * dy
        for (i in a + 1 until b) {
            val d = if (len2 == 0.0) {
                kotlin.math.hypot(xs[i] - xs[a], ys[i] - ys[a])
            } else {
                // Distance to the segment, not to the infinite line, so a looping track keeps its turns.
                val t = (((xs[i] - xs[a]) * dx + (ys[i] - ys[a]) * dy) / len2).coerceIn(0.0, 1.0)
                kotlin.math.hypot(xs[i] - (xs[a] + t * dx), ys[i] - (ys[a] + t * dy))
            }
            if (d > farD) {
                farD = d
                far = i
            }
        }
        if (far >= 0) {
            keep[far] = true
            stack.addLast(intArrayOf(a, far))
            stack.addLast(intArrayOf(far, b))
        }
    }
    return points.filterIndexed { i, _ -> keep[i] }
}

private const val PI_OVER_180 = 0.017453292519943295

/** A coordinate to 6 decimals (about 0.1 m): the rest only makes the GeoJSON longer. */
internal fun Double.coord6(): String = buildString { coord6(this@coord6) }

/** Adds [value] as [Double.coord6] writes it. Digit by digit: a long road has tens of thousands, and formatting a Double is slow. */
internal fun StringBuilder.coord6(value: Double) {
    val millionths = round(value * 1_000_000.0)
    if (!(abs(millionths) < 1e15)) { append(value); return }
    var n = millionths.toLong()
    if (n < 0) { append('-'); n = -n }
    append(n / 1_000_000).append('.')
    var rest = (n % 1_000_000).toInt()
    if (rest == 0) { append('0'); return }
    var digit = 100_000
    while (rest > 0) {
        append('0' + rest / digit)
        rest %= digit
        digit /= 10
    }
}
