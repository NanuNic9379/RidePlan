package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * A pack of road data split into grid cells (#45), from cells.json of routing-data.yml.
 * Level 1: a 1-degree cell. In a format 1 manifest it holds all the roads of the cell (the
 * level-1 tile and its 16 level-2 tiles); in format 2 (#898) it holds the level-1 tile only, and the
 * level-2 tiles (local roads) are a separate level 2 pack of the same cell, same number.
 * Level 0: the main roads of a 4-degree block, needed by every cell inside that block.
 */
data class RoutingPack(
    val id: String,
    val level: Int,
    /** lon min, lat min, lon max, lat max. */
    val bbox: List<Double>,
    val file: String,
    val bytes: Long,
    /** Space used on the phone once extracted. */
    val tileBytes: Long,
    val sha256: String,
    /** The fuel stations of the cell (#7): only level 1, only builds made after #7. */
    val fuel: FuelFile? = null,
    /**
     * Release tag holding this pack and its fuel list, when it is not the one of cells.json (#14):
     * the planet does not fit one Release, so its packs are spread over several. Null: same Release.
     */
    val release: String? = null,
) {
    /** The grid cell number, shared by the level 1 and level 2 packs of a cell ("l2-752" and "l1-752"). */
    val cellNumber: String get() = id.substringAfter('-')

    fun contains(p: LatLon): Boolean = p.lon >= bbox[0] && p.lat >= bbox[1] && p.lon <= bbox[2] && p.lat <= bbox[3]

    internal fun containsCenterOf(o: RoutingPack): Boolean = contains(LatLon((o.bbox[1] + o.bbox[3]) / 2, (o.bbox[0] + o.bbox[2]) / 2))
}

/**
 * The grid cells of one data build. Packs from different builds must never be mixed: the
 * numbering of roads and junctions at the cell edges changes with every build.
 */
data class RoutingCells(
    val build: String,
    val osmDate: String,
    val valhalla: String,
    val packs: List<RoutingPack>,
    /** Manifest format: 1 = cell packs with all roads, 2 = level 1 and level 2 packs apart (#898). */
    val format: Int = 1,
    /** Closures and speed cameras (#13), when the manifest lists them with a checksum. */
    val roadNotes: RoadNotesFile? = null,
    /** The place index of the area (#90), when the build has one. */
    val places: PlaceIndexFile? = null,
) {
    /**
     * The packs a ride needs: the cells near the straight line between consecutive stops, with a
     * margin because the real road (especially with curves) strays from the straight line, the cells
     * that link them over land where the line crosses the sea ([CellLinks]), plus the main-road blocks
     * that contain them.
     * Null if a stop falls outside every published cell.
     */
    fun needed(points: List<LatLon>, deferDetails: Boolean = false): List<RoutingPack>? = needed(DataPoints(points), deferDetails)

    /**
     * [needed] with the fuel stops along the road told from the others (#1023). They get their local roads
     * as any stop, but the ones in [onRoad]: next to a road already calculated, they are reached without. [mainRoads]: see [touched].
     */
    fun needed(ride: DataPoints, deferDetails: Boolean = false, onRoad: Set<LatLon> = emptySet(), mainRoads: Boolean = true): List<RoutingPack>? {
        if (ride.points.isEmpty() || outside(ride.all).isNotEmpty()) return null
        if (ride.fuel.isEmpty() && ride.links.isEmpty()) return touched(ride.points, deferDetails, mainRoads)
        val linked = packs.filter { p -> p.level == 1 && ride.links.any { (a, b) -> Corridor.near(a, b, p.bbox) } }
        val bases = packs.filter { it.level == 0 && linked.any(it::containsCenterOf) }
        val stations = (ride.along + ride.links.map { it.first }).filter { it !in onRoad }
        val details = packs.filter { d ->
            d.level == 2 && (stations.any { Corridor.near(it, it, d.bbox, STOP_DETAIL_KM) } || (!deferDetails && linked.any { it.cellNumber == d.cellNumber }))
        }
        return (touched(ride.road, deferDetails, mainRoads) + bases + linked + details).distinctBy { it.id }
    }

    /**
     * The packs of this build within the corridor of [points], like [needed], also when part of
     * the ride leaves the published cells (#418): what a ride across areas uses of this one, and
     * what the cleanup must keep. Empty for no points. [mainRoads]: with the main roads of a long leg further from the line
     * than its cells (#1049): worth a download, not needed to use the data that is there.
     */
    fun touched(points: List<LatLon>, deferDetails: Boolean = false, mainRoads: Boolean = true): List<RoutingPack> {
        if (points.isEmpty()) return emptyList()
        val cells = packs.filter { it.level == 1 }
        val legs = if (points.size == 1) listOf(points[0] to points[0]) else points.zipWithNext()
        val near = cells.filter { cell -> legs.any { (a, b) -> Corridor.near(a, b, cell.bbox) } }
        val linked = CellLinks.missing(cells, near, legs)
        val chosen = if (linked.isEmpty()) near else cells.filter { it in near || it in linked }
        // A block is a MB or two.
        val wide = legs.filter { (a, b) -> mainRoads && Corridor.mainRoadsKm(distanceKm(a, b)) > Corridor.marginKm(distanceKm(a, b)) }
        val bases = packs.filter { p ->
            p.level == 0 && (chosen.any(p::containsCenterOf) || chosen.isNotEmpty() && wide.any { (a, b) -> Corridor.near(a, b, p.bbox, Corridor.mainRoadsKm(distanceKm(a, b))) })
        }
        // Format 1 has no level 2 packs: the cell pack holds the local roads too.
        val details = packs.filter { d -> d.level == 2 && chosen.any { it.cellNumber == d.cellNumber } }
        if (!deferDetails) return bases + chosen + details
        // Route first (#898): local roads only where the route starts, ends or turns, and in
        // full on a short leg, which stays near its stops anyway.
        val atStops = details.filter { d ->
            legs.any { (a, b) ->
                (distanceKm(a, b) <= SHORT_LEG_KM && Corridor.near(a, b, d.bbox)) ||
                    Corridor.near(a, a, d.bbox, STOP_DETAIL_KM) || Corridor.near(b, b, d.bbox, STOP_DETAIL_KM)
            }
        }
        return bases + chosen + atStops
    }

    /**
     * The level 2 packs along a computed [route] that are not [installed] yet (#898), within
     * [DETAIL_BAND_KM] of the road, nearest to the start first. Empty for a format 1 manifest.
     */
    fun detailsAlong(route: List<LatLon>, installed: Set<String>): List<RoutingPack> {
        if (route.size < 2) return emptyList()
        val minLon = route.minOf { it.lon } - 0.2
        val maxLon = route.maxOf { it.lon } + 0.2
        val minLat = route.minOf { it.lat } - 0.2
        val maxLat = route.maxOf { it.lat } + 0.2
        return packs.asSequence()
            .filter { it.level == 2 && it.id !in installed }
            .filter { it.bbox[0] < maxLon && it.bbox[2] > minLon && it.bbox[1] < maxLat && it.bbox[3] > minLat }
            .mapNotNull { d ->
                val at = (0 until route.lastIndex).firstOrNull { Corridor.near(route[it], route[it + 1], d.bbox, DETAIL_BAND_KM) }
                at?.let { d to it }
            }
            .sortedBy { it.second }
            .map { it.first }
            .toList()
    }

    /**
     * The positions in [points] that fall outside every published cell (#14): the stops the app
     * has no road data for, to tell the rider which ones they are.
     */
    fun outside(points: List<LatLon>): List<Int> {
        val cells = packs.filter { it.level == 1 }
        return points.indices.filter { i -> cells.none { it.contains(points[i]) } }
    }

    /** Same format as cells.json: the phone keeps a copy of the downloaded build. */
    fun toJson(): String = buildJsonObject {
        put("format", format)
        put("build", build)
        put("osmDate", osmDate)
        put("valhalla", valhalla)
        put("packs", buildJsonArray {
            packs.forEach { p ->
                add(buildJsonObject {
                    put("id", p.id)
                    put("level", p.level)
                    put("bbox", buildJsonArray { p.bbox.forEach { add(JsonPrimitive(it)) } })
                    put("file", p.file)
                    put("bytes", p.bytes)
                    put("tileBytes", p.tileBytes)
                    put("sha256", p.sha256)
                    p.release?.let { put("release", it) }
                    p.fuel?.let { f ->
                        put("fuel", buildJsonObject {
                            put("file", f.file)
                            put("bytes", f.bytes)
                            put("sha256", f.sha256)
                        })
                    }
                })
            }
        })
        roadNotes?.let { n ->
            put("roadNotes", buildJsonObject {
                put("file", n.file)
                put("bytes", n.bytes)
                put("sha256", n.sha256)
            })
        }
        places?.let { p ->
            put("places", buildJsonObject {
                put("file", p.file)
                put("bytes", p.bytes)
                put("sha256", p.sha256)
            })
        }
    }.toString()

    companion object {
        /** The manifest cells.json: cell packs with all roads. */
        const val FORMAT = 1

        /** The manifest cells-v2.json (#898): level 1 and level 2 packs apart. */
        const val FORMAT_SPLIT = 2

        /** File name of the format 2 manifest, next to cells.json; apps that do not know it keep reading cells.json. */
        const val SPLIT_MANIFEST = "cells-v2.json"

        /** A leg this short or shorter gets local roads along all its length, in the first download. */
        const val SHORT_LEG_KM = 40.0

        /** Local roads are fetched in the first download this far around every stop. */
        const val STOP_DETAIL_KM = 15.0

        /** Local roads along the route are fetched within this distance of it. */
        const val DETAIL_BAND_KM = 5.0

        fun parse(json: String): RoutingCells {
            val root = Json.parseToJsonElement(json).jsonObject
            val format = root["format"]?.jsonPrimitive?.int
            require(format == FORMAT || format == FORMAT_SPLIT) { "Unsupported data format" }
            return RoutingCells(
                format = format!!,
                build = root.str("build"),
                osmDate = root.str("osmDate"),
                valhalla = root.str("valhalla"),
                packs = root.getValue("packs").jsonArray.map { it.jsonObject.toPack() },
                // Optional and never fatal, like the fuel lists.
                roadNotes = runCatching { root["roadNotes"]?.jsonObject?.let(RoadNotesFile::of) }.getOrNull(),
                places = runCatching { root["places"]?.jsonObject?.let(PlaceIndexFile::of) }.getOrNull(),
            )
        }

        private fun JsonObject.toPack() = RoutingPack(
            id = str("id"),
            level = getValue("level").jsonPrimitive.int,
            bbox = getValue("bbox").jsonArray.map { it.jsonPrimitive.double }.also { require(it.size == 4) },
            file = str("file"),
            bytes = getValue("bytes").jsonPrimitive.long,
            tileBytes = getValue("tileBytes").jsonPrimitive.long,
            sha256 = str("sha256"),
            // Optional and never fatal: a manifest without it, or with a broken one, still routes.
            fuel = runCatching { get("fuel")?.jsonObject?.toFuelFile() }.getOrNull(),
            // Optional: a tag that could build a URL outside the Releases makes the manifest invalid.
            release = get("release")?.jsonPrimitive?.content,
        ).also {
            require(Regex("""l[012]-\d+""").matches(it.id)) { "Invalid pack" }
            require(it.release == null || RoutingAreas.RELEASE.matches(it.release)) { "Invalid pack release" }
        }

        private fun JsonObject.toFuelFile() = FuelFile(
            file = str("file"),
            bytes = getValue("bytes").jsonPrimitive.long,
            sha256 = str("sha256"),
        ).takeIf { FuelFile.NAME.matches(it.file) }

        private fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.content
    }
}

/** What the ride card offers to download. */
sealed interface DataDownload {
    /** Download size. */
    val bytes: Long

    /** Space used on the phone afterwards. */
    val tileBytes: Long
}

/** A whole region: only while the grid cells are not published yet. */
data class RegionDownload(val region: RoutingRegion) : DataDownload {
    override val bytes: Long get() = region.bytes
    override val tileBytes: Long get() = region.tarBytes
}

/**
 * What to download for the ride with grid-cell data. [wipe]: the cells on the phone come from
 * an older build and must be replaced (they cannot be mixed with the new ones).
 * [area] and [release]: the area of the data and its Release (#14); Italy unless said otherwise.
 * [kept]: the packs among [packs] that this ride does not need, fetched to keep them in the new build (see [keeping]).
 */
data class CellsDownload(
    val cells: RoutingCells,
    val packs: List<RoutingPack>,
    val wipe: Boolean,
    val area: String = RoutingAreas.ITALY,
    val release: String = RoutingAreas.ITALY_RELEASE,
    val kept: Set<String> = emptySet(),
) : DataDownload {
    /**
     * With the other packs of the area on the phone ([installed]) that the new build still has: it replaces the whole
     * area, and the data of the other rides would be lost. Nothing to add when the build stays the same.
     * [format]: of the data on the phone. A cell pack of the old one held the local roads too, now apart (#898).
     */
    fun keeping(installed: Set<String>, format: Int?): CellsDownload {
        if (!wipe) return this
        val asked = packs.mapTo(HashSet()) { it.id }
        val split = format == 1 && cells.format == RoutingCells.FORMAT_SPLIT
        val others = cells.packs.filter { it.id !in asked && (it.id in installed || (split && it.level == 2 && "l1-" + it.cellNumber in installed)) }
        return copy(packs = packs + others, kept = others.mapTo(HashSet()) { it.id })
    }

    // A block's fuel list is shared by its cells: counted once.
    override val bytes: Long get() = packs.sumOf { it.bytes } + packs.mapNotNull { it.fuel }.distinctBy { it.file }.sumOf { it.bytes }
    override val tileBytes: Long get() = packs.sumOf { it.tileBytes }

    companion object {
        /**
         * Compares the published packs with those already on the phone ([local], [installed]).
         * Null if the ride leaves the published cells; empty list if everything is already there.
         */
        fun plan(published: RoutingCells, local: RoutingCells?, installed: Set<String>, points: List<LatLon>, deferDetails: Boolean = false): CellsDownload? =
            plan(published, local, installed, DataPoints(points), deferDetails)

        fun plan(published: RoutingCells, local: RoutingCells?, installed: Set<String>, ride: DataPoints, deferDetails: Boolean = false, onRoad: Set<LatLon> = emptySet()): CellsDownload? {
            val needed = published.needed(ride, deferDetails, onRoad) ?: return null
            // Another manifest format of the same build is replaced whole: its pack ids mean other contents.
            val same = local?.build == published.build && local.format == published.format
            val missing = if (same) needed.filter { it.id !in installed } else needed
            return CellsDownload(published, missing, wipe = !same && installed.isNotEmpty())
        }

        /**
         * The ride can be routed with the cells already on the phone, offline. [mainRoads]: with all the main roads worth having
         * too ([RoutingCells.touched]); a ride downloaded before they were asked for has none and still opens.
         */
        fun coveredLocally(local: RoutingCells?, installed: Set<String>, points: List<LatLon>, deferDetails: Boolean = false): Boolean =
            coveredLocally(local, installed, DataPoints(points), deferDetails)

        fun coveredLocally(local: RoutingCells?, installed: Set<String>, ride: DataPoints, deferDetails: Boolean = false, onRoad: Set<LatLon> = emptySet(), mainRoads: Boolean = false): Boolean {
            val needed = local?.needed(ride, deferDetails, onRoad, mainRoads) ?: return false
            return needed.all { it.id in installed }
        }
    }
}

/** How much margin to keep around the straight line between two stops. */
internal object Corridor {
    /**
     * Minimum margin in km: covers the radius of "pass near" towns (2.5 km) and roads that wind
     * around a hill. To be tuned on real rides (#45).
     */
    const val MIN_MARGIN_KM = 25.0

    /** The longer the leg, the further the real road can stray from the straight line. */
    const val MARGIN_SHARE = 0.25

    const val MAX_MARGIN_KM = 80.0

    fun marginKm(legKm: Double): Double = min(MAX_MARGIN_KM, MIN_MARGIN_KM + MARGIN_SHARE * legKm)

    /**
     * How far the main roads of a leg may stray from the line, where that is more than [marginKm]: from Alaska to
     * Montana the only highways are 300 km from it (#1049).
     */
    fun mainRoadsKm(legKm: Double): Double = min(350.0, 0.15 * legKm)

    /** Is the cell [bbox] within the margin of leg a-b? [fixedMarginKm]: instead of [marginKm]. */
    fun near(a: LatLon, b: LatLon, bbox: List<Double>, fixedMarginKm: Double? = null): Boolean {
        // Local plane in km around the leg's latitude: accurate enough for tens of km.
        val kx = 111.32 * cos((a.lat + b.lat) / 2 * PI / 180)
        val ky = 110.57
        val ax = a.lon * kx
        val ay = a.lat * ky
        val bx = b.lon * kx
        val by = b.lat * ky
        val margin = fixedMarginKm ?: marginKm(hypot(bx - ax, by - ay))
        val x0 = bbox[0] * kx
        val y0 = bbox[1] * ky
        val x1 = bbox[2] * kx
        val y1 = bbox[3] * ky
        // Quick reject: the cell grown by the margin does not even touch the leg's bounding box.
        if (max(ax, bx) < x0 - margin || min(ax, bx) > x1 + margin || max(ay, by) < y0 - margin || min(ay, by) > y1 + margin) return false
        if (segmentHitsBox(ax, ay, bx, by, x0, y0, x1, y1)) return true
        val d = minOf(
            pointBox(ax, ay, x0, y0, x1, y1),
            pointBox(bx, by, x0, y0, x1, y1),
            pointSegment(x0, y0, ax, ay, bx, by),
            pointSegment(x1, y0, ax, ay, bx, by),
            pointSegment(x0, y1, ax, ay, bx, by),
            pointSegment(x1, y1, ax, ay, bx, by),
        )
        return d <= margin
    }

    private fun pointBox(x: Double, y: Double, x0: Double, y0: Double, x1: Double, y1: Double): Double =
        hypot(max(max(x0 - x, 0.0), x - x1), max(max(y0 - y, 0.0), y - y1))

    private fun pointSegment(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
        val dx = bx - ax
        val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0.0, 1.0)
        return hypot(px - (ax + t * dx), py - (ay + t * dy))
    }

    /** Liang-Barsky: does the segment cross the rectangle? */
    private fun segmentHitsBox(ax: Double, ay: Double, bx: Double, by: Double, x0: Double, y0: Double, x1: Double, y1: Double): Boolean {
        var t0 = 0.0
        var t1 = 1.0
        val dx = bx - ax
        val dy = by - ay
        val p = doubleArrayOf(-dx, dx, -dy, dy)
        val q = doubleArrayOf(ax - x0, x1 - ax, ay - y0, y1 - ay)
        for (i in 0..3) {
            if (p[i] == 0.0) {
                if (q[i] < 0) return false
            } else {
                val r = q[i] / p[i]
                if (p[i] < 0) t0 = max(t0, r) else t1 = min(t1, r)
                if (t0 > t1) return false
            }
        }
        return true
    }
}
