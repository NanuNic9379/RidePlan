package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * ZTL warnings off the planned route (#287): after a wrong turn, a detour or while the route is
 * computed again, the zones of the whole road-notes file are checked around the rider instead of
 * along the line. A zone counts when the rider is inside it, or when it lies straight ahead along
 * [bearing][update] within [warnM]. Like [ZtlWatch], only zones whose mapped rules are active or
 * unreadable now interrupt; each zone is announced once, and [announced] can be shared with the
 * on-route watch so the voice does not repeat a zone it already named.
 *
 * Everything runs on the phone with the file already downloaded: the position goes nowhere.
 */
class ZtlNearbyWatch(
    zones: List<Ztl>,
    private val vehicle: ZtlVehicle = ZtlVehicle.MOTORCYCLE,
    private val warnM: Double = ZtlWatch.WARN_M,
    private val announced: MutableSet<String> = HashSet(),
) {
    private class Indexed(val zone: Ztl, val minLat: Double, val maxLat: Double, val minLon: Double, val maxLon: Double)

    private val indexed = zones.mapNotNull { z ->
        val pts = if (z.isArea) z.ring else z.line
        if (pts.size < 2) null else Indexed(z, pts.minOf { it.lat }, pts.maxOf { it.lat }, pts.minOf { it.lon }, pts.maxOf { it.lon })
    }

    /** The zone around or ahead of the rider, [distanceM] to it (0 when inside). */
    data class Near(
        val zone: Ztl,
        val distanceM: Double,
        val inside: Boolean,
        val verdict: ZtlVerdict,
        val announce: Boolean,
        /** Where the rider would enter the zone (the rider's own position when inside). */
        val entry: LatLon? = null,
    )

    /**
     * [position]: the GPS position; [bearing]: the course in degrees (0 = north), null when
     * unknown (standing still): then only "inside" is reported.
     */
    fun update(position: LatLon, bearing: Double?, now: ZtlTime): Near? {
        if (warnM <= 0.0) return null
        val reach = if (bearing == null) 0.0 else warnM
        val near = indexed.filter { near(it, position, reach + ON_ROAD_M) }
            .map { it.zone }
            .filter { it.check(vehicle, now).let { v -> v == ZtlVerdict.ACTIVE || v == ZtlVerdict.UNKNOWN } }
        if (near.isEmpty()) return null
        inside(near, position)?.let { z -> return Near(z, 0.0, true, z.check(vehicle, now), announce = false, entry = position) }
        if (bearing == null) return null
        var d = STEP_M
        while (d <= warnM + 0.1) {
            val p = destination(position, bearing, d)
            inside(near, p)?.let { z ->
                val first = announced.add(z.id)
                return Near(z, d, false, z.check(vehicle, now), announce = first, entry = p)
            }
            d += STEP_M
        }
        return null
    }

    /** The smallest zone area containing [p], otherwise a restricted road within [ON_ROAD_M]. */
    private fun inside(zones: List<Ztl>, p: LatLon): Ztl? =
        zones.filter { it.isArea && ZtlAlong.contains(it.ring, p) }
            .minByOrNull { (it.ring.maxOf { q -> q.lat } - it.ring.minOf { q -> q.lat }) * (it.ring.maxOf { q -> q.lon } - it.ring.minOf { q -> q.lon }) }
            ?: zones.firstOrNull { !it.isArea && ZtlMap.distanceToLineM(it.line, p) <= ON_ROAD_M }

    private fun near(z: Indexed, p: LatLon, marginM: Double): Boolean {
        val dLat = marginM / M_PER_DEG
        val dLon = marginM / (M_PER_DEG * cos(p.lat * PI / 180).coerceAtLeast(0.01))
        return p.lat >= z.minLat - dLat && p.lat <= z.maxLat + dLat && p.lon >= z.minLon - dLon && p.lon <= z.maxLon + dLon
    }

    companion object {
        /** Spacing of the points tested ahead of the rider. */
        const val STEP_M = 20.0

        /** On a restricted road (not an area) within this distance of its line. */
        const val ON_ROAD_M = 15.0

        private const val M_PER_DEG = 111_320.0

        /** The point [distanceM] from [from] towards [bearing] degrees (flat plane: fine within a km). */
        internal fun destination(from: LatLon, bearing: Double, distanceM: Double): LatLon {
            val b = bearing * PI / 180
            val lat = from.lat + distanceM * cos(b) / M_PER_DEG
            val lon = from.lon + distanceM * sin(b) / (M_PER_DEG * cos(from.lat * PI / 180).coerceAtLeast(0.01))
            return LatLon(lat, lon)
        }
    }
}
