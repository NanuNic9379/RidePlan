package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.AvoidedRoad
import io.github.nanunic9379.rideplan.route.Curves
import io.github.nanunic9379.rideplan.route.Polyline
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.Unpaved
import io.github.nanunic9379.rideplan.route.withInferredMode
import kotlin.io.encoding.Base64
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * The ride inside a link, without a server (#6): at the bar the group scans the QR and has the ride.
 *
 * Everything is after the "#": the browser never sends it to the page's server.
 * Inside are the stops (every phone recalculates the route, with the same curves)
 * or, for a GPX track, the simplified track.
 */
object RideLink {
    const val PREFIX = "https://nanunic9379.github.io/RidePlan/r/#"
    private const val VERSION = "1"

    /** Beyond this many points the QR becomes too dense to scan. */
    const val MAX_TRACK_POINTS = 150

    /**
     * [options]: the sharer's curves, motorway and toll choices (#50), to rebuild the same
     * route; null for links that do not carry them.
     * [group]: the ride group the sharer invites to (#197); null for links without one.
     */
    data class Shared(val ride: Ride, val options: RouteOptions?, val group: RideGroupKey? = null)

    /**
     * The sender's computed route (#105), carried as a check value: the receiver's phone computes
     * the road again from the stops and compares, see [RouteDifference].
     * [km]: the length on the sender's phone. [dataId]: the road data it was computed with
     * ([io.github.nanunic9379.rideplan.route.RouteInfo.regionId]); null when not known (a saved
     * ride). [noMotorways]: the sender's bike is under 150 cc (#8), motorways were forbidden.
     */
    data class SenderRoute(val km: Double, val dataId: String? = null, val noMotorways: Boolean = false) {
        companion object {
            /** The check value of a ride computed on this phone; null when it has no computed road. */
            fun of(ride: Ride): SenderRoute? =
                ride.route?.let { SenderRoute(it.km, it.regionId.ifBlank { null }, it.options.noMotorways) }
        }
    }

    /** The web link (after "#") or the one the web page passes to the app (rideplan://r?d=...). */
    // Messengers and some browsers upper-case the scheme or host, or turn "#" into "%23" (#388): accepted too.
    // The payload alphabet is untouched, so the data itself is still matched case-sensitively.
    private val pattern = Regex(
        """(?:nanunic9379\.github\.io/RidePlan/r/?(?:#|%23)|rideplan://r/?\?d=)([A-Za-z0-9_-]*)""",
        RegexOption.IGNORE_CASE,
    )

    fun isLink(text: String): Boolean = pattern.containsMatchIn(text)

    /**
     * [group]: the ride group's key (#197), only when the rider chose "Ride together". It is never
     * taken from [ride]: a published ride (#3) or a GPX file must not carry it by accident.
     */
    /**
     * [sender]: the sender's route (#105), only sent when the link carries the stops (the receiver
     * computes the road again); by default the road computed on this phone.
     */
    fun encode(
        ride: Ride,
        options: RouteOptions? = null,
        group: RideGroupKey? = null,
        sender: SenderRoute? = SenderRoute.of(ride),
    ): String {
        // A calculated route is recalculated from the stops: the link stays short.
        val stopsOnly = ride.straightLines || ride.route != null
        val track = if (stopsOnly) emptyList() else simplify(ride.track)
        val fields = listOf(
            VERSION,
            ride.name.orEmpty(),
            options?.let(::optionsCode).orEmpty(),
            Polyline.encode(ride.stops.map { it.point }, 5),
            ride.stops.joinToString(SEP) { it.name.orEmpty() },
            Polyline.encode(track, 5),
            // Fields added later (#50): older versions and the web page only read the first six.
            ride.stops.joinToString("") { it.kind.name.take(1) },
            // #10 and #11: plans of the stops and the version of the ride.
            plansCode(ride.stops),
            ride.version?.let(::versionCode).orEmpty(),
            // #12: the stops where the rider sleeps and the daily cap.
            overnightsCode(ride.stops),
            ride.dayCap?.let(::dayCapCode).orEmpty(),
            // #197: the ride group's secret, only after the "#" like the rest; older apps ignore it.
            group?.code.orEmpty(),
            // #79: the ride day and the roads to avoid; older apps ignore them.
            ride.date?.let(RideDate::iso).orEmpty(),
            avoidCode(ride.avoid),
            // #105: the sender's km, road data and bike rule, to tell the receiver when its road differs.
            sender?.takeIf { stopsOnly && ride.stops.size >= 2 }?.let(::senderCode).orEmpty(),
            // #88: the short or long variants, from their stops; older apps ignore them.
            variantsCode(ride.variants, ride.stops.size),
            // #847: who made the ride and who sends it; older apps ignore them, a missing one is "Unknown".
            riderCode(ride.creator),
            riderCode(ride.receivedFrom),
        ).map { it.replace('\n', ' ') }.trimOptional()
        return PREFIX + Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(fields.joinToString("\n").encodeToByteArray())
    }

    /** Longest link payload accepted (base64 characters); a real ride link is far below this. */
    internal const val MAX_PAYLOAD = 2_000_000

    /** A ride link with more stops than this is refused: no real ride has so many, a crafted one could. */
    internal const val MAX_STOPS = 200

    /** Any malformed, truncated or oversized link is [ImportError.LINK_BROKEN]; nothing else escapes. */
    fun decode(link: String): Shared = try {
        decodeChecked(link)
    } catch (e: ImportException) {
        throw e
    } catch (e: Exception) {
        throw ImportException(ImportError.LINK_BROKEN, e::class.simpleName)
    }

    private fun decodeChecked(link: String): Shared {
        val data = pattern.find(link)?.groupValues?.get(1) ?: throw ImportException(ImportError.LINK_BROKEN)
        if (data.length > MAX_PAYLOAD) throw ImportException(ImportError.LINK_BROKEN)
        val text = runCatching {
            Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(data).decodeToString()
        }.getOrElse { throw ImportException(ImportError.LINK_BROKEN) }
        val f = text.split('\n')
        if (f.size < 6 || f[0] != VERSION) throw ImportException(ImportError.LINK_BROKEN)
        val points = runCatching { Polyline.decode(f[3], 5) }.getOrElse { throw ImportException(ImportError.LINK_BROKEN) }
        if (points.size > MAX_STOPS) throw ImportException(ImportError.LINK_BROKEN)
        val names = f[4].split(SEP)
        val kinds = f.getOrNull(6).orEmpty()
        val plans = parsePlans(f.getOrNull(7).orEmpty())
        val overnights = f.getOrNull(9).orEmpty()
        val stops = points.mapIndexed { i, p ->
            Stop(names.getOrNull(i)?.ifEmpty { null }, p, kindOf(kinds.getOrNull(i)), overnight = i != 0 && i != points.lastIndex && overnights.getOrNull(i) == '1', plan = plans.getOrNull(i))
        }
        val track = runCatching { Polyline.decode(f[5], 5) }.getOrElse { throw ImportException(ImportError.LINK_BROKEN) }
        if (stops.size < 2 && track.size < 2) throw ImportException(ImportError.NO_STOPS)
        val options = parseOptions(f[2])
        val version = parseVersion(f.getOrNull(8).orEmpty())
        val group = RideGroupKey.parse(f.getOrNull(GROUP_FIELD).orEmpty())
        val sender = if (track.size < 2 && stops.size >= 2) parseSender(f.getOrNull(SENDER_FIELD).orEmpty()) else null
        val ride = Ride(
            f[1].ifEmpty { null }, track, stops, Ride.Source.RIDEPLAN_LINK,
            sharedOptions = options, dayCap = parseDayCap(f.getOrNull(10).orEmpty()), version = version,
            invite = group,
            date = f.getOrNull(DATE_FIELD)?.let(RideDate::parse),
            avoid = parseAvoid(f.getOrNull(AVOID_FIELD).orEmpty()),
            sent = sender?.let { Ride.Sent(it, stops.map { s -> s.point to s.kind }, options) },
            variants = parseVariants(f.getOrNull(VARIANTS_FIELD).orEmpty(), stops.size),
            creator = parseRider(f.getOrNull(CREATOR_FIELD).orEmpty()),
            receivedFrom = parseRider(f.getOrNull(SENDER_RIDER_FIELD).orEmpty()),
        )
        return Shared(ride, options, group)
    }

    /** The first six fields are always there (older apps and the web page need them); empty later ones are left out. */
    private fun List<String>.trimOptional(): List<String> =
        take(REQUIRED_FIELDS) + drop(REQUIRED_FIELDS).dropLastWhile { it.isEmpty() }

    private const val REQUIRED_FIELDS = 6

    /** Position of the ride group's key (#197). */
    internal const val GROUP_FIELD = 11

    /** Position of the ride day (#79), "2026-11-30". */
    internal const val DATE_FIELD = 12

    /** Position of the roads to avoid (#79), see [avoidCode]. */
    internal const val AVOID_FIELD = 13

    /** At most this many avoided roads, and points per area, are read from a link or file. */
    internal const val MAX_AVOID = 20
    internal const val MAX_AVOID_POINTS = 64

    /** Position of the sender's route check value (#105). */
    internal const val SENDER_FIELD = 14

    /** Position of the variants (#88), see [variantsCode]. (Field 11 of the design is the group's key since #197.) */
    internal const val VARIANTS_FIELD = 15

    /** Position of who made the ride (#847), see [riderCode]. */
    internal const val CREATOR_FIELD = 16

    /** Position of who sent the ride (#847): the sender's nickname and key, which become "Received from". */
    internal const val SENDER_RIDER_FIELD = 17

    /** "nickname<SUB>key" (the key in hex, 64 characters), empty for an unknown rider. */
    internal fun riderCode(r: RiderRef?): String {
        val ref = RiderRef.of(r?.nickname, r?.key) ?: return ""
        return (clean(ref.nickname) + (ref.key?.let { SUB + it } ?: "")).trimEnd()
    }

    internal fun parseRider(code: String): RiderRef? {
        if (code.isEmpty()) return null
        val p = code.split(SUB)
        return RiderRef.of(p[0], p.getOrNull(1))
    }

    private const val NAMES_SEP = "\u001d"

    /**
     * The variants (#88), one entry per variant separated like the stop names:
     * "id<SUB>from<SUB>to<SUB>label<SUB>polyline of the stops<SUB>names", the names separated by
     * a group separator. Only stops are sent: the road is computed again, like the main one.
     */
    internal fun variantsCode(variants: List<Variant>, stopCount: Int): String =
        Variant.sanitize(variants, stopCount).joinToString(SEP) { v ->
            listOf(
                clean(v.id),
                v.fromStop.toString(),
                v.toStop.toString(),
                clean(v.label),
                Polyline.encode(v.stops.map { it.point }, 5),
                v.stops.joinToString(NAMES_SEP) { clean(it.name.orEmpty()).replace(NAMES_SEP, " ") },
            ).joinToString(SUB)
        }

    internal fun parseVariants(code: String, stopCount: Int): List<Variant> {
        if (code.isEmpty()) return emptyList()
        return code.split(SEP).take(Variant.MAX * 2).mapNotNull { entry ->
            val p = entry.split(SUB)
            if (p.size < 5) return@mapNotNull null
            val points = runCatching { Polyline.decode(p[4], 5) }.getOrNull() ?: return@mapNotNull null
            val names = p.getOrNull(5).orEmpty().split(NAMES_SEP)
            Variant.normalized(
                Variant(
                    id = p[0],
                    label = p[3],
                    fromStop = p[1].toIntOrNull() ?: return@mapNotNull null,
                    toStop = p[2].toIntOrNull() ?: return@mapNotNull null,
                    stops = points.mapIndexed { i, pt -> Stop(names.getOrNull(i)?.ifEmpty { null }, pt) },
                ),
                stopCount,
            )
        }.distinctBy { it.id }.take(Variant.MAX)
    }

    /** Longer rides in a link are nonsense (or tampering). */
    private const val MAX_SENDER_KM = 50_000.0

    private const val MAX_DATA_ID = 200

    /** "km<SEP>dataId<SEP>flags": km with one decimal, flag "s" = the sender's bike is under 150 cc. */
    internal fun senderCode(s: SenderRoute): String {
        if (!s.km.isFinite() || s.km <= 0 || s.km > MAX_SENDER_KM) return ""
        val km = kotlin.math.round(s.km * 10) / 10
        val text = if (km == kotlin.math.floor(km)) km.toLong().toString() else km.toString()
        val data = s.dataId?.replace(SEP, "")?.replace(SUB, "")?.take(MAX_DATA_ID).orEmpty()
        return listOf(text, data, if (s.noMotorways) "s" else "").joinToString(SEP).trimEnd(SEP[0])
    }

    internal fun parseSender(code: String): SenderRoute? {
        if (code.isEmpty()) return null
        val p = code.split(SEP)
        val km = p[0].toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 && it <= MAX_SENDER_KM } ?: return null
        val data = p.getOrNull(1)?.takeIf { it.isNotBlank() && it.length <= MAX_DATA_ID }
        return SenderRoute(km, data, noMotorways = p.getOrNull(2)?.contains('s') == true)
    }

    private const val SEP = "\u001f"
    private const val SUB = "\u001e"

    /**
     * One entry per stop, separated like the names: "purpose<SUB>time<SUB>pause<SUB>note",
     * empty for a stop without a plan. Empty when no stop has one.
     */
    internal fun plansCode(stops: List<Stop>): String {
        if (stops.none { it.plan?.normalized() != null }) return ""
        return stops.joinToString(SEP) { s ->
            val p = s.plan?.normalized() ?: return@joinToString ""
            listOf(
                p.purpose?.code.orEmpty(),
                p.time?.toString().orEmpty(),
                p.pauseMinutes.takeIf { it > 0 }?.toString().orEmpty(),
                p.note.replace(SEP, " ").replace(SUB, " "),
            ).joinToString(SUB).trimEnd(SUB[0])
        }
    }

    internal fun parsePlans(code: String): List<StopPlan?> {
        if (code.isEmpty()) return emptyList()
        return code.split(SEP).map { entry ->
            if (entry.isEmpty()) return@map null
            val p = entry.split(SUB)
            StopPlan(
                purpose = StopPlan.Purpose.of(p.getOrNull(0)),
                time = p.getOrNull(1)?.toIntOrNull(),
                pauseMinutes = p.getOrNull(2)?.toIntOrNull() ?: 0,
                note = p.getOrNull(3).orEmpty(),
            ).normalized()
        }
    }

    /**
     * One digit per stop, "1" where the rider sleeps (#12), without the trailing zeros; empty when
     * no stop is an overnight. Start and finish never count, like in [Stages.overnightIndices].
     */
    internal fun overnightsCode(stops: List<Stop>): String =
        stops.indices.joinToString("") { i -> if (i != 0 && i != stops.lastIndex && stops[i].overnight) "1" else "0" }.trimEnd('0')

    /**
     * The roads to avoid (#79): "id<SUB>name<SUB>area" per road, separated like the stop names;
     * the area is an encoded polyline (5 decimals, about a metre). Empty when there is none.
     */
    internal fun avoidCode(avoid: List<AvoidedRoad>): String =
        avoid.filter { it.area.size >= 3 }.take(MAX_AVOID).joinToString(SEP) { a ->
            val area = if (a.area.size > MAX_AVOID_POINTS) simplify(a.area, MAX_AVOID_POINTS, 5.0) else a.area
            listOf(clean(a.id).take(64), clean(a.name.orEmpty()).take(MAX_AVOID_NAME), Polyline.encode(area, 5)).joinToString(SUB)
        }

    internal fun parseAvoid(code: String): List<AvoidedRoad> {
        if (code.isEmpty()) return emptyList()
        return code.split(SEP).take(MAX_AVOID).mapNotNull { entry ->
            val p = entry.split(SUB)
            val id = p.getOrNull(0)?.takeIf { it.isNotBlank() && it.length <= 64 } ?: return@mapNotNull null
            val area = runCatching { Polyline.decode(p.getOrNull(2).orEmpty(), 5) }.getOrNull()
                ?.takeIf { it.size in 3..MAX_AVOID_POINTS } ?: return@mapNotNull null
            AvoidedRoad(id, p.getOrNull(1)?.take(MAX_AVOID_NAME)?.ifBlank { null }, area)
        // By area too: a large zone is kept out one way in at a time, all under its id (#287).
        }.distinctBy { it.id to it.area }
    }

    private const val MAX_AVOID_NAME = 120

    private fun clean(s: String) = s.replace(SEP, " ").replace(SUB, " ").replace('\n', ' ')

    /** Daily cap (#12): "K300" (km a day) or "H6.5" (riding hours a day). */
    internal fun dayCapCode(cap: DayCap): String {
        if (!cap.valid) return ""
        val letter = if (cap.unit == DayCap.Unit.KM) "K" else "H"
        // At most 2 decimals, no exponent: caps are between 1 and a few thousand.
        val v = kotlin.math.round(cap.value * 100) / 100
        val text = if (v == kotlin.math.floor(v)) v.toLong().toString() else v.toString()
        return letter + text
    }

    internal fun parseDayCap(code: String): DayCap? {
        val unit = when (code.firstOrNull()) {
            'K' -> DayCap.Unit.KM
            'H' -> DayCap.Unit.HOURS
            else -> return null
        }
        val value = code.drop(1).toDoubleOrNull() ?: return null
        return DayCap(unit, value).takeIf { it.valid && value <= MAX_CAP }
    }

    /** Larger caps in a link are nonsense (or tampering): no day is that long. */
    private const val MAX_CAP = 5000.0

    /** "rideId<SEP>number<SEP>updated (seconds)<SEP>note". */
    internal fun versionCode(v: RideVersion): String = listOf(
        v.rideId.replace(SEP, ""),
        v.number.toString(),
        (v.updatedAt / 1000).toString(),
        v.note.take(RideVersion.MAX_NOTE).replace(SEP, " "),
    ).joinToString(SEP)

    internal fun parseVersion(code: String): RideVersion? {
        val p = code.split(SEP)
        val id = p[0].takeIf { it.isNotBlank() && it.length <= 64 } ?: return null
        val number = p.getOrNull(1)?.toIntOrNull()?.takeIf { it >= 1 } ?: return null
        return RideVersion(
            rideId = id,
            number = number,
            note = p.getOrNull(3).orEmpty().take(RideVersion.MAX_NOTE),
            updatedAt = (p.getOrNull(2)?.toLongOrNull() ?: 0) * 1000,
        )
    }

    /**
     * "MAX,h,t,f,n": curves, then h = no motorways, t = no tolls, f = no ferries, n = around
     * towns (#30), u = unpaved roads allowed, d = unpaved roads preferred (#9); older apps ignore
     * the letters. The riding mode is not sent: the receiver finds
     * it again from the switches.
     */
    internal fun optionsCode(o: RouteOptions): String =
        (
            listOf(o.curves.name) + listOfNotNull(
                "h".takeIf { o.avoidHighways },
                "t".takeIf { o.avoidTolls },
                "f".takeIf { o.avoidFerries },
                "n".takeIf { o.avoidTowns },
                "u".takeIf { o.unpaved == Unpaved.ALLOW },
                "d".takeIf { o.unpaved == Unpaved.PREFER },
                "m".takeIf { !o.avoidMotorroads },
                "c".takeIf { !o.motorwaysByCountry },
                "z".takeIf { !o.byRideDate },
                "y".takeIf { o.avoidZtl },
            )
        ).joinToString(",")

    internal fun parseOptions(code: String): RouteOptions? {
        val parts = code.split(',')
        val curves = Curves.entries.firstOrNull { it.name == parts[0] } ?: return null
        return RouteOptions(
            curves,
            avoidHighways = "h" in parts,
            avoidTolls = "t" in parts,
            avoidFerries = "f" in parts,
            avoidTowns = "n" in parts,
            avoidMotorroads = "m" !in parts,
            motorwaysByCountry = "c" !in parts,
            byRideDate = "z" !in parts,
            avoidZtl = "y" in parts,
            unpaved = when {
                "d" in parts -> Unpaved.PREFER
                "u" in parts -> Unpaved.ALLOW
                else -> Unpaved.AVOID
            },
        ).withInferredMode()
    }

    /** One letter per stop: S stop, V dragged via point, P pass-by town. */
    private fun kindOf(c: Char?): Stop.Kind = Stop.Kind.entries.firstOrNull { it.name.first() == c } ?: Stop.Kind.STOP

    /** Beyond this many metres off the real track, the GPX file is the better way to share (#92). */
    const val FAR_DEVIATION_M = 50.0

    /**
     * How far, in metres, the track in the link can stray from [ride]'s real track (#92): 0 when
     * the link carries the stops (the route is computed again) or the whole track.
     */
    fun trackDeviationM(ride: Ride): Double {
        if (ride.straightLines || ride.route != null || ride.track.size <= MAX_TRACK_POINTS) return 0.0
        val track = ride.track
        val kept = keptIndices(track)
        var worst = 0.0
        for (k in 0 until kept.lastIndex) {
            val a = kept[k]
            val b = kept[k + 1]
            for (i in a + 1 until b) worst = maxOf(worst, offsetKm(track[i], track[a], track[b]))
        }
        return worst * 1000
    }

    /** Douglas-Peucker with growing tolerance until the track fits in [MAX_TRACK_POINTS]. */
    internal fun simplify(track: List<LatLon>): List<LatLon> = simplify(track, MAX_TRACK_POINTS, 20.0)

    /** Simplifies a stored track with a caller-specific point cap and initial tolerance. */
    internal fun simplify(
        track: List<LatLon>,
        maxPoints: Int,
        initialToleranceM: Double,
        balancedSplits: Boolean = false,
    ): List<LatLon> {
        require(maxPoints >= 2)
        require(initialToleranceM > 0.0)
        return keptIndices(track, maxPoints, initialToleranceM / 1000.0, balancedSplits).map { track[it] }
    }

    private fun keptIndices(
        track: List<LatLon>,
        maxPoints: Int = MAX_TRACK_POINTS,
        initialToleranceKm: Double = 0.02,
        balancedSplits: Boolean = false,
    ): List<Int> {
        if (track.size <= 2) return track.indices.toList()
        val levels = douglasPeucker(track, initialToleranceKm, balancedSplits)
        var tolerance = initialToleranceKm
        while (levels.count { it > tolerance } > maxPoints) tolerance *= 1.5
        return track.indices.filter { levels[it] > tolerance }
    }

    /**
     * For each point the tolerance, in km, under which it is kept; 0 for those left out already with [tolKm]. Where a
     * stretch is split does not depend on the tolerance, so one pass answers for every larger one: a point stays as long
     * as its own split and all those around it do. On a road of thousands of km a pass for each tolerance froze the app.
     */
    private fun douglasPeucker(points: List<LatLon>, tolKm: Double, balancedSplits: Boolean): DoubleArray {
        val keep = DoubleArray(points.size)
        keep[0] = Double.POSITIVE_INFINITY
        keep[points.lastIndex] = Double.POSITIVE_INFINITY
        val stack = ArrayDeque(listOf(Triple(0, points.lastIndex, Double.POSITIVE_INFINITY)))
        while (stack.isNotEmpty()) {
            val (a, b, around) = stack.removeLast()
            var worst = -1
            var worstD = tolKm
            val offset = Offset(points[a], points[b])
            for (i in a + 1 until b) {
                val d = offset.km(points[i])
                if (d > worstD) { worst = i; worstD = d }
            }
            val level = minOf(worstD, around)
            if (worst >= 0) {
                // Split nearly balanced when a zig-zag puts the farthest point at an endpoint.
                // This keeps the scan bounded by O(n log n) instead of quadratic on noisy GPX.
                val span = b - a
                val quarter = span / 4
                if (balancedSplits && (worst - a < quarter || b - worst < quarter)) {
                    val midpoint = a + span / 2
                    if (midpoint != worst) {
                        // Preserve the actual over-tolerance point, then add a balanced
                        // subdivision so pathological tracks do not create deep scans.
                        keep[worst] = level
                        keep[midpoint] = level
                        val left = minOf(worst, midpoint)
                        val right = maxOf(worst, midpoint)
                        stack += Triple(a, left, level)
                        stack += Triple(left, right, level)
                        stack += Triple(right, b, level)
                    } else {
                        keep[worst] = level
                        stack += Triple(a, worst, level)
                        stack += Triple(worst, b, level)
                    }
                } else {
                    keep[worst] = level
                    stack += Triple(a, worst, level)
                    stack += Triple(worst, b, level)
                }
            }
        }
        return keep
    }

    private fun offsetKm(p: LatLon, a: LatLon, b: LatLon): Double = Offset(a, b).km(p)

    /** Distances from the segment [a]-[b], on a plane: fine for a few km. What does not depend on the point is worked out once. */
    private class Offset(private val a: LatLon, b: LatLon) {
        private val k = 111.32
        private val c = cos(a.lat * kotlin.math.PI / 180)
        private val bx = (b.lon - a.lon) * k * c
        private val by = (b.lat - a.lat) * k
        private val len2 = bx * bx + by * by

        fun km(p: LatLon): Double {
            val px = (p.lon - a.lon) * k * c
            val py = (p.lat - a.lat) * k
            val t = if (len2 == 0.0) 0.0 else ((px * bx + py * by) / len2).coerceIn(0.0, 1.0)
            val dx = px - t * bx
            val dy = py - t * by
            return sqrt(dx * dx + dy * dy)
        }
    }
}
