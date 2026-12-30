package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.stopTags
import io.github.nanunic9379.rideplan.ride.StopTags
import io.github.nanunic9379.rideplan.ride.StopPlan
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stages
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.distanceKm
import io.github.nanunic9379.rideplan.ride.stopsEditable
import kotlin.math.abs

/** The station has a price; a station of the no-price fallback ([RidePlanAdvisor.unpriced]) has none. */
val PricedStation.hasPrice: Boolean get() = !price.perLitre.isNaN()

/** One day of the ride in km along the route (the whole ride is one day when it is not split). */
data class DaySpan(val day: Int, val startKm: Double, val endKm: Double, val seconds: Double = 0.0)

/** Why a fuel stop is where it is: what the "Why this station" sheet explains. */
enum class FuelStopWhy {
    /** The cheapest open station of the window before the reserve point. */
    CHEAPEST_IN_WINDOW,

    /** No station in the window: the last one before it, so the stop moved earlier. */
    MOVED_EARLIER,

    /** The rider already has this fuel station as a stop: kept as it is. */
    RIDER_STOP,
}

/**
 * One fuel stop of the plan. [slot] is its position before the rider removed any stop (the key of "Use");
 * [letter] is the A, B, C of the map and the sheets. [choices] are the stations of the window (the chosen one
 * included), by km: what "Other stations in the window" lists.
 */
data class FuelStopPlan(
    val slot: Int,
    val letter: String,
    val day: Int,
    val dayStartKm: Double,
    val station: PricedStation,
    /** Where the reserve would start if the tank was full at the start of this leg (km along the route). */
    val reserveKm: Double,
    val windowFromKm: Double,
    val choices: List<PricedStation>,
    val why: FuelStopWhy,
) {
    val km: Double get() = station.km
    val kept: Boolean get() = why == FuelStopWhy.RIDER_STOP

    /** How far before the reserve point the stop is. */
    val beforeReserveKm: Double get() = (reserveKm - km).coerceAtLeast(0.0)
}

/** A window with no station at all and none before it either: the rider must be told. */
data class FuelGap(val day: Int, val fromKm: Double, val toKm: Double)

/**
 * What the ride needs for fuel: [stops] in ride order (the rider's own fuel stops, [FuelStopPlan.kept], included),
 * [gaps] where no station can be found, [legKm] the range from a full tank to the reserve.
 */
data class RidePlan(val legKm: Double, val days: List<DaySpan>, val stops: List<FuelStopPlan>, val gaps: List<FuelGap>) {
    /** The stops the rider does not have yet: what "Add to the ride" adds. */
    val suggested: List<FuelStopPlan> get() = stops.filter { !it.kept }

    /** The card is shown only when there is something to suggest or to warn about. */
    val needed: Boolean get() = suggested.isNotEmpty() || gaps.isNotEmpty()

    /**
     * The same plan with letters that fit a ride of [rideStops] (#987): a fuel stop the ride has keeps the letter it has
     * on the map and in the lists, the others take the ones after it, so no letter is there twice.
     */
    fun lettered(rideStops: List<Stop>): RidePlan {
        val own = stopTags(rideStops).withIndex().filter { it.value.letter != null }.map { it.index }.toMutableList()
        if (own.isEmpty()) return this
        val tags = stopTags(rideStops)
        var next = own.size
        return copy(
            stops = stops.map { s ->
                val at = if (!s.kept) null
                else own.firstOrNull { distanceKm(rideStops[it].point, s.station.station.station.point) < RidePlanAdvisor.SAME_PLACE_KM }
                if (at != null) own.remove(at)
                s.copy(letter = at?.let { tags[it].letter } ?: StopTags.letter(next++))
            },
        )
    }

    fun stopsOfDay(day: Int): List<FuelStopPlan> = stops.filter { it.day == day }

    companion object {
        val None = RidePlan(0.0, emptyList(), emptyList(), emptyList())
    }
}

/**
 * The fuel part of the Ride plan: where a bike with a full tank at the start of each day must stop to fuel, from the
 * range of [FuelModel] and the stations around the reserve points ([FuelReservePoints]). Pure: the stations, the days
 * and the rider's choices come in as values; there is no clock, no network and no UI here.
 *
 * Per day, from a full tank: the reserve point is [legKm] after the start of the leg. The stop is the cheapest open
 * station of the window before it (never after it). With no station in the window the stop moves earlier, to the last
 * one before it; with none at all the window is reported as a [FuelGap]. After a stop the tank is full again.
 * A fuel station the rider already has as a stop refuels too and stays.
 */
object RidePlanAdvisor {
    /** The window before a reserve point also gets this much margin, so a stop is not forced into the last 30 km. */
    const val MARGIN_KM = 20.0

    /** Length of the window before the reserve point: [FuelReservePoints.WINDOW_KM] plus the margin. */
    const val PLAN_WINDOW_KM = FuelReservePoints.WINDOW_KM + MARGIN_KM

    private const val EPS = 1e-6
    /** Safety stop, far above any ride: stops left out by it would look like none needed. */
    private const val MAX_STOPS = 1000


    /** A stop this close to a station (km) is that station. */
    internal const val SAME_PLACE_KM = 0.05

    /** The same station at km this close is one pass of the ride. */
    private const val SAME_PASS_KM = 1.0

    /**
     * The plan of a ride. [days]: the spans of the days (one span for the whole ride). [fullLegKm]: [FuelModel.fullLegKm],
     * null for a bike without a range (no plan). [riderStops]: stations the rider already has as stops. [chosen]: the
     * station (by id) the rider picked for a slot, from the window's choices. [dismissed]: stations (by id) the rider removed from the plan: the plan
     * is made again without them, so a later stop moves with the removal (a stop of the rider's own is never dropped). [isOpen]: false for a station known to be closed. [enabled]: the switch.
     * [reserveZoneKm]: the km of the reserve ([FuelModel.reserveKm]): a stop of the rider in it still refuels, the tank is not empty before it.
     */
    fun plan(
        stations: List<PricedStation>,
        days: List<DaySpan>,
        fullLegKm: Double?,
        riderStops: List<PricedStation> = emptyList(),
        chosen: Map<Int, Int> = emptyMap(),
        dismissed: Set<Int> = emptySet(),
        isOpen: (PricedStation) -> Boolean = { true },
        enabled: Boolean = true,
        reserveZoneKm: Double = 0.0,
    ): RidePlan {
        val leg = fullLegKm?.takeIf { it > 0 && it.isFinite() }
        if (!enabled || leg == null || days.isEmpty()) return RidePlan(leg ?: 0.0, days, emptyList(), emptyList())
        // A removed stop is gone from the candidates: the plan is made again, so the stops after it move with it.
        val usable = FuelPlanner.candidates(stations).filter(isOpen).filter { it.price.id !in dismissed }
        val rider = riderStops.sortedBy { it.km }
        val zone = reserveZoneKm.coerceAtLeast(0.0)
        val raw = ArrayList<FuelStopPlan>()
        val gaps = ArrayList<FuelGap>()
        for (day in days) {
            var cursor = day.startKm
            var reserve = cursor + leg
            // After a stop of the rider the day end may lie in the reserve zone: the road routed again can be a little longer.
            var afterOwn = false
            while (reserve + (if (afterOwn) zone else 0.0) < day.endKm - EPS && raw.size < MAX_STOPS) {
                // The rider's own stop that refuels: the last one before the reserve point; else the first one in the reserve zone,
                // still reachable before the tank is empty (a road routed again after the stops were added is longer, #894).
                val ahead = rider.filter { it.km > cursor + EPS && it.km < day.endKm - EPS }
                val own = ahead.lastOrNull { it.km <= reserve + EPS } ?: ahead.firstOrNull { it.km <= cursor + leg + zone + EPS }
                if (own != null) {
                    raw += FuelStopPlan(raw.size, "", day.day, day.startKm, own, reserve, reserve - PLAN_WINDOW_KM, listOf(own), FuelStopWhy.RIDER_STOP)
                    cursor = own.km
                    afterOwn = true
                    reserve = cursor + leg
                    continue
                }
                afterOwn = false
                val from = reserve - PLAN_WINDOW_KM
                val window = usable.filter { it.km > cursor + EPS && it.km >= from && it.km <= reserve + EPS }
                val slot = raw.size
                val pick = chosen[slot]?.let { id -> window.firstOrNull { it.price.id == id } }
                    ?: window.minWithOrNull(compareBy<PricedStation>({ it.price.perLitre }, { -it.km }))
                if (pick != null) {
                    raw += FuelStopPlan(slot, "", day.day, day.startKm, pick, reserve, from, window, FuelStopWhy.CHEAPEST_IN_WINDOW)
                    cursor = pick.km
                } else {
                    val earlier = usable.lastOrNull { it.km > cursor + EPS && it.km < from }
                    if (earlier == null) {
                        gaps += FuelGap(day.day, maxOf(from, cursor), reserve)
                        break
                    }
                    raw += FuelStopPlan(slot, "", day.day, day.startKm, earlier, reserve, from, listOf(earlier), FuelStopWhy.MOVED_EARLIER)
                    cursor = earlier.km
                }
                reserve = cursor + leg
            }
        }
        return RidePlan(leg, days, raw.mapIndexed { i, s -> s.copy(letter = StopTags.letter(i)) }, gaps)
    }

    /**
     * The stations of the ride without any price (no price tiles, or the price switch is off): the plan then falls
     * back to the reserve points of [FuelReservePoints.refills], the last station before each, with no price said.
     * Their ids are negative, so they never meet a real price id.
     */
    fun unpriced(stations: List<StationOnRide>): List<PricedStation> = stations.sortedBy { it.km }.mapIndexed { i, s ->
        PricedStation(s, StationPrice(-(i + 1), s.station.point, Double.NaN, "", ""), 0)
    }

    /**
     * The stations the plan chooses from (#1008): the [priced] ones, and every other station of the [road] with no price
     * said, as prices are known only in some countries. With both in a window the priced ones win.
     * [road] null: the stations of the road are not known yet, and none is given: from the priced ones alone the plan
     * would say that a country without prices has no station (#1047).
     */
    fun stations(priced: List<PricedStation>, road: List<StationOnRide>?): List<PricedStation> {
        if (road == null) return emptyList()
        // A price too old to use still says that there is a station.
        val usable = FuelPlanner.candidates(priced)
        val byPoint = usable.groupBy { it.station.station.point }
        // A road ridden twice passes the station twice, and the price was matched to one pass only.
        val rest = road.filter { s -> byPoint[s.station.point].orEmpty().none { abs(it.km - s.km) < SAME_PASS_KM } }
        val (priceKnown, unknown) = rest.partition { it.station.point in byPoint }
        return (usable + priceKnown.map { byPoint.getValue(it.station.point).first().copy(station = it) } + unpriced(unknown)).sortedBy { it.km }
    }

    /** The days of [ride] in km of a route of [totalKm]: its stages when it is split into days, else one span. */
    fun days(ride: Ride, totalKm: Double = ride.lengthKm): List<DaySpan> {
        if (totalKm <= 0) return emptyList()
        if (!Stages.active(ride)) return listOf(DaySpan(1, 0.0, totalKm))
        val stages = Stages.split(ride)
        if (stages.isEmpty()) return listOf(DaySpan(1, 0.0, totalKm))
        val scale = if (ride.lengthKm > 0) totalKm / ride.lengthKm else 1.0
        return stages.map { DaySpan(it.day, it.startKm * scale, it.endKm * scale, it.seconds) }
    }

    /** The stations of [priced] that [ride] already has as a stop in between (a fuel stop the rider added or saved). */
    fun riderFuelStops(ride: Ride, priced: List<PricedStation>, totalKm: Double = ride.lengthKm): List<PricedStation> {
        val inner = ride.stops.drop(1).dropLast(1)
        if (inner.isEmpty() || priced.isEmpty()) return emptyList()
        val near = inner.map { stop -> priced.filter { distanceKm(it.station.station.point, stop.point) < SAME_PLACE_KM } }
        if (near.all { it.isEmpty() }) return emptyList()
        val kms = FuelAlong.stopKms(ride.line, ride.stops.map { it.point }, totalKm)
        return inner.indices.mapNotNull { i ->
            // On a road ridden twice: the pass of the stop.
            near[i].minWithOrNull(compareBy({ distanceKm(it.station.station.point, inner[i].point) }, { abs(it.km - kms[i + 1]) }))
        }.distinctBy { it.price.id to it.km }
    }

    /**
     * The first stop of [stops] still ahead of the rider at [alongKm] that lies in the reserve window: from
     * [PLAN_WINDOW_KM] before the reserve point at [reserveAlongKm] on (a stop beyond it is still the plan's choice).
     * Null with fuel to spare, when nothing is planned ahead or the next planned stop is far from the reserve.
     */
    fun nextPlanned(stops: List<StationOnRide>, alongKm: Double, reserveAlongKm: Double): StationOnRide? =
        stops.filter { it.km > alongKm + PASSED_KM }.minByOrNull { it.km }
            ?.takeIf { it.km >= reserveAlongKm - PLAN_WINDOW_KM }

    private const val PASSED_KM = 0.2

    /**
     * The low-range warning [w] with the planned stop [planned] as its station, when the rider can reach it and it is
     * not beyond the station the warning would name: the plan, not another station, is what the rider is told about.
     * [stations]: every station of the route, to find the one after it for the gap.
     */
    fun preferPlanned(w: LowRangeWarning?, planned: StationOnRide?, stations: List<StationOnRide>, totalKm: Double, alongKm: Double, leftKm: Double): LowRangeWarning? {
        if (w == null || planned == null || planned.km <= alongKm + PASSED_KM) return w
        val toStation = planned.km - alongKm
        if (toStation > leftKm || planned.km > w.station.km + EPS || toStation > FuelRange.WARN_AHEAD_KM) return w
        val next = stations.filter { it.km > planned.km + PASSED_KM }.minByOrNull { it.km }
        return LowRangeWarning(planned, toStation, ((next?.km ?: totalKm) - planned.km).coerceAtLeast(0.0), next == null)
    }
}

/**
 * The ride with the fuel stops [at] added as normal stops (the same as "Refuel here" for each), so that Share, GPX and
 * navigation use them. The road is dropped and routed again.
 */
fun Ride.withFuelStopsAdded(at: List<StationOnRide>): Ride {
    if (!stopsEditable || stops.size < 2) return this
    // Every position is measured on the ride as it is now: after the first insert the road is gone.
    val kms = FuelAlong.stopKms(line, stops.map { it.point }, lengthKm)
    val fresh = at.filter { s -> stops.none { distanceKm(it.point, s.station.point) < 0.03 } }.sortedBy { it.km }
    if (fresh.isEmpty()) return this
    val out = stops.toMutableList()
    var added = 0
    for (s in fresh) {
        val index = (1 until stops.lastIndex).count { kms[it] <= s.km } + 1 + added
        out.add(index, Stop(s.station.label, s.station.point, Stop.Kind.STOP, plan = StopPlan(StopPlan.Purpose.FUEL)))
        added++
    }
    return copy(stops = out).unrouted()
}

/**
 * "Add to the ride" of the Ride plan card (#894): one action for the whole plan. [withDays] is the ride with the
 * planned days (the proposed cap and the day ends the fuel and cold layers moved); the fuel stops [fuel] go in on top
 * of it. A part that is switched off arrives here empty (the same ride, no stations) and adds nothing. No further
 * prompt: the caller edits once and shows one Undo that restores [before].
 */
object RidePlanApply {
    /** The ride after the tap, or [before] when there is nothing to add. */
    fun apply(before: Ride, withDays: Ride, fuel: List<StationOnRide>): Ride {
        val fresh = withDays.withFuelStopsAdded(fuel)
        return if (fresh == before) before else fresh
    }
}
