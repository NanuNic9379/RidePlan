package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.RouteIndex
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * The forecast kept for one point of the route (#167): [alongM] metres along the route (the
 * unscaled polyline, see [RouteIndex]) and a short run of hourly temperatures, [temps] from the
 * hour starting at [from] (UTC epoch millis, one entry per hour; null = the forecast had no value).
 * The run covers a few hours around the planned arrival so a rider who is early or late reads
 * another hour of the same point. Holds no coordinates: only where on the route, not where on Earth.
 */
@Serializable
data class RoutePointWeather(
    val alongM: Double,
    val from: Long,
    val temps: List<Double?>,
) {
    /** The temperature at [etaMs], interpolated between forecast hours; null when the run does not cover it. */
    fun tempAt(etaMs: Long): Double? {
        if (temps.isEmpty()) return null
        val h = (etaMs - from).toDouble() / HOUR
        if (h < -TOLERANCE_H || h > temps.lastIndex + TOLERANCE_H) return null
        val x = h.coerceIn(0.0, temps.lastIndex.toDouble())
        val lo = floor(x).toInt()
        val hi = ceil(x).toInt()
        val a = temps[lo]
        val b = temps[hi]
        return when {
            a == null && b == null -> null
            a == null -> b
            b == null -> a
            else -> a + (b - a) * (x - lo)
        }
    }

    private companion object {
        const val HOUR = 3_600_000.0
        const val TOLERANCE_H = 1.5
    }
}

/** The coldest point ahead: [alongM] on the route and its [tempC] at the time the rider gets there. */
data class ColdPoint(val alongM: Double, val tempC: Double)

/**
 * The weather along the route (D6 of the ecosystem audit): the temperature at a distance along
 * the route at the time the rider gets there. Built from the forecast kept with the ride; the
 * points between are interpolated by distance. Pure: the caller says when the rider is where
 * ([etaAt], from [TimeModel]), so a late rider reads a later forecast hour.
 */
class WeatherModel(points: List<RoutePointWeather>) {
    private val points = points.sortedBy { it.alongM }

    val isEmpty: Boolean get() = points.isEmpty()

    /** The temperature at [alongM] when the rider is there at [etaMs]; null with no forecast for that time. */
    fun tempAt(alongM: Double, etaMs: Long): Double? {
        if (points.isEmpty()) return null
        val i = points.indexOfFirst { it.alongM >= alongM }
        if (i < 0) return points.last().tempAt(etaMs)
        if (i == 0) return points[0].tempAt(etaMs)
        val a = points[i - 1]
        val b = points[i]
        val ta = a.tempAt(etaMs)
        val tb = b.tempAt(etaMs)
        if (ta == null || tb == null) return ta ?: tb
        val span = b.alongM - a.alongM
        return if (span <= 0.0) tb else ta + (tb - ta) * (alongM - a.alongM) / span
    }

    /**
     * The first place at or after [fromM], within [aheadM], where the temperature is at or below
     * [coldC]; [etaAt] gives when the rider is at a distance along the route. Null when it stays warmer.
     */
    fun coldAlongM(fromM: Double, coldC: Double, etaAt: (Double) -> Long, aheadM: Double = Double.POSITIVE_INFINITY): Double? =
        scan(fromM, aheadM).firstOrNull { (tempAt(it, etaAt(it)) ?: Double.MAX_VALUE) <= coldC }

    /** The coldest place within [aheadM] of [fromM] that is at or below [coldC]; null when none. */
    fun coldestAhead(fromM: Double, coldC: Double, etaAt: (Double) -> Long, aheadM: Double): ColdPoint? =
        scan(fromM, aheadM)
            .mapNotNull { a -> tempAt(a, etaAt(a))?.let { ColdPoint(a, it) } }
            .filter { it.tempC <= coldC }
            .minByOrNull { it.tempC }

    private fun scan(fromM: Double, aheadM: Double): Sequence<Double> {
        val end = minOf(points.lastOrNull()?.alongM ?: return emptySequence(), fromM + aheadM)
        return generateSequence(fromM.coerceAtLeast(0.0)) { it + STEP_M }.takeWhile { it <= end }
    }

    companion object {
        /** Resolution of the scan along the route. */
        const val STEP_M = 500.0
    }
}

/**
 * The forecast points of a ride that are not stops (PR 9 of the ecosystem plan): evenly by
 * distance along the route, each at the time the rider gets there. Together with the stops they
 * go out in the one Open-Meteo request, rounded and kept out of private zones as the stops are.
 */
object RouteWeather {
    /** About one point per this many metres of route... */
    const val SPACING_M = 20_000.0

    /** ...and never more than this many between the stops (the request stays one GET). */
    const val MAX_POINTS = 24

    /** A kept hour run starts this long before the planned arrival... */
    const val BEFORE_MS = 3 * 3_600_000L

    /** ...and ends this long after: room for a rider who runs late. */
    const val AFTER_MS = 9 * 3_600_000L

    /**
     * The time model of the planned ride: knots at the stops along [index], riding time from the
     * minutes the sheet expects the group at each stop ([minutesAt]: arrival, the start at its
     * departure), pauses and nights as in [Timetable]. Null when the first stop has no time.
     */
    fun timeModel(stops: List<Stop>, stopAlongM: List<Double>, minutesAt: Map<Int, Int?>): Pair<TimeModel, Double>? {
        val start = minutesAt[0] ?: return null
        val knots = ArrayList<TimeModel.Knot>().apply { add(TimeModel.Knot(0.0, 0.0)) }
        val points = ArrayList<TimeModel.StopPoint>()
        var seconds = 0.0
        var leave = start.toDouble()
        var prevAlong = 0.0
        for (k in 1..stops.lastIndex) {
            val arrival = minutesAt[k] ?: break
            val along = maxOf(prevAlong, stopAlongM.getOrNull(k) ?: break)
            seconds += maxOf(0.0, arrival - leave) * 60.0
            knots += TimeModel.Knot(along, seconds)
            val overnight = stops[k].overnight && k < stops.lastIndex
            val pause = stops[k].plan?.pauseMinutes ?: 0
            if (k < stops.lastIndex) points += TimeModel.StopPoint(along, pause, overnight)
            leave = arrival + pause.toDouble()
            if (overnight) leave = TimeModel.nextMorning(leave, Timetable.DAY_START_MIN)
            prevAlong = along
        }
        return TimeModel(knots, points) to start.toDouble()
    }

    /**
     * The in-between samples: [N] points evenly by distance along [index], each at its ETA from
     * the [timeModel] of the plan. Points inside a private zone of [zones] are left out.
     */
    fun samples(
        index: RouteIndex,
        stops: List<Stop>,
        minutesAt: Map<Int, Int?>,
        midnightMillis: Long,
        zones: List<PrivateZone>,
    ): List<RideWeather.Sample> {
        if (index.line.size < 2 || stops.size < 2) return emptyList()
        val stopAlong = stops.map { index.alongOf(it.point)?.alongM ?: return emptyList() }
        val (model, startMinutes) = timeModel(stops, stopAlong, minutesAt) ?: return emptyList()
        val length = index.lengthM
        val n = minOf(MAX_POINTS, floor(length / SPACING_M).toInt())
        if (n <= 0) return emptyList()
        return (1..n).mapNotNull { k ->
            val along = length * k / (n + 1)
            // Past the last stop with a known time the model has no riding time: no ETA, no point.
            if (along > model.lengthM) return@mapNotNull null
            val p = index.pointAt(along) ?: return@mapNotNull null
            if (zones.any { it.contains(p) }) return@mapNotNull null
            val minutes = model.clockAt(startMinutes, 0.0, along)
            RideWeather.Sample(
                stop = ROUTE_ONLY,
                lat = RideWeather.round(p.lat, RideWeather.FINE_STEP),
                lon = RideWeather.round(p.lon, RideWeather.FINE_STEP),
                at = midnightMillis + (minutes * 60_000.0).roundToLong(),
                alongM = along,
            )
        }
    }

    /** [RideWeather.Sample.stop] of a point that is on the route but not a stop. */
    const val ROUTE_ONLY = -1

    /** The short hourly run of one series around [at]. */
    fun window(series: RideWeather.Series, at: Long, alongM: Double): RoutePointWeather? {
        val idx = series.times.indices.filter { abs(series.times[it] - at) <= AFTER_MS && series.times[it] >= at - BEFORE_MS }
        if (idx.isEmpty()) return null
        val first = idx.first()
        val temps = idx.map { series.temp[it].takeIf { t -> !t.isNaN() } }
        if (temps.all { it == null }) return null
        return RoutePointWeather(alongM.roundToLong().toDouble(), series.times[first], temps)
    }
}
