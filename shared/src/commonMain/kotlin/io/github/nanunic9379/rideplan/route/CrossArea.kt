package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.nav.RouteLine
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min

/**
 * One piece of a ride that crosses areas of road data (#14): the stops [first]..[last] (positions
 * in the ride), routed with the data of [area]. [before] and [after]: the hidden junction where
 * the ride comes in from the previous area or goes on into the next one. The junction is routed
 * like a stop but it is not one: it never shows in the stop list, in the GPX or in a link.
 */
data class AreaLeg(
    val area: String,
    val first: Int,
    val last: Int,
    val before: LatLon? = null,
    val after: LatLon? = null,
    /** What decides the data of the leg when it is not simply its own points (#1023). */
    val data: DataPoints? = null,
) {
    init {
        // A leg through an area between two others holds no stop of the ride: last = first - 1.
        require(first >= 0 && last >= first - 1) { "Bad leg" }
    }

    /** A leg through an area that holds none of the ride's stops, only its two junctions. */
    val passesThrough: Boolean get() = last < first

    /** The points this leg is routed through: the junctions around the ride's own stops. */
    fun points(all: List<LatLon>): List<LatLon> =
        listOfNotNull(before) + all.subList(first, last + 1) + listOfNotNull(after)

    /** What decides the data this leg needs. */
    fun dataPoints(all: List<LatLon>): DataPoints = data ?: DataPoints(points(all))

    /** The same as stops, for the engine: a junction is a plain unnamed stop. */
    fun stops(all: List<Stop>): List<Stop> =
        listOfNotNull(before?.let(::junction)) + all.subList(first, last + 1) + listOfNotNull(after?.let(::junction))

    private fun junction(p: LatLon) = Stop(null, p)
}

/**
 * Rides across two or more areas of road data (#14). Each area is a separate build: the engine
 * cannot route from one into the other. So the ride is split into consecutive legs, each inside
 * one area; where a leg passes into the next area a hidden junction is placed where both areas
 * have complete data (their outlines overlap: the Alps and Italy share northern Italy). Each leg
 * is routed with its own area's data and the pieces are joined into one route
 * ([ValhallaRoute.join]).
 */
object CrossArea {
    /** A junction this far inside both outlines is deep enough: the roads around it are complete in both. */
    const val DEEP_KM = 10.0

    /** Closer than this to the edge of either outline is no place for a junction. */
    const val MIN_DEPTH_KM = 1.0

    /** Spacing of the places tried on the straight line between two stops. */
    const val STEP_KM = 1.0

    /** When the straight line misses the overlap: how far to the side the junction may move. */
    val SIDE_KM = listOf(5.0, 10.0, 20.0, 40.0, 80.0)

    /** Spacing along the line of the places tried to the side. */
    const val SIDE_STEP_KM = 5.0

    /** A junction deep in both areas is worth this much more riding than a shallow one on the line. */
    const val MAX_DETOUR_KM = 10.0

    private const val MAX_SAMPLES = 2000

    /**
     * The ride's legs, each inside one of [areas] (the outline decides, see [RoutingArea.covers]).
     * Each leg goes as far as its area holds the stops in a row; the area holding more of them
     * in a row comes first, then the smaller one. Where the next stop is in the next area too,
     * the ride changes area at that stop; otherwise at a junction ([junction]).
     * A single leg when one area holds every stop. Where two areas in a row do not overlap, the
     * ride goes through up to [MAX_BETWEEN] areas in between ([through]), each a leg with no stop
     * ([AreaLeg.passesThrough]). Null when a stop is in no area, or no such way exists.
     */
    fun split(areas: List<RoutingArea>, points: List<LatLon>): List<AreaLeg>? = split(areas, points, null)

    /**
     * [split] with only a part of the areas (the ones on the phone, the ones whose builds could be read): a long way round
     * ([Reach]) only when the ride needs one with every area of the [index] too. Otherwise an area is missing, not a road.
     */
    internal fun splitPart(areas: List<RoutingArea>, points: List<LatLon>, fuel: Set<Int>, index: List<RoutingArea>): List<AreaLeg>? =
        split(areas, points, fuel)?.takeIf { !isWide(areas, points, fuel) || isWide(index, points, fuel) }

    /** The ride gets across [areas] only by a long way round ([Reach]) somewhere. */
    private fun isWide(areas: List<RoutingArea>, points: List<LatLon>, fuel: Set<Int>): Boolean {
        val base = answer(areas, points.filterIndexed { i, _ -> i !in fuel || i == 0 || i == points.lastIndex })
        return (if (base.legs != null) base else answer(areas, points)).wide
    }

    /** [without]: the areas not to use on some of the stretches (#1027). */
    private fun split(areas: List<RoutingArea>, points: List<LatLon>, without: Without?): List<AreaLeg>? {
        if (without != null) return compute(areas, points, without).legs
        return answer(areas, points).legs
    }

    private fun answer(areas: List<RoutingArea>, points: List<LatLon>): Split {
        // The same ride is split again by the download plan, the message, the list of areas to read:
        // a ride with no way across costs the most, so the last few answers are kept.
        val sign = areas.map { it.id to it.release }
        recent.firstOrNull { it.points == points && it.sign == sign }?.let { return it }
        val found = compute(areas, points)
        val split = Split(sign, points, found.legs, found.wide)
        // A search that ran out of work proved nothing: asking again may do better (never kept).
        if (!found.gaveUp) recent = (listOf(split) + recent).take(RECENT)
        return split
    }

    /**
     * [split] of a ride with fuel stops along its road, at the positions [fuel] (#1023): the ride is
     * split by its other stops, as before the fuel stops were added, and each of them joins the leg
     * it is on. So they change neither the areas nor the data. Where one is in both areas of a
     * change and close to the junction, the ride changes area there: the hidden junction could be on the wrong side of it.
     * As plain stops when one is in none of the areas the ride goes through.
     */
    fun split(areas: List<RoutingArea>, points: List<LatLon>, fuel: Set<Int>): List<AreaLeg>? = split(areas, points, fuel, null)

    /** The stretches of [without] are the ones between the positions in [points], fuel stops included. */
    private fun split(areas: List<RoutingArea>, points: List<LatLon>, fuel: Set<Int>, without: Without?): List<AreaLeg>? {
        val along = fuel.filter { it in 1 until points.lastIndex }.sorted()
        if (along.isEmpty()) return split(areas, points, without)
        val others = points.indices.filter { it !in along }
        // Between two other stops: left out where it is left out on any of the stretches in between.
        val base = split(areas, others.map(points::get), without?.run { copy(stretches = stretches.mapTo(HashSet()) { (id, i) -> id to others.indexOfLast { it <= i } }) })
            ?: return split(areas, points, without)
        return withFuel(areas.associateBy { it.id }, base, points, others, along) ?: split(areas, points, without)
    }

    /**
     * Areas left out ([stretches]: the id of each with the position of the stop where the stretch starts), and what the
     * splits of one ride share: the ways found, as most stretches do not change from one to the next.
     */
    private data class Without(
        val stretches: Set<Pair<String, Int>>,
        val found: HashMap<List<Any>, Way> = HashMap(),
    )

    /** This close to a hidden junction it is not clear on which side of it a fuel stop is: the ride changes area at the stop. */
    const val CHANGE_KM = 40.0

    /** Puts the fuel stops [along] into the legs [base] of the ride without them; [others]: the position in [points] of each of its stops. */
    private fun withFuel(byId: Map<String, RoutingArea>, base: List<AreaLeg>, points: List<LatLon>, others: List<Int>, along: List<Int>): List<AreaLeg>? {
        val ride = others.map(points::get)
        val inLeg = List(base.size) { ArrayList<Int>() }
        // Between two stops in a row: the legs on the way from one to the other, and the fuel stops to place in them.
        for (gap in 0 until others.lastIndex) {
            val here = along.filter { it > others[gap] && it < others[gap + 1] }
            if (here.isEmpty()) continue
            val first = base.indexOfLast { !it.passesThrough && gap in it.first..it.last }
            val last = base.indexOfFirst { !it.passesThrough && gap + 1 in it.first..it.last }
            if (first < 0 || last < first) return null
            val placed = place(byId, base.subList(first, last + 1), points[others[gap]], points[others[gap + 1]], here.map(points::get)) ?: return null
            here.forEachIndexed { k, i -> inLeg[first + placed[k]] += i }
        }
        // Where the ride changes area at a fuel stop instead of at the junction, by the leg before the change.
        val changeAt = HashMap<Int, Int>()
        for (k in 0 until base.lastIndex) {
            val junction = base[k].after ?: continue
            val a = byId[base[k].area] ?: return null
            val b = byId[base[k + 1].area] ?: return null
            listOfNotNull(inLeg[k].lastOrNull(), inLeg[k + 1].firstOrNull())
                .filter { distanceKm(points[it], junction) <= CHANGE_KM && it !in changeAt.values && depth(a, b, points[it]) >= MIN_DEPTH_KM }
                .minByOrNull { distanceKm(points[it], junction) }
                ?.let { changeAt[k] = it }
        }
        return base.mapIndexed { k, leg ->
            val from = changeAt[k - 1]
            val to = changeAt[k]
            // The one where the area changes is in both legs, at the end of the first and at the start of the second.
            val mine = (inLeg[k] + listOfNotNull(from, to)).distinct().sorted()
            val own = if (leg.passesThrough) emptyList() else (leg.first..leg.last).map { others[it] }
            val held = (own + mine).sorted()
            val links = listOfNotNull(
                from?.let { points[it] to leg.before!! },
                to?.let { points[it] to leg.after!! },
            )
            // The corridor of the leg as it was, with its junctions, and the fuel stops in their place.
            val inside = (own + mine.filter { it != from && it != to }).sorted()
            val shift = if (leg.before != null) 1 else 0
            val data = DataPoints(
                listOfNotNull(leg.before) + inside.map(points::get) + listOfNotNull(leg.after),
                inside.indices.filter { inside[it] in along }.mapTo(LinkedHashSet()) { it + shift },
                links,
            )
            val start = held.firstOrNull() ?: others[leg.first]
            AreaLeg(
                leg.area, start, held.lastOrNull() ?: (start - 1),
                before = leg.before.takeIf { from == null },
                after = leg.after.takeIf { to == null },
                data = data,
            )
        }.takeIf { legs -> legs.all { it.points(points).size > 1 } }
    }

    /**
     * The leg of [legs] each of [fuel] is on, on the way [from]-[to]: in order, each in an area that
     * holds it, along the shortest line through them and the junctions. Null if there is no such way.
     */
    private fun place(byId: Map<String, RoutingArea>, legs: List<AreaLeg>, from: LatLon, to: LatLon, fuel: List<LatLon>): List<Int>? {
        // By leg reached and fuel stops passed: the shortest line so far, by the place it ends at, and the leg of each stop.
        class Line(val km: Double, val at: LatLon, val on: List<Int>)
        val holds = legs.map { leg -> fuel.map { byId[leg.area]?.covers(it) == true } }
        var lines = mapOf(0 to listOf(Line(0.0, from, emptyList())))
        for (k in legs.indices) {
            val here = HashMap<Int, List<Line>>()
            for (n in 0..fuel.size) {
                val come = lines[n].orEmpty()
                val passed = if (n > 0 && holds[k][n - 1]) here[n - 1].orEmpty().map { Line(it.km + distanceKm(it.at, fuel[n - 1]), fuel[n - 1], it.on + k) } else emptyList()
                // Two lines that end at the same place: only the shorter goes on.
                val best = (come + passed).groupBy { it.at }.values.map { l -> l.minBy { it.km } }
                if (best.isNotEmpty()) here[n] = best
            }
            if (k == legs.lastIndex) return here[fuel.size]?.minBy { it.km + distanceKm(it.at, to) }?.on
            // No junction: the ride changes area at a stop, which is the end of this way.
            val junction = legs[k].after ?: return null
            lines = here.mapValues { (_, l) -> l.minBy { it.km + distanceKm(it.at, junction) }.let { listOf(Line(it.km + distanceKm(it.at, junction), junction, it.on)) } }
        }
        return null
    }

    /** [sign]: the id and build of each area, so a list parsed again from the same index is the same key and no area outline is kept. */
    private class Split(val sign: List<Pair<String, String>>, val points: List<LatLon>, val legs: List<AreaLeg>?, val wide: Boolean)

    /** Replaced as a whole, never changed: callers on different threads at worst lose an entry. */
    private var recent: List<Split> = emptyList()
    private const val RECENT = 8

    /** How freely a junction is chosen (#1049): each next one only between two stops where the ones before it found no way. */
    internal enum class Reach(val onePiece: Boolean, val detourShare: Double) {
        /** On the piece of land of the stop, and little riding off the straight line. */
        NEAR(true, OVERLAP_DETOUR_SHARE),

        /** On any piece within [FERRY_KM]: the areas hold the ferries between their pieces (Apulia is in the Balkans for the one to Durres). */
        BY_FERRY(false, OVERLAP_DETOUR_SHARE),

        /** The long way round by land (the whole Adriatic, the Black Sea). */
        FAR(false, 3.0),
    }

    /** Two pieces of an area further apart than this have no ferry between them that takes a bike: Hawaii and Alaska are one area. */
    private const val FERRY_KM = 400.0

    /** The [legs] (null: no way), whether the search gave up for want of work left, so that "no way" is not proven, and
     * whether the way is a long one round ([Reach]). */
    private class Computed(val legs: List<AreaLeg>?, val gaveUp: Boolean = false, val wide: Boolean = false)

    private fun compute(areas: List<RoutingArea>, points: List<LatLon>, without: Without? = null): Computed {
        if (points.isEmpty()) return Computed(null)
        val held = points.map { p -> areas.filter { it.covers(p) } }
        if (held.any { it.isEmpty() }) return Computed(null)
        // All the junction searches of this ride, whatever the pair of stops: a long ride with many stops must not search for ever.
        var budget = Budget(MAX_SPLIT_SEARCHES)
        var gaveUp = false
        var widest = Reach.NEAR

        /** The ways looked for: the second time round most of them are the same. */
        val looked = HashMap<List<Any>, Way>()

        /** [area] is not to be used from the stop [i] to the next one. */
        fun out(area: RoutingArea, i: Int) = without != null && area.id to i in without.stretches

        fun way(a: RoutingArea, b: RoutingArea, e: Int, reach: Reach): Way {
            if (without == null) return looked.getOrPut(listOf(a.id, b.id, e, reach)) { search(areas, a, b, points[e], points[e + 1], budget, reach) }
            val left = areas.filter { !out(it, e) }
            val key = listOf(a.id, b.id, points[e], points[e + 1], left.map { it.id }, reach)
            return without.found[key] ?: search(left, a, b, points[e], points[e + 1], budget, reach).also { if (!it.gaveUp && !it.hurried) without.found[key] = it }
        }

        /** The last stop of the run that [area] holds from [start] on. */
        fun end(area: RoutingArea, start: Int): Int {
            var e = start
            while (e < points.lastIndex && area in held[e + 1] && !out(area, e)) e++
            return e
        }

        fun order(start: Int, choices: List<RoutingArea>) = choices.sortedWith(
            compareByDescending<RoutingArea> { end(it, start) }.thenBy { it.size }.thenBy { it.id },
        )

        // An area that cannot go on from a stop fails the same way whatever came before.
        val failed = HashSet<Pair<Int, String>>()

        fun from(start: Int, before: LatLon?, choices: List<RoutingArea>): List<AreaLeg>? {
            for (a in order(start, choices)) {
                if (!failed.add(start to a.id)) continue
                val e = end(a, start)
                if (e == points.lastIndex) return listOf(AreaLeg(a.id, start, e, before = before))
                if (out(a, e)) {
                    // It holds the stop but has no data from there on: another area that holds the stop goes on.
                    if (e == start && before == null) continue
                    val rest = from(e, null, held[e].filter { !out(it, e) }) ?: continue
                    return listOf(AreaLeg(a.id, start, e, before = before)) + rest
                }
                for (b in order(e + 1, held[e + 1].filter { !out(it, e) })) {
                    if (b.covers(points[e])) {
                        // The stop is in both areas: the ride changes area right there.
                        if (e == start && before == null) continue
                        val rest = from(e, null, listOf(b)) ?: continue
                        return listOf(AreaLeg(a.id, start, e, before = before)) + rest
                    }
                    // The long way round only between the two stops that need it: the rest of the ride stays as it is.
                    val way = Reach.entries.filter { it <= widest }.firstNotNullOfOrNull { reach ->
                        way(a, b, e, reach).also { if (it.gaveUp) gaveUp = true }.steps
                    } ?: continue
                    val rest = from(e + 1, way.last().second, listOf(b)) ?: continue
                    // The areas in between hold no stop: a leg of their own with its two junctions.
                    val middle = way.dropLast(1).mapIndexed { k, (c, j) ->
                        AreaLeg(c.id, e + 1, e, before = j, after = way[k + 1].second)
                    }
                    return listOf(AreaLeg(a.id, start, e, before = before, after = way.first().second)) + middle + rest
                }
            }
            return null
        }
        var legs = from(0, null, held[0])
        if (legs == null) {
            widest = Reach.entries.last()
            failed.clear()
            budget = Budget(MAX_SPLIT_SEARCHES)
            legs = from(0, null, held[0])
        }
        return Computed(legs, legs == null && gaveUp, legs != null && widest > Reach.NEAR)
    }

    /**
     * How many areas the ride may cross with no stop of its own in them (Milan - Munich: the
     * Alps; Bari - Tromso: Austria-Hungary, Germany, Nordics...).
     */
    const val MAX_BETWEEN = 8

    /** Spacing of the places tried for a junction in the overlap of two areas ([deepPlaces]): half of [DEEP_KM], so that a thin band is not missed. */
    private const val PLACE_STEP_KM = DEEP_KM / 2

    /** Most places tried in the overlap of one piece of an outline with one of the other: the step grows for a large overlap. */
    private const val MAX_PLACES = 2500

    /** Junction searches one [through] may spend: a ride with no way across must not search for ever. */
    const val MAX_SEARCHES = 600

    /** Junction searches all the [through] of one split may spend together, however many stops it has. */
    const val MAX_SPLIT_SEARCHES = 1500

    /** A junction off the line may add at most this much riding: the larger of [MIN_OVERLAP_DETOUR_KM] and this share of the straight line. */
    private const val OVERLAP_DETOUR_SHARE = 0.4
    const val MIN_OVERLAP_DETOUR_KM = 100.0

    /** A way across shorter by less than this is no better: the roads differ more than that from the straight lines. */
    private const val SAME_WAY_KM = 20.0

    /** How many areas more than the fewest a way may cross, and how much shorter it must be for that. */
    private const val MORE_AREAS = 2
    private const val MUCH_SHORTER_KM = 150.0
    private const val MUCH_SHORTER_SHARE = 0.08

    /** Junction searches spent on a shorter way once there is one, and the ones always left for the other stops of the ride. */
    private const val SHORTER_SEARCHES = 60
    private const val SPLIT_RESERVE = MAX_SPLIT_SEARCHES / 2

    /** On land only: a shallow junction on the line gives way to a deep one that adds at most this much riding. */
    private const val SHALLOW_SWAP_KM = 50.0

    /** A place deep inside two areas, and the piece of each outline it is on ([RoutingArea.ringOf]). */
    internal class Place(val at: LatLon, val ringA: Int, val ringB: Int)

    /** A way across: the areas entered with their junctions, and the length of the straight lines through them. */
    private class Steps(val km: Double, val steps: List<Pair<RoutingArea, LatLon>>)

    /** Junction searches left: shared by every [through] of one split. */
    internal class Budget(var left: Int)

    /** The way found by [search]: [steps] null when there is none; [gaveUp]: the search ran out of work, so that proves nothing.
     * [hurried]: the work left was for the other stops, so there may be a shorter way. */
    internal class Way(val steps: List<Pair<RoutingArea, LatLon>>?, val gaveUp: Boolean, val hurried: Boolean = false)

    /**
     * How the ride goes from area [a] (which holds [from]) to area [b] (which holds [to]) when the
     * two do not need to overlap: directly, or through areas in between (Paris is in the north of
     * France and Madrid in Iberia, with the south of France between them). Each element is the
     * area entered and the hidden junction where the ride enters it: the last is [b]. The fewest areas
     * in between win (none, then one...), among as many the shortest way; at most [MAX_BETWEEN] of them.
     * A junction is on the same piece of each outline as the stop or junction before it (a ride
     * does not leave Sardinia for the Alps by road), and off the straight line only when that adds
     * little riding. Gives up after [MAX_SEARCHES] searches. Null if none.
     */
    internal fun through(areas: List<RoutingArea>, a: RoutingArea, b: RoutingArea, from: LatLon, to: LatLon): List<Pair<RoutingArea, LatLon>>? =
        search(areas, a, b, from, to, Budget(MAX_SEARCHES)).steps

    /** [through] with the work shared by a whole split ([budget]) and the answer "gave up" told from "no way". */
    internal fun search(areas: List<RoutingArea>, a: RoutingArea, b: RoutingArea, from: LatLon, to: LatLon, budget: Budget, reach: Reach = Reach.NEAR): Way {
        // Junctions on land first (#959): two areas that overlap only over the sea (eastern Germany and the
        // Nordics meet in the Baltic) are no way across, another chain of areas may be. Only when none is
        // found are the outlines alone trusted again, and the route search moves what it can.
        // Far from the coast first (a small island off the coast is a port, not a junction), then
        // anywhere on land.
        for (margin in listOf(LAND_FAR_KM, LAND_MARGIN_KM)) {
            val way = searchWith(areas, a, b, from, to, budget, margin, reach)
            if (way.steps != null || way.gaveUp) return way
        }
        return searchWith(areas, a, b, from, to, budget, 0.0, reach)
    }

    private fun searchWith(areas: List<RoutingArea>, a: RoutingArea, b: RoutingArea, from: LatLon, to: LatLon, budget: Budget, landKm: Double, reach: Reach): Way {
        // No chain of areas touching each other leads from a to b: no search can find a way.
        if (!connected(areas, a, b)) return Way(null, false)
        val graph = neighbours(areas)
        val byId = areas.associateBy { it.id }
        // Areas of the list touch the ones the graph says; one that is not in the list is judged by its outline.
        fun touching(x: RoutingArea): List<RoutingArea> =
            if (x.id in byId) graph.of[x.id].orEmpty().mapNotNull(byId::get) else areas.filter { it.id != x.id && overlap(x, it) }
        fun adjacent(x: RoutingArea, y: RoutingArea) =
            if (x.id in byId && y.id in byId) y.id in graph.of[x.id].orEmpty() else overlap(x, y)

        // Found once per call: the junction of each step.
        val met = HashMap<Triple<String, String, LatLon>, List<LatLon>>()
        var searches = 0
        var gaveUp = false

        // A way was left out for its length or for want of work: "none" does not mean that there is none.
        var cut = false

        var hurried = false

        // The searches done when the first way across was found.
        var foundAt = -1

        /**
         * The junctions from [x] into [y] for a ride at [at]: the one on the line if there is one, then
         * the best one on each piece of [y] (they lead to different places on). Only on the piece of
         * [x] that holds [at], and, into the area of the destination, on the piece that holds it.
         */
        fun meets(x: RoutingArea, y: RoutingArea, at: LatLon): List<LatLon> {
            val key = Triple(x.id, y.id, at)
            met[key]?.let { return it }
            if (!adjacent(x, y)) return emptyList()
            if (foundAt >= 0 && (searches - foundAt >= SHORTER_SEARCHES || budget.left <= SPLIT_RESERVE)) {
                // There is a way already: the work left is for the other stops.
                cut = true
                if (searches - foundAt < SHORTER_SEARCHES) hurried = true
                return emptyList()
            }
            if (searches >= MAX_SEARCHES || budget.left <= 0) {
                gaveUp = true
                return emptyList()
            }
            searches++
            budget.left--
            val ringX = x.ringOf(at)
            val ringY = if (y.id == b.id) y.ringOf(to) else -2
            val here = distanceKm(at, to)
            val limit = maxOf(MIN_OVERLAP_DETOUR_KM, reach.detourShare * here)
            fun samePiece(area: RoutingArea, p: Int, q: Int) = p == q || !reach.onePiece && apartKm(area, p, q) <= FERRY_KM
            fun rightPiece(inX: Int, inY: Int) = samePiece(x, ringX, inX) && (ringY == -2 || samePiece(y, ringY, inY))
            BorderGates.only(x, y, at, to)
                ?.takeIf { rightPiece(x.ringOf(it), y.ringOf(it)) && distanceKm(at, it) + distanceKm(it, to) - here <= limit }
                ?.let { g -> return listOf(g).also { met[key] = it } }
            val found = junction(x, y, at, to, landKm)?.takeIf { rightPiece(x.ringOf(it), y.ringOf(it)) }
            // With the sea left out, a shallow place on the line gives way to a deep one near it, on the same piece too (#959).
            // Only where leaving the sea out changed the answer: the place on the line that was deep is at sea.
            val shallow = landKm > 0.0 && found != null && depth(x, y, found) < DEEP_KM && junction(x, y, at, to) != found
            val lineRing = if (shallow) -3 else found?.let(y::ringOf)
            val others = deepOf(x, y, landKm)
                .filter { rightPiece(it.ringA, it.ringB) && it.ringB != lineRing }
                .filter { distanceKm(at, it.at) + distanceKm(it.at, to) - here <= limit }
                .groupBy { it.ringB }
                .values.map { g -> g.minBy { distanceKm(at, it.at) + distanceKm(it.at, to) }.at }
                .sortedBy { distanceKm(at, it) + distanceKm(it, to) }
            val line = found.takeUnless { shallow && others.any { distanceKm(at, it) + distanceKm(it, to) - here <= SHALLOW_SWAP_KM } }
            return (listOfNotNull(line) + others).also { met[key] = it }
        }

        // What cannot go on from an area, on one piece of it, with this many areas left and these areas already used:
        // the closest to the destination it failed from. Reaching it again no closer fails again; closer may not.
        val dead = HashMap<Pair<Triple<String, Int, Int>, Set<String>>, Double>()

        /**
         * The shortest way on from [cur] at [at] with [left] more areas in between, shorter than [limit]; null if there
         * is none. Of ways as long as each other ([SAME_WAY_KM]) the one whose junction is nearest to [to].
         */
        fun go(cur: RoutingArea, at: LatLon, used: Set<String>, left: Int, limit: Double): Steps? {
            var tooLong = false
            meets(cur, b, at).firstOrNull()?.let { j ->
                val km = distanceKm(at, j) + distanceKm(j, to)
                if (km < limit) {
                    if (foundAt < 0) foundAt = searches
                    return Steps(km, listOf(b to j))
                }
                // Through an area in between it may be shorter.
                tooLong = true
                if (left == 0) cut = true
            }
            if (left == 0 || gaveUp) return null
            val state = Triple(cur.id, cur.ringOf(at), left) to used
            val here = distanceKm(at, to)
            dead[state]?.let { if (here >= it) return null }
            val next = touching(cur).filter { it.id != b.id && it.id !in used }
                .flatMap { c -> meets(cur, c, at).filter { distanceKm(it, to) < here }.map { c to it } }
                .sortedBy { (_, j) -> distanceKm(j, to) }
            var best: Steps? = null
            val cutBefore = cut
            cut = tooLong
            for ((c, j) in next) {
                val step = distanceKm(at, j)
                val most = best?.let { it.km - SAME_WAY_KM } ?: limit
                if (step + distanceKm(j, to) >= most) {
                    cut = true
                    continue
                }
                val rest = go(c, j, used + c.id, left - 1, most - step) ?: continue
                best = Steps(step + rest.km, listOf(c to j) + rest.steps)
            }
            if (best == null && !cut && !gaveUp) dead[state] = minOf(here, dead[state] ?: Double.MAX_VALUE)
            cut = cut || cutBefore
            return best
        }
        // The fewest areas in between first: every one is a leg routed, and a junction on the way. Among as many, the shortest way.
        // One or two areas more are worth it only for a much shorter way (#1049): New York - Los Angeles stays out of Canada.
        var best: Steps? = null
        var fewest = 0
        for (between in 0..MAX_BETWEEN) {
            val found = best
            if (found != null && between > fewest + MORE_AREAS) break
            val limit = found?.let { it.km - maxOf(MUCH_SHORTER_KM, MUCH_SHORTER_SHARE * it.km) } ?: Double.MAX_VALUE
            val way = go(a, from, setOf(a.id), between, limit)
            if (way != null) {
                if (found == null) fewest = between
                best = way
            }
            if (gaveUp) break
        }
        return best?.let { Way(it.steps, false, hurried) } ?: Way(null, gaveUp)
    }

    /** How far from a junction that failed ([AcrossRoute]) another one is looked for. */
    const val ALTERNATIVE_RADIUS_KM = 250.0

    /**
     * Alternatives are at least this far from each other and from the ones that failed: the same bay
     * would fail again (#937: the sea off the Riviera is wider than 8 km). Where the overlap is too
     * thin to hold enough places so far apart, the ones left are taken [ALTERNATIVE_MIN_SPACING_KM] apart.
     */
    const val ALTERNATIVE_SPACING_KM = 25.0
    const val ALTERNATIVE_MIN_SPACING_KM = 8.0

    /**
     * Other places for the junction between [a] and [b] when the engine could not place [around]
     * on a road (it is at sea: the outlines of areas include the sea): places at least [DEEP_KM]
     * inside both outlines, on the same piece of each as [around], the nearest first, spaced
     * [ALTERNATIVE_SPACING_KM] apart and away from every junction in [rejected].
     */
    fun alternatives(a: RoutingArea, b: RoutingArea, around: LatLon, rejected: List<LatLon>, max: Int = 12): List<LatLon> {
        val ringA = a.ringOf(around)
        val ringB = b.ringOf(around)
        val picked = ArrayList<LatLon>()
        // The ring filter comes before the choice of margin: places far from the coast on another piece do not count.
        val candidates = listOf(LAND_FAR_KM, LAND_MARGIN_KM, 0.0)
            .firstNotNullOfOrNull { m -> deepOf(a, b, m).filter { it.ringA == ringA && it.ringB == ringB }.takeIf { it.isNotEmpty() } }.orEmpty()
            .map { it.at to distanceKm(around, it.at) }
            .filter { (_, d) -> d <= ALTERNATIVE_RADIUS_KM }
            .sortedBy { it.second }
            .map { it.first }
        // Far apart first, so that a few tries leave a wide bay behind; then closer ones where the overlap is thin.
        for (spacing in listOf(ALTERNATIVE_SPACING_KM, ALTERNATIVE_MIN_SPACING_KM)) {
            for (p in candidates) {
                if (picked.size < max && (rejected + picked).none { distanceKm(it, p) < spacing }) picked += p
            }
        }
        return picked
    }

    /** [sign]: the id and build of each area, as for [Split]: no outline is kept. */
    private class Neighbours(val sign: Set<Pair<String, String>>, val of: Map<String, List<String>>)

    /** Replaced as a whole, never changed (like [recent]): the neighbours of the last list of areas asked about. */
    private var neighbours: Neighbours? = null

    /** Which areas of the list share ground with which, worked out once per list of areas. */
    private fun neighbours(areas: List<RoutingArea>): Neighbours {
        val sign = areas.mapTo(LinkedHashSet()) { it.id to it.release }
        // The ones of a longer list do for a part of it (#1027): who asks looks only at its own areas.
        return neighbours?.takeIf { it.sign.containsAll(sign) } ?: run {
            val of = HashMap<String, MutableList<String>>()
            for (i in areas.indices) for (k in i + 1 until areas.size) {
                if (overlap(areas[i], areas[k])) {
                    of.getOrPut(areas[i].id) { ArrayList() } += areas[k].id
                    of.getOrPut(areas[k].id) { ArrayList() } += areas[i].id
                }
            }
            Neighbours(sign, of).also { neighbours = it }
        }
    }

    /** The places deep in both areas, kept between calls: a ride is split more than once, and the same pairs come up again. */
    private class DeepCache(val of: Map<List<String>, List<Place>>)

    /** Replaced as a whole, never changed: callers on different threads at worst lose an entry. */
    private var deepCache = DeepCache(emptyMap())
    private const val DEEP_CACHED = 400

    private fun deepOf(x: RoutingArea, y: RoutingArea, landKm: Double): List<Place> {
        val key = listOf(x.id, x.release, y.id, y.release, landKm.toString())
        deepCache.of[key]?.let { return it }
        val places = deepPlaces(x, y, landKm)
        val old = deepCache.of
        deepCache = DeepCache((if (old.size >= DEEP_CACHED) emptyMap() else old) + (key to places))
        return places
    }

    /**
     * Whether [b] can be reached from [a] through at most [MAX_BETWEEN] areas in between, each one
     * overlapping the next ([overlap]): a ride cannot cross from Italy to Malta when no area of the
     * list is in between, and Bari - New York is too many areas away. Never too strict: a junction
     * needs a place inside both outlines, so where this says no, [through] would search all its
     * junctions in vain. The neighbours are worked out once per list of areas.
     */
    internal fun connected(areas: List<RoutingArea>, a: RoutingArea, b: RoutingArea): Boolean {
        val n = neighbours(areas)
        // An area not in the list is not ruled out: through works on what it is given.
        if (areas.none { it.id == a.id } || areas.none { it.id == b.id }) return true
        var layer = listOf(a.id)
        val seen = hashSetOf(a.id)
        val ids = areas.mapTo(HashSet()) { it.id }
        repeat(MAX_BETWEEN + 1) {
            if (b.id in layer) return true
            layer = layer.flatMap { n.of[it].orEmpty() }.filter { it in ids && seen.add(it) }
        }
        return b.id in layer
    }

    /**
     * Whether the outlines of [x] and [y] share any ground: a corner of one inside the other, or
     * two edges crossing. Areas with no outline count by their boxes.
     */
    private fun overlap(x: RoutingArea, y: RoutingArea): Boolean {
        if (!boxesMeet(x, y)) return false
        if (!x.hasOutline || !y.hasOutline) return true
        for (r in x.outline) for (q in y.outline) {
            if (r.minLat > q.maxLat || q.minLat > r.maxLat || r.minLon > q.maxLon || q.minLon > r.maxLon) continue
            if (r.lats.indices.any { i -> q.contains(LatLon(r.lats[i], r.lons[i])) } ||
                q.lats.indices.any { i -> r.contains(LatLon(q.lats[i], q.lons[i])) }
            ) return true
            if (edgesCross(r, q)) return true
        }
        return false
    }

    private fun edgesCross(r: RoutingArea.Ring, q: RoutingArea.Ring): Boolean {
        var j = r.lats.lastIndex
        for (i in r.lats.indices) {
            val ay = r.lats[j]; val ax = r.lons[j]; val by = r.lats[i]; val bx = r.lons[i]
            j = i
            if (maxOf(ay, by) < q.minLat || minOf(ay, by) > q.maxLat || maxOf(ax, bx) < q.minLon || minOf(ax, bx) > q.maxLon) continue
            var l = q.lats.lastIndex
            for (k in q.lats.indices) {
                val cy = q.lats[l]; val cx = q.lons[l]; val dy = q.lats[k]; val dx = q.lons[k]
                l = k
                val d1 = side(ax, ay, bx, by, cx, cy)
                val d2 = side(ax, ay, bx, by, dx, dy)
                val d3 = side(cx, cy, dx, dy, ax, ay)
                val d4 = side(cx, cy, dx, dy, bx, by)
                if (d1 * d2 < 0 && d3 * d4 < 0) return true
            }
        }
        return false
    }

    private fun side(ax: Double, ay: Double, bx: Double, by: Double, px: Double, py: Double) =
        (bx - ax) * (py - ay) - (by - ay) * (px - ax)

    private fun boxesMeet(a: RoutingArea, b: RoutingArea) =
        a.bbox[0] <= b.bbox[2] && b.bbox[0] <= a.bbox[2] && a.bbox[1] <= b.bbox[3] && b.bbox[1] <= a.bbox[3]

    /**
     * Places at least [DEEP_KM] inside both [a] and [b], on a grid over where the boxes of their
     * pieces meet (not the box of the whole area: Alaska and Hawaii have one as wide as the world),
     * spaced [PLACE_STEP_KM] or more: the ride between two stops far apart may pass from one area
     * to the next nowhere near the straight line between them (Bari - Madrid: the line is at sea,
     * Italy meets France in the Alps). Where the two overlap only in a thin band, with no place
     * that deep, the places at least [MIN_DEPTH_KM] inside both.
     */
    internal fun deepPlaces(a: RoutingArea, b: RoutingArea, landKm: Double = 0.0): List<Place> {
        if (!boxesMeet(a, b)) return emptyList()
        val deep = LinkedHashMap<LatLon, Place>()
        val shallow = LinkedHashMap<LatLon, Place>()
        for (x in pieceBoxes(a)) for (y in pieceBoxes(b)) {
            val west = maxOf(x[0], y[0])
            val east = minOf(x[2], y[2])
            val south = maxOf(x[1], y[1])
            val north = minOf(x[3], y[3])
            if (west > east || south > north) continue
            val wKm = (east - west) * KM_PER_DEG_LON * cos((south + north) / 2 * PI / 180)
            val hKm = (north - south) * KM_PER_DEG_LAT
            var step = PLACE_STEP_KM
            val wanted = (wKm / step).coerceAtLeast(1.0) * (hKm / step).coerceAtLeast(1.0)
            if (wanted > MAX_PLACES) step *= kotlin.math.sqrt(wanted / MAX_PLACES)
            val cols = ceil(wKm / step).toInt().coerceAtLeast(1)
            val rows = ceil(hKm / step).toInt().coerceAtLeast(1)
            for (i in 0 until rows) for (k in 0 until cols) {
                val p = LatLon(south + (north - south) * (i + 0.5) / rows, west + (east - west) * (k + 0.5) / cols)
                if (p in deep || p in shallow) continue
                val d = depth(a, b, p)
                if (d >= MIN_DEPTH_KM && (landKm == 0.0 || onLand(p, landKm))) (if (d >= DEEP_KM) deep else shallow)[p] = Place(p, a.ringOf(p), b.ringOf(p))
            }
        }
        return (if (deep.isNotEmpty()) deep else shallow).values.toList()
    }

    /** The pieces of an area by [RoutingArea.ringOf]: the ones across the antimeridian are one. */
    private fun piece(a: RoutingArea, ring: Int): List<RoutingArea.Ring> =
        if (ring == a.outline.size) a.outline.filter { it.touchesAntimeridian } else listOfNotNull(a.outline.getOrNull(ring))

    /** How far apart two pieces of [a] are, from the corners of one to the edges of the other. Far when one is not known. */
    private fun apartKm(a: RoutingArea, p: Int, q: Int): Double {
        val key = listOf(a.id, a.release, minOf(p, q), maxOf(p, q))
        apart[key]?.let { return it }
        fun from(x: List<RoutingArea.Ring>, y: List<RoutingArea.Ring>): Double {
            val edges = RoutingArea(a.id, a.name, a.release, a.bbox, y)
            return x.minOfOrNull { r -> r.lats.indices.minOf { i -> edgeKm(edges, LatLon(r.lats[i], r.lons[i])) } } ?: Double.MAX_VALUE
        }
        val x = piece(a, p)
        val y = piece(a, q)
        val km = if (x.isEmpty() || y.isEmpty()) Double.MAX_VALUE else minOf(from(x, y), from(y, x))
        apart = (if (apart.size >= DEEP_CACHED) emptyMap() else apart) + (key to km)
        return km
    }

    /** Replaced as a whole, never changed (like [deepCache]). */
    private var apart: Map<List<Any>, Double> = emptyMap()

    /** The boxes of the pieces of the outline (west, south, east, north); the box of the area if it has none. */
    private fun pieceBoxes(a: RoutingArea): List<DoubleArray> =
        if (a.hasOutline) a.outline.map { doubleArrayOf(it.minLon, it.minLat, it.maxLon, it.maxLat) } else listOf(a.bbox.toDoubleArray())

    /**
     * Where the ride passes from area [a] (which holds [from]) into area [b] (which holds [to]):
     * a place inside both outlines, near the straight line between the two stops. On the line,
     * the first place (from [from]'s side) at least [DEEP_KM] inside both. If there is none,
     * places to the side of it, up to the largest of [SIDE_KM]: the shortest detour among those
     * deep enough. Where the line crosses the overlap only where it is thin (on a coast: Lisbon -
     * Bordeaux passes the Pyrenees by the sea, #661), the deepest place on the line is kept unless
     * a deep one costs at most [MAX_DETOUR_KM] more. Otherwise the deepest place found. Null when
     * the two areas have no overlap there at least [MIN_DEPTH_KM] deep.
     */
    fun junction(a: RoutingArea, b: RoutingArea, from: LatLon, to: LatLon, landKm: Double = 0.0): LatLon? {
        val km = distanceKm(from, to)
        val n = ceil(km / STEP_KM).toInt().coerceIn(1, MAX_SAMPLES)
        var best: LatLon? = null
        var bestDepth = 0.0
        for (i in 0..n) {
            val p = along(from, to, i.toDouble() / n, 0.0)
            val d = depth(a, b, p).takeIf { it < MIN_DEPTH_KM || landKm == 0.0 || onLand(p, landKm) } ?: 0.0
            if (d >= DEEP_KM) return p
            if (d >= MIN_DEPTH_KM && d > bestDepth) {
                best = p
                bestDepth = d
            }
        }
        val onLine = best
        val m = ceil(km / SIDE_STEP_KM).toInt().coerceIn(1, MAX_SAMPLES)
        var deep: LatLon? = null
        var deepDetour = if (onLine != null) MAX_DETOUR_KM else Double.MAX_VALUE
        for (side in SIDE_KM) for (sign in listOf(1.0, -1.0)) for (i in 0..m) {
            val p = along(from, to, i.toDouble() / m, sign * side)
            val d = depth(a, b, p).takeIf { it < MIN_DEPTH_KM || landKm == 0.0 || onLand(p, landKm) } ?: 0.0
            if (d < MIN_DEPTH_KM) continue
            val detour = distanceKm(from, p) + distanceKm(p, to) - km
            if (d >= DEEP_KM) {
                if (detour <= deepDetour) {
                    deep = p
                    deepDetour = detour
                }
            } else if (onLine == null && d > bestDepth) {
                best = p
                bestDepth = d
            }
        }
        return deep ?: best
    }

    /** A junction is on land when this far from the coast on every side: the country outlines are coarse (about 500 m). */
    const val LAND_MARGIN_KM = 2.0

    /** The first choice: a small island (Fehmarn, Rugen) is a port for a ferry, not a place to change area. */
    const val LAND_FAR_KM = 8.0

    /**
     * Whether [p] is on land, with [marginKm] to spare on every side, by the country outlines
     * ([Countries.onLand]): the outline of a routing area includes the sea next to the coast (#959).
     */
    internal fun onLand(p: LatLon, marginKm: Double = LAND_MARGIN_KM): Boolean {
        val dLat = marginKm / KM_PER_DEG_LAT
        val dLon = marginKm / (KM_PER_DEG_LON * cos(p.lat * PI / 180).coerceAtLeast(0.01))
        return Countries.onLand(p) &&
            Countries.onLand(LatLon(p.lat + dLat, p.lon)) &&
            Countries.onLand(LatLon(p.lat - dLat, p.lon)) &&
            Countries.onLand(LatLon(p.lat, p.lon + dLon)) &&
            Countries.onLand(LatLon(p.lat, p.lon - dLon))
    }

    /** How far [p] is inside both areas, in km: 0 when it is outside either. */
    internal fun depth(a: RoutingArea, b: RoutingArea, p: LatLon): Double {
        if (!a.covers(p) || !b.covers(p)) return 0.0
        return min(edgeKm(a, p), edgeKm(b, p))
    }

    /** Distance in km from [p] to the nearest edge of the area's outline (its box if it has none). */
    internal fun edgeKm(area: RoutingArea, p: LatLon): Double {
        val kx = KM_PER_DEG_LON * cos(p.lat * PI / 180)
        val ky = KM_PER_DEG_LAT
        if (!area.hasOutline) {
            val box = area.bbox
            return minOf((p.lon - box[0]) * kx, (box[2] - p.lon) * kx, (p.lat - box[1]) * ky, (box[3] - p.lat) * ky)
        }
        var best = Double.MAX_VALUE
        for (r in area.outline) {
            // A ring whose box is further than the best edge so far cannot hold a closer edge.
            val dx = maxOf(r.minLon - p.lon, 0.0, p.lon - r.maxLon) * kx
            val dy = maxOf(r.minLat - p.lat, 0.0, p.lat - r.maxLat) * ky
            if (hypot(dx, dy) >= best) continue
            var j = r.lats.lastIndex
            for (i in r.lats.indices) {
                val d = segmentKm(
                    (r.lons[j] - p.lon) * kx, (r.lats[j] - p.lat) * ky,
                    (r.lons[i] - p.lon) * kx, (r.lats[i] - p.lat) * ky,
                )
                if (d < best) best = d
                j = i
            }
        }
        return best
    }

    /** Distance from the origin to the segment a-b, on a local plane in km. */
    private fun segmentKm(ax: Double, ay: Double, bx: Double, by: Double): Double {
        val dx = bx - ax
        val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else ((-ax * dx - ay * dy) / len2).coerceIn(0.0, 1.0)
        return hypot(ax + t * dx, ay + t * dy)
    }

    /**
     * The place at share [t] of the straight line [from]-[to], moved [sideKm] to its left
     * (negative: to its right), on a local plane: accurate enough for tens of km.
     */
    internal fun along(from: LatLon, to: LatLon, t: Double, sideKm: Double): LatLon {
        val lat = from.lat + (to.lat - from.lat) * t
        val lon = from.lon + (to.lon - from.lon) * t
        if (sideKm == 0.0) return LatLon(lat, lon)
        val kx = KM_PER_DEG_LON * cos(lat * PI / 180)
        val ky = KM_PER_DEG_LAT
        val ex = (to.lon - from.lon) * kx
        val ey = (to.lat - from.lat) * ky
        val len = hypot(ex, ey)
        // Left of the direction of travel; a line of no length has no side: east.
        val (nx, ny) = if (len == 0.0) 1.0 to 0.0 else -ey / len to ex / len
        return LatLon(
            (lat + sideKm * ny / ky).coerceIn(-90.0, 90.0),
            (lon + sideKm * nx / kx).coerceIn(-180.0, 180.0),
        )
    }

    private const val KM_PER_DEG_LAT = 110.57
    private const val KM_PER_DEG_LON = 111.32

    /** Degrees the ride turns from [before] to [next], positive to the right, from -180 to 180; null when it cannot be told. */
    private fun turnBetween(before: List<LatLon>, next: List<LatLon>): Double? {
        val end = before.lastOrNull() ?: return null
        val start = next.firstOrNull() ?: return null
        // Some metres away: the last piece of a road snapped to a point can be very short.
        val from = before.lastOrNull { distanceKm(it, end) >= TURN_LOOK_KM } ?: before.first()
        val to = next.firstOrNull { distanceKm(it, start) >= TURN_LOOK_KM } ?: next.last()
        if (from == end || to == start) return null
        return (RouteLine.bearing(start, to) - RouteLine.bearing(from, end) + 540) % 360 - 180
    }

    private const val TURN_LOOK_KM = 0.02

    /** Low: a fork where both branches have the same name is said too. A bend taken for one only costs an instruction too many. */
    private const val TURN_DEG = 20.0

    /** Valhalla's maneuver types for the start of a leg (start, start right, start left). */
    private val DEPARTURES = setOf(1, 2, 3)

    /**
     * Joins the routes of the legs ([parts], in order) into one route. Each part starts where the
     * previous one ended: that point appears once. At a hidden junction (a leg with
     * [AreaLeg.after]) the arrival and the next departure are no maneuvers of the rider: the
     * arrival is dropped and the departure joins the maneuver before it, so the rider hears
     * nothing there. At a stop shared by two legs both stay, as at any stop of a route. A point of
     * [stops] that the ride only passes through is no stop (#1029): one time for the two legs, and no
     * arrival (#1038: the arrivals are the stops, one each). Where the ride goes straight on along the same road nothing is
     * said. Otherwise the departure of the next leg becomes the turn: the engines know nothing of a turn between two areas.
     * Maneuver indices, speed limits and unpaved stretches move onto the joined line.
     */
    fun join(
        parts: List<ValhallaRoute.Result>,
        legs: List<AreaLeg>,
        stops: List<Stop> = emptyList(),
        /** The words for a turn between two areas and the street it leads to; without them the departure's own ("Drive east on Via Roma."). */
        turnText: (TurnSign, String?) -> String? = { _, _ -> null },
    ): ValhallaRoute.Result {
        require(parts.size == legs.size && parts.isNotEmpty()) { "One route per leg" }

        /** The change after leg [k] is at a point the ride passes through, not at a stop. */
        fun passing(k: Int) = legs[k].after == null && legs[k].last in 1 until stops.lastIndex && stops[legs[k].last].kind != Stop.Kind.STOP

        /** Nothing to say to the rider where leg [k] ends. */
        fun goesOn(k: Int): Boolean {
            if (legs[k].after != null) return true
            if (!passing(k)) return false
            val before = parts[k].maneuvers.lastOrNull { !it.isArrival }?.streets.orEmpty()
            val next = parts[k + 1].maneuvers.firstOrNull()?.streets.orEmpty()
            return before.any(next::contains) && abs(turnBetween(parts[k].shape, parts[k + 1].shape) ?: 0.0) <= TURN_DEG
        }
        if (parts.size == 1) return parts[0]
        val shape = ArrayList<LatLon>()
        val maneuvers = ArrayList<Maneuver>()
        val limits = ArrayList<SpeedLimit>()
        val rough = ArrayList<RoughStretch>()
        val motorroads = ArrayList<BanStretch>()
        val tolls = ArrayList<TollStretch>()
        // Per-leg times (#83): a hidden junction is a "break" for the engine but not a stop of
        // the ride, so the leg that ends there and the one that starts there are one leg.
        val legSeconds = ArrayList<Double>()
        var legsTimed = true
        var alongM = 0.0
        parts.forEachIndexed { i, part ->
            val same = shape.isNotEmpty() && part.shape.isNotEmpty() && shape.last() == part.shape.first()
            val base = if (same) shape.lastIndex else shape.size
            var startM = alongM
            part.shape.forEachIndexed { k, p ->
                if (k == 0 && same) return@forEachIndexed
                if (shape.isNotEmpty()) alongM += distanceKm(shape.last(), p) * 1000
                shape += p
                if (k == 0) startM = alongM
            }
            var mine = part.maneuvers.map { it.copy(beginIndex = it.beginIndex + base, endIndex = it.endIndex + base) }
            if (i < parts.lastIndex && (goesOn(i) || passing(i)) && mine.lastOrNull()?.isArrival == true) mine = mine.dropLast(1)
            val start = mine.firstOrNull()
            if (i > 0 && goesOn(i - 1) && start != null && start.type in DEPARTURES && maneuvers.isNotEmpty()) {
                val last = maneuvers.last()
                maneuvers[maneuvers.lastIndex] = last.copy(
                    endIndex = start.endIndex,
                    km = last.km + start.km,
                    seconds = last.seconds + start.seconds,
                    // Written by the engine for the arrival that is gone: "then you will arrive", "continue for 3 kilometers".
                    // Empty: the app says how far to go on, with the distance to the next turn.
                    verbalPre = null,
                    verbalPost = last.verbalPost?.let { "" },
                )
                mine = mine.drop(1)
            } else if (i > 0 && passing(i - 1) && start != null && start.type in DEPARTURES) {
                val type = Maneuver.turnType(turnBetween(parts[i - 1].shape, part.shape) ?: 0.0)
                val text = turnText(TurnSign.of(type), start.streets.firstOrNull())
                val turn = if (text == null) start.copy(type = type) else start.copy(type = type, instruction = text, verbalAlert = text, verbalPre = text)
                mine = listOf(turn) + mine.drop(1)
                // "Then you will arrive": nobody arrives there.
                maneuvers.lastOrNull()?.let { maneuvers[maneuvers.lastIndex] = it.copy(verbalPre = null) }
            }
            maneuvers += mine
            part.speedLimits.stretches.mapTo(limits) { it.copy(fromM = it.fromM + startM, toM = it.toM + startM) }
            part.surfaces.stretches.mapTo(rough) { it.copy(fromM = it.fromM + startM, toM = it.toM + startM) }
            part.motorroads.mapTo(motorroads) { it.copy(fromM = it.fromM + startM, toM = it.toM + startM) }
            part.tolls.stretches.mapTo(tolls) { it.copy(fromM = it.fromM + startM, toM = it.toM + startM) }
            if (part.legSeconds.isEmpty()) legsTimed = false
            part.legSeconds.forEachIndexed { k, t ->
                if (k == 0 && i > 0 && (legs[i - 1].after != null || passing(i - 1)) && legSeconds.isNotEmpty()) {
                    legSeconds[legSeconds.lastIndex] = legSeconds.last() + t
                } else {
                    legSeconds += t
                }
            }
        }
        return ValhallaRoute.Result(
            shape = shape,
            km = parts.sumOf { it.km },
            seconds = parts.sumOf { it.seconds },
            maneuvers = maneuvers,
            speedLimits = SpeedLimits.of(limits),
            surfaces = RoadSurfaces.of(rough),
            motorroads = motorroads,
            tolls = RoadTolls.of(tolls),
            legSeconds = if (legsTimed) legSeconds else emptyList(),
            roadsWalked = parts.all { it.roadsWalked },
            cost = parts.sumOf { it.cost ?: Double.NaN }.takeUnless { it.isNaN() },
        )
    }

    /**
     * What to download for a ride across areas: the cells of each leg in its own area (an area
     * met twice gets the packs of both legs). Null when the ride stays in one area, cannot be
     * split, or a leg leaves its area's published cells. [index]: every area there is, also the ones not in [published].
     */
    fun plan(
        published: List<PublishedArea>, local: List<LocalArea>, points: List<LatLon>, deferDetails: Boolean = false, fuel: Set<Int> = emptySet(),
        onRoad: Set<LatLon> = emptySet(), index: List<RoutingArea> = published.map { it.area },
    ): AreasDownload? {
        val legs = splitPart(published.map { it.area }, points, fuel, index)?.takeIf { it.size > 1 } ?: return null
        val parts = LinkedHashMap<String, CellsDownload>()
        for (leg in legs) {
            val p = published.first { it.area.id == leg.area }
            val mine = local.firstOrNull { it.id == leg.area }
            val d = CellsDownload.plan(p.cells, mine?.cells, mine?.installed.orEmpty(), leg.dataPoints(points), deferDetails, onRoad)
                ?.copy(area = p.area.id, release = p.area.release) ?: return null
            parts[leg.area] = parts[leg.area]?.let { it.copy(packs = (it.packs + d.packs).distinctBy { pack -> pack.id }) } ?: d
        }
        return AreasDownload(parts.values.toList(), legs, published.filter { p -> legs.any { it.area == p.area.id } }.associate { it.area.id to it.area.name })
    }

    /**
     * The data on the phone that routes a ride across areas with no download: each leg inside an
     * area whose cells are already there. Null if the ride stays in one area or a leg misses cells.
     * [around]: when an area on the shortest way misses cells the ride goes round it, if the others can (#1024):
     * only on the stretches between two stops where it misses them, as it may be the only one with the data of another (#1027).
     * [mainRoads]: see [CellsDownload.coveredLocally].
     */
    fun local(
        areas: List<RoutingArea>, local: List<LocalArea>, points: List<LatLon>, deferDetails: Boolean = false, fuel: Set<Int> = emptySet(),
        onRoad: Set<LatLon> = emptySet(), around: Boolean = false, mainRoads: Boolean = false,
    ): RoutingData.Across? {
        val withData = areas.filter { a -> local.any { it.id == a.id && it.cells != null } }
        val byId = local.associateBy { it.id }
        fun covered(area: String, data: DataPoints) = byId.getValue(area).let { CellsDownload.coveredLocally(it.cells, it.installed, data, deferDetails, onRoad, mainRoads) }
        /** The stretches with missing cells, and the areas that miss them there, in the order of the ride. */
        fun blame(legs: List<AreaLeg>): Map<IntRange, List<String>> {
            val by = LinkedHashMap<IntRange, MutableList<String>>()
            for (leg in legs) {
                val stretches = stretches(leg, points, fuel)
                // All of them when each one alone has its cells: together they need more.
                val bad = stretches.filter { (_, data) -> !covered(leg.area, data) }.ifEmpty { stretches }
                for ((at, _) in bad) by.getOrPut(at) { ArrayList() } += leg.area
            }
            return by
        }

        // The ways already found serve both searches below: most stretches are the same.
        val found = HashMap<List<Any>, Way>()

        /** The ways across, each time without the area that [leaveOut] says, until one has all its cells. */
        fun search(leaveOut: (missing: List<AreaLeg>, without: Without) -> Set<Pair<String, Int>>): RoutingData.Across? {
            // The last resort is the way the data on the phone allows, however long.
            var legs = (if (around) split(withData, points, fuel) else splitPart(withData, points, fuel, areas)) ?: return null
            var without = Without(emptySet(), found)
            while (true) {
                val missing = legs.filter { !covered(it.area, it.dataPoints(points)) }
                if (missing.isEmpty()) {
                    if (legs.size == 1) return null
                    return RoutingData.Across(legs.map { RoutingData.Across.Part(RoutingData.Cells(byId.getValue(it.area).cells!!, it.area), it) })
                }
                if (!around) return null
                val more = leaveOut(missing, without)
                // Every way round leaves out at least one more area on a stretch, so this ends.
                if (without.stretches.containsAll(more)) return null
                without = without.copy(stretches = without.stretches + more)
                legs = split(withData, points, fuel, without) ?: return null
            }
        }
        val byStretch = search { missing, without ->
            blame(missing).flatMapTo(HashSet()) { (at, ids) ->
                // One area at a time, as the junctions of the others move with the next way: the first one that is not alone
                // in holding a stop of the stretch, since without that one there is no way at all.
                fun alone(id: String) = listOf(at.first, at.last + 1).any { i ->
                    withData.none { it.id != id && it.id to at.first !in without.stretches && it.covers(points[i]) }
                }
                val out = ids.firstOrNull { !alone(it) } ?: ids.first()
                at.map { out to it }
            }
        }
        if (byStretch != null || !around) return byStretch
        // Which area to leave out first is a guess: the other one, a whole area at a time (#1024), finds some more ways.
        return search { missing, _ -> points.indices.mapTo(HashSet()) { missing.first().area to it } }
    }

    /** The stretches [leg] is on, from a stop that is not in [fuel] to the next: the positions in [points] from its start to before its end, and its data in the area. */
    private fun stretches(leg: AreaLeg, points: List<LatLon>, fuel: Set<Int>): List<Pair<IntRange, DataPoints>> {
        val others = points.indices.filter { it == 0 || it == points.lastIndex || it !in fuel }
        // The fuel stops where the ride changes area, each with the junction it took the place of.
        val start = leg.data?.links?.firstOrNull()?.takeIf { leg.before == null && leg.first !in others }
        val end = leg.data?.links?.lastOrNull()?.takeIf { leg.after == null && leg.last !in others }
        return others.zipWithNext().mapNotNull { (from, to) ->
            // Its own points on this stretch, with the junction where it comes in after the start or goes out before the end.
            // At a fuel stop the stretch still goes to the junction, and the stop is only a link, as in the data of the leg.
            val comesIn = leg.first in (from + 1)..to
            val goesOut = leg.last in from until to
            val own = (maxOf(from, leg.first)..minOf(to, leg.last)).filter { !(comesIn && start != null && it == leg.first) && !(goesOut && end != null && it == leg.last) }
            val before = (start?.second ?: leg.before).takeIf { comesIn }
            val after = (end?.second ?: leg.after).takeIf { goesOut }
            val mine = listOfNotNull(before) + own.map(points::get) + listOfNotNull(after)
            if (mine.size < 2) return@mapNotNull null
            val shift = if (before != null) 1 else 0
            val links = listOfNotNull(start.takeIf { comesIn }, end.takeIf { goesOut })
            (from until to) to DataPoints(mine, own.indices.filter { own[it] != from && own[it] != to }.map { it + shift }.filterTo(LinkedHashSet()) { it in 1 until mine.lastIndex }, links)
        }
    }
}

/**
 * The download for a ride across areas (#14): one [CellsDownload] per area, each into its own
 * folder, and the legs to route once the data is there.
 */
data class AreasDownload(
    val parts: List<CellsDownload>,
    val legs: List<AreaLeg>,
    /** Area id to its name, for the list the rider sees before downloading (#664). */
    val names: Map<String, String> = emptyMap(),
) : DataDownload {
    /** The areas of the ride with what each one downloads ([AreaShare.bytes] 0: already on the phone). */
    val shares: List<AreaShare> get() = parts.map { AreaShare(it.area, names[it.area] ?: it.area, it.bytes) }

    override val bytes: Long get() = parts.sumOf { it.bytes }
    override val tileBytes: Long get() = parts.sumOf { it.tileBytes }

    /** Everything is already on the phone. */
    val ready: Boolean get() = parts.all { it.packs.isEmpty() }

    /** The data to route the ride with, once downloaded. */
    val data: RoutingData.Across
        get() = RoutingData.Across(
            legs.map { leg ->
                val part = parts.first { it.area == leg.area }
                RoutingData.Across.Part(RoutingData.Cells(part.cells, part.area), leg)
            },
        )
}

/** One area of a ride that crosses several (#664): its id, the name from the index and the size of its download. */
data class AreaShare(val id: String, val name: String, val bytes: Long) {
    val onPhone: Boolean get() = bytes == 0L
}
