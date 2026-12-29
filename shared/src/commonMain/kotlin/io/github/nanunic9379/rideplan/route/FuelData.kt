package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor

/**
 * Fuel stations on the phone (#7). Valhalla keeps no points of interest, so routing-data.yml
 * publishes, next to each 1-degree road cell, a small list of its stations (OpenStreetMap
 * amenity=fuel). The app downloads it with the cell, after checking its SHA-256.
 *
 * Without the list (data built before #7, a failed download, a ride outside the cells) the
 * stations are unknown: the app says so and never guesses that there are none.
 */
data class FuelFile(val file: String, val bytes: Long, val sha256: String) {
    /**
     * True for a list shared by the cells of a 4-degree block (fuel-l0-<block>-<build>.tsv, builds
     * from #653: fewer files to upload); false for the one-cell list of earlier builds.
     */
    val shared: Boolean get() = file.startsWith("fuel-l0-")

    companion object {
        /** fuel-l1-<cell>-<build>.tsv or fuel-l0-<block>-<build>.tsv: no name can leave the download directory. */
        val NAME = Regex("""fuel-l[01]-\d+-[\w.]+\.tsv""")
    }
}

/** A fuel station from OpenStreetMap. [brand] and [name] are empty in many places. */
data class FuelStation(val point: LatLon, val brand: String? = null, val name: String? = null) {
    /** What to call it, as a stop of the ride: the name, otherwise the brand. */
    val label: String? get() = name ?: brand
}

object FuelData {
    /** First field of the first line of a list: format 1, columns lat, lon, brand, name. */
    private const val HEADER = "#rideplan-fuel 1"

    /** A shared list has a line `#cell<TAB><pack id>` before the stations of each cell. */
    private const val CELL_MARK = "#cell"

    /**
     * The list of one cell out of a [shared] block list: the header and the lines of its section,
     * as a one-cell list that [parse] reads. Null when the file has no section for [packId]: the
     * stations of that cell are then unknown, never "none". A wrong header fails like [parse].
     */
    fun section(shared: String, packId: String): String? {
        val lines = shared.lineSequence().iterator()
        require(lines.hasNext()) { "Unknown fuel list" }
        val header = lines.next()
        require(header.split('\t').first().trim() == HEADER) { "Unknown fuel list" }
        val out = StringBuilder(header).append('\n')
        var found = false
        var inside = false
        for (line in lines) {
            if (line.startsWith(CELL_MARK + "\t")) {
                if (found) break
                inside = line.substringAfter('\t').trim() == packId
                found = inside
            } else if (inside) {
                out.append(line).append('\n')
            }
        }
        return if (found) out.toString() else null
    }

    /**
     * Reads one cell's list (tab-separated, one station per line). A wrong header fails, because
     * the columns could mean something else; a single broken line is skipped.
     */
    fun parse(text: String): List<FuelStation> {
        val lines = text.lineSequence().iterator()
        require(lines.hasNext() && lines.next().split('\t').first().trim() == HEADER) { "Unknown fuel list" }
        val out = ArrayList<FuelStation>()
        for (line in lines) {
            if (line.isBlank()) continue
            val f = line.split('\t')
            val lat = f.getOrNull(0)?.trim()?.toDoubleOrNull() ?: continue
            val lon = f.getOrNull(1)?.trim()?.toDoubleOrNull() ?: continue
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
            out += FuelStation(LatLon(lat, lon), f.getOrNull(2).orNullIfBlank(), f.getOrNull(3).orNullIfBlank())
        }
        return out
    }

    /**
     * The level-1 cells whose stations may be within [nearKm] of the [line]: those containing a
     * point of the line, grown by [nearKm]. Null when part of the line lies outside every cell.
     */
    fun cellsAlong(cells: RoutingCells, line: List<LatLon>, nearKm: Double = FuelAlong.NEAR_KM): List<RoutingPack>? {
        val level1 = cells.packs.filter { it.level == 1 }
        val chosen = LinkedHashSet<RoutingPack>()
        for (p in line) {
            if (level1.none { it.contains(p) }) return null
            val dLat = nearKm / KM_PER_DEG_LAT
            val dLon = nearKm / (KM_PER_DEG_LON * cos(p.lat * PI / 180).coerceAtLeast(0.01))
            level1.filterTo(chosen) { c ->
                p.lon >= c.bbox[0] - dLon && p.lon <= c.bbox[2] + dLon && p.lat >= c.bbox[1] - dLat && p.lat <= c.bbox[3] + dLat
            }
        }
        return chosen.toList()
    }

    /**
     * The stations that may be near the [line], from the lists on the phone. [read] gives the text
     * of a cell's list, null when the phone does not have it. Null (unknown) as soon as one cell
     * along the line has no readable list: a missing list must never look like "no stations".
     */
    fun stationsAlong(cells: RoutingCells, line: List<LatLon>, read: (packId: String) -> String?): List<FuelStation>? {
        if (line.isEmpty()) return null
        val around = cellsAlong(cells, line) ?: return null
        return around.flatMap { cell ->
            val text = read(cell.id) ?: return null
            runCatching { parse(text) }.getOrNull() ?: return null
        }
    }

    /**
     * The cells of one area on the phone and how to read the list of one of them (null: not on the
     * phone). [area]: its id, to say where a list that is missing would be stored.
     */
    class Source(val cells: RoutingCells, val area: String = "", val read: (packId: String) -> String?)

    /** A ride is planned with the stations known when the stretch with no list is shorter than this (see [stationsAcross]). */
    const val MAX_GAP_KM = 60.0

    /**
     * The part of such a stretch that may lie outside every area on the phone (a coast, a bridge
     * over a border): no area there means nobody knows its stations, so only a short one is tolerated.
     */
    const val MAX_OUTSIDE_KM = 10.0

    /**
     * The stations that may be near the [line] of a ride across several areas (#912): each point
     * of the line is read from the first of [sources] that has a list for the cell holding it, and
     * the cells around it (grown by the usual distance) are read from every source that has them,
     * so stations are found on both sides of an area border. A station held by two areas counts
     * once.
     *
     * A road can run through cells that were never downloaded (a motorway is in the main-road tiles
     * of its block): a stretch of the line in cells with no list is tolerated when it is at most
     * [maxGapKm] long and has a known stretch on both sides; the points of it that no area holds at
     * all add up to at most [MAX_OUTSIDE_KM]. Null (unknown) when a longer stretch,
     * or the start or the end of the line, has no list, or the line is empty: a missing list must
     * never look like "no stations" over a distance a tank cannot cover.
     */
    fun stationsAcross(sources: List<Source>, line: List<LatLon>, maxGapKm: Double = MAX_GAP_KM): List<FuelStation>? {
        if (line.isEmpty() || sources.isEmpty()) return null
        val level1 = sources.map { s -> s.cells.packs.filter { it.level == 1 } }
        val near = NearCells(level1)
        // The lists, parsed once per pack id (a cell shared by two areas is the same list).
        val lists = HashMap<Pair<Int, String>, List<FuelStation>?>()
        fun list(i: Int, id: String) = lists.getOrPut(i to id) {
            sources[i].read(id)?.let { text -> runCatching { parse(text) }.getOrNull() }
        }
        val stations = LinkedHashMap<Pair<Double, Double>, FuelStation>()
        val wanted = HashSet<Pair<Int, String>>()
        // The cells that hold a point of the line: their list is needed, the grown neighbours' only if present.
        val own = HashSet<Pair<Int, String>>()
        var lastKnown = -1
        // Points of the current stretch with no list that lie in no area at all, and how far they run.
        var outsideKm = 0.0
        for ((k, p) in line.withIndex()) {
            val around = near.at(p)
            val covered = around.any { (i, c) -> c.contains(p) && list(i, c.id) != null }
            if (!covered) {
                var inArea = false
                for ((i, c) in around) if (c.contains(p)) { own += i to c.id; inArea = true }
                if (!inArea && k > 0) {
                    outsideKm += io.github.nanunic9379.rideplan.ride.distanceKm(line[k - 1], p)
                    if (outsideKm > MAX_OUTSIDE_KM) return null
                }
                continue
            }
            outsideKm = 0.0
            // A stretch with no list between two known points: how long.
            if (k - lastKnown > 1) {
                if (lastKnown < 0) return null
                if (!gapOk(line, lastKnown, k, maxGapKm)) return null
            }
            lastKnown = k
            val dLat = FuelAlong.NEAR_KM / KM_PER_DEG_LAT
            val dLon = FuelAlong.NEAR_KM / (KM_PER_DEG_LON * cos(p.lat * PI / 180).coerceAtLeast(0.01))
            for ((i, c) in around) {
                if (p.lon >= c.bbox[0] - dLon && p.lon <= c.bbox[2] + dLon && p.lat >= c.bbox[1] - dLat && p.lat <= c.bbox[3] + dLat) {
                    wanted += i to c.id
                }
            }
        }
        if (lastKnown != line.lastIndex) return null
        for ((i, id) in wanted) {
            val found = list(i, id)
            if (found == null) {
                // No list for a cell near the line: fine if it only touches the line's margin, or another area's list holds that ground.
                if ((i to id) in own) continue
                val cell = level1[i].first { it.id == id }
                val centre = LatLon((cell.bbox[1] + cell.bbox[3]) / 2, (cell.bbox[0] + cell.bbox[2]) / 2)
                val holdsLine = line.any { cell.contains(it) }
                val excused = sources.indices.any { j ->
                    j != i && level1[j].any { it.contains(centre) && list(j, it.id) != null }
                }
                if (holdsLine && !excused) return null
                continue
            }
            for (s in found) stations.getOrPut(s.point.lat to s.point.lon) { s }
        }
        return stations.values.toList()
    }

    /**
     * The cells of every area around a point, looked up once per degree square: a line across a continent has 100,000
     * points and the areas on the phone hundreds of cells, and comparing them all took seconds (#1047). In the order of
     * the areas; a cell is there when the point may be in it or within [FuelAlong.NEAR_KM] of it.
     */
    private class NearCells(private val level1: List<List<RoutingPack>>) {
        private val squares = HashMap<Pair<Int, Int>, List<Pair<Int, RoutingPack>>>()

        fun at(p: LatLon): List<Pair<Int, RoutingPack>> {
            val lat = floor(p.lat).toInt()
            val lon = floor(p.lon).toInt()
            return squares.getOrPut(lat to lon) {
                val dLat = FuelAlong.NEAR_KM / KM_PER_DEG_LAT
                // The widest margin of the square: at its latitude furthest from the equator.
                val farthest = maxOf(abs(lat), abs(lat + 1)).toDouble()
                val dLon = FuelAlong.NEAR_KM / (KM_PER_DEG_LON * cos(farthest * PI / 180).coerceAtLeast(0.01))
                level1.flatMapIndexed { i, cells ->
                    cells.filter {
                        lon + 1 >= it.bbox[0] - dLon && lon <= it.bbox[2] + dLon && lat + 1 >= it.bbox[1] - dLat && lat <= it.bbox[3] + dLat
                    }.map { i to it }
                }
            }
        }
    }

    private fun gapOk(line: List<LatLon>, from: Int, to: Int, maxGapKm: Double): Boolean {
        var km = 0.0
        for (k in from until to) km += io.github.nanunic9379.rideplan.ride.distanceKm(line[k], line[k + 1])
        return km <= maxGapKm
    }

    /**
     * The lists to fetch for [line]: each cell holding a point of the line whose list no source has
     * on the phone, with the id of the area to keep it in (the first source that publishes a list
     * for it) and the pack. Empty when nothing is missing or nothing can be fetched.
     */
    fun missingLists(sources: List<Source>, line: List<LatLon>): List<Pair<String, RoutingPack>> {
        val out = LinkedHashMap<String, Pair<String, RoutingPack>>()
        val near = NearCells(sources.map { s -> s.cells.packs.filter { it.level == 1 } })
        // Whether a source has a cell's list, looked up once: a line has thousands of points in a few cells.
        val present = HashMap<Pair<Int, String>, Boolean>()
        fun has(i: Int, id: String) = present.getOrPut(i to id) { sources[i].read(id) != null }
        for (p in line) {
            val holding = near.at(p).filter { (_, c) -> c.contains(p) }
            if (holding.isEmpty() || holding.any { (i, c) -> has(i, c.id) }) continue
            val (i, c) = holding.firstOrNull { it.second.fuel != null } ?: continue
            out.getOrPut(sources[i].area + "/" + c.id) { sources[i].area to c }
        }
        return out.values.toList()
    }

    private fun String?.orNullIfBlank(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

    internal const val KM_PER_DEG_LAT = 110.57
    internal const val KM_PER_DEG_LON = 111.32
}
