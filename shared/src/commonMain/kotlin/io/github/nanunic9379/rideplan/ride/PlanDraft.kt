package io.github.nanunic9379.rideplan.ride

/**
 * A ride being planned on the map from scratch (#33). The first tap sets the start, each further
 * tap adds the next stop at the end. Every change can be undone, one step at a time.
 *
 * Map taps stay unnamed; geocoded places keep their labels aligned with the points. The stop
 * kinds follow the import rules: start and finish are stops, the points in between pass through.
 */
data class PlanDraft(
    val points: List<LatLon> = emptyList(),
    /** Names returned by place search, aligned with [points]. */
    val placeNames: List<String?> = emptyList(),
    /** The name typed in the sheet; applied when the ride is saved. */
    val name: String = "",
    /** Earlier versions of [points], last = the one before the current. */
    private val history: List<Snapshot> = emptyList(),
    /** The bike chosen for this ride (#102), see [Ride.bikeId]; null = the default bike. */
    val bikeId: String? = null,
    /**
     * Waypoints placed by the loop generator (#168): the road only passes near them
     * ([Stop.Kind.PASS]), they are not places the rider chose.
     */
    val passing: Set<LatLon> = emptySet(),
    /**
     * The only point is the destination of a quick trip that could not find the rider (#170): the
     * next point set (a tap, a search result, "My position") becomes the start, before it.
     */
    val awaitingStart: Boolean = false,
    /** "Stop here" (true) or "Ride through" (false) as the rider chose for a point (#1002); the others keep the usual kind. */
    val stopHere: Map<LatLon, Boolean> = emptyMap(),
) {
    data class Snapshot(
        val points: List<LatLon>, val placeNames: List<String?>, val passing: Set<LatLon> = emptySet(), val stopHere: Map<LatLon, Boolean> = emptyMap(),
    )
    val canUndo: Boolean get() = history.isNotEmpty()

    /** A route needs a start and at least one more stop. */
    val canFinish: Boolean get() = points.size >= 2

    /** Already back at the start. */
    val isRoundTrip: Boolean get() = points.size >= 3 && points.first() == points.last()

    /** "Round trip" makes sense once the ride goes somewhere and does not come back yet. */
    val canRoundTrip: Boolean get() = points.size >= 2 && points.first() != points.last()

    /** A tap on the map: the start, then the next stop. Tapping the last point again does nothing. */
    fun withTap(point: LatLon): PlanDraft =
        if (points.lastOrNull() == point) this
        else if (awaitingStart && points.size == 1) changed(listOf(point) + points, listOf<String?>(null) + normalizedNames())
        else changed(points + point, normalizedNames() + null)

    /** Adds a geocoded place as the start or next stop. */
    fun withPlace(name: String, point: LatLon): PlanDraft {
        if (points.lastOrNull() == point) return this
        val clean = name.trim().take(MAX_NAME).ifBlank { null }
        return if (awaitingStart && points.size == 1) changed(listOf(point) + points, listOf(clean) + normalizedNames())
        else changed(points + point, normalizedNames() + clean)
    }

    /**
     * A place found by name (#90): put where it adds the shortest detour, between two stops or
     * after the last one. A round trip keeps its finish last. With fewer than two stops it is
     * simply the next one, like [withPlace].
     */
    fun withPlaceAtBest(name: String, point: LatLon): PlanDraft {
        if (points.size < 2) return withPlace(name, point)
        if (point in points) return this
        val at = bestIndex(point)
        val clean = name.trim().take(MAX_NAME).ifBlank { null }
        return changed(points.toMutableList().also { it.add(at, point) }, normalizedNames().toMutableList().also { it.add(at, clean) })
    }

    /** Where [point] adds the least distance (straight lines): an index between stops, or [points].size for the end. */
    internal fun bestIndex(point: LatLon): Int {
        var best = points.size
        var cost = if (isRoundTrip) Double.MAX_VALUE else distance(points.last(), point)
        for (i in 1..points.lastIndex) {
            val extra = distance(points[i - 1], point) + distance(point, points[i]) - distance(points[i - 1], points[i])
            if (extra < cost) {
                cost = extra
                best = i
            }
        }
        return best
    }

    private fun distance(a: LatLon, b: LatLon): Double {
        val x = (b.lon - a.lon) * kotlin.math.cos((a.lat + b.lat) / 2 * kotlin.math.PI / 180)
        return kotlin.math.hypot(x, b.lat - a.lat)
    }

    /** "Use my position": where the rider is becomes the start, before anything already tapped. */
    fun withStartHere(point: LatLon): PlanDraft = if (points.firstOrNull() == point) this else changed(listOf(point) + points, listOf(null) + normalizedNames())

    /** Adds the start again as the finish. */
    fun withRoundTrip(): PlanDraft = if (!canRoundTrip) this else changed(points + points.first(), normalizedNames() + normalizedNames().firstOrNull())

    /**
     * A loop from the generator (#168): [loop] is start, waypoints and start again. It replaces the
     * stops after the start, in one step that "Undo last" takes back.
     */
    fun withLoop(loop: List<LatLon>): PlanDraft {
        if (loop.size < 3 || loop == points) return this
        val startName = normalizedNames().firstOrNull()
        val names = loop.indices.map { if (it == 0 || it == loop.lastIndex) startName else null }
        return changed(loop, names, passing = loop.subList(1, loop.lastIndex).toSet())
    }

    /** The start moved to [point] (a tap or a place while setting up a loop, #168), or set when there is none. */
    fun withStart(point: LatLon, name: String? = null): PlanDraft {
        val clean = name?.trim()?.take(MAX_NAME)?.ifBlank { null }
        if (points.isEmpty()) return changed(listOf(point), listOf(clean))
        if (points.first() == point) return this
        val names = normalizedNames().toMutableList().also { it[0] = clean }
        return changed(points.toMutableList().also { it[0] = point }, names)
    }

    fun withMoved(index: Int, point: LatLon): PlanDraft =
        if (index !in points.indices || points[index] == point) this
        // "Stop here" or "Ride through" goes along with the point.
        else changed(
            points.toMutableList().also { it[index] = point }, normalizedNames(),
            stopHere = stopHere[points[index]]?.let { stopHere + (point to it) } ?: stopHere,
        )

    fun withReordered(from: Int, to: Int): PlanDraft =
        if (from !in points.indices || to !in points.indices || from == to) this
        else changed(points.toMutableList().also { it.add(to, it.removeAt(from)) }, normalizedNames().toMutableList().also { it.add(to, it.removeAt(from)) })

    /** Whether the ride stops at [index] or only passes there (#1002); start and finish are always stops. */
    fun withStopHere(index: Int, stop: Boolean): PlanDraft =
        if (index !in 1 until points.lastIndex || (stops[index].kind == Stop.Kind.STOP) == stop) this
        else changed(points, normalizedNames(), stopHere = stopHere + (points[index] to stop))

    /** While planning any point can go, down to an empty map. */
    fun withRemoved(index: Int): PlanDraft =
        if (index !in points.indices) this else changed(points.toMutableList().also { it.removeAt(index) }, normalizedNames().toMutableList().also { it.removeAt(index) })

    /** Back to the points before the last change (a tap, a drag, "Round trip"...). */
    fun undone(): PlanDraft = if (!canUndo) this else history.last().let { last ->
        copy(points = last.points, placeNames = last.placeNames, passing = last.passing, stopHere = last.stopHere, history = history.dropLast(1))
    }

    fun withName(name: String): PlanDraft = copy(name = name.take(MAX_NAME))

    val stops: List<Stop>
        get() = Stop.guessKinds(points.mapIndexed { i, point -> Stop(normalizedNames().getOrNull(i), point) }, towns = false)
            .mapIndexed { i, stop -> if (i in 1 until points.lastIndex && stop.point in passing) stop.copy(kind = Stop.Kind.PASS) else stop }
            .mapIndexed { i, stop -> if (i in 1 until points.lastIndex) stopHere[stop.point]?.let { stop.copy(kind = stop.kindFor(it)) } ?: stop else stop }

    /**
     * The ride to show and route while planning. Its name is applied only by [finished]: typing
     * the name does not route the ride again.
     */
    fun ride(): Ride = Ride(null, emptyList(), stops, Ride.Source.PLANNED, bikeId = bikeId)

    /** "Done": [current] (the planned ride, routed or still being routed) with the typed name. */
    fun finished(current: Ride, defaultName: String? = null): Ride {
        val clean = name.trim().ifEmpty { defaultName?.trim()?.takeIf(String::isNotEmpty) }
        return if (current.name == clean) current else current.copy(name = clean)
    }

    private fun normalizedNames() = points.indices.map { placeNames.getOrNull(it) }

    private fun changed(fresh: List<LatLon>, names: List<String?>, passing: Set<LatLon> = this.passing, stopHere: Map<LatLon, Boolean> = this.stopHere) = copy(
        awaitingStart = false,
        points = fresh,
        placeNames = names,
        // A waypoint the rider removed or moved is no longer the generator's.
        passing = passing.filterTo(HashSet()) { it in fresh },
        stopHere = stopHere.filterKeys { it in fresh },
        history = (history + Snapshot(points, normalizedNames(), this.passing, this.stopHere)).takeLast(MAX_UNDO),
    )

    companion object {
        /** A plan whose only point is the destination [point]: the rider still has to say where to start (#170). */
        fun toDestination(name: String, point: LatLon): PlanDraft =
            PlanDraft(points = listOf(point), placeNames = listOf(name.trim().take(MAX_NAME).ifBlank { null }), awaitingStart = true)

        const val MAX_UNDO = 50
        const val MAX_NAME = 80
    }
}
