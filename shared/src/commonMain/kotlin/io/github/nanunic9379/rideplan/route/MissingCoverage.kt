package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.ceil
import kotlin.math.max

/**
 * The countries a ride needs that no area of road data holds (#270), so the rider reads
 * "Turkey is not covered yet" instead of a generic "no data for this area".
 * [countries]: ISO codes (see [Countries.named]) in the order the ride meets them.
 * [between]: every stop has road data, but no area joins them and the way from one to the next
 * crosses [countries] (origin and destination covered, the land in between not). With no country
 * then, no data is missing: no road or ferry joins the stops, as across an ocean (#1048).
 */
data class MissingCoverage(val countries: List<String>, val between: Boolean) {
    enum class Kind { ONE_COUNTRY, COUNTRIES, BETWEEN, NO_WAY }

    /** Which sentence tells it: one country, several, the land between covered stops, or no way between them. */
    val kind: Kind
        get() = when {
            between && countries.isEmpty() -> Kind.NO_WAY
            between -> Kind.BETWEEN
            countries.size == 1 -> Kind.ONE_COUNTRY
            else -> Kind.COUNTRIES
        }

    companion object {
        /** Spacing of the places checked on the straight line between two stops. */
        const val STEP_KM = 5.0

        /**
         * What is missing for [points] given every published area [areas] (the index, not only the
         * areas near the ride: a ride in Turkey has none near it). Null when nothing can be named:
         * areas that join, a stop at sea or land in between in a country with no
         * outline (then the stops themselves are named), or no area known at all.
         */
        fun of(areas: List<RoutingArea>, points: List<LatLon>): MissingCoverage? {
            if (areas.isEmpty() || points.isEmpty()) return null
            fun covered(p: LatLon) = areas.any { it.covers(p) }

            val outside = points.filterNot(::covered)
            if (outside.isNotEmpty()) {
                val codes = outside.map(Countries::named)
                if (codes.any { it == null }) return null
                return MissingCoverage(codes.filterNotNull().distinct(), between = false)
            }
            // The areas join (Italy and the Alps overlap): nothing is missing.
            if (points.size < 2 || CrossArea.split(areas, points) != null) return null
            val codes = LinkedHashSet<String>()
            for ((a, b) in points.zipWithNext()) {
                val parts = max(1, ceil(distanceKm(a, b) / STEP_KM).toInt())
                for (k in 1 until parts) {
                    val t = k.toDouble() / parts
                    val p = LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
                    if (covered(p)) continue
                    // Land with no data and no name to give: not "there is no way".
                    codes += Countries.named(p) ?: if (Countries.onLand(p)) return null else continue
                }
            }
            return MissingCoverage(codes.toList(), between = true)
        }
    }
}
