package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.stopTags
import io.github.nanunic9379.rideplan.ride.StopTag
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.route.FuelRange
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stages
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.TimeModel
import io.github.nanunic9379.rideplan.ride.distanceKm
import io.github.nanunic9379.rideplan.route.Maneuver
import io.github.nanunic9379.rideplan.route.TurnSign

/**
 * One position from the phone's GPS. [speedMps] and [bearing] when the receiver provides them;
 * [accuracyM]: radius of the error, metres. [altitudeM] above the ellipsoid, for the climb of the
 * recorded track (#299).
 */
data class Fix(
    val point: LatLon,
    val timeMs: Long,
    val speedMps: Double? = null,
    val bearing: Double? = null,
    val accuracyM: Double? = null,
    val altitudeM: Double? = null,
)

/** A stop on the line: [along] metres from the start. [arrival]: a real stop, not a pass-through. */
data class StopMark(val index: Int, val stop: Stop, val along: Double, val arrival: Boolean, val finish: Boolean)

/** The end of today's ride: [stop] is an overnight stop, [seconds] the riding time to it, [pauseMinutes] the pauses before it. */
data class DayEnd(val stop: StopMark, val seconds: Double, val pauseMinutes: Int)

/** A maneuver placed on the line: [along] metres from the start. */
data class PlacedManeuver(val index: Int, val maneuver: Maneuver, val along: Double)

/**
 * The ride prepared for navigation: the line, the maneuvers and the stops placed on it.
 * A ride without maneuvers (GPX track) is followed without turn instructions.
 */
class NavRoute(val ride: Ride) {
    val line = RouteLine(ride.line)

    val maneuvers: List<PlacedManeuver> = ride.maneuvers.mapIndexed { i, m ->
        PlacedManeuver(i, m, line.along.getOrElse(m.beginIndex.coerceIn(0, maxOf(0, line.along.size - 1))) { 0.0 })
    }

    /** Turn by turn; otherwise only the track is followed. */
    val hasInstructions: Boolean get() = maneuvers.isNotEmpty()

    /** Computed on the phone from stops: it can be computed again from where you are. */
    val canReroute: Boolean get() = ride.route != null && ride.stops.size >= 2

    val stops: List<StopMark> = placeStops()

    /**
     * Time along the line: riding time from the maneuvers (or the route total spread by length),
     * the pauses of the real stops and the nights. Null for a track without time (GPX).
     */
    val time: TimeModel? by lazy { buildTimeModel() }

    private fun buildTimeModel(): TimeModel? {
        val length = line.length
        val knots = ArrayList<TimeModel.Knot>()
        if (maneuvers.isNotEmpty() && maneuvers.any { it.maneuver.seconds > 0 }) {
            var total = 0.0
            maneuvers.forEach { m ->
                knots += TimeModel.Knot(m.along, total)
                total += m.maneuver.seconds
            }
            // Each maneuver's seconds run up to the next maneuver (or the end): the knot there is its end.
            knots += TimeModel.Knot(maxOf(length, maneuvers.last().along), total)
        } else {
            val seconds = ride.route?.seconds ?: return null
            if (length <= 0) return null
            knots += TimeModel.Knot(0.0, 0.0)
            knots += TimeModel.Knot(length, seconds)
        }
        val overnight = Stages.overnightIndices(ride).toSet()
        val points = stops.filter { it.arrival && !it.finish }
            .map { TimeModel.StopPoint(it.along, it.stop.plan?.pauseMinutes ?: 0, it.index in overnight) }
        return TimeModel(knots, points)
    }

    /** Metres of ferry between two places of the line: the engine is off there. */
    fun ferryM(fromM: Double, toM: Double): Double = maneuvers.indices.filter { maneuvers[it].maneuver.type == Maneuver.FERRY_ENTER }.sumOf { i ->
        val end = maneuvers.getOrNull(i + 1)?.along ?: line.length
        (minOf(toM, end) - maxOf(fromM, maneuvers[i].along)).coerceAtLeast(0.0)
    }

    private fun placeStops(): List<StopMark> {
        if (ride.stops.size < 2 || line.points.size < 2) return emptyList()
        val out = ArrayList<StopMark>()
        // The end of every leg of a route computed on the phone is exactly a "break" stop.
        val legEnds = maneuvers.filter { it.maneuver.isArrival }.map { it.along }
        val breaks = ride.stops.indices.filter { it > 0 && (ride.stops[it].kind == Stop.Kind.STOP || it == ride.stops.lastIndex) }
        val exact = legEnds.size == breaks.size
        var from = 0.0
        for (i in 1 until ride.stops.size) {
            val stop = ride.stops[i]
            val last = i == ride.stops.lastIndex
            val isBreak = i in breaks
            val along = when {
                last -> line.length
                exact && isBreak -> legEnds[breaks.indexOf(i)]
                else -> (line.firstNear(stop.point, STOP_NEAR_M, from) ?: line.snap(stop.point, from))?.along ?: from
            }
            from = along
            out += StopMark(i, stop, along, arrival = isBreak, finish = last)
        }
        return out
    }

    companion object {
        /** A stop is "on" the track within this distance (GPX waypoints are rarely exact). */
        const val STOP_NEAR_M = 300.0
    }
}

/** What to say. The screen turns it into text in the app language. */
sealed interface Announcement {
    /** Start of the navigation: the first instruction, or the track to follow. */
    data class Start(val maneuver: Maneuver?, val remainingM: Double) : Announcement

    /** A maneuver ahead: [stage] tells how far ahead; [distanceM] already rounded for the voice. */
    data class Turn(val maneuver: Maneuver, val stage: Stage, val distanceM: Int) : Announcement

    /** By [stop] without reaching its point (#1001): in a minute guidance goes on to the next one. */
    data class NearStop(val stop: StopMark, val seconds: Int) : Announcement

    /** Right after a maneuver, when the next one is far: "Continue for 12 km". [distanceM]: to the next maneuver, to say it in miles (#15). */
    data class Continue(val text: String, val distanceM: Double? = null) : Announcement

    data class Arrived(val stop: StopMark) : Announcement

    /** Away from the road: [canReroute] = a new route is being computed. */
    data class OffRoute(val canReroute: Boolean) : Announcement

    data object BackOnRoute : Announcement
}

enum class Stage { FAR, NEAR, NOW }

/** Distances at which a maneuver is announced: farther on fast roads. */
data class AnnounceDistances(val far: Double, val near: Double, val now: Double) {
    companion object {
        fun forSpeed(speedMps: Double): AnnounceDistances {
            val now = maxOf(40.0, speedMps * 6)
            return when {
                speedMps >= 25.0 -> AnnounceDistances(2000.0, 800.0, now) // 90 km/h and more
                speedMps >= 14.0 -> AnnounceDistances(800.0, 300.0, now) // 50 to 90 km/h
                else -> AnnounceDistances(400.0, 150.0, now)
            }
        }
    }
}

/** Thresholds of the navigation; the defaults suit a motorcycle. */
data class NavConfig(
    /** Farther than this from the road (plus GPS error) counts as away. */
    val offRouteM: Double = 45.0,
    /** Back on the road under this distance: lower than [offRouteM], so the state does not flicker. */
    val backOnRouteM: Double = 25.0,
    /** How long one must stay away before it counts as off route. */
    val offRouteSeconds: Double = 5.0,
    /** While still off route, try to compute again after this time. */
    val rerouteRetrySeconds: Double = 20.0,
    /** A stop is reached within this distance. */
    val arriveM: Double = 40.0,
    /** Speed assumed before the GPS gives one: a country road. */
    val defaultSpeedMps: Double = 16.0,
)

/** The navigation after one fix. */
data class NavUpdate(
    /** On the road: the point on the road; off route: the GPS position. */
    val position: LatLon,
    val onRoute: Boolean,
    val offRoute: Boolean,
    val offsetM: Double,
    val alongM: Double,
    val remainingM: Double,
    /** Null when the track has no time (GPX). */
    val remainingSeconds: Double?,
    val next: PlacedManeuver?,
    val distanceToNextM: Double?,
    /** The maneuver after [next], if it comes soon after it. */
    val then: PlacedManeuver?,
    val speedMps: Double?,
    /** Speed limit of the road here, km/h (#31); null off the road or where it is unknown. */
    val speedLimitKmh: Int? = null,
    /** Direction for the map: the road when on it, the GPS course otherwise. */
    val bearing: Double?,
    val announcements: List<Announcement>,
    /** Compute a new route from here now. */
    val reroute: Boolean,
    val finished: Boolean,
    /** The last stop reached, if any. */
    val lastArrival: StopMark?,
    /** Off a track that cannot be re-routed (#108): where to rejoin it; null otherwise. */
    val rejoin: Rejoin? = null,
)

/**
 * Turn-by-turn navigation (#5), without any platform: feed it GPS fixes, it says where you are
 * on the road, what comes next, what to announce and when the route must be computed again.
 */
class Navigator(
    val route: NavRoute,
    private val config: NavConfig = NavConfig(),
    /**
     * The rider has not ridden this ride yet (#988): a start next to its final stretch is a ride to
     * begin, not one almost over. False for a road computed again on the way.
     */
    private var notBegun: Boolean = false,
    /** The words for a turn no engine described: see [shown]. */
    private val turnText: (TurnSign, String?) -> String? = { _, _ -> null },
) {
    private var along: Double? = null
    private var awaySince: Long? = null
    private var offRoute = false
    private var lastRerouteMs: Long? = null
    private var lastFix: Fix? = null
    private var lastBearing: Double? = null
    private var started = false
    private var finished = false
    // Snapshot state: skipping a stop on a track changes no fix, and the screen must still update.
    private var nextStopIndex by mutableIntStateOf(0)
    private var lastArrival: StopMark? = null
    private var lastNextIndex: Int? = null
    /** The stops the rider left out ([skipNextStop]), by index in the ride. */
    private var skipped by mutableStateOf(emptySet<Int>())

    /** The stops not passed yet nor left out. */
    private val ahead: List<StopMark> get() = route.stops.drop(nextStopIndex).filter { it.index !in skipped }
    /** Stages already said for each maneuver. */
    private val said = HashMap<Int, Stage>()

    /** The next named/real stop ahead, excluding pass-throughs and the finish. */
    val nextStop: StopMark? get() = ahead.firstOrNull { it.arrival && !it.finish }

    /** The stops still to visit (pass-throughs and the finish excluded), the next one first (#107). */
    val upcomingStops: List<StopMark> get() = ahead.filter { it.arrival && !it.finish }

    /**
     * Where today ends (#12): the next overnight stop ahead, with the riding time to it from
     * [alongM] and the pauses to take on the way. Null without an overnight stop ahead: the day ends at the finish.
     */
    fun dayEnd(alongM: Double): DayEnd? {
        val overnight = Stages.overnightIndices(route.ride).toSet()
        val mark = ahead.firstOrNull { it.index in overnight } ?: return null
        val model = route.time ?: return null
        val seconds = model.ridingSeconds(alongM, mark.along)
        return DayEnd(mark, seconds, model.pauseMinutes(pauseFloorM(), mark.along) - skippedPauseMinutes(mark.along))
    }

    /** Pauses count for the stops not yet passed: those at or after the next stop. */
    private fun pauseFloorM(): Double = ahead.firstOrNull()?.along?.minus(1.0) ?: Double.POSITIVE_INFINITY

    /** The pauses ahead, up to [toM], at stops left out: the time of the ride still has them, the rider does not. */
    private fun skippedPauseMinutes(toM: Double = route.line.length): Int = pauseFloorM().let { floor ->
        route.stops.filter { it.index in skipped && it.arrival && !it.finish && it.along > floor && it.along < toM }.sumOf { it.stop.plan?.pauseMinutes ?: 0 }
    }

    /** Minutes of pause still to take on the way to the finish. */
    fun pauseMinutesAhead(): Int = route.time?.let { it.pauseMinutes(pauseFloorM()) - skippedPauseMinutes() } ?: 0

    /**
     * Time left to the finish from [alongM]: riding time plus the pauses still to take.
     * The one figure behind the ETA chips, the sunset check and the spoken "how far".
     */
    fun etaSecondsToFinish(alongM: Double): Double? {
        val model = route.time ?: return null
        return model.etaSeconds(alongM, route.line.length, pauseFloorM())?.minus(skippedPauseMinutes() * 60)
    }

    /** Riding time from [fromM] to [toM] along the route, null when the route has no time (#107). */
    fun secondsBetween(fromM: Double, toM: Double): Double? = route.time?.ridingSeconds(fromM, toM)

    /** The stop to reach after [mark], the finish included. */
    fun stopAfter(mark: StopMark): StopMark? = route.stops.firstOrNull { it.index > mark.index && it.arrival }

    /** Everything after [mark], to compute a road that leaves it behind (#1001). */
    fun stopsAfter(mark: StopMark): List<Stop> = route.stops.filter { it.index > mark.index }.map { it.stop }

    /**
     * Leave the next stop out: guidance goes on along the road, whose pass-through points before it stay (#1041).
     * [reached]: it counts as reached (#1001), and so does what comes before it.
     */
    fun skipNextStop(reached: Boolean = false): StopMark? {
        val mark = nextStop ?: return null
        skipped = skipped + mark.index
        // What was said so far was of an arrival, not of the turn that may take its place.
        route.maneuvers.forEach { if (it.maneuver.isArrival && kotlin.math.abs(it.along - mark.along) < 1.0) said.remove(it.index) }
        if (reached) nextStopIndex = route.stops.indexOfFirst { it.index == mark.index } + 1
        return mark
    }

    /**
     * What the rider hears and sees of [m]; null for a departure and for the arrival at a stop left out (#1041), unless the
     * road turns there, as at the end of a road ridden in and out: nothing else would say it, so the departure becomes the turn.
     */
    private fun shown(m: PlacedManeuver): PlacedManeuver? {
        if (m.maneuver.sign == TurnSign.DEPART) return null
        if (!m.maneuver.isArrival) {
            // "Then you will arrive", and the distance up to a stop left out: not any more.
            val arrival = route.maneuvers.getOrNull(m.index + 1)?.takeIf(::leftOut) ?: return m
            val post = if (shown(arrival) == null) m.maneuver.verbalPost?.let { "" } else m.maneuver.verbalPost
            return m.copy(maneuver = m.maneuver.copy(verbalPre = null, verbalPost = post))
        }
        if (!leftOut(m)) return m
        val turn = turnAt(m.along)
        val go = route.maneuvers.getOrNull(m.index + 1)?.maneuver?.takeIf { it.sign == TurnSign.DEPART }
        if (go == null || kotlin.math.abs(turn) <= TURN_DEG) return null
        // The corner next to the stop: the engine says that one itself. Turning back it says nowhere.
        val back = ridesBack(m.along)
        val type = Maneuver.turnType(if (back) 180.0 else turn.coerceIn(-SHARPEST_DEG, SHARPEST_DEG))
        // A hairpin of the same road is no turn; a sharp corner is, and a road ridden back over itself.
        val before = route.maneuvers.lastOrNull { it.index < m.index && !it.maneuver.isArrival }?.maneuver?.streets.orEmpty()
        if (!back && kotlin.math.abs(turnAt(m.along, CORNER_LOOK_M)) <= CORNER_DEG && (before.any(go.streets::contains) || (before.isEmpty() && go.streets.isEmpty()))) return null
        if (!back && route.maneuvers.any { it.index != m.index && !it.maneuver.isArrival && it.maneuver.sign != TurnSign.DEPART && kotlin.math.abs(it.along - m.along) <= TURN_LOOK_M }) return null
        val text = turnText(TurnSign.of(type), go.streets.firstOrNull())
        return m.copy(maneuver = if (text == null) go.copy(type = type) else go.copy(type = type, instruction = text, verbalAlert = text, verbalPre = text))
    }

    /** The arrival at a stop left out, and at no other one. */
    private fun leftOut(m: PlacedManeuver): Boolean = m.maneuver.isArrival &&
        route.stops.filter { it.arrival && kotlin.math.abs(it.along - m.along) < 1.0 }.let { here -> here.isNotEmpty() && here.all { it.index in skipped } }

    /** Whether the road after [alongM] is the one before it, ridden back. */
    private fun ridesBack(alongM: Double): Boolean {
        val a = route.line.pointAt((alongM - TURN_LOOK_M).coerceAtLeast(0.0)) ?: return false
        val b = route.line.pointAt(alongM + TURN_LOOK_M) ?: return false
        return distanceKm(a, b) * 1000 < SAME_ROAD_M
    }

    /** Degrees the road turns at [alongM], positive to the right. */
    private fun turnAt(alongM: Double, lookM: Double = TURN_LOOK_M): Double =
        RiderMotion.angleDelta(route.line.bearingAt((alongM - lookM).coerceAtLeast(0.0)), route.line.bearingAt(alongM + lookM))

    /** [u] with the maneuvers ahead as they are after a stop was left out, before the next fix. */
    fun refreshed(u: NavUpdate): NavUpdate {
        val (next, then) = nextFrom(u.alongM)
        return u.copy(next = next, distanceToNextM = next?.let { it.along - u.alongM }, then = then)
    }

    private fun nextFrom(at: Double): Pair<PlacedManeuver?, PlacedManeuver?> {
        val next = route.maneuvers.firstNotNullOfOrNull { m -> if (m.along > at + PASSED_M) shown(m) else null }
        val then = next?.let { n ->
            route.maneuvers.firstNotNullOfOrNull { m -> if (m.index > n.index) shown(m) else null }
                ?.takeIf { it.along - n.along <= THEN_M }
        }
        return next to then
    }

    fun update(fix: Fix): NavUpdate {
        val out = ArrayList<Announcement>()
        // The receiver's speed unless it says 0 while the position is clearly moving (#300).
        val speed = GroundSpeed.of(fix, lastFix)
        val accuracy = (fix.accuracyM ?: 10.0).coerceIn(0.0, 40.0)
        val snap = locate(fix, speed, accuracy)
        val limit = (if (offRoute) config.backOnRouteM else config.offRouteM) + accuracy
        val away = snap == null || snap.offset > limit

        // Off route only after some seconds away: one bad fix is not enough.
        var reroute = false
        if (away) {
            val since = awaySince ?: fix.timeMs.also { awaySince = it }
            if (!offRoute && fix.timeMs - since >= config.offRouteSeconds * 1000) {
                offRoute = true
                out += Announcement.OffRoute(route.canReroute)
                if (route.canReroute) {
                    reroute = true
                    lastRerouteMs = fix.timeMs
                }
            } else if (offRoute && route.canReroute &&
                fix.timeMs - (lastRerouteMs ?: 0L) >= config.rerouteRetrySeconds * 1000
            ) {
                reroute = true
                lastRerouteMs = fix.timeMs
            }
        } else {
            awaySince = null
            if (offRoute) {
                offRoute = false
                out += Announcement.BackOnRoute
            }
            along = snap!!.along
        }

        val at = along ?: 0.0
        val onRoute = !away
        val (next, then) = nextFrom(at)
        val distance = next?.let { it.along - at }

        if (onRoute && !started) {
            started = true
            // The first fix can snap mid-track: the stops behind it were never ridden here and
            // are skipped silently, not announced as arrivals one after another.
            while (nextStopIndex < route.stops.size && route.stops[nextStopIndex].along < at - config.arriveM) nextStopIndex++
            out += Announcement.Start(route.maneuvers.firstOrNull()?.maneuver, route.line.length - at)
        } else if (onRoute && !offRoute && !finished) {
            announceTurns(next, distance, speed ?: config.defaultSpeedMps, out)
        }
        lastNextIndex = next?.index

        if (onRoute) arrivals(fix, at, out)

        // Off the road the bearing feeds the new route's start heading (#221): when the receiver
        // gives none, the direction of the last movement, never the old route's, which would make
        // the new route start with a short back-and-forth.
        val bearing = when {
            onRoute && route.line.points.size >= 2 -> route.line.bearingAt(at)
            // The receiver's course only when it also says it is moving: with a reported 0 it is stale.
            fix.bearing != null && (fix.speedMps ?: speed ?: 0.0) > 1.5 -> fix.bearing
            else -> movedBearing(fix) ?: lastBearing
        }
        lastBearing = bearing
        lastFix = fix
        return NavUpdate(
            position = if (onRoute) snap!!.point else fix.point,
            onRoute = onRoute,
            offRoute = offRoute,
            offsetM = snap?.offset ?: Double.MAX_VALUE,
            alongM = at,
            remainingM = (route.line.length - at).coerceAtLeast(0.0),
            remainingSeconds = remainingSeconds(at),
            next = next,
            distanceToNextM = distance,
            then = then,
            speedMps = speed,
            speedLimitKmh = if (onRoute) route.ride.speedLimits.at(at) else null,
            bearing = bearing,
            announcements = out,
            reroute = reroute,
            finished = finished,
            lastArrival = lastArrival,
            rejoin = if (offRoute && !route.canReroute) rejoinFrom(fix.point) else null,
        )
    }

    /** Where to rejoin the track from [point] (#108): the nearest point ahead of where it was left. */
    fun rejoinFrom(point: LatLon): Rejoin? = TrackGuide.rejoin(route.line, point, along)

    /** What [mark] is called: its number in the ride, or its letter when it is a fuel stop (#987). */
    fun tagOf(mark: StopMark): StopTag = stopTags(route.ride.stops).getOrNull(mark.index) ?: StopTag(mark.index + 1, null)

    /** [remainingStops] with [station] added where it falls along the road, [stationM] from the start (#109). */
    fun remainingStopsWith(station: Stop, stationM: Double): List<Stop> {
        fromBeginning()?.let { all ->
            val alongOf = route.stops.associate { it.index to it.along }
            return FuelRange.withStation(all.map { it.value }, all.map { alongOf[it.index] ?: 0.0 }, station, stationM)
        }
        val at = referenceAlong()
        val ahead = ahead.filter { it.along > at + config.arriveM }
        if (ahead.isEmpty()) return FuelRange.withStation(listOfNotNull(route.ride.stops.lastOrNull()), listOf(Double.MAX_VALUE), station, stationM)
        return FuelRange.withStation(ahead.map { it.stop }, ahead.map { it.along }, station, stationM)
    }

    /**
     * Where the rider is on the line for choosing the stops still ahead: the last snapped place,
     * or, when the phone never got on the track (started far from it), the closest point of the
     * line to the last fix. Never km 0, which would send a reroute back to the first stops.
     */
    private fun referenceAlong(): Double =
        along ?: lastFix?.let { route.line.snap(it.point) }?.along ?: 0.0

    /**
     * Where a ride not begun yet is joined (#988) from [point], whose closest place on the line is
     * [nearest]. Null: at that place, as for a start beside the middle of the track.
     */
    private fun beginning(point: LatLon, nearest: Snap): Beginning? {
        val start = route.ride.stops.firstOrNull()?.point
        if (!notBegun || along != null || !route.canReroute || start == null) return null
        val length = route.line.length
        val toStart = distanceKm(point, start) * 1000
        val nearestM = nearest.along
        return when {
            // The start is the closest place of the ride: to it when it is far, else already there.
            nearestM <= config.arriveM -> Beginning.FROM_START.takeIf { toStart > NEAR_START_M }
            // Around the start of a ride much longer than that: it may come back here at the end.
            toStart <= NEAR_START_M && length >= toStart * NEAR_START_RATIO && nearestM > length / 2 -> Beginning.NEAR_START
            // By the finish and far from the start: the ride still has to be ridden.
            toStart > NEAR_START_M && length - nearestM <= length * FINAL_SHARE -> Beginning.FROM_START
            else -> null
        }
    }

    private enum class Beginning {
        /** All the stops after the start. */
        NEAR_START,
        /** The start itself, then all the others. */
        FROM_START,
    }

    /** The stops of a ride to begin, with their place in the ride; null when it is joined where the rider is. */
    private fun fromBeginning(): List<IndexedValue<Stop>>? {
        val point = lastFix?.point ?: return null
        val from = route.line.snap(point)?.let { beginning(point, it) } ?: return null
        return route.ride.stops.withIndex().filter { (i, _) -> (i > 0 || from == Beginning.FROM_START) && i !in skipped }
    }

    /** From now on the ride is joined where the rider is: it was begun, or no road to its beginning can be computed. */
    fun joinHere() {
        notBegun = false
    }

    /** The stops still ahead (pass-throughs included), to compute a new route towards them. */
    fun remainingStops(excludingStopIndex: Int? = null): List<Stop> {
        fromBeginning()?.let { all -> return all.filter { it.index != excludingStopIndex }.map { it.value } }
        val at = referenceAlong()
        // A stop already passed or counted as reached (#1001) does not come back.
        val ahead = ahead.filter { it.along > at + config.arriveM && it.index != excludingStopIndex }.map { it.stop }
        return ahead.ifEmpty { listOfNotNull(route.ride.stops.lastOrNull()) }
    }

    /**
     * The road near the last known point first: on out-and-back rides and loops the same
     * road is ridden twice and the position must not jump to the other pass.
     */
    private fun locate(fix: Fix, speed: Double?, accuracy: Double): Snap? {
        val line = route.line
        val limit = config.offRouteM + accuracy
        val last = along
        if (last == null) {
            val first = line.firstNear(fix.point, limit) ?: line.snap(fix.point) ?: return null
            // On the final stretch of a ride not begun yet: not on its way, a road to its beginning is computed.
            return first.takeIf { beginning(fix.point, it) == null }
        }
        val ahead = maxOf(1000.0, (speed ?: config.defaultSpeedMps) * 60)
        // Forwards first: at the turning point of an out-and-back road both passes are equally
        // close, and the rider is on the one ahead.
        val forward = line.snap(fix.point, last - 20, last + ahead)
        if (forward != null && forward.offset <= limit) return nearerPass(fix, last, forward, limit) ?: forward
        val window = line.snap(fix.point, last - 150, last + ahead)
        if (window != null && window.offset <= limit) return window
        // A shortcut or a long GPS gap: the first later stretch of road that is close enough.
        return line.firstNear(fix.point, limit, last - 150) ?: window
    }

    /**
     * A street ridden into town and back out has both passes within reach: the closest one is a matter of
     * centimetres, and the wrong one skips the stop at its end (#1001). The pass before [found] wins, unless the
     * bike moves the way of the later one, as after turning round.
     */
    private fun nearerPass(fix: Fix, last: Double, found: Snap, limit: Double): Snap? {
        val line = route.line
        val first = line.firstNear(fix.point, limit, (last - 20).coerceAtLeast(0.0)) ?: return null
        if (found.along - first.along < PASSES_APART_M || first.offset > found.offset + SAME_STREET_M) return null
        val heading = movedBearing(fix) ?: fix.bearing?.takeIf { (fix.speedMps ?: 0.0) > 1.5 } ?: return first
        fun off(at: Double) = kotlin.math.abs(RiderMotion.angleDelta(heading, line.bearingAt(at)))
        return first.takeIf { off(first.along) <= off(found.along) }
    }

    /** Direction from the last fix to [fix], once the two are far enough apart to trust it. */
    private fun movedBearing(fix: Fix): Double? {
        val prev = lastFix ?: return null
        if (distanceKm(prev.point, fix.point) * 1000 < MOVED_M) return null
        return RouteLine.bearing(prev.point, fix.point)
    }

    private fun announceTurns(next: PlacedManeuver?, distance: Double?, speed: Double, out: MutableList<Announcement>) {
        // Just passed a maneuver and the next one is far: say how long to keep going.
        val passed = lastNextIndex
        if (passed != null && next?.index != passed && next != null && distance != null) {
            val d = AnnounceDistances.forSpeed(speed)
            route.maneuvers.getOrNull(passed)?.let(::shown)?.maneuver?.verbalPost?.let { post ->
                if (distance > d.far * 1.5) out += Announcement.Continue(post, distance)
            }
        }
        if (next == null || distance == null) return
        val d = AnnounceDistances.forSpeed(speed)
        val stage = when {
            distance <= d.now -> Stage.NOW
            distance <= d.near -> Stage.NEAR
            distance <= d.far -> Stage.FAR
            else -> return
        }
        val done = said[next.index]
        if (done != null && done >= stage) return
        said[next.index] = stage
        // Arrival is said by the stop itself, when it is reached.
        if (stage == Stage.NOW && next.maneuver.isArrival) return
        out += Announcement.Turn(next.maneuver, stage, spokenDistance(distance))
    }

    private fun arrivals(fix: Fix, at: Double, out: MutableList<Announcement>) {
        var i = nextStopIndex
        while (i < route.stops.size) {
            val mark = route.stops[i]
            // Close to the stop counts only near its place on the line: on a loop the finish is
            // also where the ride starts.
            val close = at >= mark.along - 1000 && distanceKm(fix.point, mark.stop.point) * 1000 <= config.arriveM
            val passed = at >= mark.along - config.arriveM
            if (!close && !passed) {
                // A stop left out, as at the end of a side road, does not hide the one after it; nor do the points on the way to it.
                if (mark.index !in skipped && (mark.arrival || route.stops.drop(i).firstOrNull { it.arrival }?.index !in skipped)) break
                i++
                continue
            }
            nextStopIndex = ++i
            if (mark.arrival && mark.index !in skipped) {
                lastArrival = mark
                if (mark.finish) finished = true
                out += Announcement.Arrived(mark)
            }
        }
    }

    private fun remainingSeconds(at: Double): Double? {
        val model = route.time ?: return null
        return model.ridingSeconds(at, route.line.length)
    }

    companion object {
        /** A start this close to the first stop is "around the start" (#988)... */
        const val NEAR_START_M = 5_000.0

        /** ...when the ride is at least this many times longer than the way to the first stop. */
        const val NEAR_START_RATIO = 4.0

        /** The last part of the ride, where nobody begins it. */
        const val FINAL_SHARE = 0.1

        /** The road turns at a stop when its direction this far before and after differs by more than [TURN_DEG]. */
        const val TURN_LOOK_M = 20.0
        /** Two points this close are on the same road: the sides of a hairpin are further apart. */
        const val SAME_ROAD_M = 8.0
        /** A corner turns this much within a few metres, a hairpin little by little. */
        const val CORNER_LOOK_M = 3.0
        const val CORNER_DEG = 60.0
        /** More than this and the words would be to turn back. */
        const val SHARPEST_DEG = 150.0
        const val TURN_DEG = 20.0

        /** Two places of the line this far apart along it are two passes, not one. */
        const val PASSES_APART_M = 60.0

        /** Two passes this close to each other are on the same street. */
        const val SAME_STREET_M = 15.0

        /** A maneuver this close behind is already done. */
        const val PASSED_M = 5.0

        /** Fixes closer than this are GPS noise for the direction of travel. */
        const val MOVED_M = 8.0

        /** Show "then" only if the second maneuver follows within this distance. */
        const val THEN_M = 600.0

        /** Distance for the voice: whole km from 1 km, otherwise steps of 50 m (never 0). */
        fun spokenDistance(m: Double): Int = when {
            m >= 950 -> (kotlin.math.round(m / 1000) * 1000).toInt()
            else -> maxOf(50, (kotlin.math.round(m / 50) * 50).toInt())
        }
    }
}
