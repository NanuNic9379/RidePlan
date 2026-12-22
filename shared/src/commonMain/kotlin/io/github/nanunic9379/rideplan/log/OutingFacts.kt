package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PrivateZone
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.SharePreview
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/** What the outing page says about a recorded track (#299, #296), without UI. */
object OutingFacts {
    /** A planned stop counts as reached when the track passed this close. */
    const val REACHED_M = 150.0
    /** The same curve on another outing: the greatest lean this close, the same way. */
    const val SAME_CURVE_M = 40.0

    /**
     * Stops after the start that the recorded road passed by, and how many there were.
     * Null when the ride has no stops beyond the start.
     */
    fun stopsReached(stops: List<LatLon>, track: List<TrackPoint>): Pair<Int, Int>? {
        val targets = stops.drop(1)
        if (targets.isEmpty() || track.isEmpty()) return null
        val line = track.map { it.point }
        val reached = targets.count { s -> distanceToLineM(s, line) <= REACHED_M }
        return reached to targets.size
    }

    /** Metres from [p] to the nearest point of [line]: the track is simplified, so between its points too. */
    internal fun distanceToLineM(p: LatLon, line: List<LatLon>): Double {
        if (line.size == 1) return distanceKm(p, line[0]) * 1000
        val kx = 111_195.0 * cos(p.lat * PI / 180)
        val ky = 111_195.0
        var best = Double.MAX_VALUE
        for (i in 1 until line.size) {
            val ax = (line[i - 1].lon - p.lon) * kx
            val ay = (line[i - 1].lat - p.lat) * ky
            val bx = (line[i].lon - p.lon) * kx
            val by = (line[i].lat - p.lat) * ky
            val dx = bx - ax
            val dy = by - ay
            val len = dx * dx + dy * dy
            val f = if (len == 0.0) 0.0 else ((-ax * dx - ay * dy) / len).coerceIn(0.0, 1.0)
            best = minOf(best, sqrt((ax + f * dx).let { it * it } + (ay + f * dy).let { it * it }))
        }
        return best
    }

    /** The same curve on the other recorded outings of the ride, oldest first. */
    fun sameCurve(curve: CurveStat, others: List<OutingTrack>): List<Pair<Long, CurveStat>> =
        others.sortedBy { it.day }.mapNotNull { o ->
            o.lean?.curves
                ?.filter { it.hasPlace && curve.hasPlace && it.right == curve.right && distanceKm(LatLon(it.lat, it.lon), LatLon(curve.lat, curve.lon)) * 1000 <= SAME_CURVE_M }
                ?.maxByOrNull { it.absLean }
                ?.let { o.day to it }
        }

    /**
     * The recorded road as a ride for GPX export: private zones removed and, as for every
     * share, the first and last km fuzzed (#6, #12). [trimEnds] false keeps those km: the GPX saved
     * by itself in the rider's folder (#761) cuts the private zones only.
     */
    fun exportRide(name: String?, track: List<TrackPoint>, zones: List<PrivateZone>, trimEnds: Boolean = true): Ride? {
        if (track.size < 2) return null
        val line = track.map { it.point }
        val ride = Ride(name, line, listOf(Stop(null, line.first()), Stop(null, line.last())), Ride.Source.GPX)
        return SharePreview.of(ride, zones, trimEnds = trimEnds).ride.takeIf { it.line.size >= 2 }
    }

    /** One line per curve, for a spreadsheet. Positions are left out: the file may be shared. */
    fun curvesCsv(lean: LeanSummary): String = buildString {
        append("n,start_s,duration_s,side,max_lean_deg,mean_lean_deg,physics_lean_deg,entry_kmh,apex_kmh,exit_kmh,")
        append("max_brake_mps2,brake_at_s,trail_braking,reopen_s,corrections,lateral_mps2\n")
        lean.curves.forEachIndexed { i, c ->
            append(i + 1).append(',').append(c.t).append(',').append(c.durS).append(',')
            append(if (c.right) "right" else "left").append(',')
            append(c.absLean).append(',').append(c.meanLean).append(',').append(kotlin.math.abs(c.physicsLean)).append(',')
            append(c.entryKmh).append(',').append(c.apexKmh).append(',').append(c.exitKmh).append(',')
            append(c.brake).append(',').append(c.brakeAt ?: "").append(',').append(c.trailBraking).append(',')
            append(c.reopenS ?: "").append(',').append(c.corrections).append(',')
            append(c.lateral ?: "").append('\n')
        }
    }

    /** The first line of [pointsCsv]: what each column holds and its unit. */
    const val POINTS_CSV_UNITS =
        "# t_s: seconds from the start; speed_kmh: GPS speed in km/h; " +
            "lean_deg: lean in degrees (positive to the right; empty where there is no lean data); " +
            "distance_km: distance ridden from the start in km. No positions and no clock times."

    /**
     * One line per recorded point (#296 E7), for a spreadsheet: time from the start, speed, lean and
     * the distance so far. Like [curvesCsv] it may be shared, so it holds no latitude, longitude or
     * wall-clock time: only seconds relative to the start. A point with no lean value gets an empty
     * cell, never 0 (missing is not upright), and so does one with no speed. Decimals always use '.'.
     *
     * [leanAt] is [LeanSummary.leanPoints]; it is used only when it matches the track point for point.
     */
    fun pointsCsv(points: List<TrackPoint>, leanAt: List<Int?>?): String = buildString {
        val lean = leanAt?.takeIf { it.size == points.size }
        append(csvCell(POINTS_CSV_UNITS)).append('\n')
        append("t_s,speed_kmh,lean_deg,distance_km\n")
        var km = 0.0
        points.forEachIndexed { i, p ->
            if (i > 0) km += distanceKm(points[i - 1].point, p.point)
            append(p.t).append(',')
            append(p.kmh?.toString().orEmpty()).append(',')
            append(lean?.get(i)?.toString().orEmpty()).append(',')
            append(decimal(km, 3)).append('\n')
        }
    }

    /** A CSV cell, quoted when it holds a comma, a quote or a line break. */
    internal fun csvCell(text: String): String =
        if (text.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + text.replace("\"", "\"\"") + "\""
        else text

    /** [value] with [places] decimals and always a '.', whatever the phone's language. */
    internal fun decimal(value: Double, places: Int): String {
        var scale = 1L
        repeat(places) { scale *= 10 }
        val scaled = kotlin.math.round(kotlin.math.abs(value) * scale).toLong()
        val sign = if (value < 0 && scaled != 0L) "-" else ""
        if (places == 0) return "$sign$scaled"
        return "$sign${scaled / scale}.${(scaled % scale).toString().padStart(places, '0')}"
    }
}
