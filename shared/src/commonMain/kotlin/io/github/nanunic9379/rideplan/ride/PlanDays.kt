package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.personal.localUtcOffsetMinutes
import io.github.nanunic9379.rideplan.profile.civilDate
import kotlin.math.abs
import kotlin.time.Clock

private const val DAY_MILLIS = 86_400_000L
private const val MINUTE_MILLIS = 60_000L

/** The phone's clock for the plan: the instant and the UTC offset. Tests pass a fixed one. */
class PlanClock(val nowMillis: Long, val offsetMinutes: Int) {
    companion object {
        fun phone(): PlanClock {
            val now = Clock.System.now().toEpochMilliseconds()
            return PlanClock(now, localUtcOffsetMinutes(now))
        }
    }
}

/**
 * What the Ride plan reads from outside the ride (#829): the rider's pace, the towns along the road, the fuel
 * layer (stations and the bike's ranges), the kept forecast of this very ride for the cold layer and the
 * rider's thresholds. Every part is optional: without it that layer says nothing.
 */
data class PlanInputs(
    /** [RiderPace.factor] of the rider's outings; 1 without enough past rides or with the pace off. */
    val paceFactor: Double = 1.0,
    /** [DayTowns] along the road, offline; empty where the data has none. */
    val towns: List<Town> = emptyList(),
    /** Stations along the road and the ranges of the bike; null without a bike with a tank or without a station list. */
    val fuel: FuelLegs? = null,
    /** The kept forecast of this ride; null when there is none or the cold check or the weather is off. */
    val forecast: RideForecast? = null,
    val coldC: Int = WarnThresholds.DEFAULT_COLD_C,
    val darkLeadMinutes: Int = 0,
    val clock: PlanClock = PlanClock(0L, 0),
)

/** The ride day and the phone's clock, the way the sunset check of the ride sheet reads them (#231). */
internal class RideDayClock(val midnight: Long, val firstDate: Int, val offset: Int, val month: Int)

internal fun rideDayClock(ride: Ride, clock: PlanClock): RideDayClock {
    val today = RideWeather.localDay(clock.nowMillis, clock.offsetMinutes)
    val day = ride.date?.takeIf { it >= today } ?: today
    val midnight = RideWeather.midnightOf(day, clock.offsetMinutes)
    return RideDayClock(midnight, day, clock.offsetMinutes, civilDate(midnight + clock.offsetMinutes * MINUTE_MILLIS + DAY_MILLIS / 2).second)
}

/** The shared layers as one [SplitContext]: the time model's start and pauses, the sunset of [SolarTimes] mid-ride, pace, towns, fuel and cold. */
internal fun planContext(ride: Ride, inputs: PlanInputs, day: RideDayClock = rideDayClock(ride, inputs.clock)): SplitContext {
    val table = Timetable.of(ride, paceFactor = inputs.paceFactor)
    val start = table.rows.firstOrNull()?.let { it.departure ?: it.arrival }?.mod(StopPlan.MINUTES_PER_DAY) ?: Timetable.DAY_START_MIN
    val middle = ride.line.getOrNull(ride.line.size / 2)
    val sunset = middle?.let {
        val shift = SolarTimes.clockShiftMinutes(it, ride.stops.firstOrNull()?.point ?: ride.line.first(), day.offset)
        SolarTimes.sunsetOnClock(day.midnight + DAY_MILLIS / 2, it, shift)
    }?.let { SunsetWatch.clockMinutes(it, day.offset) }
    val margin = maxOf(SplitSuggestion.SUNSET_MARGIN_MINUTES, inputs.darkLeadMinutes)
    val weather = inputs.forecast?.model()
    // The ride's own time along its road: riding time of the whole ride with the rider's pace, one leg (the cold layer
    // only reads how far the rider gets in the first hours of a day).
    val cold = weather?.let {
        val lengthM = ride.lengthKm * 1000
        val model = TimeModel(
            listOf(TimeModel.Knot(0.0, 0.0), TimeModel.Knot(lengthM, Stages.secondsPerKm(ride) * ride.lengthKm)),
            dayStartMinutes = start,
            paceFactor = inputs.paceFactor,
        )
        ColdLayer(it, model, { d -> day.midnight + (d - 1) * DAY_MILLIS }, inputs.coldC.toDouble(), sunset?.let { s -> s - margin })
    }
    return SplitContext(
        startMinutes = start,
        pauseMinutes = table.pauseMinutes,
        sunsetMinutes = sunset,
        month = day.month,
        marginMinutes = margin,
        paceFactor = inputs.paceFactor,
        fuel = inputs.fuel,
        cold = cold,
        towns = inputs.towns,
    )
}

/** One place of a day: its [name] (a stop's name, a town) or null, then the kilometre, the ride stop [index] when it is one and its [tag]. */
data class PlanPlace(val name: String?, val km: Double, val index: Int?, val tag: StopTag? = null)

/**
 * One day of the plan (#829): where it starts and ends, the figures with the rider's pace, the arrival and the sunset
 * of that evening (clock minutes), why it ends there and where the end can move.
 * [reason] and [moves] are null / empty for the last day, which ends at the finish.
 */
class PlanDay(
    val day: Int,
    val from: PlanPlace,
    val to: PlanPlace,
    val startKm: Double,
    val endKm: Double,
    val seconds: Double,
    /** When the day leaves, clock minutes; later than the others after a "start later" of the cold layer. */
    val startMinutes: Int?,
    val arriveMinutes: Int?,
    val sunsetMinutes: Int?,
    val last: Boolean,
    val reason: DayEndReason?,
    val moves: List<DayMoves.Candidate>,
) {
    val km: Double get() = endKm - startKm
}

/**
 * The days of a ride as the plan shows them: the shifts of [SplitShift] applied, the reasons and the end moves.
 * [ride]: the ride with the day ends as overnight stops (what "Add to the ride" adds); [stages]: its days.
 */
class PlannedDays(
    val ride: Ride,
    val stages: List<Stage>,
    val days: List<PlanDay>,
    val shift: ShiftPlan?,
    val stopKm: List<Double>,
    /** Every day, with its own stops and pauses, is over before the sunset where it ends, on its date, with the margin. */
    val endsInLight: Boolean = false,
) {
    /** The days as the spans the fuel plan reads. */
    fun spans(): List<io.github.nanunic9379.rideplan.route.DaySpan> = days.map { io.github.nanunic9379.rideplan.route.DaySpan(it.day, it.startKm, it.endKm, it.seconds) }
}

object PlanDays {
    /** A shifted end this far from the split's own end is a move; less is the same place. */
    private const val MOVED_KM = 1.0

    /**
     * The days of [ride] (a ride with [Ride.dayCap] or overnights, or the ride with the proposed cap already set),
     * with the layers of [inputs] applied. Null when the ride is not in at least two days.
     */
    fun of(ride: Ride, inputs: PlanInputs): PlannedDays? {
        if (ride.line.size < 2 || ride.straightLines || ride.lengthKm <= 0 || !Stages.active(ride)) return null
        val first = Stages.split(ride, towns = inputs.towns)
        if (first.size < 2) return null
        val day = rideDayClock(ride, inputs.clock)
        val ctx = planContext(ride, inputs, day)
        val geo = Polyline(ride.line)
        val scale = if (geo.length > 1e-9) ride.lengthKm / geo.length else 1.0
        val shift = if (ctx.fuel != null || ctx.cold != null) SplitShift.adjust(first, SplitSuggestion.stopCandidates(ride), ctx.fuel, ctx.cold) else null
        // The shifts become real day ends: overnight stops at the moved places, so the days, the times and the
        // verdicts below are those of a ride that has them, and "Add to the ride" writes exactly what is shown.
        val moved = shift?.endsKm?.withIndex()?.any { (i, km) -> abs(km - first[i].endKm) >= MOVED_KM } == true
        val base = if (moved) withEnds(ride, first, shift!!.endsKm, inputs.towns, geo, scale) else ride
        val stages = Stages.split(base, towns = inputs.towns).takeIf { it.size == first.size } ?: return build(ride, first, null, ctx, day, inputs)
        return build(base, stages, shift, ctx, day, inputs)
    }

    private fun build(ride: Ride, stages: List<Stage>, shift: ShiftPlan?, ctx: SplitContext, day: RideDayClock, inputs: PlanInputs): PlannedDays {
        val geo = Polyline(ride.line)
        val scale = if (geo.length > 1e-9) ride.lengthKm / geo.length else 1.0
        val stopKm = Stages.stopPositions(ride, geo).map { it * scale }
        // A ride with no planned time still has a plan day: it leaves at the start of the context (the time model's own default).
        val first = ride.stops.firstOrNull()
        val timed = if (first != null && first.plan?.time == null) {
            ride.copy(stops = listOf(first.copy(plan = (first.plan ?: StopPlan()).copy(time = ctx.startMinutes))) + ride.stops.drop(1))
        } else ride
        val plans = DayPlan.of(timed, Timetable.of(timed, paceFactor = inputs.paceFactor), inputs.towns)
        val verdicts0 = DayVerdicts.of(
            plans, ride.stops, day.midnight, day.firstDate, day.offset, inputs.forecast?.stops.orEmpty(),
            WarnThresholds.of(inputs.coldC, inputs.darkLeadMinutes),
        )
        val firstStart = shift?.startMinutes?.firstOrNull()
        // The verdicts come from the map's time: the rider's pace and a later morning (#822) move the arrival, not the sunset.
        val verdicts = verdicts0.mapIndexed { i, v ->
            val delay = if (shift != null && firstStart != null) (shift.startMinutes.getOrNull(i) ?: firstStart) - firstStart else 0
            val extra = ((inputs.paceFactor - 1.0) * (stages.getOrNull(i)?.seconds ?: 0.0) / 60.0 + delay) * MINUTE_MILLIS
            if (v.arriveMillis == null || extra == 0.0) v
            else DayVerdict(v.day, v.dateDay, v.plan, v.sunsetMillis, v.arriveMillis + extra.toLong(), v.dark, v.darkMinutes, v.lightLeftMinutes, v.leaveEarlierMinutes, v.cold, v.lowestC)
        }
        val reasons = DayEndReasons.of(stages, verdicts, stopKm, day.offset, ctx.fuel, inputs.paceFactor, ctx.marginMinutes, shift)
        val tags = stopTags(ride.stops)
        val rows = stages.mapIndexed { i, stage ->
            val v = verdicts.firstOrNull { it.day == stage.day }
            val last = i == stages.lastIndex
            // A cold stretch can delay the morning of a day (#822): it leaves later and arrives later.
            val delay = if (shift != null && firstStart != null) (shift.startMinutes.getOrNull(i) ?: firstStart) - firstStart else 0
            val start = v?.plan?.startMinutes?.plus(delay)?.mod(StopPlan.MINUTES_PER_DAY)
            val arrive = v?.arriveMillis?.let { SunsetWatch.clockMinutes(it, day.offset) }
            PlanDay(
                day = stage.day,
                from = place(stage, start = true, tags),
                to = place(stage, start = false, tags),
                startKm = stage.startKm,
                endKm = stage.endKm,
                seconds = stage.seconds * inputs.paceFactor,
                startMinutes = start,
                arriveMinutes = arrive,
                sunsetMinutes = v?.sunsetMillis?.let { SunsetWatch.clockMinutes(it, day.offset) },
                last = last,
                reason = if (last) null else reasons.firstOrNull { it.day == stage.day },
                moves = if (last) emptyList() else DayMoves.candidates(ride, stages, stage.day, stopKm, inputs.towns),
            )
        }
        val endsInLight = verdicts.size == stages.size && verdicts.all { v ->
            val arrive = v.arriveMillis
            val sunset = v.sunsetMillis
            !v.isDark && arrive != null && sunset != null && sunset - arrive >= ctx.marginMinutes * MINUTE_MILLIS
        }
        return PlannedDays(ride, stages, rows, shift, stopKm, endsInLight)
    }

    internal fun place(stage: Stage, start: Boolean, tags: List<StopTag>): PlanPlace {
        val stop = if (start) stage.stops.firstOrNull() else stage.stops.lastOrNull()
        val index = if (start) stage.startStop else stage.endStop
        val town = if (start) stage.startTown else stage.endTown
        val name = stop?.name?.takeIf { it.isNotBlank() }?.substringBefore(',')?.trim()
        val label = when {
            name != null && town != null && !name.contains(town, ignoreCase = true) && index != null && index != 0 -> "$name, $town"
            name != null -> name
            else -> town
        }
        return PlanPlace(label, if (start) stage.startKm else stage.endKm, index, index?.let(tags::getOrNull))
    }

    /**
     * [ride] with each end of [endsKm] an overnight stop: a stop of the ride within [Stages.WALK_KM] of the end is
     * marked, else a new stop is inserted there, named for the town when there is one. The road is kept.
     */
    internal fun withEnds(ride: Ride, stages: List<Stage>, endsKm: List<Double>, towns: List<Town>, geo: Polyline, scale: Double): Ride {
        val stopKm = Stages.stopPositions(ride, geo).map { it * scale }
        var out = ride
        val inserts = ArrayList<Pair<Double, Stop>>()
        endsKm.forEachIndexed { i, km ->
            val own = stages[i].endStop
            val unchanged = abs(km - stages[i].endKm) < MOVED_KM
            val index = if (unchanged && own != null) own
            else ride.stops.indices.filter { it != 0 && it != ride.stops.lastIndex && ride.stops[it].kind == Stop.Kind.STOP }
                .filter { abs(stopKm[it] - km) <= Stages.WALK_KM }.minByOrNull { abs(stopKm[it] - km) }
            if (index != null) out = out.withOvernight(index, true)
            else {
                val town = DayTowns.at(towns, km, Stages.WALK_KM)
                inserts += km to Stop(town, geo.pointAt(km / scale), Stop.Kind.STOP, overnight = true)
            }
        }
        if (inserts.isEmpty()) return out.copy(dayCap = null)
        val stops = out.stops.toMutableList()
        for ((km, stop) in inserts.sortedByDescending { it.first }) {
            val at = (1 until out.stops.lastIndex).count { stopKm[it] <= km } + 1
            stops.add(at.coerceIn(1, stops.size - 1), stop)
        }
        // Every end is an overnight now: the cap would only cut the days between them again.
        return out.copy(stops = stops, dayCap = null)
    }

    /** How many days the ride has for "Go day N" and the day-done line; 0 when it has no days. */
    fun dayCount(ride: Ride, towns: List<Town>): Int = if (Stages.active(ride)) Stages.split(ride, towns = towns).size else 0

    /** Day [day] (1 = first) of [ride] as a ride of its own, for "Go day N"; null when the ride has no such day. */
    fun slice(ride: Ride, day: Int, towns: List<Town>): Ride? {
        if (!Stages.active(ride)) return null
        return Stages.split(ride, towns = towns).getOrNull(day - 1)?.takeIf { it.track.size > 1 }?.toRide(ride, ride.name.orEmpty())
    }

    /** The end of day [day] when it is not the last: how many days the ride has and how long tomorrow's riding is, with the rider's [pace]. Null for the last day. */
    fun dayDone(ride: Ride, day: Int, towns: List<Town>, pace: Double): io.github.nanunic9379.rideplan.nav.DayDone? {
        if (!Stages.active(ride)) return null
        val stages = Stages.split(ride, towns = towns)
        if (day < 1 || day >= stages.size) return null
        val next = stages[day]
        return io.github.nanunic9379.rideplan.nav.DayDone(
            day, stages.size, next.seconds.takeIf { it > 0 }?.times(pace),
            nextFrom = place(next, start = true, emptyList()).name, nextTo = place(next, start = false, emptyList()).name,
        )
    }

    /**
     * "Move the end" of [day] to [candidate]: the ride with that end an overnight. On a ride whose ends are
     * already overnights the old end is released first, so the end moves instead of a day being added.
     */
    fun moved(planned: PlannedDays, day: Int, candidate: DayMoves.Candidate): Ride {
        val stage = planned.stages.getOrNull(day - 1) ?: return planned.ride
        val ride = planned.ride
        val released = stage.endStop?.takeIf { stage.overnight && it != candidate.index }?.let { ride.withOvernight(it, false) } ?: ride
        return DayMoves.moved(released, planned.stages, day, candidate)
    }


    /** A day end with no stop of the ride near is named for a town this close to it (km of road), else by the placeholder. */
    private const val NAME_TOWN_KM = 15.0

    /**
     * The days of [planned] written into the ride as overnight stops (#894): each end is a stop of the ride (the stop
     * within walking distance, else a new one named for the town) and the day cap goes. The days then belong to the
     * stops, so a road routed again a little longer keeps the same days; a bare cap would cut them somewhere else.
     * An end with no name (no stop or town in reach) gets the nearest town within [NAME_TOWN_KM], else [placeholder] of its day.
     */
    fun committed(planned: PlannedDays, towns: List<Town>, placeholder: (day: Int) -> String): Ride =
        commit(planned.ride, planned.stages, towns, placeholder)

    /**
     * What "Add to the ride" writes for the days (#894). [planned]: the days as the plan shows them, null when the
     * plan could not build them. [proposalCap]: the cap of a split the app proposes, null for a ride the rider split
     * themselves. [withFuel]: the same tap adds fuel stops, so days kept as a bare cap are written as overnights too
     * (a longer road would cut a cap somewhere else and the fuel stops would no longer fit). Without a split to write
     * the ride is returned as it is.
     */
    fun forTap(before: Ride, planned: PlannedDays?, proposalCap: DayCap?, withFuel: Boolean, towns: List<Town>, placeholder: (day: Int) -> String): Ride {
        if (planned != null) return if (proposalCap != null || withFuel) committed(planned, towns, placeholder) else planned.ride
        val cap = proposalCap ?: return before
        val capped = before.copy(dayCap = cap)
        val stages = Stages.split(capped, towns = towns)
        return if (stages.size >= 2) commit(capped, stages, towns, placeholder) else before
    }

    private fun commit(ride: Ride, stages: List<Stage>, towns: List<Town>, placeholder: (day: Int) -> String): Ride {
        if (stages.size < 2 || ride.line.size < 2) return ride
        val geo = Polyline(ride.line)
        val scale = if (geo.length > 1e-9) ride.lengthKm / geo.length else 1.0
        val out = withEnds(ride, stages, stages.dropLast(1).map { it.endKm }, towns, geo, scale)
        // Every end has a name: the town near it, else "End of day N".
        val km = Stages.stopPositions(out, Polyline(out.line)).map { it * scale }
        var day = 0
        val named = out.stops.mapIndexed { i, s ->
            if (!s.overnight || i == 0 || i == out.stops.lastIndex) return@mapIndexed s
            day++
            if (!s.name.isNullOrBlank()) s
            else s.copy(name = DayTowns.at(towns, km.getOrElse(i) { 0.0 }, NAME_TOWN_KM) ?: placeholder(day))
        }
        return out.copy(stops = named)
    }
}
