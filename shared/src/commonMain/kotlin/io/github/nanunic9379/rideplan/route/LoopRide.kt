package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sin

/**
 * What the rider asks of a loop (#168): about this many km, or about this long in the saddle.
 * The search compares the routed ride with it in the same measure: km with km, time with time.
 */
sealed interface LoopTarget {
    data class Distance(val km: Double) : LoopTarget

    data class Duration(val minutes: Double) : LoopTarget

    /** The routed ride in the measure of the target: km, or minutes. */
    fun measure(km: Double, seconds: Double): Double = when (this) {
        is Distance -> km
        is Duration -> seconds / 60
    }

    /** The target value itself, in the same measure as [measure]. */
    val value: Double
        get() = when (this) {
            is Distance -> km
            is Duration -> minutes
        }

    /** The km to aim at first: for a time, at the average speed of the chosen curves level. */
    fun firstKm(curves: Curves): Double = when (this) {
        is Distance -> km
        is Duration -> minutes / 60 * LoopGeometry.averageKmh(curves)
    }
}

/**
 * Where to put the waypoints of a loop (#168). They sit on a circle that passes through the start,
 * its centre [LoopGeometry.waypoints] away in the chosen direction: the engine then rides start →
 * waypoints → start, and the road around a circle rarely comes back the same way.
 */
object LoopGeometry {
    private const val EARTH_KM = 6371.0088

    /** A point [km] away from [from] heading [bearing] degrees from north. */
    fun destination(from: LatLon, bearing: Double, km: Double): LatLon {
        val d = km / EARTH_KM
        val b = bearing * PI / 180
        val lat1 = from.lat * PI / 180
        val lon1 = from.lon * PI / 180
        val lat2 = asin((sin(lat1) * cos(d) + cos(lat1) * sin(d) * cos(b)).coerceIn(-1.0, 1.0))
        val lon2 = lon1 + atan2(sin(b) * sin(d) * cos(lat1), cos(d) - sin(lat1) * sin(lat2))
        val lon = ((lon2 * 180 / PI + 540) % 360) - 180
        return LatLon(lat2 * 180 / PI, lon)
    }

    /**
     * [count] waypoints on the circle of [radiusKm] through [start] whose centre lies towards
     * [bearing]: evenly spaced with the start, going round clockwise. The start is not included.
     */
    fun waypoints(start: LatLon, radiusKm: Double, bearing: Double, count: Int = LoopSearch.WAYPOINTS): List<LatLon> {
        val centre = destination(start, bearing, radiusKm)
        val back = bearing + 180
        return (1..count).map { k -> destination(centre, back + k * 360.0 / (count + 1), radiusKm) }
    }

    /** Length of the polygon start + [count] waypoints, as a multiple of the radius. */
    fun perimeterFactor(count: Int = LoopSearch.WAYPOINTS): Double {
        val sides = count + 1
        return sides * 2 * sin(PI / sides)
    }

    /**
     * How much longer the road is than the straight lines between the waypoints. Roads wind, and
     * more so when bends are sought: a first guess, the search corrects it with the real road.
     */
    fun roadFactor(curves: Curves): Double = when (curves) {
        Curves.NORMAL -> 1.3
        Curves.SOME -> 1.35
        Curves.MORE -> 1.4
        Curves.MAX -> 1.45
    }

    /** Average riding speed on a loop, to turn a time into a first length. */
    fun averageKmh(curves: Curves): Double = when (curves) {
        Curves.NORMAL -> 60.0
        Curves.SOME -> 55.0
        Curves.MORE -> 50.0
        Curves.MAX -> 45.0
    }

    /** The circle radius for a loop of about [km] by road. */
    fun radiusFor(km: Double, curves: Curves, count: Int = LoopSearch.WAYPOINTS): Double =
        km / (roadFactor(curves) * perimeterFactor(count))

    /** The directions of the circle centres: [count] evenly spread, turned by [turn] degrees. */
    fun bearings(count: Int, turn: Double = 0.0): List<Double> =
        (0 until count).map { ((turn + it * 360.0 / count) % 360 + 360) % 360 }

    /** Points along [line] every [stepKm], first and last included. */
    fun resample(line: List<LatLon>, stepKm: Double = SAMPLE_KM): List<LatLon> {
        if (line.size < 2) return line
        val out = ArrayList<LatLon>()
        out += line.first()
        var carried = 0.0
        for ((a, b) in line.zipWithNext()) {
            val length = distanceKm(a, b)
            if (length <= 0.0) continue
            var at = stepKm - carried
            while (at <= length) {
                val f = at / length
                out += LatLon(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f)
                at += stepKm
            }
            carried = (carried + length) % stepKm
        }
        if (out.last() != line.last()) out += line.last()
        return out
    }

    /**
     * Share of the loop ridden twice (0 = never, 0.5 = all of it out and back): a sample counts
     * when the road passed there already, more than [REPEAT_GAP_KM] earlier.
     */
    fun overlap(shape: List<LatLon>): Double {
        val samples = resample(shape)
        if (samples.size < 2) return 0.0
        val gap = (REPEAT_GAP_KM / SAMPLE_KM).toInt()
        val firstSeen = HashMap<Long, Int>()
        val latRef = samples.first().lat
        var repeated = 0
        samples.forEachIndexed { i, p ->
            val (x, y) = cell(p, latRef)
            var earliest = Int.MAX_VALUE
            for (dx in -1..1) for (dy in -1..1) firstSeen[key(x + dx, y + dy)]?.let { if (it < earliest) earliest = it }
            if (earliest <= i - gap) repeated++
            firstSeen.getOrPut(key(x, y)) { i }
        }
        return repeated.toDouble() / samples.size
    }

    /** Share of [a] that runs along [b] (within about [CELL_KM]): two candidates on the same roads. */
    fun similarity(a: List<LatLon>, b: List<LatLon>): Double {
        val sa = resample(a)
        val sb = resample(b)
        if (sa.isEmpty() || sb.isEmpty()) return 0.0
        val latRef = sa.first().lat
        val cells = sb.mapTo(HashSet()) { p -> cell(p, latRef).let { (x, y) -> key(x, y) } }
        val along = sa.count { p ->
            val (x, y) = cell(p, latRef)
            (-1..1).any { dx -> (-1..1).any { dy -> key(x + dx, y + dy) in cells } }
        }
        return along.toDouble() / sa.size
    }

    private fun cell(p: LatLon, latRef: Double): Pair<Int, Int> {
        val kmPerLon = 111.32 * cos(latRef * PI / 180).coerceAtLeast(0.01)
        return floor(p.lon * kmPerLon / CELL_KM).toInt() to floor(p.lat * 111.32 / CELL_KM).toInt()
    }

    private fun key(x: Int, y: Int): Long = (x.toLong() shl 32) or (y.toLong() and 0xFFFFFFFFL)

    /** Distance between samples along a road. */
    const val SAMPLE_KM = 0.1

    /** Grid size for "the same road": a road and its neighbour cell, about 150 to 300 m. */
    const val CELL_KM = 0.15

    /** Passing the same place again within this distance is just the road going on. */
    const val REPEAT_GAP_KM = 1.0
}

/** How close a routed loop is to the target (#168), and the next radius to try. */
object LoopFit {
    /** A loop within 15% of what was asked is good: the issue's "done when". */
    const val TOLERANCE = 0.15

    /** One correction changes the radius at most this much, up or down. */
    const val MAX_STEP = 2.0

    /** +0.1 = 10% longer than asked. */
    fun error(target: Double, measured: Double): Double = measured / target - 1

    fun within(target: Double, measured: Double, tolerance: Double = TOLERANCE): Boolean =
        measured > 0 && abs(error(target, measured)) <= tolerance

    /** The road grows about in step with the circle: scale the radius by what is missing. */
    fun nextRadius(radiusKm: Double, target: Double, measured: Double): Double {
        if (measured <= 0) return radiusKm * MAX_STEP
        return radiusKm * (target / measured).coerceIn(1 / MAX_STEP, MAX_STEP)
    }
}

/** A routed loop the rider can pick (#168). [points]: start, waypoints, start again. */
data class LoopCandidate(
    val points: List<LatLon>,
    val km: Double,
    val seconds: Double,
    val shape: List<LatLon>,
    /** +0.1 = 10% longer than asked, in the target's own measure. */
    val error: Double,
    /** Share ridden twice, see [LoopGeometry.overlap]. */
    val overlap: Double,
) {
    /** Lower is better: close to the target first, then few roads ridden twice. */
    val score: Double get() = abs(ln(1 + error)) + LoopSearch.OVERLAP_WEIGHT * overlap
}

/** One try of the engine on a set of loop points. */
sealed interface LoopAttempt {
    data class Routed(val km: Double, val seconds: Double, val shape: List<LatLon>) : LoopAttempt

    /** The road data on the phone does not reach the points. */
    data object NotCovered : LoopAttempt

    /** No road found (a waypoint at sea, an island...). */
    data object Failed : LoopAttempt
}

sealed interface LoopOutcome {
    /** Best first; at most [LoopSearch.CANDIDATES]. */
    data class Found(val loops: List<LoopCandidate>) : LoopOutcome

    /** No road data on the phone around the start: download the area first. */
    data object NotCovered : LoopOutcome

    data object NoRoute : LoopOutcome
}

/**
 * The loop generator (#168): a few circles around the start in different directions, each routed
 * and its size corrected once or twice until the road is close to the length (or time) asked.
 * The engine is passed in as [route], so the search runs the same in tests and on the phone.
 */
object LoopSearch {
    const val CANDIDATES = 3
    const val WAYPOINTS = 3

    /** Corrections of the radius after the first try, per candidate. */
    const val MAX_ADJUST = 2

    /** No data or no road: try a smaller circle, it may stay on the data and on land. */
    const val SHRINK = 0.7

    /** How much a loop ridden twice weighs against one off the target (0.5 ridden twice ≈ 25% off). */
    const val OVERLAP_WEIGHT = 0.5

    /** Two candidates sharing this much road are the same loop: only the better stays. */
    const val SAME_LOOP = 0.6

    /** Engine calls at most, for a progress bar. */
    const val MAX_ATTEMPTS = CANDIDATES * (MAX_ADJUST + 1)

    /** The ride's stops for loop [points]: start and finish stop, the waypoints only pass near. */
    fun stops(points: List<LatLon>): List<Stop> = points.mapIndexed { i, p ->
        Stop(null, p, if (i == 0 || i == points.lastIndex) Stop.Kind.STOP else Stop.Kind.PASS)
    }

    /**
     * Up to [CANDIDATES] loops from [start]. [turn] turns every direction (degrees): "other loops"
     * asks again with another turn. [progress] gets the engine calls done so far; the search stops
     * early when [isActive] turns false.
     */
    fun run(
        start: LatLon,
        target: LoopTarget,
        curves: Curves,
        turn: Double = 0.0,
        isActive: () -> Boolean = { true },
        progress: (Int) -> Unit = {},
        route: (List<LatLon>) -> LoopAttempt,
    ): LoopOutcome {
        val found = ArrayList<LoopCandidate>()
        var notCovered = false
        var calls = 0
        val firstRadius = LoopGeometry.radiusFor(target.firstKm(curves), curves)
        for (bearing in LoopGeometry.bearings(CANDIDATES, turn)) {
            var radius = firstRadius
            var best: LoopCandidate? = null
            for (attempt in 0..MAX_ADJUST) {
                if (!isActive()) break
                val points = listOf(start) + LoopGeometry.waypoints(start, radius, bearing) + start
                val result = route(points)
                progress(++calls)
                when (result) {
                    is LoopAttempt.Routed -> {
                        val measured = target.measure(result.km, result.seconds)
                        val candidate = LoopCandidate(
                            points, result.km, result.seconds, result.shape,
                            LoopFit.error(target.value, measured), LoopGeometry.overlap(result.shape),
                        )
                        if (best == null || candidate.score < best.score) best = candidate
                        if (LoopFit.within(target.value, measured)) break
                        radius = LoopFit.nextRadius(radius, target.value, measured)
                    }
                    LoopAttempt.NotCovered -> { notCovered = true; radius *= SHRINK }
                    LoopAttempt.Failed -> radius *= SHRINK
                }
            }
            best?.let { found += it }
        }
        if (found.isEmpty()) return if (notCovered) LoopOutcome.NotCovered else LoopOutcome.NoRoute
        return LoopOutcome.Found(pick(found))
    }

    /**
     * The loops to show, best first: the same loop found from two directions only once, and when
     * some loop is within the tolerance, none more than twice as far off.
     */
    fun pick(candidates: List<LoopCandidate>): List<LoopCandidate> {
        val sorted = candidates.sortedBy { it.score }
        val distinct = ArrayList<LoopCandidate>()
        for (c in sorted) {
            if (distinct.none { LoopGeometry.similarity(c.shape, it.shape) >= SAME_LOOP }) distinct += c
        }
        val anyGood = distinct.any { abs(it.error) <= LoopFit.TOLERANCE }
        return distinct.filter { !anyGood || abs(it.error) <= 2 * LoopFit.TOLERANCE }.take(CANDIDATES)
    }
}
