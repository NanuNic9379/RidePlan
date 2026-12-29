package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs

/**
 * One area of road data (#14): its own build, its own Release with its own cells.json, its own
 * folder on the phone. Cells of different areas never mix (each is a separate build).
 * [bbox]: lon min, lat min, lon max, lat max. [outline]: the outline of the OpenStreetMap extract,
 * where the data is complete; empty when unknown (then only [bbox] counts). [countries]: with no
 * outline, the countries whose roads the data holds (ISO codes, see [Countries]); empty = any.
 */
class RoutingArea internal constructor(
    val id: String,
    val name: String,
    /** Release tag with cells.json, the packs and the fuel lists. */
    val release: String,
    val bbox: List<Double>,
    internal val outline: List<Ring> = emptyList(),
    internal val countries: Set<String> = emptySet(),
) {
    internal class Ring(val lats: DoubleArray, val lons: DoubleArray) {
        val minLat = lats.min()
        val maxLat = lats.max()
        val minLon = lons.min()
        val maxLon = lons.max()

        /** Cut by the antimeridian: the other half is a ring on the far side of the map. */
        val touchesAntimeridian = minLon <= -ANTIMERIDIAN_EDGE || maxLon >= ANTIMERIDIAN_EDGE

        /** Shoelace formula, square degrees. */
        val area: Double by lazy {
            var s = 0.0
            var j = lats.lastIndex
            for (i in lats.indices) {
                s += lons[j] * lats[i] - lons[i] * lats[j]
                j = i
            }
            abs(s) / 2
        }

        /** Even-odd rule on this ring alone. */
        fun contains(p: LatLon): Boolean {
            if (p.lat < minLat || p.lat > maxLat || p.lon < minLon || p.lon > maxLon) return false
            var inside = false
            var j = lats.lastIndex
            for (i in lats.indices) {
                val yi = lats[i]
                val yj = lats[j]
                if ((yi > p.lat) != (yj > p.lat) && p.lon < lons[i] + (p.lat - yi) / (yj - yi) * (lons[j] - lons[i])) inside = !inside
                j = i
            }
            return inside
        }
    }

    /**
     * Which piece of the outline holds [p]: the smallest ring that contains it (an island and the
     * mainland are different pieces, and a road does not lead from one to the other). -1 with no
     * outline or when no ring contains it. The pieces cut by the antimeridian (Chukotka, the
     * Aleutians) are one piece: the id [outline].size.
     */
    internal fun ringOf(p: LatLon): Int {
        var best = -1
        var bestArea = Double.MAX_VALUE
        for ((i, r) in outline.withIndex()) {
            if (r.contains(p) && r.area < bestArea) {
                best = if (r.touchesAntimeridian) outline.size else i
                bestArea = r.area
            }
        }
        return best
    }

    val hasOutline: Boolean get() = outline.isNotEmpty()

    /**
     * The point is in the box. An area in pieces on both sides of the antimeridian (Alaska and
     * Hawaii) has a box as wide as the world: with an outline, the box of one of its pieces counts.
     */
    fun inBox(p: LatLon): Boolean {
        if (!(p.lon >= bbox[0] && p.lat >= bbox[1] && p.lon <= bbox[2] && p.lat <= bbox[3])) return false
        return outline.isEmpty() || outline.any { p.lat >= it.minLat && p.lat <= it.maxLat && p.lon >= it.minLon && p.lon <= it.maxLon }
    }

    /**
     * The point is where this area's data is complete: inside the outline (even-odd rule), or
     * the box if there is none, and then in one of [countries] when they are given.
     */
    fun covers(p: LatLon): Boolean {
        if (!inBox(p)) return false
        if (outline.isEmpty()) return countries.isEmpty() || inCountries(p)
        var inside = false
        for (r in outline) {
            if (p.lat < r.minLat || p.lat > r.maxLat || p.lon < r.minLon || p.lon > r.maxLon) continue
            var j = r.lats.lastIndex
            for (i in r.lats.indices) {
                val yi = r.lats[i]
                val yj = r.lats[j]
                if ((yi > p.lat) != (yj > p.lat)) {
                    val x = r.lons[i] + (p.lat - yi) / (yj - yi) * (r.lons[j] - r.lons[i])
                    if (p.lon < x) inside = !inside
                }
                j = i
            }
        }
        return inside
    }

    /**
     * The country outlines are coarse (about 500 m): a point in no country (the sea, a gap) counts,
     * and so does one within [COUNTRY_MARGIN_DEG] of one of [countries], so that a stop right on
     * the border is not lost.
     */
    private fun inCountries(p: LatLon): Boolean {
        val at = Countries.at(p)
        if (at == null || at in countries) return true
        val d = COUNTRY_MARGIN_DEG
        return listOf(p.lat + d to p.lon, p.lat - d to p.lon, p.lat to p.lon + d, p.lat to p.lon - d).any { (lat, lon) ->
            lat in -90.0..90.0 && lon in -180.0..180.0 && Countries.at(LatLon(lat, lon)) in countries
        }
    }

    fun coversAll(points: List<LatLon>): Boolean = points.isNotEmpty() && points.all(::covers)

    /** Size used to prefer the smaller area: the outline's area, or the box's (square degrees). */
    val size: Double
        get() = if (outline.isEmpty()) (bbox[2] - bbox[0]) * (bbox[3] - bbox[1])
        else outline.sumOf { it.area }

    override fun toString(): String = "RoutingArea($id)"

    private companion object {
        /** About 2 km. */
        const val COUNTRY_MARGIN_DEG = 0.02

        /** A ring this close to lon 180 or -180 is one half of a piece cut there. */
        const val ANTIMERIDIAN_EDGE = 179.9
    }
}

/** The road data of one area on the phone: the copy of its build manifest and the packs already extracted. */
data class LocalArea(val id: String, val cells: RoutingCells?, val installed: Set<String>)

/** The published build of one area, read from its Release. */
data class PublishedArea(val area: RoutingArea, val cells: RoutingCells)

/**
 * The index of the areas (#14), areas.json made by routing-areas.yml and routing-data.yml, and the
 * choice of the area for a ride. Since immutable releases (#653) the index lives on the
 * routing-index-data branch (see [RoutingIndex]) and names, for every area, the Release of its
 * latest complete build (routing-<area>-<run>-<attempt>), or the old fixed Release until the area
 * has one.
 */
object RoutingAreas {
    const val FORMAT = 1

    /** Today's Italy: built by routing-data.yml, kept in routing/cells on the phone since #45. */
    const val ITALY = "it"
    const val ITALY_RELEASE = "routing-data"

    /** Italy's builds since immutable releases (#653): routing-it-<run id>-<run attempt>. */
    val ITALY_BUILD = Regex("""routing-it-[0-9]+-[0-9]+""")

    /** What Italy's data holds when its outline is unknown: Italy and San Marino (Vatican City is in no outline). */
    val ITALY_COUNTRIES = setOf("IT", "SM")

    /** No id or tag can build a path or a URL outside its place. */
    val AREA_ID = Regex("""[a-z0-9][a-z0-9-]{0,31}""")
    val RELEASE = Regex("""routing-[a-z0-9-]{1,40}""")

    /**
     * Before the index is published, or offline with no copy of it: only Italy, exactly as before
     * #14 (the box is the old sanity box). With no outline the country tells a stop abroad
     * (Lugano, Innsbruck): Italy's border cells hold only the Italian side of their roads, so
     * such a stop needs another area, and the app says so instead of routing half of it.
     */
    val FALLBACK: List<RoutingArea> =
        listOf(RoutingArea(ITALY, "Italy", ITALY_RELEASE, listOf(6.0, 35.0, 19.0, 48.0), countries = ITALY_COUNTRIES))

    /**
     * Reads the index. A wrong format fails (the fields could mean something else); a single
     * broken area is skipped, and so is a repeated id. Italy is always there: if the index forgot
     * it, the fallback entry is added, so the data already on the phone stays usable.
     */
    fun parse(json: String): List<RoutingArea> {
        val root = Json.parseToJsonElement(json).jsonObject
        require(root["format"]?.jsonPrimitive?.int == FORMAT) { "Unsupported index format" }
        val out = ArrayList<RoutingArea>()
        for (item in root.getValue("areas").jsonArray) {
            val area = runCatching { item.jsonObject.toArea() }.getOrNull() ?: continue
            if (out.none { it.id == area.id }) out += area
        }
        if (out.none { it.id == ITALY }) out += FALLBACK
        return out
    }

    private fun JsonObject.toArea(): RoutingArea {
        val id = getValue("id").jsonPrimitive.content
        val release = getValue("release").jsonPrimitive.content
        require(AREA_ID.matches(id) && RELEASE.matches(release))
        // Italy's data is in routing-data since #45, then in its own builds (#653): the index cannot
        // move it anywhere else.
        require(id != ITALY || release == ITALY_RELEASE || ITALY_BUILD.matches(release))
        val bbox = getValue("bbox").jsonArray.map { it.jsonPrimitive.double }
        require(bbox.size == 4 && bbox[0] < bbox[2] && bbox[1] < bbox[3])
        require(bbox[0] >= -180 && bbox[2] <= 180 && bbox[1] >= -90 && bbox[3] <= 90)
        // A broken outline only loses the outline: the box still works.
        val outline = runCatching {
            val o = get("outline")?.jsonObject ?: return@runCatching emptyList()
            val precision = o.getValue("precision").jsonPrimitive.int.also { require(it in 1..7) }
            o.getValue("rings").jsonArray.map { ring ->
                Countries.decode(ring.jsonPrimitive.content, precision).let { (lats, lons) ->
                    require(lats.size >= 3)
                    RoutingArea.Ring(lats, lons)
                }
            }
        }.getOrDefault(emptyList())
        val name = get("name")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: id
        return RoutingArea(id, name, release, bbox, outline, if (id == ITALY && outline.isEmpty()) ITALY_COUNTRIES else emptySet())
    }

    /**
     * The areas worth asking online for this ride, best first: those whose outline holds every
     * stop (smallest first), then those whose box holds at least one stop, for a ride that
     * crosses the edge of the data (the published cells decide, and name the stops outside).
     */
    fun candidates(areas: List<RoutingArea>, points: List<LatLon>): List<RoutingArea> {
        if (points.isEmpty()) return emptyList()
        val full = areas.filter { it.coversAll(points) }.sortedBy { it.size }
        val partial = areas.filter { a -> a !in full && points.any(a::inBox) }.sortedWith(
            compareByDescending<RoutingArea> { a -> points.count(a::covers) }.thenBy { it.size },
        )
        return full + partial
    }

    /**
     * The areas a ride across several areas goes through, in order, taken from the whole index:
     * also those with no stop of the ride in them or near it (Bari - Madrid goes through France).
     * Their published builds are needed to plan the download ([CrossArea.plan]). Empty when one
     * area holds the ride or no way across exists.
     */
    fun crossing(areas: List<RoutingArea>, points: List<LatLon>, fuel: Set<Int> = emptySet()): List<RoutingArea> {
        val byId = areas.associateBy { it.id }
        return CrossArea.split(areas, points, fuel)?.takeIf { it.size > 1 }?.map { it.area }?.distinct()?.mapNotNull(byId::get).orEmpty()
    }

    /**
     * The areas to read the published build of for the ride: those it crosses ([crossing]) first,
     * all of them, then the [candidates], so that the list stays at most [max] longer than the way
     * across, and never longer than [MAX_READ] in all. [unavailable]: areas with no usable published
     * build, left out of the way across: the ride then goes by another chain of areas, if there is one.
     */
    fun toRead(areas: List<RoutingArea>, points: List<LatLon>, max: Int, unavailable: Set<String> = emptySet(), fuel: Set<Int> = emptySet()): List<RoutingArea> {
        val usable = if (unavailable.isEmpty()) areas else areas.filter { it.id !in unavailable }
        // Without some areas a long way round is no answer, unless the ride needs one with all of them.
        val byId = usable.associateBy { it.id }
        val way = if (unavailable.isEmpty()) crossing(usable, points, fuel)
        else CrossArea.splitPart(usable, points, fuel, areas)?.takeIf { it.size > 1 }?.map { it.area }?.distinct()?.mapNotNull(byId::get).orEmpty()
        return (way + candidates(usable, points).filter { it !in way }.take(max)).distinct().take(MAX_READ)
    }

    /** The most areas whose published builds are read for one ride: a long ride across a continent needs a dozen. */
    const val MAX_READ = 24

    /**
     * Data on the phone that routes the ride with no download. [strict]: only an area whose
     * outline holds every stop (an area with no known outline counts, as before #14). Not strict:
     * any area whose installed cells cover the stops, e.g. offline, or when no area covers them
     * fully (a border cell of Italy holds only the Italian side of its roads).
     * Among several: the one that fully covers, then the smaller. [mainRoads]: see [CellsDownload.coveredLocally].
     */
    fun local(areas: List<RoutingArea>, local: List<LocalArea>, points: List<LatLon>, strict: Boolean = true, deferDetails: Boolean = false, fuel: Set<Int> = emptySet(), onRoad: Set<LatLon> = emptySet(), mainRoads: Boolean = false): LocalArea? {
        val byId = areas.associateBy { it.id }
        val usable = local.filter { CellsDownload.coveredLocally(it.cells, it.installed, DataPoints(points, fuel), deferDetails, onRoad, mainRoads) }
            .filter { !strict || byId[it.id]?.coversAll(points) != false }
        return usable.minWithOrNull(
            compareBy<LocalArea> { if (byId[it.id]?.coversAll(points) == true) 0 else 1 }
                .thenBy { byId[it.id]?.size ?: Double.MAX_VALUE }
                .thenBy { it.id },
        )
    }

    /**
     * What to download for the ride: one area when one holds it all ([plan]), otherwise the
     * areas the ride crosses, leg by leg ([CrossArea.plan]). Null when a stop is in no published
     * area, or the ride cannot pass from one area to the next: [outside] names the stops. [index]: every area there is.
     */
    fun download(
        published: List<PublishedArea>, local: List<LocalArea>, points: List<LatLon>, deferDetails: Boolean = false, fuel: Set<Int> = emptySet(),
        onRoad: Set<LatLon> = emptySet(), index: List<RoutingArea> = published.map { it.area },
    ): DataDownload? =
        plan(published, local, points, deferDetails, fuel, onRoad)
            ?: CrossArea.plan(published, local, points, deferDetails, fuel, onRoad, index)
            // A fuel stop put in an area that has no cells there: the split by every stop may do (#1023).
            ?: if (fuel.isEmpty()) null else CrossArea.plan(published, local, points, deferDetails, index = index)

    /**
     * What to download for the ride in a single area, among the published areas whose outline
     * holds every stop: the smallest download wins (data already on the phone costs nothing),
     * then the smaller area. Null if there is none, or its cells do not cover the stops.
     * A border cell of an area that does not hold every stop is never enough: it has only that
     * area's side of the roads (Milan - Lugano with Italy's data), see [download].
     */
    fun plan(published: List<PublishedArea>, local: List<LocalArea>, points: List<LatLon>, deferDetails: Boolean = false, fuel: Set<Int> = emptySet(), onRoad: Set<LatLon> = emptySet()): CellsDownload? {
        val plans = published.filter { it.area.coversAll(points) }.mapNotNull { p ->
            val mine = local.firstOrNull { it.id == p.area.id }
            CellsDownload.plan(p.cells, mine?.cells, mine?.installed.orEmpty(), DataPoints(points, fuel), deferDetails, onRoad)
                ?.copy(area = p.area.id, release = p.area.release)
                ?.let { p.area to it }
        }
        return plans.minWithOrNull(
            compareBy<Pair<RoutingArea, CellsDownload>> { (_, d) -> d.bytes }
                .thenBy { (a, _) -> a.size },
        )?.second
    }

    /**
     * The stops outside the road data, for the message (#14). First the stops in no published
     * area. If each stop is in some area but the ride cannot pass from one to the next (the
     * areas do not overlap), the stops outside the area that holds most of them. Last, the stops
     * outside the cells of the area that leaves out the fewest. Empty when nothing is known.
     */
    fun outside(published: List<PublishedArea>, points: List<LatLon>): List<Int> {
        if (published.isEmpty()) return emptyList()
        val nowhere = points.indices.filter { i -> published.none { it.area.covers(points[i]) } }
        if (nowhere.isNotEmpty()) return nowhere
        val byOutline = published.map { p -> points.indices.filter { !p.area.covers(points[it]) } }.minBy { it.size }
        if (byOutline.isNotEmpty() && CrossArea.split(published.map { it.area }, points) == null) return byOutline
        return published.filter { p -> p.cells.packs.any { it.level == 1 } }
            .map { it.cells.outside(points) }
            .minByOrNull { it.size }
            .orEmpty()
    }
}
