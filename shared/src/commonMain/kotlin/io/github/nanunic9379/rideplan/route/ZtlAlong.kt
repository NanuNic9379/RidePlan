package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm

/**
 * A ZTL the ride goes through (#287), from km [fromKm] to km [toKm]. [entry]: where the ride
 * enters it. [stretch]: points of the ride inside it, to draw it. [avoidable]: false when the ride
 * starts or ends inside, where no other route can avoid it.
 */
data class ZtlOnRide(
    val zone: Ztl,
    val fromKm: Double,
    val toKm: Double,
    val entry: LatLon,
    val stretch: List<LatLon>,
    val middle: LatLon = entry,
    val avoidable: Boolean = true,
) {
    /** The verdict for [vehicle] at [at]: what the mapped tags say, never a guarantee. */
    fun check(vehicle: ZtlVehicle, at: ZtlTime): ZtlVerdict = zone.check(vehicle, at)

    /**
     * A road to keep the alternative route away from: the zone itself when it is small enough for
     * the engine's limit, otherwise a small square where the ride enters (or around the middle
     * of a restricted road).
     */
    fun avoided(language: String?): AvoidedRoad {
        val ring = zone.ring
        val area = if (zone.isArea && perimeterKm(ring) <= MAX_AVOID_PERIMETER_KM) ring
        else RoadNotesAlong.square(if (zone.isArea) entry else middle, RoadNotesAlong.AVOID_HALF_M)
        return AvoidedRoad(zone.id, zone.name(language), area)
    }

    companion object {
        /** Valhalla refuses exclude polygons with a perimeter above 10 km by default. */
        const val MAX_AVOID_PERIMETER_KM = 8.0

        private fun perimeterKm(ring: List<LatLon>) = ring.zipWithNext { a, b -> distanceKm(a, b) }.sum()
    }
}

object ZtlAlong {
    /** Spacing of the ride points tested against a zone boundary. */
    const val STEP_M = 20.0

    /** Inside a zone for less than this the ride only brushes its boundary. */
    const val MIN_INSIDE_M = 30.0

    /** Within this of the start or end of the ride a zone cannot be avoided. */
    const val END_KM = 0.1

    /** The ZTL roads and zones the [line] goes through, in order along the ride. [totalKm]: as in [FuelAlong.report]. */
    fun onRide(route: RouteIndex, zones: List<Ztl>): List<ZtlOnRide> = onRide(route.line, zones, route.scaledToKm)

    /** [startKm]: a zone entered within this of the start cannot be avoided; 0 when the start is the moving bike. */
    fun onRide(line: List<LatLon>, zones: List<Ztl>, totalKm: Double? = null, startKm: Double = END_KM): List<ZtlOnRide> {
        if (line.size < 2 || zones.isEmpty()) return emptyList()
        val dense = RoadNotesAlong.densify(line, STEP_M)
        val lengthM = dense.last().second
        val scale = if (totalKm != null && totalKm > 0 && lengthM > 0) totalKm * 1000 / lengthM else 1.0
        val total = lengthM * scale / 1000
        val areas = areas(dense, zones.filter { it.isArea }, scale)
        val roads = roads(line, zones.filter { !it.isArea }, totalKm).filter { r ->
            // A restricted road inside a mapped zone is part of that zone's warning.
            areas.none { a -> r.fromKm >= a.fromKm - 0.05 && r.toKm <= a.toKm + 0.05 }
        }
        return (areas + roads).map {
            it.copy(avoidable = it.fromKm > startKm && it.toKm < total - END_KM)
        }.sortedBy { it.fromKm }
    }

    private fun roads(line: List<LatLon>, zones: List<Ztl>, totalKm: Double?): List<ZtlOnRide> {
        if (zones.isEmpty()) return emptyList()
        val byId = zones.associateBy { it.id }
        val closures = zones.map { Closure(it.id, it.highway, it.line, it.tags, it.names) }
        return RoadNotesAlong.closures(line, closures, totalKm, skipNever = false).mapNotNull { c ->
            val zone = byId[c.closure.id] ?: return@mapNotNull null
            ZtlOnRide(zone, c.fromKm, c.toKm, c.stretch.firstOrNull() ?: c.middle, c.stretch, c.middle)
        }
    }

    private fun areas(dense: List<Pair<LatLon, Double>>, zones: List<Ztl>, scale: Double): List<ZtlOnRide> {
        val out = ArrayList<ZtlOnRide>()
        for (z in zones) {
            val minLat = z.ring.minOf { it.lat }
            val maxLat = z.ring.maxOf { it.lat }
            val minLon = z.ring.minOf { it.lon }
            val maxLon = z.ring.maxOf { it.lon }
            var run = ArrayList<Pair<LatLon, Double>>()
            fun close() {
                if (run.isEmpty()) return
                val from = run.first().second
                val to = run.last().second
                // A ride that starts or ends inside has a run cut by the end of the line: keep it.
                val cut = run.first() === dense.first() || run.last() === dense.last()
                if (to - from >= MIN_INSIDE_M || cut) {
                    out += ZtlOnRide(z, from * scale / 1000, to * scale / 1000, run.first().first, run.map { it.first }, run[run.size / 2].first)
                }
                run = ArrayList()
            }
            for (p in dense) {
                val pt = p.first
                val inside = pt.lat in minLat..maxLat && pt.lon in minLon..maxLon && contains(z.ring, pt)
                if (inside) run += p else close()
            }
            close()
        }
        return out
    }

    /** Even-odd rule on a closed ring (lat/lon as a flat plane: plenty accurate for a town). */
    internal fun contains(ring: List<LatLon>, p: LatLon): Boolean {
        var inside = false
        var j = ring.lastIndex
        for (i in ring.indices) {
            val a = ring[i]
            val b = ring[j]
            if ((a.lat > p.lat) != (b.lat > p.lat) && p.lon < (b.lon - a.lon) * (p.lat - a.lat) / (b.lat - a.lat) + a.lon) inside = !inside
            j = i
        }
        return inside
    }
}

/**
 * ZTL warnings while navigating (#287): the next zone within [warnM] ahead whose mapped rules are
 * active or unknown at the moment, and which ones were already announced, so the voice says each
 * one once. Positions in metres along the navigated line ([ZtlOnRide.fromKm] computed without
 * scaling, like [CameraWatch]). Zones that the mapped schedule says are open now, or outside their
 * hours, are not announced: a missing schedule could hide a real restriction, so the sheet before
 * the ride says it, the banner only interrupts for the likely cases.
 */
class ZtlWatch(zones: List<ZtlOnRide>, private val vehicle: ZtlVehicle = ZtlVehicle.MOTORCYCLE, private val warnM: Double = WARN_M) {
    private val ahead = zones.sortedBy { it.fromKm }
    private val announced = HashSet<Int>()
    private var lastAnnouncedKm = -SAME_KM

    /** The zone ahead, [distanceM] to its entry (0 when inside), and its [verdict] now. */
    data class Ahead(val zone: ZtlOnRide, val distanceM: Double, val inside: Boolean, val verdict: ZtlVerdict, val announce: Boolean)

    fun update(alongM: Double, now: ZtlTime): Ahead? {
        for ((i, z) in ahead.withIndex()) {
            val d = z.fromKm * 1000 - alongM
            if (alongM > z.toKm * 1000 + PASSED_M) continue
            if (d > warnM) return null
            val verdict = z.check(vehicle, now)
            if (verdict == ZtlVerdict.ALLOWED || verdict == ZtlVerdict.OUTSIDE_HOURS) continue
            val inside = d <= 0
            // Pieces of one zone close together (a road split in many ways) are announced once.
            val first = i !in announced && z.fromKm - lastAnnouncedKm > SAME_KM
            if (first) lastAnnouncedKm = z.fromKm
            announced += i
            return Ahead(z, d.coerceAtLeast(0.0), inside, verdict, announce = first && !inside)
        }
        return null
    }

    companion object {
        const val WARN_M = 500.0
        const val PASSED_M = 15.0

        /** A zone this close after one already announced is the same one for the voice. */
        const val SAME_KM = 0.5
    }
}
