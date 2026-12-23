package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Every ZTL of the road-notes file on the map (#287), not only those on a ride: drawn from
 * [MIN_ZOOM] (a town fills the screen), and the zone under a tap, to explain the amber line.
 * Everything comes from the file already on the phone: nothing is asked of any server.
 */
object ZtlMap {
    /** Below this the zones are too small to read and would clutter the map. */
    const val MIN_ZOOM = 11f

    /** How far from a restricted road a tap still picks it, in screen points. */
    const val TAP_SLOP_DP = 16.0

    /** Zone boundaries and restricted roads as GeoJSON lines. */
    fun geoJson(zones: List<Ztl>): String =
        zones.mapNotNull { z -> (if (z.isArea) z.ring else z.line).takeIf { it.size >= 2 } }
            .joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { points ->
                points.joinToString(",", """{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":[""", "]}}") {
                    "[${it.lon},${it.lat}]"
                }
            }

    /**
     * How a zone is drawn at one time (#287): the outline says whether it applies now, never colour
     * alone. [ACTIVE]: solid, [OUTSIDE]: dashed (outside the mapped hours), [UNKNOWN]: dotted (rules
     * cannot be read), [EXEMPT]: open to this vehicle, drawn as a quiet dashed line without fill.
     */
    enum class Look(val code: String) { ACTIVE("a"), OUTSIDE("o"), UNKNOWN("u"), EXEMPT("x") }

    fun look(verdict: ZtlVerdict): Look = when (verdict) {
        ZtlVerdict.ACTIVE -> Look.ACTIVE
        ZtlVerdict.OUTSIDE_HOURS -> Look.OUTSIDE
        ZtlVerdict.UNKNOWN -> Look.UNKNOWN
        ZtlVerdict.ALLOWED -> Look.EXEMPT
    }

    /** Zone boundaries and restricted roads as GeoJSON lines, each with its [Look] as property "s". */
    fun lineGeoJson(zones: List<Ztl>, vehicle: ZtlVehicle, at: ZtlTime): String =
        zones.mapNotNull { z -> (if (z.isArea) z.ring else z.line).takeIf { it.size >= 2 }?.let { z to it } }
            .joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { (z, points) ->
                points.joinToString(
                    ",",
                    """{"type":"Feature","properties":{"s":"${look(z.check(vehicle, at)).code}"},"geometry":{"type":"LineString","coordinates":[""",
                    "]}}",
                ) { "[${it.lon},${it.lat}]" }
            }

    /** The soft fill: the zone areas that apply or may apply now; a zone open to this vehicle has none. */
    fun fillGeoJson(zones: List<Ztl>, vehicle: ZtlVehicle, at: ZtlTime): String =
        zones.filter { it.isArea && look(it.check(vehicle, at)) != Look.EXEMPT }
            .joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { z -> polygon(z.ring) }

    /** Low-emission zones: the outline of the areas as lines (information only), and their soft fill. */
    fun lezLineGeoJson(zones: List<Lez>): String =
        zones.mapNotNull { z -> (if (z.isArea) z.ring else z.line).takeIf { it.size >= 2 } }
            .joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { points ->
                points.joinToString(",", """{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":[""", "]}}") {
                    "[${it.lon},${it.lat}]"
                }
            }

    fun lezFillGeoJson(zones: List<Lez>): String =
        zones.filter { it.isArea }.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { z -> polygon(z.ring) }

    private fun polygon(ring: List<LatLon>): String =
        ring.joinToString(",", """{"type":"Feature","properties":{},"geometry":{"type":"Polygon","coordinates":[[""", "]]}}") {
            "[${it.lon},${it.lat}]"
        }

    /** The low-emission zone at [p]: the smallest area that contains it; null when none. */
    fun lezAt(zones: List<Lez>, p: LatLon): Lez? =
        zones.asSequence().filter { it.isArea && inBox(it.ring, p, 0.0) && ZtlAlong.contains(it.ring, p) }
            .minByOrNull { boxArea(it.ring) }

    /** Metres per screen point at [zoom] and [lat] (Web Mercator, 512-point tiles as MapLibre). */
    fun metresPerPoint(zoom: Double, lat: Double): Double = 78_271.517 * cos(lat * PI / 180) / 2.0.pow(zoom)

    /**
     * The zone at [p]: the smallest area that contains it, otherwise the nearest restricted road
     * within [toleranceM]; null when none.
     */
    fun at(zones: List<Ztl>, p: LatLon, toleranceM: Double): Ztl? {
        zones.asSequence().filter { it.isArea && inBox(it.ring, p, 0.0) && ZtlAlong.contains(it.ring, p) }
            .minByOrNull { boxArea(it.ring) }
            ?.let { return it }
        return zones.asSequence().filter { !it.isArea && it.line.size >= 2 && inBox(it.line, p, toleranceM) }
            .map { it to distanceToLineM(it.line, p) }
            .filter { it.second <= toleranceM }
            .minByOrNull { it.second }
            ?.first
    }

    private fun inBox(points: List<LatLon>, p: LatLon, marginM: Double): Boolean {
        val dLat = marginM / 111_320.0
        val dLon = marginM / (111_320.0 * cos(p.lat * PI / 180).coerceAtLeast(0.01))
        return p.lat >= points.minOf { it.lat } - dLat && p.lat <= points.maxOf { it.lat } + dLat &&
            p.lon >= points.minOf { it.lon } - dLon && p.lon <= points.maxOf { it.lon } + dLon
    }

    private fun boxArea(ring: List<LatLon>): Double =
        (ring.maxOf { it.lat } - ring.minOf { it.lat }) * (ring.maxOf { it.lon } - ring.minOf { it.lon })

    /** Distance from [p] to a polyline in metres, on a flat plane around [p] (fine for a tap). */
    internal fun distanceToLineM(line: List<LatLon>, p: LatLon): Double {
        val kx = 111_320.0 * cos(p.lat * PI / 180)
        val ky = 110_574.0
        var best = Double.MAX_VALUE
        for (i in 0 until line.lastIndex) {
            val ax = (line[i].lon - p.lon) * kx
            val ay = (line[i].lat - p.lat) * ky
            val bx = (line[i + 1].lon - p.lon) * kx
            val by = (line[i + 1].lat - p.lat) * ky
            val dx = bx - ax
            val dy = by - ay
            val len = dx * dx + dy * dy
            val t = if (len == 0.0) 0.0 else (-(ax * dx + ay * dy) / len).coerceIn(0.0, 1.0)
            val x = ax + t * dx
            val y = ay + t * dy
            best = minOf(best, sqrt(x * x + y * y))
        }
        return best
    }
}
