package io.github.nanunic9379.rideplan.social

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.route.Curves
import io.github.nanunic9379.rideplan.route.RidingMode
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.Unpaved
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Explore rides (#98): rides that other riders published on Nostr, found by the area of the map.
 * Everything here is pure (no network, no screen) so the search and the filters can be tested.
 */

/** A box on the map; [west] > [east] means it crosses the antimeridian. */
data class GeoBounds(val south: Double, val west: Double, val north: Double, val east: Double) {
    init {
        require(south <= north && south >= -90.0 && north <= 90.0) { "Bad latitudes" }
    }

    /** The longitude ranges of this box with no wrap: one, or two when it crosses the antimeridian. */
    internal fun lonRanges(): List<ClosedFloatingPointRange<Double>> {
        if (east - west >= 360.0) return listOf(-180.0..180.0)
        val w = wrap(west)
        val e = wrap(east)
        return if (w <= e) listOf(w..e) else listOf(w..180.0, -180.0..e)
    }

    fun contains(p: LatLon): Boolean = p.lat in south..north && lonRanges().any { p.lon in it }

    fun intersects(other: GeoBounds): Boolean {
        if (other.south > north || other.north < south) return false
        return lonRanges().any { a -> other.lonRanges().any { b -> a.start <= b.endInclusive && b.start <= a.endInclusive } }
    }

    companion object {
        /** The box around [points] (never crosses the antimeridian); null for an empty list. */
        fun around(points: List<LatLon>): GeoBounds? {
            if (points.isEmpty()) return null
            return GeoBounds(points.minOf { it.lat }, points.minOf { it.lon }, points.maxOf { it.lat }, points.maxOf { it.lon })
        }

        internal fun wrap(lon: Double): Double {
            var l = lon
            while (l >= 180.0) l -= 360.0
            while (l < -180.0) l += 360.0
            return l
        }
    }
}

/** Which geohash cells to ask relays for to cover the visible map (rides carry cells of precision 3 and 4). */
object ExploreArea {
    /** More cells than this in one request is too much for a relay filter: the rider is asked to zoom in. */
    const val MAX_CELLS = 12

    sealed interface Query {
        /**
         * Ask for [cells], all of length [precision]. With precision 4, [parents] are their distinct
         * precision-3 cells: a ride with too many fine cells carries only coarse ones (see RideEvent).
         */
        data class Cells(val precision: Int, val cells: List<String>, val parents: List<String> = emptyList()) : Query {
            /** What goes in the relay filter's `#g` tag: the cells and their parents. */
            val filterCells: List<String> get() = (cells + parents).distinct()
        }

        /** The map shows too much for one search. */
        data object TooWide : Query
    }

    /** Fine cells (4) when they fit, else coarse ones (3), else too wide. */
    fun query(bounds: GeoBounds): Query {
        for (precision in intArrayOf(4, 3)) {
            val cells = cover(bounds, precision, MAX_CELLS)
            if (cells != null) {
                val parents = if (precision == 4) cells.map { it.take(3) }.distinct() else emptyList()
                return Query.Cells(precision, cells, parents)
            }
        }
        return Query.TooWide
    }

    /** Cell size in degrees (longitude, latitude) at [precision]. */
    internal fun cellSize(precision: Int): Pair<Double, Double> {
        val bits = precision * 5
        val lonBits = (bits + 1) / 2
        val latBits = bits / 2
        return 360.0 / (1L shl lonBits).toDouble() to 180.0 / (1L shl latBits).toDouble()
    }

    /** The cells of [precision] that touch [bounds], or null when there are more than [limit]. */
    fun cover(bounds: GeoBounds, precision: Int, limit: Int): List<String>? {
        val (w, h) = cellSize(precision)
        val rowFrom = floor((bounds.south + 90.0) / h).toLong()
        val rowTo = floor((min(bounds.north, 89.9999999) + 90.0) / h).toLong()
        val rows = rowTo - rowFrom + 1
        val ranges = bounds.lonRanges()
        var cols = 0L
        for (r in ranges) cols += floor(min(r.endInclusive, 179.9999999).plus(180.0) / w).toLong() - floor((r.start + 180.0) / w).toLong() + 1
        if (rows * cols > limit) return null
        val out = LinkedHashSet<String>()
        for (row in rowFrom..rowTo) {
            val lat = (row + 0.5) * h - 90.0
            for (r in ranges) {
                val colFrom = floor((r.start + 180.0) / w).toLong()
                val colTo = floor((min(r.endInclusive, 179.9999999) + 180.0) / w).toLong()
                for (col in colFrom..colTo) {
                    out += Geohash.encode(LatLon(lat.coerceIn(-90.0, 90.0), ((col + 0.5) * w - 180.0).coerceIn(-180.0, 180.0)), precision)
                }
            }
        }
        return out.toList()
    }
}

/** How a published ride rides, as far as its own route switches say. */
enum class RideStyle { CURVES, QUIET, FAST, DIRT }

/** How long a ride takes (an estimate from its length). */
enum class RideDuration { COUPLE_OF_HOURS, HALF_DAY, FULL_DAY, SEVERAL_DAYS }

/** Length bands of the filters. */
enum class LengthBand(val fromKm: Double, val toKm: Double) {
    UP_TO_80(0.0, 80.0),
    FROM_80_TO_150(80.0, 150.0),
    FROM_150_TO_300(150.0, 300.0),
    OVER_300(300.0, Double.POSITIVE_INFINITY),
    ;

    fun contains(km: Double) = km >= fromKm && km < toKm
}

/** A published ride found on relays: the event read once, with what the list and the filters need. */
data class ExploreRide(
    val address: NostrAddress,
    val eventId: String,
    /** Publishing time, seconds. */
    val createdAt: Long,
    /** May be empty: the screen then shows its own placeholder. */
    val title: String,
    val summary: String,
    val km: Double,
    val ride: Ride,
    val options: RouteOptions?,
    /** Where the ride starts, for its pin. */
    val start: LatLon,
    val box: GeoBounds,
    /** Version number of the ride (#11); 0 when the event carries none. */
    val version: Int,
) {
    val coordinate: String get() = address.coordinate
    val pubkey: String get() = address.pubkey
    val style: RideStyle? get() = ExploreRides.styleOf(options)
    val duration: RideDuration get() = ExploreRides.durationOf(km, options)
}

/** What the rider chose in the filter sheet. Nothing chosen = no filtering. */
data class ExploreFilter(
    val length: LengthBand? = null,
    val duration: RideDuration? = null,
    val style: RideStyle? = null,
    val onlyPhotos: Boolean = false,
    val suitsMyBike: Boolean = false,
) {
    val active: Boolean get() = this != ExploreFilter()
}

/** What the filters need to know about the rider and the area. */
data class ExploreContext(
    /** Range of the rider's default bike on a full tank, km; null when not known. */
    val bikeRangeKm: Double? = null,
    /** Geohash cells (precision 5) of the photo spots seen in the area. */
    val photoCells: Set<String> = emptySet(),
)

object ExploreRides {
    /** Precision of the cells photo spots carry (see [PhotoSpotEvent]). */
    const val PHOTO_PRECISION = 5

    /** Most rides kept from one search. */
    const val MAX_RIDES = 100

    /** Average speeds (km/h, stops included) of the duration estimate: bendy roads are slower. */
    private const val SPEED_CURVY = 40.0
    private const val SPEED_NORMAL = 50.0

    /** The ride in a kind [RideEvent.KIND] event, or null when it is not a valid one. The signature is not checked here. */
    fun fromEvent(event: NostrEvent): ExploreRide? {
        if (event.kind != RideEvent.KIND) return null
        val d = event.tag("d")?.takeIf { it.isNotBlank() && it.length <= 64 } ?: return null
        val shared = runCatching { RideEvent.parse(event.toJson()) }.getOrNull() ?: return null
        val ride = shared.ride
        val points = ride.line + ride.stops.map { it.point }
        val box = GeoBounds.around(points) ?: return null
        val start = ride.stops.firstOrNull()?.point ?: ride.line.firstOrNull() ?: return null
        val km = event.tag("distance")?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 } ?: ride.lengthKm
        return ExploreRide(
            address = NostrAddress(RideEvent.KIND, event.pubkey, d),
            eventId = event.id,
            createdAt = event.createdAt,
            title = (event.tag("title") ?: ride.name).orEmpty().trim().take(RideEvent.MAX_TITLE),
            summary = event.tag("summary").orEmpty().trim().take(RideEvent.MAX_SUMMARY),
            km = km,
            ride = ride,
            options = shared.options ?: ride.sharedOptions,
            start = start,
            box = box,
            version = ride.version?.number ?: 0,
        )
    }

    /**
     * One entry per ride: the same address from several relays (or an older version of it) counts
     * once, the highest version winning, then the newest event. Newest first, at most [MAX_RIDES].
     */
    fun dedupe(rides: List<ExploreRide>): List<ExploreRide> =
        rides.groupBy { it.coordinate }
            .values
            .map { group -> group.maxWith(compareBy<ExploreRide>({ it.version }, { it.createdAt })) }
            .sortedWith(compareByDescending<ExploreRide> { it.createdAt }.thenBy { it.coordinate })
            .take(MAX_RIDES)

    /** Rides whose box touches the visible [bounds]: relays match whole cells, which are larger than the map. */
    fun inArea(rides: List<ExploreRide>, bounds: GeoBounds): List<ExploreRide> = rides.filter { it.box.intersects(bounds) }

    fun styleOf(options: RouteOptions?): RideStyle? = when {
        options == null -> null
        options.unpaved == Unpaved.PREFER -> RideStyle.DIRT
        options.curves == Curves.MAX || options.mode == RidingMode.CURVY -> RideStyle.CURVES
        options.mode == RidingMode.TOURING || options.avoidTowns -> RideStyle.QUIET
        options.mode == RidingMode.FAST -> RideStyle.FAST
        else -> null
    }

    /** Hours on the road (an estimate, stops included). */
    fun hoursOf(km: Double, options: RouteOptions?): Double {
        val speed = if (options?.curves == Curves.MAX || options?.mode == RidingMode.CURVY) SPEED_CURVY else SPEED_NORMAL
        return km / speed
    }

    fun durationOf(km: Double, options: RouteOptions?): RideDuration {
        val h = hoursOf(km, options)
        return when {
            h < 3.0 -> RideDuration.COUPLE_OF_HOURS
            h < 5.0 -> RideDuration.HALF_DAY
            h < 9.0 -> RideDuration.FULL_DAY
            else -> RideDuration.SEVERAL_DAYS
        }
    }

    /** The precision-5 cells of the places [ride] passes through: where a photo spot counts as "on the ride". */
    fun photoCellsOf(ride: ExploreRide): Set<String> =
        (ride.ride.stops.map { it.point } + ride.ride.line.take(1)).mapTo(mutableSetOf()) { Geohash.encode(it, PHOTO_PRECISION) }

    /** The cells to ask relays for photo spots about: those of every ride. */
    fun photoCellsFor(rides: List<ExploreRide>): List<String> =
        rides.flatMapTo(LinkedHashSet()) { photoCellsOf(it) }.take(MAX_PHOTO_CELLS)

    const val MAX_PHOTO_CELLS = 60

    fun matches(ride: ExploreRide, filter: ExploreFilter, context: ExploreContext): Boolean {
        if (filter.length?.contains(ride.km) == false) return false
        if (filter.duration != null && ride.duration != filter.duration) return false
        if (filter.style != null && ride.style != filter.style) return false
        if (filter.onlyPhotos && photoCellsOf(ride).none { it in context.photoCells }) return false
        // Unknown range: nothing can be said, so nothing is hidden.
        if (filter.suitsMyBike && context.bikeRangeKm != null && ride.km > context.bikeRangeKm) return false
        return true
    }

    fun filter(rides: List<ExploreRide>, filter: ExploreFilter, context: ExploreContext): List<ExploreRide> =
        if (!filter.active) rides else rides.filter { matches(it, filter, context) }

    /** "Last N days" style age, in whole days, from the publishing time. */
    fun ageDays(createdAt: Long, nowSeconds: Long): Long = max(0L, (nowSeconds - createdAt) / 86_400L)
}
