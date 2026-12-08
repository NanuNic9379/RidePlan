package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.PI
import kotlin.math.cos

/**
 * Fuel stations on the map from further out (#403). The basemap tiles carry no fuel stations at
 * low zoom and no counts, so the lists downloaded with each routing cell (#7) feed a clustered
 * source instead: between [CLUSTER_MIN_ZOOM] and [PIN_MIN_ZOOM] nearby stations merge into one
 * marker with a count; from [PIN_MIN_ZOOM] the tiles draw every station, as before.
 *
 * Only the stations around the part of the map being looked at are loaded, at most
 * [MAX_STATIONS], and again only after the map moved more than [RELOAD_KM].
 */
object FuelMap {
    /** About a 10 km scale bar on a phone: further out, no fuel stations at all. */
    const val CLUSTER_MIN_ZOOM = 11f

    /** From here the tile pins take over: the offline source stops, so no station is drawn twice. */
    const val PIN_MIN_ZOOM = 13.5f

    /** Below this zoom nothing new is loaded: the clusters would not be drawn anyway. */
    const val LOAD_MIN_ZOOM = 10.0

    /** Stations loaded around the map centre: a phone screen at zoom 11 is about 12 x 25 km. */
    const val RADIUS_KM = 30.0

    /** The map centre may move this far before the stations are loaded again. */
    const val RELOAD_KM = 10.0

    /** At most this many stations go to the map, the nearest to the centre first. */
    const val MAX_STATIONS = 3000

    /** A box on the map, in degrees. */
    data class Area(val south: Double, val west: Double, val north: Double, val east: Double) {
        fun contains(p: LatLon): Boolean = p.lat in south..north && p.lon in west..east

        /** True when a cell's bbox (lon min, lat min, lon max, lat max) touches this box. */
        fun overlaps(bbox: List<Double>): Boolean =
            bbox.size >= 4 && bbox[0] <= east && bbox[2] >= west && bbox[1] <= north && bbox[3] >= south
    }

    /** The box [radiusKm] around [centre], cut at the poles and at the antimeridian. */
    fun around(centre: LatLon, radiusKm: Double = RADIUS_KM): Area {
        val dLat = radiusKm / FuelData.KM_PER_DEG_LAT
        val dLon = radiusKm / (FuelData.KM_PER_DEG_LON * cos(centre.lat * PI / 180).coerceAtLeast(0.01))
        return Area(
            south = (centre.lat - dLat).coerceAtLeast(-90.0),
            west = (centre.lon - dLon).coerceAtLeast(-180.0),
            north = (centre.lat + dLat).coerceAtMost(90.0),
            east = (centre.lon + dLon).coerceAtMost(180.0),
        )
    }

    /**
     * Where to load stations around, after the map stopped at [view] with [zoom]: the [last]
     * centre while the map stays within [RELOAD_KM] of it or is zoomed out, otherwise [view].
     */
    fun loadCentre(last: LatLon?, view: LatLon, zoom: Double): LatLon? = when {
        zoom < LOAD_MIN_ZOOM -> last
        last != null && distanceKm(last, view) <= RELOAD_KM -> last
        else -> view
    }

    /** The level-1 cells whose station lists may hold stations inside [area]. */
    fun cellsIn(cells: RoutingCells, area: Area): List<RoutingPack> =
        cells.packs.filter { it.level == 1 && it.fuel != null && area.overlaps(it.bbox) }

    /** The stations inside [area], each once, at most [max] of them, the nearest to [centre] first. */
    fun nearest(stations: List<FuelStation>, centre: LatLon, area: Area, max: Int = MAX_STATIONS): List<FuelStation> {
        val inside = stations.filter { area.contains(it.point) }.distinctBy { it.point }
        return if (inside.size <= max) inside else inside.sortedBy { distanceKm(centre, it.point) }.take(max)
    }

    /** The stations as GeoJSON points with their name and brand, for the tap card (#401). */
    fun featuresJson(stations: List<FuelStation>): String =
        stations.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") { s ->
            val props = buildList {
                s.name?.let { add(""""name":${JsonPrimitive(it)}""") }
                s.brand?.let { add(""""brand":${JsonPrimitive(it)}""") }
            }.joinToString(",")
            """{"type":"Feature","properties":{$props},"geometry":{"type":"Point","coordinates":[${s.point.lon},${s.point.lat}]}}"""
        }
}
