package io.github.nanunic9379.rideplan.ride

import kotlin.math.floor

/**
 * The single source of time along a ride: when the rider is at a point of the route, and where
 * the rider is at a time. Riding time, the pauses planned at stops and the nights of a
 * multi-day ride all live here, so the plan sheet, the ETA chips and the voice answer the same
 * question with the same figures.
 *
 * Distances are metres along the unscaled polyline (the same measure as `RouteLine.along`);
 * a later route index can feed [along] values in without changes here.
 * Times of the day are minutes after midnight of the first day and may exceed 1440.
 */
class TimeModel(
    knots: List<Knot>,
    stops: List<StopPoint> = emptyList(),
    val dayStartMinutes: Int = Timetable.DAY_START_MIN,
    /** The rider's pace against the map's (#819): 1.06 = 6 % slower. Scales every riding time, not the pauses. */
    val paceFactor: Double = 1.0,
) {
    /** Cumulative riding [seconds] from the start at [alongM]; both never decrease. */
    data class Knot(val alongM: Double, val seconds: Double)

    /**
     * A stop with a pause: [pauseMinutes] is the time the group stays; after an [overnight]
     * stop the clock restarts the next morning. The finish is not a stop of the model.
     */
    data class StopPoint(val alongM: Double, val pauseMinutes: Int = 0, val overnight: Boolean = false)

    private val knots: List<Knot> = knots.sortedBy { it.alongM }.let { sorted ->
        val pace = paceFactor.takeIf { it.isFinite() && it > 0 } ?: 1.0
        if (pace == 1.0) sorted else sorted.map { it.copy(seconds = it.seconds * pace) }
    }
    val stops: List<StopPoint> = stops.sortedBy { it.alongM }

    val lengthM: Double get() = knots.lastOrNull()?.alongM ?: 0.0

    /** Riding time of the whole route, without pauses. */
    val ridingSeconds: Double get() = knots.lastOrNull()?.seconds ?: 0.0

    /** Cumulative riding seconds at [alongM] (clamped to the route). */
    fun ridingAt(alongM: Double): Double {
        if (knots.isEmpty()) return 0.0
        val i = knots.indexOfFirst { alongM <= it.alongM }
        if (i < 0) return knots.last().seconds
        if (i == 0) return knots[0].seconds
        val a = knots[i - 1]
        val b = knots[i]
        return a.seconds + (b.seconds - a.seconds) * (alongM - a.alongM) / (b.alongM - a.alongM)
    }

    /** The first along reached after [seconds] of riding (inverse of [ridingAt]). */
    fun alongAtRiding(seconds: Double): Double {
        if (knots.isEmpty()) return 0.0
        val i = knots.indexOfFirst { seconds <= it.seconds }
        if (i < 0) return knots.last().alongM
        if (i == 0) return knots[0].alongM
        val a = knots[i - 1]
        val b = knots[i]
        return a.alongM + (b.alongM - a.alongM) * (seconds - a.seconds) / (b.seconds - a.seconds)
    }

    /** Riding time from [fromM] to [toM], without pauses. */
    fun ridingSeconds(fromM: Double, toM: Double): Double = (ridingAt(toM) - ridingAt(fromM)).coerceAtLeast(0.0)

    /** The stops whose pause lies on the way: after [floorM] and before [toM]. */
    fun stopsBetween(floorM: Double, toM: Double): List<StopPoint> = stops.filter { it.alongM > floorM && it.alongM < toM }

    /** Minutes of pause at the stops after [floorM] and before [toM]. */
    fun pauseMinutes(floorM: Double, toM: Double = Double.POSITIVE_INFINITY): Int =
        stopsBetween(floorM, toM).sumOf { it.pauseMinutes }

    /**
     * Seconds from [fromM] to [toM]: riding time plus the pauses on the way (nights not
     * included, see [clockAt]). Pauses count for stops after [floorM], by default the ones ahead of [fromM].
     */
    fun etaSeconds(fromM: Double, toM: Double = lengthM, floorM: Double = fromM): Double =
        ridingSeconds(fromM, toM) + pauseMinutes(floorM, toM) * 60.0

    /** The next overnight stop after [floorM], where the day ends. */
    fun dayEndAfter(floorM: Double): StopPoint? = stops.firstOrNull { it.overnight && it.alongM > floorM }

    /**
     * The clock (minutes) on arrival at [toM], leaving [fromM] at [startMinutes]: pauses and
     * nights between are taken into account. Pauses count after [floorM].
     */
    fun clockAt(startMinutes: Double, fromM: Double, toM: Double, floorM: Double = fromM): Double {
        var clock = startMinutes
        var at = fromM
        for (stop in stopsBetween(floorM, toM)) {
            clock += ridingSeconds(at, stop.alongM) / 60
            at = maxOf(at, stop.alongM)
            clock += stop.pauseMinutes
            if (stop.overnight) clock = nextMorning(clock, dayStartMinutes)
        }
        return clock + ridingSeconds(at, toM) / 60
    }

    /**
     * Where the rider is at [minutes] of the clock, leaving [fromM] at [startMinutes] (inverse
     * of [clockAt]). During a pause or a night it is the stop; before the start [fromM];
     * after the end the finish.
     */
    fun alongAtClock(minutes: Double, startMinutes: Double, fromM: Double, floorM: Double = fromM): Double {
        if (minutes <= startMinutes) return fromM
        var clock = startMinutes
        var at = fromM
        for (stop in stopsBetween(floorM, Double.POSITIVE_INFINITY)) {
            val arrive = clock + ridingSeconds(at, stop.alongM) / 60
            if (minutes < arrive) return alongAtRiding(ridingAt(at) + (minutes - clock) * 60)
            at = maxOf(at, stop.alongM)
            var leave = arrive + stop.pauseMinutes
            if (stop.overnight) leave = nextMorning(leave, dayStartMinutes)
            if (minutes < leave) return stop.alongM
            clock = leave
        }
        return alongAtRiding(ridingAt(at) + (minutes - clock) * 60)
    }

    companion object {
        /** The first [dayStart] after [minutes]: the next morning, also when the night runs past midnight. */
        fun nextMorning(minutes: Double, dayStart: Int): Double {
            val day = StopPlan.MINUTES_PER_DAY
            val sameDay = floor(minutes / day) * day + dayStart
            return if (sameDay > minutes) sameDay else sameDay + day
        }
    }
}
