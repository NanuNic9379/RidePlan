package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Roads closed to bikes under 150 cc that the engine may still use (#77): `motorroad=yes`, the
 * Italian *strade extraurbane principali* (blue car sign). Valhalla 3.9.2 cannot ban them for the
 * `motorcycle` costing (docs/ROUTING.md), but its road data does know them: on a trunk or primary
 * road with `motorroad=yes` the data removes moped access (`countryaccess.cc`). So the road is
 * walked a second time with the `motor_scooter` costing, which follows moped access:
 *
 * 1. the route's own walk ([ValhallaRoadAttributes]) gives every trunk and primary road with its
 *    OSM way ([candidates]);
 * 2. around each of them (with [MARGIN_M] of ordinary road on both sides) the shape is matched
 *    with `motor_scooter` (`map_snap`): a road a moped may not use cannot be matched, so its way
 *    is missing from that match;
 * 3. a candidate whose way is missing, where the match of its window worked, is a motorroad.
 *
 * Also roads tagged `moped=no` show up: rare on trunk and primary roads, and worth a look anyway.
 * Where the match fails altogether nothing is claimed.
 */
object ValhallaMotorroads {
    /** Ordinary road kept on both sides of a candidate, so the match starts and ends on it. */
    const val MARGIN_M = 300.0

    /** The road classes where `motorroad=yes` takes moped access away (`classification <= kPrimary`). */
    val ROAD_CLASSES = setOf("trunk", "primary")

    private val ATTRIBUTES = listOf("edge.way_id", "edge.begin_shape_index", "edge.end_shape_index", "shape")

    /** The roads that can be motorroads, from a walk of the route ([ValhallaTrackCheck.parseOpen]). */
    fun candidates(edges: List<ValhallaTrackCheck.Edge>): List<ValhallaTrackCheck.Edge> =
        edges.filter { it.roadClass in ROAD_CLASSES && it.wayId != null && it.toM > it.fromM }

    /** The moped match of one piece of the road. */
    fun request(points: List<LatLon>): String = buildJsonObject {
        put("encoded_polyline", Polyline.encode(points, 6))
        put("shape_match", "map_snap")
        put("costing", "motor_scooter")
        put("units", "kilometers")
        put("shape_format", "polyline6")
        put("filters", buildJsonObject {
            put("attributes", buildJsonArray { ATTRIBUTES.forEach { add(JsonPrimitive(it)) } })
            put("action", "include")
        })
    }.toString()

    /** The ways a moped could use in one response. */
    fun parseWays(json: String): Set<Long> {
        val root = Json.parseToJsonElement(json).jsonObject
        return (root["edges"] as? JsonArray).orEmpty().mapNotNullTo(HashSet()) { it.jsonObject["way_id"]?.jsonPrimitive?.longOrNull }
    }

    /**
     * The stretches of [line] (metres along it) to match again: each candidate with [MARGIN_M]
     * on both sides, clipped to the line; overlapping ones are joined.
     */
    fun windows(candidates: List<ValhallaTrackCheck.Edge>, lineM: Double): List<ClosedFloatingPointRange<Double>> {
        val out = ArrayList<ClosedFloatingPointRange<Double>>()
        for (c in candidates.sortedBy { it.fromM }) {
            val from = (c.fromM - MARGIN_M).coerceAtLeast(0.0)
            val to = (c.toM + MARGIN_M).coerceAtMost(lineM)
            if (to <= from) continue
            val last = out.lastOrNull()
            if (last != null && from <= last.endInclusive) out[out.lastIndex] = last.start..maxOf(last.endInclusive, to)
            else out += from..to
        }
        return out
    }

    /** One window matched with `motor_scooter`: [ways] it used; null when it could not be matched. */
    data class Window(val fromM: Double, val toM: Double, val ways: Set<Long>?)

    /**
     * The motorroad stretches: candidates whose way is missing from the moped match of the
     * window around them. A window that could not be matched claims nothing.
     */
    fun classify(candidates: List<ValhallaTrackCheck.Edge>, windows: List<Window>): List<BanStretch> {
        val raw = candidates.mapNotNull { c ->
            val mid = (c.fromM + c.toM) / 2
            val window = windows.firstOrNull { mid in it.fromM..it.toM } ?: return@mapNotNull null
            val ways = window.ways ?: return@mapNotNull null
            if (c.wayId == null || c.wayId in ways) return@mapNotNull null
            BanStretch(c.fromM, c.toM, BanKind.MOTORROAD, c.name)
        }
        return ValhallaTrackCheck.join(raw).filter { it.lengthM >= ValhallaTrackCheck.MIN_M }
    }

    /**
     * Checks [line] (the computed road, or an imported track) whose walk gave [edges]. [engine]
     * runs one `trace_attributes` request. Empty when there is nothing to check or nothing found.
     */
    fun check(line: List<LatLon>, edges: List<ValhallaTrackCheck.Edge>, engine: (String) -> String): List<BanStretch> {
        val candidates = candidates(edges)
        if (candidates.isEmpty() || line.size < 2) return emptyList()
        val along = DoubleArray(line.size)
        for (i in 1 until line.size) along[i] = along[i - 1] + distanceKm(line[i - 1], line[i]) * 1000
        val windows = windows(candidates, along.last()).mapNotNull { range ->
            val points = slice(line, along, range.start, range.endInclusive)
            if (points.size < 2) return@mapNotNull null
            val pieces = ValhallaSpeedLimits.walk(points, engine, ::request) { json, _ -> parseWays(json) }
            Window(range.start, range.endInclusive, if (pieces.isEmpty()) null else pieces.flatMapTo(HashSet()) { it })
        }
        return classify(candidates, windows)
    }

    /** The points of [line] from [fromM] to [toM], with the points just outside so the ends are covered. */
    internal fun slice(line: List<LatLon>, along: DoubleArray, fromM: Double, toM: Double): List<LatLon> {
        val first = (along.indexOfFirst { it >= fromM }.takeIf { it >= 0 } ?: return emptyList()).let { (it - 1).coerceAtLeast(0) }
        val last = along.indexOfLast { it <= toM }.let { if (it < 0) return emptyList() else (it + 1).coerceAtMost(line.lastIndex) }
        return if (last > first) line.subList(first, last + 1) else emptyList()
    }
}
