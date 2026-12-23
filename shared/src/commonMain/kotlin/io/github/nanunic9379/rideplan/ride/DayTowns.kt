package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.PlaceIndex
import io.github.nanunic9379.rideplan.route.PlaceKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max

/**
 * A town a day of a long ride can end in (#820): a place of the offline place index near the road.
 * [km]: road km from the start of the ride; [offKm]: how far it lies from the road.
 */
data class Town(val name: String, val kind: PlaceKind, val point: LatLon, val km: Double, val offKm: Double)

/**
 * The towns along a ride, offline, from the place index files the app already has (#90, #612).
 * Pure: the caller hands over the lines of each index (header first); with none, or where the
 * data has no town near the road, the result is empty and the split behaves as before.
 */
object DayTowns {
    /** How far from the road a city or a town still counts, in km. */
    const val CORRIDOR_KM = 5.0

    /** How far from the road a village still counts, in km. */
    const val VILLAGE_CORRIDOR_KM = 3.0

    /** The same town listed twice (two indexes, a name in two languages) within this distance is one. */
    private const val SAME_TOWN_KM = 4.0

    /** The line is looked at in at most this many points: a long ride stays cheap. */
    private const val MAX_POINTS = 1500

    private fun corridor(kind: PlaceKind): Double? = when (kind) {
        PlaceKind.CITY, PlaceKind.TOWN -> CORRIDOR_KM
        PlaceKind.VILLAGE -> VILLAGE_CORRIDOR_KM
        else -> null
    }

    /**
     * The towns near the road of [ride], in order along it. [indexes]: the lines of every place
     * index (the whole file, header first); one that cannot be read is skipped.
     */
    fun along(indexes: List<Sequence<String>>, ride: Ride): List<Town> =
        combine(indexes.map { runCatching { scan(it, ride) }.getOrDefault(emptyList()) })

    /** Each place once, in order along the road, from the results of [scan] for several indexes. */
    fun combine(lists: List<List<Town>>): List<Town> = dedupe(lists.flatten()).sortedBy { it.km }

    /** The towns of one index [lines] (header first) near the road of [ride]. Fails on an unknown format. */
    fun scan(lines: Sequence<String>, ride: Ride): List<Town> {
        val line = ride.line
        if (line.size < 2 || ride.straightLines) return emptyList()
        val step = max(1, line.size / MAX_POINTS)
        val sampled = (line.indices step step).map { line[it] } + (if ((line.size - 1) % step != 0) listOf(line.last()) else emptyList())
        val cheap = Polyline(sampled)
        val full = Polyline(line).length
        if (cheap.length <= 0 || full <= 0) return emptyList()
        val scale = ride.lengthKm / full
        val ratio = full / cheap.length
        val pad = CORRIDOR_KM / 111.0
        val minLat = sampled.minOf { it.lat } - pad
        val maxLat = sampled.maxOf { it.lat } + pad
        val lonPad = pad / max(0.2, cos(sampled.sumOf { it.lat } / sampled.size * PI / 180))
        val minLon = sampled.minOf { it.lon } - lonPad
        val maxLon = sampled.maxOf { it.lon } + lonPad
        val found = ArrayList<Town>()
        var first = true
        for (l in lines) {
            if (first) {
                require(PlaceIndex.readable(l)) { "Unknown place index format" }
                first = false
                continue
            }
            parse(l, minLat, maxLat, minLon, maxLon, cheap, ratio, scale)?.let { found += it }
        }
        require(!first) { "Empty place index" }
        return found
    }

    private fun parse(l: String, minLat: Double, maxLat: Double, minLon: Double, maxLon: Double, cheap: Polyline, ratio: Double, scale: Double): Town? {
        val cols = l.split('\t')
        if (cols.size < 5) return null
        val kind = PlaceKind.of(cols[2]) ?: return null
        val reach = corridor(kind) ?: return null
        val lat = cols[0].toDoubleOrNull() ?: return null
        val lon = cols[1].toDoubleOrNull() ?: return null
        if (lat < minLat || lat > maxLat || lon < minLon || lon > maxLon) return null
        val name = cols[4].split('|').firstOrNull { it.isNotBlank() }?.trim() ?: return null
        val p = LatLon(lat, lon)
        val (_, pos) = cheap.project(p, 0)
        val on = cheap.pointAt(pos)
        val off = distanceKm(p, on)
        if (off > reach) return null
        return Town(name, kind, p, pos * ratio * scale, off)
    }

    /** One town per place: the bigger kind, then the nearer to the road, wins. */
    private fun dedupe(towns: List<Town>): List<Town> {
        val kept = ArrayList<Town>()
        for (t in towns.sortedWith(compareBy<Town>({ weight(it.kind) }, { it.offKm }))) {
            if (kept.none { k -> distanceKm(k.point, t.point) < SAME_TOWN_KM && (k.name == t.name || abs(k.km - t.km) < SAME_TOWN_KM) }) kept += t
        }
        return kept
    }

    private fun weight(kind: PlaceKind) = when (kind) {
        PlaceKind.CITY -> 0
        PlaceKind.TOWN -> 1
        else -> 2
    }

    /** The town a point [km] along the road belongs to: the nearest within [reachKm] of road, null when none. */
    fun at(towns: List<Town>, km: Double, reachKm: Double): String? =
        towns.filter { abs(it.km - km) <= reachKm }.minByOrNull { abs(it.km - km) + it.offKm }?.name

    /** Cost of ending at [town] when the ideal end is [km]: distance, with a small penalty for a village and the walk off the road. */
    internal fun cost(town: Town, km: Double, capKm: Double): Double =
        abs(town.km - km) + town.offKm + (if (town.kind == PlaceKind.VILLAGE) 0.05 * capKm else 0.0)
}
