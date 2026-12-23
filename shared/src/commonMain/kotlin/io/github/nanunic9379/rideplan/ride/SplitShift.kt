package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.FuelReservePoints
import io.github.nanunic9379.rideplan.route.StationOnRide

/**
 * What the split engine moved, and why (#822). Every note belongs to the day end it is shown
 * with, [endDay]: the reasons of [DayEndReasons] say it in plain words.
 */
sealed interface ShiftNote {
    val endDay: Int

    /** The reserve point [reserveKm] fell before the end of the day with no fuel stop before it: the end moved from [fromKm] to [toKm]. */
    data class FuelMovedEarlier(override val endDay: Int, val fromKm: Double, val toKm: Double, val reserveKm: Double) : ShiftNote

    /** The reserve point [reserveKm] is inside the day and the day carries the fuel stop [name] at [stationKm] before the end. */
    data class FuelStopAdded(override val endDay: Int, val name: String?, val stationKm: Double, val reserveKm: Double) : ShiftNote

    /** A cold stretch at the start of [nextDay] (forecast [tempC] at [forecastMinutes], [coldKmAfterStart] km after the start): it starts [delayMinutes] later, at [newStartMinutes]. */
    data class ColdStartLater(
        override val endDay: Int,
        val nextDay: Int,
        val delayMinutes: Int,
        val newStartMinutes: Int,
        val coldKmAfterStart: Double,
        val tempC: Double,
        val forecastMinutes: Int,
    ) : ShiftNote

    /** The same cold stretch crossed on day [endDay] instead, in the warmer hours: the end moved from [fromKm] to [toKm], past it. */
    data class ColdEndMoved(
        override val endDay: Int,
        val nextDay: Int,
        val fromKm: Double,
        val toKm: Double,
        val coldKmAfterStart: Double,
        val tempC: Double,
        val forecastMinutes: Int,
    ) : ShiftNote

    /** Neither a later start nor a later end clears the cold stretch at the start of [nextDay]: the plan keeps it and says so. */
    data class ColdKept(override val endDay: Int, val nextDay: Int, val coldKmAfterStart: Double, val tempC: Double, val forecastMinutes: Int) : ShiftNote
}

/**
 * The days after the shifts: [endsKm] the end of every day but the last (road km, as [Stage.endKm]),
 * [startMinutes] when each day leaves (clock minutes, the day's index is day - 1), the [notes] in order.
 */
data class ShiftPlan(val endsKm: List<Double>, val startMinutes: List<Int>, val notes: List<ShiftNote>) {
    val isEmpty: Boolean get() = notes.isEmpty()

    /** The notes shown with the end of [day]. */
    fun notesOf(day: Int): List<ShiftNote> = notes.filter { it.endDay == day }
}

/**
 * The cold layer for the shifts: the forecast along the route ([weather]), the time model of the
 * ride ([timeModel], metres along the route; its [TimeModel.dayStartMinutes] is the morning start),
 * the phone's midnight of each day ([dayMidnightMs]: day 1 -> UTC epoch millis), the temperature
 * [coldC] at or below which a stretch counts as cold and the latest clock minute a day may arrive
 * ([latestArriveMinutes]: sunset minus the margin; null = no limit).
 */
class ColdLayer(
    val weather: WeatherModel,
    val timeModel: TimeModel,
    val dayMidnightMs: (Int) -> Long,
    val coldC: Double,
    val latestArriveMinutes: Int? = null,
)

/**
 * Moves the day ends of a split ride for two layers (#822), pure like [SplitSuggestion]:
 * - Fuel: a day end never falls after the reserve point without a fuel stop before it. The end moves
 *   earlier (to a stop near the reserve point, else the reserve point itself); a day that has the stop
 *   before its end says so.
 * - Cold: a cold stretch in the first [COLD_HOURS] of a day is not crossed at the forecast cold hour:
 *   the day starts later (up to [MAX_DELAY_MINUTES], never past the sunset limit), else the end of
 *   the day before moves past the stretch so it is crossed in the warmer hours.
 */
object SplitShift {
    /** The first hours of a day where a cold stretch counts. */
    const val COLD_HOURS = 3.0
    const val MAX_DELAY_MINUTES = 120
    const val DELAY_STEP_MINUTES = 30

    /** How far from its end (as a share of the day) an end may move to land on a stop. */
    const val WINDOW = 0.25

    private const val MIN_MOVE_KM = 1.0
    private const val CLEAR_KM = 1.0
    private const val STEP_M = WeatherModel.STEP_M
    private const val MINUTE_MS = 60_000L

    /**
     * [stages]: the split to adjust; [candidatesKm]: road km of the ride stops a day may end at;
     * [fuel] and [cold]: the layers, each optional.
     */
    fun adjust(stages: List<Stage>, candidatesKm: List<Double> = emptyList(), fuel: FuelLegs? = null, cold: ColdLayer? = null): ShiftPlan {
        val total = stages.lastOrNull()?.endKm ?: 0.0
        val ends = stages.dropLast(1).map { it.endKm }.toMutableList()
        val firstStart = cold?.timeModel?.dayStartMinutes ?: Timetable.DAY_START_MIN
        val starts = MutableList(stages.size) { firstStart }
        val notes = mutableListOf<ShiftNote>()
        if (stages.size < 2) return ShiftPlan(ends, starts, notes)
        val refills = fuel?.let { FuelReservePoints.refills(it.stations, total, it.firstLegKm, it.fullLegKm) }.orEmpty()

        fun uncovered(endKm: Double): Double? {
            if (fuel == null) return null
            refills.firstOrNull { (r, s) -> r <= endKm && s.km > endKm }?.let { return it.first }
            val next = refills.lastOrNull()?.let { it.second.km + fuel.fullLegKm } ?: fuel.firstLegKm
            return next.takeIf { it < total && it <= endKm }
        }

        if (fuel != null) {
            for (i in ends.indices) {
                val start = if (i == 0) 0.0 else ends[i - 1]
                val end = ends[i]
                val reserve = uncovered(end)
                if (reserve != null && reserve > start + MIN_MOVE_KM) {
                    val lo = maxOf(start + MIN_MOVE_KM, reserve - WINDOW * (end - start))
                    val to = candidatesKm.filter { it > start + MIN_MOVE_KM && it >= lo && it <= reserve }.maxOrNull() ?: reserve
                    ends[i] = to
                    notes += ShiftNote.FuelMovedEarlier(i + 1, end, to, reserve)
                }
                for ((r, s) in refills) {
                    if (r > start && r <= ends[i] && s.km <= ends[i]) notes += stopAdded(i + 1, r, s)
                }
            }
        }

        if (cold != null) {
            for (d in 2..stages.size) {
                val s = ends[d - 2]
                val dayEnd = if (d - 1 < ends.size) ends[d - 1] else total
                val hit = coldAhead(cold, d, s, starts[d - 1]) ?: continue
                val temp = cold.weather.tempAt(hit * 1000, etaMs(cold, d, s, starts[d - 1], hit)) ?: cold.coldC
                val forecast = clockOf(cold, d, etaMs(cold, d, s, starts[d - 1], hit))
                val kmAfter = hit - s
                // Later start: the first step where the stretch is no longer cold and the day still arrives in time.
                val delay = (DELAY_STEP_MINUTES..MAX_DELAY_MINUTES step DELAY_STEP_MINUTES).firstOrNull { delay ->
                    val st = starts[d - 1] + delay
                    coldAhead(cold, d, s, st) == null && arrivesInTime(cold, st, s, dayEnd)
                }
                if (delay != null) {
                    starts[d - 1] += delay
                    notes += ShiftNote.ColdStartLater(d - 1, d, delay, starts[d - 1], kmAfter, temp, forecast)
                    continue
                }
                val moved = endPast(cold, d, s, starts[d - 1], ends, total, candidatesKm, ::uncovered, starts)
                if (moved != null) {
                    notes += ShiftNote.ColdEndMoved(d - 1, d, s, moved, kmAfter, temp, forecast)
                    ends[d - 2] = moved
                } else {
                    notes += ShiftNote.ColdKept(d - 1, d, kmAfter, temp, forecast)
                }
            }
        }
        return ShiftPlan(ends, starts, notes)
    }

    private fun stopAdded(day: Int, reserve: Double, s: StationOnRide) =
        ShiftNote.FuelStopAdded(day, s.station.name ?: s.station.brand, s.km, reserve)

    private fun etaMs(cold: ColdLayer, day: Int, fromKm: Double, startMin: Int, atKm: Double): Long =
        cold.dayMidnightMs(day) + (cold.timeModel.clockAt(startMin.toDouble(), fromKm * 1000, atKm * 1000) * MINUTE_MS).toLong()

    private fun clockOf(cold: ColdLayer, day: Int, ms: Long): Int =
        (((ms - cold.dayMidnightMs(day)) / MINUTE_MS).toInt()).mod(StopPlan.MINUTES_PER_DAY)

    /** The first cold km (road km) in the first hours of the day [day] that leaves [fromKm] at [startMin]; null when none. */
    private fun coldAhead(cold: ColdLayer, day: Int, fromKm: Double, startMin: Int): Double? {
        val tm = cold.timeModel
        val reach = tm.alongAtClock(startMin + COLD_HOURS * 60, startMin.toDouble(), fromKm * 1000)
        val ahead = (reach - fromKm * 1000).coerceAtLeast(0.0)
        val m = cold.weather.coldAlongM(fromKm * 1000, cold.coldC, { a -> etaMs(cold, day, fromKm, startMin, a / 1000) }, ahead)
        return m?.let { it / 1000 }
    }

    private fun arrivesInTime(cold: ColdLayer, startMin: Int, fromKm: Double, toKm: Double): Boolean {
        val latest = cold.latestArriveMinutes ?: return true
        return cold.timeModel.clockAt(startMin.toDouble(), fromKm * 1000, toKm * 1000) <= latest + 1e-6
    }

    /**
     * The end of the day before [day], moved past the cold stretch at the start of [day] so it is
     * crossed in the previous day's hours; null when no end works: it must be warm there, stay in
     * [WINDOW] of the old end, before the next end and with no uncovered reserve point.
     */
    private fun endPast(
        cold: ColdLayer,
        day: Int,
        startKm: Double,
        startMin: Int,
        ends: List<Double>,
        total: Double,
        candidatesKm: List<Double>,
        uncovered: (Double) -> Double?,
        starts: List<Int>,
    ): Double? {
        // Where the cold stretch ends at the forecast hour of the day.
        var cur = startKm * 1000
        var extent = startKm * 1000
        val limit = cold.timeModel.alongAtClock(startMin + COLD_HOURS * 60, startMin.toDouble(), startKm * 1000)
        while (cur <= limit) {
            val t = cold.weather.tempAt(cur, etaMs(cold, day, startKm, startMin, cur / 1000))
            if (t != null && t <= cold.coldC) extent = cur
            cur += STEP_M
        }
        val past = extent / 1000 + CLEAR_KM
        val prevStart = if (day >= 3) ends[day - 3] else 0.0
        val dayKm = startKm - prevStart
        val nextEnd = if (day - 1 < ends.size) ends[day - 1] else total
        val maxEnd = minOf(startKm + WINDOW * dayKm, nextEnd - MIN_MOVE_KM)
        if (past > maxEnd) return null
        val to = candidatesKm.filter { it >= past && it <= maxEnd }.minOrNull() ?: past
        if (uncovered(to) != null) return null
        // The stretch must not be cold when day day-1 reaches it (no forecast there counts as not cold).
        val prevMin = starts[day - 2]
        var a = startKm * 1000
        while (a <= to * 1000) {
            val t = cold.weather.tempAt(a, etaMs(cold, day - 1, prevStart, prevMin, a / 1000))
            if (t != null && t <= cold.coldC) return null
            a += STEP_M
        }
        if (!arrivesInTime(cold, prevMin, prevStart, to)) return null
        // After the move the day must start clear of the cold stretch.
        return to.takeIf { coldAhead(cold, day, it, startMin) == null }
    }
}
