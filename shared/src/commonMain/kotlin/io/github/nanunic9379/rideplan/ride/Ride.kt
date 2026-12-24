package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.Maneuver
import io.github.nanunic9379.rideplan.route.RouteInfo
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.RoadSurfaces
import io.github.nanunic9379.rideplan.route.RoadTolls
import io.github.nanunic9379.rideplan.route.SpeedLimits
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLon(val lat: Double, val lon: Double) {
    init {
        require(lat in -90.0..90.0 && lon in -180.0..180.0) { "Coordinates out of range: $lat, $lon" }
    }
}

/**
 * A place found by name: in the offline index of the road data (#90, with [kind] and, for peaks
 * and passes, [ele] in metres) or by the platform geocoder (both null).
 */
data class PlaceResult(
    val name: String,
    val point: LatLon,
    val kind: io.github.nanunic9379.rideplan.route.PlaceKind? = null,
    val ele: Int? = null,
)

/**
 * A stop with its name, if the source provides one.
 * [kind]: how much the exact point matters (#29).
 * [overnight]: the rider sleeps here: a day of a multi-day trip ends at this stop (#12).
 * [plan]: what the group does there and when (#10); null for a plain stop.
 */
data class Stop(
    val name: String?,
    val point: LatLon,
    val kind: Kind = Kind.STOP,
    val overnight: Boolean = false,
    val plan: StopPlan? = null,
) {
    enum class Kind {
        /** I really go there (bar, fuel, farm restaurant): the route gets there and stops. */
        STOP,

        /** Point dragged on the map: the route passes exactly through it, without stopping. */
        VIA,

        /** "Pass around there": a town. A nearby road is enough, without entering the center. */
        PASS,
    }

    companion object {
        private val street = Regex(
            """(?i)(^|[\s,])(via|viale|piazza|piazzale|corso|largo|vicolo|strada|contrada|c\.da|località|loc\.|ss|sp|sr|str\.|rue|avenue|street|road|calle|avenida|straße|strasse|platz|weg)\b""",
        )
        private val business = Regex(
            """(?i)\b(bar|caff[eè]|cafe|ristorante|restaurant|trattoria|osteria|pizzeria|agriturismo|masseria|hotel|albergo|b&b|rifugio|camping|distributore|benzina|eni|q8|esso|tamoil|ip|museo|castello|santuario|chiesa|belvedere|lago|passo|parcheggio)\b""",
        )
        private val houseNumber = Regex("""^\d+[a-zA-Z/]*$""")
        private val postCode = Regex("""^\d{4,5}\s+""")

        /** The name looks like a town ("Matera", "75100 Matera MT", "Stigliano, Provincia di Matera"). */
        fun looksLikeTown(name: String): Boolean {
            val parts = name.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            return parts.isNotEmpty() && parts.size <= 3 &&
                !parts.first().replace(postCode, "").any(Char::isDigit) && parts.none(houseNumber::matches) &&
                !street.containsMatchIn(name) && !business.containsMatchIn(name)
        }

        /**
         * Kind of freshly imported stops: start and finish are stops, unnamed points are
         * exact pass-throughs; with [towns] the towns become wide pass-throughs (Google link, #29).
         */
        fun guessKinds(stops: List<Stop>, towns: Boolean): List<Stop> = stops.mapIndexed { i, s ->
            val kind = when {
                i == 0 || i == stops.lastIndex -> Kind.STOP
                s.name == null -> Kind.VIA
                towns && looksLikeTown(s.name) -> Kind.PASS
                else -> Kind.STOP
            }
            s.copy(kind = kind)
        }
    }
}

/**
 * An imported ride (#27, #5).
 * [track]: the actual road (from GPX or KML, or calculated on the phone, #3). If it is empty,
 * the stops are joined by straight lines on the map.
 * [route]: present when RidePlan calculated the road.
 */
data class Ride(
    val name: String?,
    val track: List<LatLon>,
    val stops: List<Stop>,
    val source: Source,
    val route: RouteInfo? = null,
    /**
     * Route options of this ride: those of whoever shared it by link (#50), or those it was routed
     * and saved with (#64). The route is rebuilt with these; null = the rider's global preferences.
     */
    val sharedOptions: RouteOptions? = null,
    /**
     * Turn instructions of a road computed on the phone (#5). Not saved: like the track they
     * come back when the ride is routed again, in the language of the moment.
     */
    val maneuvers: List<Maneuver> = emptyList(),
    /** Speed limits along the computed road (#31). Not saved, like [maneuvers]. */
    val speedLimits: SpeedLimits = SpeedLimits.NONE,
    /** Daily cap of a multi-day trip (#12); null = no automatic split into days. */
    val dayCap: DayCap? = null,
    /** Unpaved stretches along the computed road (#9). Not saved, like [maneuvers]. */
    val surfaces: RoadSurfaces = RoadSurfaces.NONE,
    /** Toll stretches along the computed road (#404). Not saved, like [maneuvers]. */
    val tolls: RoadTolls = RoadTolls.NONE,
    /** Version of the ride (#11); null until it is saved for the first time. */
    val version: RideVersion? = null,
    /**
     * Roads the route must keep away from (#13), e.g. a pass closed in winter. Saved with the ride
     * and carried by links, QR and GPX files (#79): the avoided pass stays avoided.
     */
    val avoid: List<io.github.nanunic9379.rideplan.route.AvoidedRoad> = emptyList(),
    /** Alternative locally computed routes; transient and omitted from ride exports. */
    val routeAlternatives: List<Ride> = emptyList(),
    /** The selected route's position in the original alternatives row; transient UI state. */
    val routeChoiceIndex: Int = 0,
    /**
     * The ride group a link invites to (#197). Transient: never saved with the ride, never
     * exported or published; the app asks whether to join and then drops it.
     */
    val invite: RideGroupKey? = null,
    /**
     * The garage bike this ride is for (#102), by [io.github.nanunic9379.rideplan.profile.Bike.id];
     * null = the default bike. Its rules (under 150 cc, #8) and range route the ride. Kept with the
     * saved ride on the phone and in the backup, never in a link, QR or GPX file.
     */
    val bikeId: String? = null,
    /**
     * Stretches of the computed road closed to bikes under 150 cc although the engine may use them:
     * `motorroad=yes` roads (#77, Italian *strade extraurbane principali*). Found only when the
     * ride's bike is under 150 cc. Not saved, like [surfaces].
     */
    val motorroads: List<io.github.nanunic9379.rideplan.route.BanStretch> = emptyList(),
    /**
     * The day the group rides it (#79), as days since 1970-01-01 on the phone's calendar; null =
     * not chosen. Only the day, never a time: saved, and carried by links, QR and GPX files.
     */
    val date: Int? = null,
    /**
     * What the sender of a link computed (#105), to warn when this phone builds a different road.
     * Transient: never saved, exported or shared again.
     */
    val sent: Sent? = null,
    /**
     * Short or long options of a stretch of the ride (#88), at most [Variant.MAX]. Saved, and
     * carried by links, QR and GPX files; their road is computed like the main one, never saved.
     */
    val variants: List<Variant> = emptyList(),
    /**
     * Who made the ride (#847); kept for ever, through edits, shares and duplicates. Null = not
     * known (a GPX file, an older app) or, on a ride planned here, this rider: see [isOwn].
     */
    val creator: RiderRef? = null,
    /** Who sent the ride last, by link or QR (#847); replaced at every new import. Null = not known. */
    val receivedFrom: RiderRef? = null,
    /** Made on this phone even though it was edited elsewhere and came back (#847); kept with the saved ride, never sent. */
    val madeHere: Boolean = false,
) {
    /** Made on this phone: "Created by" is this rider. Planned here and never received, or marked [madeHere]. */
    val isOwn: Boolean get() = madeHere || (source == Source.PLANNED && creator == null && receivedFrom == null)

    /**
     * The sender's [route] with the [stops] (point and kind) and [options] the link came with:
     * once the rider changes the stops, there is nothing left to compare.
     */
    data class Sent(
        val route: RideLink.SenderRoute,
        val stops: List<Pair<LatLon, Stop.Kind>>,
        val options: RouteOptions?,
    )

    enum class Source {
        GPX, KML, GOOGLE_LINK, RIDEPLAN_LINK,

        /** Planned from scratch by tapping the map (#33). */
        PLANNED,
    }

    /** True when there is no real track, only the stops. */
    val straightLines: Boolean get() = track.size < 2

    /** The line to draw: the track, or the stops in a row. */
    val line: List<LatLon> get() = if (straightLines) stops.map { it.point } else track

    /** To be calculated: stops only, at least two. */
    val needsRoute: Boolean get() = straightLines && stops.size >= 2

    val lengthKm: Double get() = route?.km ?: line.zipWithNext { a, b -> distanceKm(a, b) }.sum()

    /** South-west and north-east of everything on the map. */
    fun bounds(): Pair<LatLon, LatLon> {
        val all = line + stops.map { it.point }
        return LatLon(all.minOf { it.lat }, all.minOf { it.lon }) to LatLon(all.maxOf { it.lat }, all.maxOf { it.lon })
    }
}

/** The ride day (#79) as text: "2026-11-30", the form links and GPX files carry. */
object RideDate {
    /** Days outside this range are nonsense (or tampering): no ride is planned that far. */
    private val YEARS = 2000..2999

    fun iso(day: Int): String = RideWeather.isoDate(day)

    /** The day of "2026-11-30"; null for anything else, including impossible dates. */
    fun parse(text: String): Int? {
        val m = Regex("""(\d{4})-(\d{2})-(\d{2})""").matchEntire(text.trim()) ?: return null
        val (y, mo, d) = m.destructured.toList().map(String::toInt)
        if (y !in YEARS || mo !in 1..12 || d !in 1..31) return null
        val day = io.github.nanunic9379.rideplan.profile.epochDay(y, mo, d).toInt()
        // 2026-02-31 would quietly become 3 March: refuse it.
        return day.takeIf { iso(it) == text.trim() }
    }

    /** ISO day of the week, 1 = Monday ... 7 = Sunday. */
    fun weekday(day: Int): Int = (day + 3).mod(7) + 1
}

/** Reconstruct the original order of route choices after a different one becomes selected. */
fun Ride.routeChoicesInStableOrder(): List<Ride> {
    val selected = routeChoiceIndex.coerceIn(0, routeAlternatives.size)
    val alternatives = routeAlternatives.iterator()
    return buildList(routeAlternatives.size + 1) {
        repeat(routeAlternatives.size + 1) { index ->
            add(if (index == selected) this@routeChoicesInStableOrder else alternatives.next())
        }
    }
}

/** Distance as the crow flies (haversine formula). */
fun distanceKm(a: LatLon, b: LatLon): Double {
    val r = 6371.0088
    val dLat = (b.lat - a.lat).toRadians()
    val dLon = (b.lon - a.lon).toRadians()
    val h = sin(dLat / 2).let { it * it } +
        cos(a.lat.toRadians()) * cos(b.lat.toRadians()) * sin(dLon / 2).let { it * it }
    return 2 * r * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

private fun Double.toRadians() = this * kotlin.math.PI / 180.0
