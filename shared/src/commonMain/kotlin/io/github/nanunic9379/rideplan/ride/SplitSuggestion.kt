package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.FuelReservePoints
import io.github.nanunic9379.rideplan.route.StationOnRide
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The rider's choices for the split suggestion (#885), from Settings: the switch, the hours of
 * riding a day above which a ride counts as long, and the routes where the rider chose
 * "Keep one day" (by [SplitSuggestion.routeKey]).
 */
data class SplitPrefs(
    val enabled: Boolean = true,
    val thresholdHours: Double = SplitSuggestion.DEFAULT_HOURS,
    val keptRoutes: Set<String> = emptySet(),
)

/**
 * What the shared layers say about the ride day (#885). Every value comes in from outside: no
 * clock, no network inside the suggestion.
 * [startMinutes]: when the ride leaves, clock minutes (the [Timetable] start, else its default).
 * [pauseMinutes]: the planned pauses of the whole ride (the [TimeModel] pauses).
 * [sunsetMinutes]: the sunset on the ride day near the ride, clock minutes; null when unknown or polar.
 * [month]: the month of the ride day (1-12), for the "why" line.
 * [paceFactor]: the rider's pace against the map's (1.06 = 6 % slower); 1 without past rides.
 */
data class SplitContext(
    val startMinutes: Int = Timetable.DAY_START_MIN,
    val pauseMinutes: Int = 0,
    val sunsetMinutes: Int? = null,
    val month: Int? = null,
    val marginMinutes: Int = SplitSuggestion.SUNSET_MARGIN_MINUTES,
    val paceFactor: Double = 1.0,
    /** The fuel layer (#822): a day end never falls after the reserve point without a fuel stop. Null: no fuel shifts. */
    val fuel: FuelLegs? = null,
    /** The cold layer (#822): a cold stretch at the start of a day shifts the start or the day before's end. Null: none. */
    val cold: ColdLayer? = null,
    /** The towns along the road (#820): a day ends in one when there is one in reach. */
    val towns: List<Town> = emptyList(),
)

/**
 * "Long for one day: split it into 3 days of about 5 h?" (#885). [days]: the days
 * [Stages.split] really makes with [cap], at most [Stages.MAX_DAYS]; [daySeconds]: riding time of an
 * average day with the rider's pace, above the threshold when even that many days are not enough.
 * [byTime]: the riding time is above the threshold; [bySunset]: the one-day ride would end after
 * sunset minus the margin. [endsInLight]: the sunset is known and every day ends before it minus
 * the margin; only then may the rider be told so.
 */
data class SplitProposal(
    val days: Int,
    val cap: DayCap,
    val ridingSeconds: Double,
    val daySeconds: Double,
    val byTime: Boolean,
    val bySunset: Boolean,
    val endsInLight: Boolean,
    val thresholdHours: Double,
    val sunsetMinutes: Int?,
    val month: Int?,
    /** What the fuel and cold layers moved (#822); null when no layer was given. */
    val shift: ShiftPlan? = null,
)

/**
 * Proposes splitting a ride that is too long for one day (#885). Pure: it reads the same layers as
 * the rest of the app, the ride's own pace of [Stages.secondsPerKm], the pauses of the time model and
 * the sunset of [SolarTimes], and the split itself is [Stages.split] with an hours [DayCap]: no
 * second splitter, no second set of numbers.
 */
object SplitSuggestion {
    const val DEFAULT_HOURS = 7.0
    const val MIN_HOURS = 4.0
    const val MAX_HOURS = 10.0
    const val STEP_HOURS = 0.5

    /** A day must end at least this long before sunset. */
    const val SUNSET_MARGIN_MINUTES = 45

    /** Less daylight than this for riding (a start just before dusk) says nothing useful: the sunset rule is left out. */
    const val MIN_DAYLIGHT_MINUTES = 120

    /** "Keep one day" is remembered for this many routes, the newest. */
    const val MAX_KEPT = 50

    /** A cap a hair above the exact share, so a ride of exactly 3 shares is 3 days and not 4. */
    private const val CAP_SLACK = 1.001
    private const val CAP_STEP = 0.025
    private const val CAP_STEPS = 14

    /** The threshold the rider set, kept in its range and steps. */
    fun threshold(hours: Double): Double =
        ((hours.coerceIn(MIN_HOURS, MAX_HOURS) / STEP_HOURS).roundToInt() * STEP_HOURS)

    /** Riding seconds of the whole ride with the rider's pace: the route time the rest of the app uses. */
    fun ridingSeconds(ride: Ride, paceFactor: Double = 1.0): Double =
        Stages.secondsPerKm(ride) * ride.lengthKm * (paceFactor.takeIf { it.isFinite() && it > 0 } ?: 1.0)

    /**
     * The suggestion, or null when there is none to make: the switch is off, the ride is already in
     * days or has overnight stops, the rider kept this route as one day, or it fits one day.
     */
    fun evaluate(ride: Ride, prefs: SplitPrefs, ctx: SplitContext): SplitProposal? {
        if (!prefs.enabled) return null
        if (ride.line.size < 2 || ride.straightLines || ride.lengthKm <= 0) return null
        if (Stages.active(ride)) return null
        if (routeKey(ride) in prefs.keptRoutes) return null
        val threshold = threshold(prefs.thresholdHours)
        val riding = ridingSeconds(ride, ctx.paceFactor)
        if (riding <= 0) return null
        val pauses = ctx.pauseMinutes.coerceAtLeast(0)
        // The latest a day may end, when the daylight leaves enough to ride.
        val latest = ctx.sunsetMinutes?.let { it - ctx.marginMinutes }
            ?.takeIf { it - ctx.startMinutes >= MIN_DAYLIGHT_MINUTES }
        val byTime = riding > threshold * 3600 + 1e-6
        val bySunset = latest != null && ctx.startMinutes + riding / 60 + pauses > latest + 1e-6
        if (!byTime && !bySunset) return null

        // The fewest days where each day keeps under the threshold and ends in the light. With no such
        // number (short winter days, or more than the splitter's limit) the hours alone decide.
        val days = (2..Stages.MAX_DAYS).firstOrNull { n -> fits(riding, pauses, n, threshold, ctx.startMinutes, latest) }
            ?: if (byTime) minDays(riding, threshold) else return null
        val cap = capFor(ride, days, ctx.towns)
        val stages = Stages.split(ride, cap, ctx.towns)
        val real = stages.size.takeIf { it >= 2 } ?: return null
        // The sunset is named in the "why" when it changes the plan: it fires, or it makes the days shorter than the threshold.
        val sunsetMatters = bySunset || days > minDays(riding, threshold)
        val shift = if (ctx.fuel != null || ctx.cold != null) {
            SplitShift.adjust(stages, stopCandidates(ride), ctx.fuel, ctx.cold)
        } else null
        return SplitProposal(
            days = real,
            cap = cap,
            ridingSeconds = riding,
            daySeconds = riding / real,
            byTime = byTime,
            bySunset = sunsetMatters,
            endsInLight = latest != null && endsBy(latest, stages, shift, ride, ctx, pauses),
            thresholdHours = threshold,
            sunsetMinutes = ctx.sunsetMinutes,
            month = ctx.month,
            shift = shift,
        )
    }

    /** Road km of the ride stops a day may end at (the start and finish are not ends). */
    internal fun stopCandidates(ride: Ride): List<Double> {
        val geo = Polyline(ride.line)
        if (geo.length <= 0) return emptyList()
        val scale = ride.lengthKm / geo.length
        val pos = Stages.stopPositions(ride, geo)
        return ride.stops.indices.filter { it != 0 && it != ride.stops.lastIndex && ride.stops[it].kind == Stop.Kind.STOP }.map { pos[it] * scale }
    }

    /** True when every day of [stages], with the ends and later mornings of [shift], is over by [latest]. */
    private fun endsBy(latest: Int, stages: List<Stage>, shift: ShiftPlan?, ride: Ride, ctx: SplitContext, pauses: Int): Boolean {
        val pace = Stages.secondsPerKm(ride) * ridingSeconds(ride, ctx.paceFactor) / ridingSeconds(ride)
        val ends = shift?.endsKm.orEmpty() + stages.drop(shift?.endsKm?.size ?: 0).map { it.endKm }
        return ends.indices.all { i ->
            val km = ends[i] - if (i == 0) 0.0 else ends[i - 1]
            val delay = shift?.let { it.startMinutes[i] - it.startMinutes[0] } ?: 0
            // A minute of grace: the cap is a hair above the exact share.
            ctx.startMinutes + delay + km * pace / 60 + pauses.toDouble() / ends.size <= latest + 1.0
        }
    }

    private fun minDays(riding: Double, threshold: Double): Int =
        (2..Stages.MAX_DAYS).firstOrNull { riding / it <= threshold * 3600 + 1e-6 } ?: Stages.MAX_DAYS

    private fun fits(riding: Double, pauses: Int, days: Int, threshold: Double, start: Int, latest: Int?): Boolean {
        if (days < 1) return false
        val day = riding / days
        if (day > threshold * 3600 + 1e-6) return false
        return latest == null || start + day / 60 + pauses.toDouble() / days <= latest + 1e-6
    }

    /**
     * The hours [DayCap] that makes [Stages.split] cut the ride into [days] balanced days. Hours of
     * the route's own pace, the unit [Stages.capKm] reads, so the cap is the same with any rider pace.
     */
    fun capFor(ride: Ride, days: Int, towns: List<Town> = emptyList()): DayCap {
        val hours = Stages.secondsPerKm(ride) * ride.lengthKm / 3600.0 / days.coerceAtLeast(1)
        // A day that ends early at a stop leaves more for the others: widen the cap a little until
        // the split really makes [days] days, never more than a third.
        var cap = DayCap(DayCap.Unit.HOURS, hours * CAP_SLACK)
        var step = 0
        while (step < CAP_STEPS && tooTight(ride, cap, days, towns)) {
            step++
            cap = DayCap(DayCap.Unit.HOURS, hours * (CAP_SLACK + step * CAP_STEP))
        }
        return cap
    }

    /** More days than [days], or the splitter's limit reached with the rest of the road piled on the last day. */
    private fun tooTight(ride: Ride, cap: DayCap, days: Int, towns: List<Town>): Boolean {
        val stages = Stages.split(ride, cap, towns)
        return stages.size > days ||
            (stages.size == Stages.MAX_DAYS && stages.last().seconds > cap.value * 3600 * CAP_SLACK)
    }

    /** Three day counts around [days]: one fewer and one more, within 2..[Stages.MAX_DAYS]. */
    fun dayOptions(days: Int): List<Int> {
        val first = (days - 1).coerceIn(2, Stages.MAX_DAYS - 2)
        return (first..(first + 2)).toList()
    }

    /**
     * The route as "Keep one day" remembers it: its length to 10 km and its ends to about a
     * kilometre. A small change of the road keeps the choice; a new end or a much longer road asks again.
     */
    fun routeKey(ride: Ride): String {
        val line = ride.line
        fun p(point: LatLon?) = point?.let { "${(it.lat * 100).roundToInt()},${(it.lon * 100).roundToInt()}" } ?: "-"
        return "${(ride.lengthKm / 10).roundToInt()}|${p(line.firstOrNull())}|${p(line.lastOrNull())}"
    }

    /** [kept] with [key] added as the newest, at most [MAX_KEPT]. */
    fun keep(kept: List<String>, key: String): List<String> = (kept - key + key).takeLast(MAX_KEPT)
}

/**
 * Why a day of a split ride ends where it ends (#885): the same layers the plan reads, said in
 * plain words. Each part is null when it has nothing to say.
 */
data class DayEndReason(
    val day: Int,
    val daylight: Daylight?,
    val fuel: Fuel?,
    val cold: Cold?,
    val pace: Pace?,
    /** What the fuel and cold layers moved for this end (#822), in plain data for the "why" lines. */
    val shifts: List<ShiftNote> = emptyList(),
) {
    /** Arrival and sunset as clock minutes; [marginMinutes] between them, [minMarginMinutes] the rule. */
    data class Daylight(val arriveMinutes: Int, val sunsetMinutes: Int, val marginMinutes: Int, val minMarginMinutes: Int)

    /**
     * [reserveBeforeEndKm]: the reserve starts this far before the end of the day; [fillName] and
     * [fillKm]: where the rider fills up (km from the ride's start). [nextFuelKm]: the first station
     * after the start of the next day, km after that start; null when there is none or no next day.
     */
    data class Fuel(val reserveBeforeEndKm: Double, val fillName: String?, val fillKm: Double, val nextFuelKm: Double?)

    /** The coldest point of the next day: [stop] index in the ride, [kmAfterStart] of that day, [reachMinutes] clock, forecast [tempC] at [forecastMinutes]. */
    data class Cold(val nextDay: Int, val stop: Int, val kmAfterStart: Double, val reachMinutes: Int?, val tempC: Double, val forecastMinutes: Int)

    /** The rider's own pace: [percent] slower (negative: faster) than the map, the day [seconds] instead of [mapSeconds]. */
    data class Pace(val percent: Int, val seconds: Double, val mapSeconds: Double)

    val isEmpty: Boolean get() = daylight == null && fuel == null && cold == null && pace == null && shifts.isEmpty()
}

/** The fuel layer for [DayEndReasons]: the stations along the road and the ranges of [io.github.nanunic9379.rideplan.route.FuelModel]. */
data class FuelLegs(val stations: List<StationOnRide>, val firstLegKm: Double, val fullLegKm: Double)

object DayEndReasons {
    private const val MINUTE_MILLIS = 60_000L

    /** Below this difference from the map the pace is not worth a line. */
    private const val PACE_MIN_PERCENT = 2

    /**
     * The reasons of every day of [stages] but the last, which ends at the finish. [verdicts]: the
     * days of [DayVerdicts.of] for the same split (sunset, arrival and the cold of the forecast);
     * [stopKm]: road km of each ride stop from the start; [offsetMinutes]: the phone's UTC offset.
     */
    fun of(
        stages: List<Stage>,
        verdicts: List<DayVerdict>,
        stopKm: List<Double>,
        offsetMinutes: Int,
        fuel: FuelLegs? = null,
        paceFactor: Double = 1.0,
        minMarginMinutes: Int = SplitSuggestion.SUNSET_MARGIN_MINUTES,
        shift: ShiftPlan? = null,
    ): List<DayEndReason> {
        if (stages.size < 2) return emptyList()
        val total = stages.last().endKm
        val refills = fuel?.let { FuelReservePoints.refills(it.stations, total, it.firstLegKm, it.fullLegKm) }.orEmpty()
        val percent = ((paceFactor - 1.0) * 100).roundToInt()
        return stages.dropLast(1).map { stage ->
            val v = verdicts.firstOrNull { it.day == stage.day }
            val next = verdicts.firstOrNull { it.day == stage.day + 1 }
            val daylight = if (v?.arriveMillis != null && v.sunsetMillis != null && !v.isDark &&
                v.sunsetMillis - v.arriveMillis >= minMarginMinutes * MINUTE_MILLIS
            ) {
                DayEndReason.Daylight(
                    SunsetWatch.clockMinutes(v.arriveMillis, offsetMinutes),
                    SunsetWatch.clockMinutes(v.sunsetMillis, offsetMinutes),
                    ((v.sunsetMillis - v.arriveMillis) / MINUTE_MILLIS).toInt(),
                    minMarginMinutes,
                )
            } else null
            val fuelReason = fuel?.let {
                // The last reserve point inside the day: the rider fills up before the end.
                val inside = refills.lastOrNull { (r, _) -> r > stage.startKm && r <= stage.endKm }
                inside?.let { (reserve, station) ->
                    val after = it.stations.filter { s -> s.km > stage.endKm }.minByOrNull { s -> s.km }
                    DayEndReason.Fuel(
                        reserveBeforeEndKm = stage.endKm - reserve,
                        fillName = station.station.name ?: station.station.brand,
                        fillKm = station.km,
                        nextFuelKm = after?.let { s -> s.km - stage.endKm },
                    )
                }
            }
            val cold = next?.cold?.let { c ->
                val km = stopKm.getOrNull(c.stop) ?: return@let null
                val nextStage = stages.getOrNull(stage.day) ?: return@let null
                DayEndReason.Cold(
                    nextDay = next.day,
                    stop = c.stop,
                    kmAfterStart = (km - nextStage.startKm).coerceAtLeast(0.0),
                    reachMinutes = next.plan.minutes[c.stop]?.mod(StopPlan.MINUTES_PER_DAY),
                    tempC = c.tempC,
                    forecastMinutes = SunsetWatch.clockMinutes(c.at, offsetMinutes),
                )
            }
            val pace = if (abs(percent) >= PACE_MIN_PERCENT) {
                DayEndReason.Pace(percent, stage.seconds * paceFactor, stage.seconds)
            } else null
            DayEndReason(stage.day, daylight, fuelReason, cold, pace, shift?.notesOf(stage.day).orEmpty())
        }
    }
}

/**
 * Where the end of a day can move (#885): the ride's own stops near it, before and after. Picking
 * one marks it as an overnight ([withOvernight]), the machinery the Days page already uses, so
 * Share, GPX per day and Go work unchanged.
 */
object DayMoves {
    /**
     * One candidate end, with [km] road km from the start. A ride stop has its [index] and [name]
     * (null: unnamed); a town without a stop of the ride has no [index] but the [point] and the
     * [insertAt] place a new stop takes in the ride. [town]: the town the end is in (#820), null
     * when the place data has none there.
     */
    data class Candidate(
        val index: Int?,
        val name: String?,
        val km: Double,
        val current: Boolean,
        val town: String? = null,
        val point: LatLon? = null,
        val insertAt: Int = -1,
        /** What the ride stop [index] is called when it has no name. */
        val tag: StopTag? = null,
    )

    /** How far from the end (as a share of the day) a stop may be to be offered. */
    const val WINDOW = 0.25

    fun candidates(ride: Ride, stages: List<Stage>, day: Int, stopKm: List<Double>, towns: List<Town> = emptyList()): List<Candidate> {
        val stage = stages.getOrNull(day - 1) ?: return emptyList()
        if (day >= stages.size) return emptyList()
        val next = stages[day]
        val reach = WINDOW * stage.km
        val lo = maxOf(stage.startKm, stage.endKm - reach)
        val hi = minOf(next.endKm, stage.endKm + reach)
        val near = ride.stops.indices.filter { i ->
            i != 0 && i != ride.stops.lastIndex && ride.stops[i].kind == Stop.Kind.STOP &&
                stopKm.getOrNull(i)?.let { it > lo && it < hi || i == stage.endStop } == true
        }
        val tags = stopTags(ride.stops)
        val stops = near.map { i ->
            // A stop in a town is shown with the town's name: "Albergo Sole, Foggia".
            val town = towns.filter { abs(it.km - stopKm[i]) <= Stages.WALK_KM }.minByOrNull { abs(it.km - stopKm[i]) }?.name
                ?: stage.endTown.takeIf { i == stage.endStop }
            Candidate(i, ride.stops[i].name, stopKm[i], i == stage.endStop, town, tag = tags[i])
        }
        // A town too close to a stop of the ride is that stop: not offered twice.
        val offered = towns.filter { t ->
            t.km > lo && t.km < hi && stops.none { abs(it.km - t.km) <= Stages.WALK_KM }
        }.map { t ->
            val after = (1 until ride.stops.lastIndex).firstOrNull { (stopKm.getOrNull(it) ?: Double.MAX_VALUE) > t.km } ?: ride.stops.lastIndex
            Candidate(
                index = null, name = null, km = t.km,
                current = stage.endStop == null && stage.endTown == t.name && abs(stage.endKm - t.km) <= Stages.WALK_KM,
                town = t.name, point = t.point, insertAt = after,
            )
        }
        return (stops + offered).sortedBy { it.km }
    }

    /**
     * The ride with day [day] of [stages] ending at [candidate]: that stop becomes an overnight, and a
     * cap-split ride gets the cap that keeps the days before and after it, so moving an end never
     * cuts a day in two.
     */
    fun moved(ride: Ride, stages: List<Stage>, day: Int, candidate: Candidate): Ride {
        val marked = if (candidate.index != null) ride.withOvernight(candidate.index, true) else {
            val point = candidate.point ?: return ride
            val at = candidate.insertAt.coerceIn(1, ride.stops.size.coerceAtLeast(1))
            ride.copy(stops = ride.stops.toMutableList().also { it.add(at, Stop(candidate.town, point, Stop.Kind.STOP, overnight = true)) })
        }
        val cap = ride.dayCap?.takeIf { it.valid } ?: return marked
        val after = stages.size - day
        val total = stages.lastOrNull()?.endKm ?: return marked
        val km = maxOf(candidate.km / day, if (after > 0) (total - candidate.km) / after else 0.0) * 1.001
        val hours = km * Stages.secondsPerKm(ride) / 3600.0
        return marked.copy(dayCap = if (cap.unit == DayCap.Unit.KM) DayCap(DayCap.Unit.KM, km) else DayCap(DayCap.Unit.HOURS, hours))
    }
}
