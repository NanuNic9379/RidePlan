package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.Timetable
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put

/** Valhalla tile data is compatible with the engine only within the same major/minor release. */
object ValhallaDataVersion {
    private val version = Regex("""^(\d+)\.(\d+)(?:\.\d+)?$""")

    fun compatible(data: String, engine: String): Boolean {
        val dataParts = version.matchEntire(data)?.groupValues ?: return false
        val engineParts = version.matchEntire(engine)?.groupValues ?: return false
        return dataParts[1] == engineParts[1] && dataParts[2] == engineParts[2]
    }
}

/**
 * A region of road data (Release "routing-data", #3).
 * [bbox]: lon min, lat min, lon max, lat max. [file]: Valhalla tar compressed with gzip.
 */
data class RoutingRegion(
    val id: String,
    val bbox: List<Double>,
    val file: String,
    val bytes: Long,
    /** Space used on the phone, uncompressed. */
    val tarBytes: Long,
    val sha256: String,
    val osmDate: String,
    val valhalla: String,
) {
    fun contains(p: LatLon): Boolean = p.lon >= bbox[0] && p.lat >= bbox[1] && p.lon <= bbox[2] && p.lat <= bbox[3]

    private val area: Double get() = (bbox[2] - bbox[0]) * (bbox[3] - bbox[1])

    companion object {
        /** The regions.json manifest published by routing-data.yml (before #45). */
        fun parseManifest(json: String): List<RoutingRegion> {
            val root = Json.parseToJsonElement(json).jsonObject
            require(root["format"]?.jsonPrimitive?.int == 1) { "Unsupported data format" }
            return root.getValue("regions").jsonArray.map { it.jsonObject.toRegion() }
        }

        /** The smallest region containing all points; null if none is enough. */
        fun bestFor(regions: List<RoutingRegion>, points: List<LatLon>): RoutingRegion? =
            regions.filter { r -> points.all(r::contains) }.minByOrNull { it.area }

        fun fromJson(json: String): RoutingRegion = Json.parseToJsonElement(json).jsonObject.toRegion()

        private fun JsonObject.toRegion() = RoutingRegion(
            id = str("id"),
            bbox = getValue("bbox").jsonArray.map { it.jsonPrimitive.double }.also { require(it.size == 4) },
            file = str("file"),
            bytes = getValue("bytes").jsonPrimitive.long,
            tarBytes = get("tarBytes")?.jsonPrimitive?.long ?: (getValue("bytes").jsonPrimitive.long * 3),
            sha256 = str("sha256"),
            osmDate = str("osmDate"),
            valhalla = str("valhalla"),
        )

        private fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.content
    }

    fun toJson(): String = buildJsonObject {
        put("id", id)
        put("bbox", buildJsonArray { bbox.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
        put("file", file)
        put("bytes", bytes)
        put("tarBytes", tarBytes)
        put("sha256", sha256)
        put("osmDate", osmDate)
        put("valhalla", valhalla)
    }.toString()
}

/**
 * The route character chosen by the rider (#4).
 * [unpaved]: avoid (default), allow or prefer unpaved roads (#9), see [Unpaved].
 * [mode]: the riding mode the switches come from (#30); null = none (preferences from before
 * #30 that match no mode, or plain defaults). See [custom].
 * New fields need a default: these options are saved on the phone and read back with
 * [RouteSettings.decode].
 */
@Serializable
data class RouteOptions(
    val curves: Curves = Curves.NORMAL,
    val avoidHighways: Boolean = false,
    val avoidTolls: Boolean = false,
    val avoidFerries: Boolean = false,
    /** Go around towns where possible (#30): best effort, see [ValhallaRoute.request]. */
    val avoidTowns: Boolean = false,
    val mode: RidingMode? = null,
    /**
     * Motorways are forbidden, not just avoided (#8): set by the bike (under 150 cc, see
     * `forBike`), never by a switch. The engine may not use a motorway even when it is the only
     * road; stops are never placed on one.
     */
    val noMotorways: Boolean = false,
    /** Unpaved roads (#9): avoided unless the rider allows or prefers them. */
    val unpaved: Unpaved = Unpaved.DEFAULT,
    /**
     * Under 150 cc, keep off `motorroad=yes` roads too (#77, Italian *strade extraurbane
     * principali*): the road is routed with Valhalla's moped profile, which cannot use them, and
     * checked afterwards ([ValhallaMotorroads]). Only has an effect with [noMotorways]. The price:
     * the moped profile has no curve preference. Switchable in the route settings.
     */
    val avoidMotorroads: Boolean = true,
    /**
     * Under 150 cc, ban motorways only where a crossed country forbids them for the bike (#148,
     * [CountryRules.forbidsSmallBike]). Off: always, whatever the country. Only has an effect
     * with a bike under 150 cc, see `forBike`. Switchable in the route settings.
     */
    val motorwaysByCountry: Boolean = true,
    /**
     * Route as on the ride's day (#150): when the ride has a saved date the engine gets a
     * departure time ([ValhallaRoute.DEPARTURE_TIME]) and honours timed restrictions and
     * conditional closures of that day. Off: the road is the same on every day.
     */
    val byRideDate: Boolean = true,
    /**
     * Keep the route out of the restricted zones (ZTL) that are active or unreadable at the
     * departure (#287). Off by default. Done by the app, not the engine, which does not enforce
     * ZTL hours: route, find the zones on it, route again with those areas excluded.
     */
    val avoidZtl: Boolean = false,
) {
    /** The road is routed with the moped profile (#77). */
    val motorScooter: Boolean get() = noMotorways && avoidMotorroads
}

/**
 * How much to seek curves: Valhalla's `use_curvature` (above 0.5 it prefers winding roads).
 * On the San Basilio → Padula test ride (#10): 0.75 makes it about 14% longer, 1 about 24%.
 * What it really does in the engine, and its limits, is in docs/ROUTING.md (#4).
 */
@Serializable
enum class Curves(val curvature: Double?) {
    NORMAL(null),
    SOME(0.6),
    MORE(0.75),
    MAX(1.0),
}

/** How the route was computed: needed to repeat the same computation (same data, same engine). */
data class RouteInfo(
    val km: Double,
    val seconds: Double,
    val regionId: String,
    val osmDate: String,
    val engine: String,
    val options: RouteOptions = RouteOptions(),
    /** The route without curve preference, to tell how much longer the ride gets. */
    val baseline: Baseline? = null,
    /**
     * The curves level the rider asked for, when the route was computed one level lower because
     * it went over unpaved road (#9, [CurvesFallback]); [options] then hold the level used.
     */
    val loweredFrom: Curves? = null,
    /** Each road-data area's OpenStreetMap extract date used for this route. */
    val osmDates: List<OsmAreaDate> = emptyList(),
    /**
     * Riding time from each stop to the next (#83), from the engine's own per-leg times: one per
     * pair of stops. Null when the engine's legs could not be matched to the stops.
     */
    val legSeconds: List<Double>? = null,
    /** Kilometres on toll roads (#85); null when the road was not walked edge by edge. */
    val tollKm: Double? = null,
    /** Unpaved kilometres (#85, the same stretches as #9); null when the road was not walked. */
    val unpavedKm: Double? = null,
) {
    data class Baseline(val km: Double, val seconds: Double)

    /** Extra distance due to curves, as a share (0.18 = +18%). Null if not comparable. */
    val extraShare: Double? get() = baseline?.takeIf { it.km > 0 }?.let { km / it.km - 1 }

    companion object {
        /** Above this threshold the warning stands out: the ride really changes. */
        const val LONG_DETOUR = 0.20
    }
}

data class OsmAreaDate(val area: String, val date: String)

/** Valhalla request and response, the same on every platform. */
object ValhallaRoute {
    /** How far from the town centre the road may pass. The engine must accept it (max_radius). */
    const val PASS_RADIUS_M = 2500

    /** Seconds added for entering a service road when towns are avoided (#30). */
    const val TOWN_SERVICE_PENALTY = 60

    /** Touring (#152): service roads (car parks, yards, narrow access lanes) cost 5 minutes to enter. */
    const val TOURING_SERVICE_PENALTY = 300

    /**
     * Seconds added for entering a road open only to reach a destination there (access =
     * destination / private / delivery, residents-only zones): the engine default is 600. The
     * route still ends on such a road when a stop is on it, but never crosses one to save time
     * or to find bends (#4).
     */
    const val DESTINATION_ONLY_PENALTY = 1800

    /**
     * Local departure time sent with the ride day (#150): the ride has only a day, so a morning
     * time is assumed, when timed zones and weekday closures are in force.
     */
    const val DEPARTURE_TIME = "09:00"

    /** Valhalla `date_time.value` of [day] (days since 1970-01-01): "2026-12-24T09:00". */
    fun dateTime(day: Int, minutesOn: Int = 0): String {
        val minutes = DEPARTURE_TIME.substringBefore(':').toInt() * 60 + DEPARTURE_TIME.substringAfter(':').toInt() + minutesOn
        val hour = minutes / 60
        return io.github.nanunic9379.rideplan.ride.RideDate.iso(day + hour / 24) + "T" + (hour % 24).toString().padStart(2, '0') + ":" + (minutes % 60).toString().padStart(2, '0')
    }

    /** `top_speed` of the moped profile (20 to 120, default 45): what a bike under 150 cc really does (#77). */
    const val MOPED_TOP_SPEED_KMH = 110

    /**
     * Motorcycle profile with default values: the closest to the ride drawn on Google.
     * Stops are "break"; dragged points and towns are "through", where no U-turn is made.
     * For a town any road within [PASS_RADIUS_M] is enough: so the route can go around it
     * instead of entering the centre (#29). Start and finish are always stops.
     *
     * [language]: Valhalla locale for the turn instructions (#5), see [language]; null = no
     * instructions (e.g. the comparison route without curves).
     * [startHeading]: direction of travel at the first stop, in degrees from north: when
     * re-routing on the move it keeps the engine from starting with a U-turn.
     */
    fun request(
        stops: List<Stop>,
        options: RouteOptions = RouteOptions(),
        language: String? = null,
        startHeading: Double? = null,
        /** Areas the route must not cross (#13): Valhalla `exclude_polygons`, closed rings. */
        avoid: List<List<LatLon>> = emptyList(),
        alternatives: Int = 0,
        /** Overrides the mode's `use_highways`, see [FastestRoute]. */
        highwayBias: Double? = null,
        /** The ride day (#150, [Ride.date]): with [RouteOptions.byRideDate] it becomes Valhalla `date_time`. */
        day: Int? = null,
        /** With [day]: minutes of riding before the first of [stops] ([StopLegs.minutesOn]). */
        minutesOn: Int = 0,
    ): String = buildJsonObject {
        put("locations", buildJsonArray {
            stops.forEachIndexed { i, stop ->
                add(buildJsonObject {
                    put("lat", stop.point.lat)
                    put("lon", stop.point.lon)
                    val kind = kindFor(stops, i)
                    put("type", if (kind == Stop.Kind.STOP) "break" else "through")
                    if (kind == Stop.Kind.PASS) put("radius", PASS_RADIUS_M)
                    // A bike banned from motorways must not be placed on one (#8): without this a
                    // stop next to a motorway could snap onto it.
                    if (options.noMotorways) put("search_filter", buildJsonObject { put("max_road_class", "trunk") })
                    if (i == 0 && startHeading != null) {
                        put("heading", ((startHeading % 360 + 360) % 360).toInt())
                        put("heading_tolerance", 60)
                    }
                })
            }
        })
        val costing = if (options.motorScooter) "motor_scooter" else "motorcycle"
        put("costing", costing)
        if (day != null && options.byRideDate) {
            // Depart at (type 1) that local time of the first stop: weekday-dependent restrictions apply.
            put("date_time", buildJsonObject {
                put("type", 1)
                put("value", dateTime(day, minutesOn))
            })
        }
        if (alternatives > 0 && stops.size == 2) put("alternates", alternatives.coerceIn(1, 3))
        put("costing_options", buildJsonObject {
            put(costing, buildJsonObject {
                // Unpaved roads (#9). Avoid (the default) keeps the safety settings of #4/#49:
                // bad surfaces (dirt, gravel) cost the most the engine allows, tracks (farm and
                // forest roads) 4 times as much plus 5 minutes to enter, and a ban on unpaved
                // roads that Valhalla 3.9.2 reads but its motorcycle profile does not apply yet
                // (sent so a newer engine does). Allow is neutral, Prefer a small bonus.
                val unpaved = options.unpaved
                put("use_trails", unpaved.useTrails)
                put("use_tracks", unpaved.useTracks)
                if (unpaved.excludeUnpaved) put("exclude_unpaved", true)
                put("destination_only_penalty", DESTINATION_ONLY_PENALTY)
                options.curves.curvature?.let { put("use_curvature", it) }
                if (options.motorScooter) {
                    // The moped profile assumes 45 km/h and avoids primary roads (#77): a small
                    // motorcycle does 110 and needs the primary roads the motorroads are not.
                    put("top_speed", MOPED_TOP_SPEED_KMH)
                    put("use_primary", 1.0)
                }
                if (options.avoidHighways || options.noMotorways) put("use_highways", 0.0)
                else (highwayBias ?: options.mode?.highwayBias)?.let { put("use_highways", it) }
                // The legal ban (#8): a hard exclusion, not a cost. It needs
                // service_limits.allow_hard_exclusions in the engine config (RouteService).
                if (options.noMotorways) put("exclude_highways", true)
                if (options.avoidTolls) put("use_tolls", 0.0)
                if (options.avoidFerries) put("use_ferry", 0.0)
                if (options.avoidTowns) {
                    // Valhalla has no "town" penalty: residential living streets and service
                    // roads are what a route crosses inside a town, so they are made expensive.
                    put("use_living_streets", 0.0)
                    put("service_penalty", if (options.mode == RidingMode.TOURING) TOURING_SERVICE_PENALTY else TOWN_SERVICE_PENALTY)
                }
            })
        })
        if (avoid.isNotEmpty()) {
            put("exclude_polygons", buildJsonArray {
                avoid.forEach { ring ->
                    add(buildJsonArray { ring.forEach { p -> add(buildJsonArray { add(JsonPrimitive(p.lon)); add(JsonPrimitive(p.lat)) }) } })
                }
            })
        }
        put("units", "kilometers")
        put("shape_format", "polyline6")
        if (language == null) {
            put("directions_type", "none")
        } else {
            put("directions_type", "instructions")
            put("directions_options", buildJsonObject {
                put("language", language)
                put("units", "kilometers")
            })
        }
    }.toString()

    /** How the engine treats stop [i]: start and finish are always stops. */
    private fun kindFor(stops: List<Stop>, i: Int): Stop.Kind =
        if (i == 0 || i == stops.lastIndex) Stop.Kind.STOP else stops[i].kind

    /**
     * The positions of the stops the engine splits the route at ("break" locations): start,
     * finish and every [Stop.Kind.STOP]. The engine returns one leg between each two of them;
     * pass-through points ("through") do not start a new leg (#83).
     */
    fun breaks(stops: List<Stop>): List<Int> = stops.indices.filter { kindFor(stops, it) == Stop.Kind.STOP }

    /** Locales with turn instructions, one per app language. */
    private val LOCALES = mapOf("en" to "en-US", "it" to "it-IT", "de" to "de-DE", "es" to "es-ES", "fr" to "fr-FR")

    /** Valhalla locale for an app language tag ("it", "it-IT", "de_CH"); English if not translated. */
    fun language(tag: String): String = LOCALES[tag.lowercase().substringBefore('-').substringBefore('_')] ?: "en-US"

    data class Result(
        val shape: List<LatLon>,
        val km: Double,
        val seconds: Double,
        /** Turn instructions (#5); empty if they were not requested. */
        val maneuvers: List<Maneuver> = emptyList(),
        /** Speed limits along [shape] (#31); empty if not computed or not in the data. */
        val speedLimits: SpeedLimits = SpeedLimits.NONE,
        /** Unpaved stretches along [shape] (#9); empty if not computed or none. */
        val surfaces: RoadSurfaces = RoadSurfaces.NONE,
        /** Stretches on roads closed under 150 cc (#77, [ValhallaMotorroads]); empty unless checked. */
        val motorroads: List<BanStretch> = emptyList(),
        /** Toll stretches along [shape] (#404); empty if not computed or none. */
        val tolls: RoadTolls = RoadTolls.NONE,
        /** Routes returned by Valhalla when the request has exactly two locations. */
        val alternatives: List<Result> = emptyList(),
        /**
         * The engine's riding time of each leg (#83), one per pair of "break" stops
         * ([breaks]); empty when the response had no per-leg summary.
         */
        val legSeconds: List<Double> = emptyList(),
        /**
         * True when the road was walked with `trace_attributes` (#85): only then are [tolls] and
         * [surfaces] known, and "none" means none rather than "not asked".
         */
        val roadsWalked: Boolean = false,
        /** What the road costs the engine for the options asked (time, curves, tolls and so on); null when it did not say. */
        val cost: Double? = null,
    )

    /**
     * Joins the legs into one line: each leg repeats the last point of the previous one, and
     * that point appears only once. Maneuver indices are moved onto the joined line.
     */
    fun parse(json: String): Result {
        val root = Json.parseToJsonElement(json).jsonObject
        val primary = parseTrip(root.getValue("trip").jsonObject)
        val tripJson = root["trip"]?.jsonObject
        val alternativesJson = (root["alternates"] as? JsonArray)
            ?: (tripJson?.get("alternates") as? JsonArray)
            ?: (tripJson?.get("alternate_paths") as? JsonArray)
        val alternatives = alternativesJson.orEmpty().mapNotNull { item ->
            val candidateObject = item.jsonObject
            val candidate = (candidateObject["trip"] as? JsonObject)
                ?: (candidateObject["route"] as? JsonObject)
                ?: candidateObject.takeIf { "summary" in it && "legs" in it }
                ?: return@mapNotNull null
            runCatching { parseTrip(candidate) }.getOrNull()
        }.distinctBy { it.shape }
        return primary.copy(alternatives = alternatives)
    }

    private fun parseTrip(trip: JsonObject): Result {
        val summary = trip.getValue("summary").jsonObject
        val shape = ArrayList<LatLon>()
        val maneuvers = ArrayList<Maneuver>()
        val legSeconds = ArrayList<Double>()
        var legsTimed = true
        for (leg in trip.getValue("legs") as JsonArray) {
            val time = (leg.jsonObject["summary"] as? JsonObject)?.get("time")?.jsonPrimitive?.doubleOrNull
            if (time == null) legsTimed = false else legSeconds += time
            val points = Polyline.decode(leg.jsonObject.getValue("shape").jsonPrimitive.content, 6)
            val index = IntArray(points.size)
            points.forEachIndexed { i, p ->
                if (shape.isEmpty() || shape.last() != p) shape += p
                index[i] = shape.lastIndex
            }
            (leg.jsonObject["maneuvers"] as? JsonArray)?.forEach { m ->
                maneuvers += Maneuver.fromJson(m.jsonObject) { i -> if (index.isEmpty()) 0 else index[i.coerceIn(0, index.lastIndex)] }
            }
        }
        return Result(
            shape = shape,
            km = summary.getValue("length").jsonPrimitive.double,
            seconds = summary.getValue("time").jsonPrimitive.double,
            maneuvers = maneuvers,
            legSeconds = if (legsTimed) legSeconds else emptyList(),
            cost = summary["cost"]?.jsonPrimitive?.doubleOrNull,
        )
    }
}

/** Split an overlong Valhalla request at a hidden pass-through point. */
/**
 * The Fast mode really picks the quickest road. Valhalla's cost is not the riding time: with its
 * default highway preference it can take a motorway detour that its own estimate says is slower
 * (Bari to Modugno: 15.8 min through the motorway link, 15.1 min straight along the SS96). So on
 * short legs the route is also asked with less motorway preference, and the candidate with the
 * shortest estimated time wins, the shorter one when two are about as quick; the others become
 * alternatives.
 */
object FastestRoute {
    /** Extra `use_highways` values tried besides the engine default. */
    val EXTRA_BIASES = listOf(0.3, 0.1)

    /** Above this straight-line length per leg the extra candidates were never quicker. */
    const val MAX_LEG_KM = 60.0

    /** True when the extra candidates are worth computing for these stops and options. */
    fun applies(stops: List<Stop>, options: RouteOptions): Boolean =
        options.mode == RidingMode.FAST && !options.avoidHighways && !options.noMotorways &&
            stops.size >= 2 && stops.zipWithNext().all { (a, b) -> distanceKm(a.point, b.point) <= MAX_LEG_KM }

    /**
     * The route to ride among [candidates] (the first one is the engine's default route): the
     * quickest, except that among routes estimated about as quick (within [tieS] or [TIE_SHARE]
     * of the quickest, whichever is larger) the shortest wins, so a detour is not taken to
     * save a few seconds. With [withAlternatives] every other different route is kept as an
     * alternative, quickest first, at most [maxAlternatives]; without, none are.
     */
    fun pick(candidates: List<ValhallaRoute.Result>, withAlternatives: Boolean, maxAlternatives: Int = 2, tieS: Double = TIE_S): ValhallaRoute.Result {
        require(candidates.isNotEmpty())
        val quickest = candidates.minOf { it.seconds }
        val tie = maxOf(tieS, quickest * TIE_SHARE)
        // minWith keeps the first of equals: the engine's default when nothing is shorter.
        val best = candidates.filter { it.seconds <= quickest + tie }
            .minWith(compareBy<ValhallaRoute.Result>({ it.km }, { it.seconds }))
        if (!withAlternatives) return best.copy(alternatives = emptyList())
        val others = (candidates + candidates.flatMap { it.alternatives })
            .map { it.copy(alternatives = emptyList()) }
            .filter { it.shape != best.shape }
            .distinctBy { it.shape }
            .sortedBy { it.seconds }
        return best.copy(alternatives = others.take(maxAlternatives))
    }

    /** Routes this close in estimated time count as equally quick: the shorter one wins. */
    const val TIE_S = 60.0
    const val TIE_SHARE = 0.05
}

object LongRoute {
    data class Split(val left: List<Stop>, val right: List<Stop>, val junction: LatLon)

    /** Retry a request after splitting only when the engine identifies its path-distance limit. */
    fun compute(
        stops: List<Stop>,
        isDistanceLimit: (Exception) -> Boolean,
        startHeading: Double? = null,
        depth: Int = 0,
        /** The engine could not place a stop on a road: a seam that fell at sea or off the data (#604). */
        isUnplaceable: (Exception) -> Boolean = { false },
        route: (List<Stop>, Double?) -> ValhallaRoute.Result,
    ): ValhallaRoute.Result = try {
        route(stops, startHeading)
    } catch (error: Exception) {
        if (!isDistanceLimit(error) || depth >= MAX_SPLITS) throw error
        val candidates = candidates(stops)
        if (candidates.isEmpty()) throw error
        // The seam on the straight line can fall in the sea (Bari to Trieste: the Adriatic).
        // Where the engine cannot place it, try it further along and to the side, inland.
        var failure: Exception = error
        var joined: ValhallaRoute.Result? = null
        for (split in candidates) {
            try {
                val left = compute(split.left, isDistanceLimit, startHeading, depth + 1, isUnplaceable, route)
                val right = compute(split.right, isDistanceLimit, null, depth + 1, isUnplaceable, route)
                joined = CrossArea.join(
                    listOf(left, right),
                    listOf(
                        AreaLeg("long-route", 0, 1, after = split.junction),
                        AreaLeg("long-route", 0, 1, before = split.junction),
                    ),
                )
                break
            } catch (e: Exception) {
                if (!isUnplaceable(e)) throw e
                failure = e
            }
        }
        joined ?: throw failure
    }

    /** Where the seam goes, in order of preference: the middle first, then moved sideways and along. */
    private val SIDE_KM = listOf(0.0, 40.0, -40.0, 100.0, -100.0, 200.0, -200.0)
    private val FRACTION_SHIFT = listOf(0.0, -0.1, 0.1)

    /** All the ways [split] can place the seam, the plain middle one first. Empty if it cannot be split. */
    fun candidates(stops: List<Stop>): List<Split> {
        val first = split(stops) ?: return emptyList()
        val out = ArrayList<Split>()
        out += first
        val seam = seamOf(stops) ?: return out
        val a = stops[seam.index].point
        val b = stops[seam.index + 1].point
        for (side in SIDE_KM) for (shift in FRACTION_SHIFT) {
            if (side == 0.0 && shift == 0.0) continue
            val fraction = (seam.fraction + shift).coerceIn(0.1, 0.9)
            val junction = sideways(greatCirclePoint(a, b, fraction), a, b, side)
            out += splitAt(stops, seam.index, junction)
        }
        return out
    }

    /** [point] moved [sideKm] to the left of the direction a -> b (right if negative). */
    private fun sideways(point: LatLon, a: LatLon, b: LatLon, sideKm: Double): LatLon {
        if (sideKm == 0.0) return point
        val kx = 111.32 * kotlin.math.cos(point.lat * kotlin.math.PI / 180.0).coerceAtLeast(0.01)
        val ky = 110.57
        val ex = (b.lon - a.lon) * kx
        val ey = (b.lat - a.lat) * ky
        val len = kotlin.math.hypot(ex, ey)
        if (len == 0.0) return point
        return LatLon(
            (point.lat + sideKm * (ex / len) / ky).coerceIn(-90.0, 90.0),
            (point.lon + sideKm * (-ey / len) / kx).coerceIn(-180.0, 180.0),
        )
    }

    private class Seam(val index: Int, val fraction: Double)

    private fun splitAt(stops: List<Stop>, index: Int, junction: LatLon): Split {
        val hidden = Stop(null, junction, Stop.Kind.VIA)
        return Split(
            left = stops.take(index + 1) + hidden,
            right = listOf(hidden) + stops.drop(index + 1),
            junction = junction,
        )
    }

    /** Splitting is retried only after Valhalla reports its 500 km path limit. */
    fun split(stops: List<Stop>): Split? {
        val seam = seamOf(stops) ?: return null
        val junction = greatCirclePoint(stops[seam.index].point, stops[seam.index + 1].point, seam.fraction)
        return splitAt(stops, seam.index, junction)
    }

    private fun seamOf(stops: List<Stop>): Seam? {
        if (stops.size < 2) return null
        val lengths = stops.zipWithNext { a, b -> distanceKm(a.point, b.point) }
        val total = lengths.sum()
        if (!total.isFinite() || total < 1.0) return null

        // Put the seam near the middle of the approximate ride, so a long route converges in a
        // few retries. Great-circle lengths are only estimates; the engine error drives retries.
        val target = total / 2.0
        var traversed = 0.0
        var index = -1
        var fraction = 0.5
        lengths.forEachIndexed { i, length ->
            if (index >= 0) return@forEachIndexed
            if (length > 0.1 && target <= traversed + length) {
                index = i
                fraction = ((target - traversed) / length).coerceIn(0.1, 0.9)
            } else traversed += length
        }
        if (index < 0) {
            index = lengths.indices.maxByOrNull { lengths[it] } ?: return null
            if (lengths[index] < 1.0) return null
        }
        return Seam(index, fraction)
    }

    private fun greatCirclePoint(from: LatLon, to: LatLon, fraction: Double): LatLon {
        val radians = kotlin.math.PI / 180.0
        val degrees = 180.0 / kotlin.math.PI
        val lat1 = from.lat * radians
        val lon1 = from.lon * radians
        val lat2 = to.lat * radians
        val lon2 = to.lon * radians
        val cosDistance = (kotlin.math.sin(lat1) * kotlin.math.sin(lat2) +
            kotlin.math.cos(lat1) * kotlin.math.cos(lat2) * kotlin.math.cos(lon2 - lon1)).coerceIn(-1.0, 1.0)
        val distance = kotlin.math.acos(cosDistance)
        if (distance < 1e-9) return from
        val a = kotlin.math.sin((1.0 - fraction) * distance) / kotlin.math.sin(distance)
        val b = kotlin.math.sin(fraction * distance) / kotlin.math.sin(distance)
        val x = a * kotlin.math.cos(lat1) * kotlin.math.cos(lon1) + b * kotlin.math.cos(lat2) * kotlin.math.cos(lon2)
        val y = a * kotlin.math.cos(lat1) * kotlin.math.sin(lon1) + b * kotlin.math.cos(lat2) * kotlin.math.sin(lon2)
        val z = a * kotlin.math.sin(lat1) + b * kotlin.math.sin(lat2)
        return LatLon(kotlin.math.atan2(z, kotlin.math.hypot(x, y)) * degrees, kotlin.math.atan2(y, x) * degrees)
    }

    private const val MAX_SPLITS = 20
}

/** Google polyline with precision 5 or 6 (Valhalla uses 6). */
object Polyline {
    fun encode(points: List<LatLon>, precision: Int): String {
        var factor = 1.0
        repeat(precision) { factor *= 10 }
        val out = StringBuilder()
        var lastLat = 0L
        var lastLon = 0L
        for (p in points) {
            val lat = kotlin.math.round(p.lat * factor).toLong()
            val lon = kotlin.math.round(p.lon * factor).toLong()
            value(out, lat - lastLat)
            value(out, lon - lastLon)
            lastLat = lat
            lastLon = lon
        }
        return out.toString()
    }

    private fun value(out: StringBuilder, delta: Long) {
        var v = if (delta < 0) (delta shl 1).inv() else delta shl 1
        while (v >= 0x20) {
            out.append(((0x20 or (v and 0x1F).toInt()) + 63).toChar())
            v = v shr 5
        }
        out.append((v.toInt() + 63).toChar())
    }

    fun decode(s: String, precision: Int): List<LatLon> {
        var factor = 1.0
        repeat(precision) { factor *= 10 }
        val out = ArrayList<LatLon>()
        var i = 0
        var lat = 0L
        var lon = 0L
        while (i < s.length) {
            for (k in 0..1) {
                var shift = 0
                var result = 0L
                while (true) {
                    val b = s[i++].code - 63
                    result = result or ((b and 0x1F).toLong() shl shift)
                    shift += 5
                    if (b < 0x20) break
                }
                val d = if (result and 1L != 0L) (result shr 1).inv() else result shr 1
                if (k == 0) lat += d else lon += d
            }
            out += LatLon(lat / factor, lon / factor)
        }
        return out
    }
}

/** Which data the route is computed with: a whole region (before #45) or the grid cells around the ride. */
sealed interface RoutingData {
    /** To repeat the same computation: the region or the build of the grid cells. */
    val dataId: String
    val osmDate: String
    val osmDates: List<OsmAreaDate>
    val valhalla: String

    data class Region(val region: RoutingRegion) : RoutingData {
        override val dataId get() = region.id
        override val osmDate get() = region.osmDate
        override val osmDates get() = listOf(OsmAreaDate(region.id, region.osmDate))
        override val valhalla get() = region.valhalla
    }

    /** [area]: the area the cells belong to (#14), each with its own tile directory. */
    data class Cells(val cells: RoutingCells, val area: String = RoutingAreas.ITALY) : RoutingData {
        // Italy keeps the id it had before #14: rides routed then still match.
        override val dataId get() = if (area == RoutingAreas.ITALY) "cells-${cells.build}" else "cells-$area-${cells.build}"
        override val osmDate get() = cells.osmDate
        override val osmDates get() = listOf(OsmAreaDate(area, cells.osmDate))
        override val valhalla get() = cells.valhalla
    }

    /**
     * A ride across areas (#14): each leg routed with the cells of its own area, see [CrossArea].
     * The id names every area's build once, in the order the ride meets them.
     */
    data class Across(val parts: List<Part>) : RoutingData {
        init {
            require(parts.isNotEmpty()) { "No legs" }
        }

        data class Part(val data: Cells, val leg: AreaLeg)

        override val dataId get() = parts.map { it.data.dataId }.distinct().joinToString("+")

        /** The oldest data used: what the ride's roads can be trusted up to. */
        override val osmDate get() = parts.minOf { it.data.osmDate }
        override val osmDates get() = parts.map { OsmAreaDate(it.data.area, it.data.cells.osmDate) }.distinctBy { it.area }
        override val valhalla get() = parts.first().data.valhalla
    }
}

/** The ride with the computed road instead of straight lines. */
fun Ride.routed(
    result: ValhallaRoute.Result,
    data: RoutingData,
    options: RouteOptions = RouteOptions(),
    baseline: ValhallaRoute.Result? = null,
    loweredFrom: Curves? = null,
): Ride = copy(
    track = result.shape,
    maneuvers = result.maneuvers,
    speedLimits = result.speedLimits,
    surfaces = result.surfaces,
    motorroads = result.motorroads,
    tolls = result.tolls,
    routeAlternatives = emptyList(),
    routeChoiceIndex = 0,
    route = RouteInfo(
        result.km, result.seconds, data.dataId, data.osmDate, "valhalla ${data.valhalla}", options,
        baseline?.let { RouteInfo.Baseline(it.km, it.seconds) },
        loweredFrom,
        data.osmDates,
        legSeconds = Timetable.stopLegSeconds(stops, result.shape, result.legSeconds),
        tollKm = if (result.roadsWalked) result.tolls.tollM / 1000 else null,
        unpavedKm = if (result.roadsWalked) result.surfaces.unpavedM / 1000 else null,
    ),
)

fun Ride.routed(
    result: ValhallaRoute.Result,
    region: RoutingRegion,
    options: RouteOptions = RouteOptions(),
    baseline: ValhallaRoute.Result? = null,
): Ride = routed(result, RoutingData.Region(region), options, baseline)

/**
 * The route options that belong to this ride (#64): the ones the rider asked for when it was routed
 * (kept in [Ride.sharedOptions], also for a saved ride), else the ones its route was computed with,
 * with the curves level asked for before a fallback (#9). Null for a ride that never had any:
 * callers then use the rider's global preferences.
 */
val Ride.ownOptions: RouteOptions?
    get() = sharedOptions ?: route?.let { r -> r.loweredFrom?.let { r.options.copy(curves = it) } ?: r.options }

/** The ride as it was before routing, to route it again with other preferences. */
fun Ride.unrouted(): Ride = if (route != null || routeAlternatives.isNotEmpty()) copy(
    track = emptyList(), route = null, maneuvers = emptyList(), speedLimits = SpeedLimits.NONE,
    surfaces = RoadSurfaces.NONE, motorroads = emptyList(), tolls = RoadTolls.NONE, routeAlternatives = emptyList(), routeChoiceIndex = 0,
) else this

/** Re-routable: a ride made only of stops, already routed or not yet (not a GPX track). */

val Ride.routable: Boolean get() = stops.size >= 2 && (route != null || straightLines)
