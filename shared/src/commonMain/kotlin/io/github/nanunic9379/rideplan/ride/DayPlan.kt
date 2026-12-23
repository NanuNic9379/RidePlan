package io.github.nanunic9379.rideplan.ride

import kotlin.math.ceil

/**
 * One day of the ride with its own clock (#231): when the group leaves in the morning and gets to
 * the end of the day, and when it is at each stop. A single-day ride is one plan from the
 * [Timetable]; a multi-day trip (#12) restarts the clock every morning, because the [Timetable]
 * runs on without sleeping and would put day 2 at 33:00.
 *
 * [startMinutes], [arriveMinutes]: clock minutes on the day's own date (an arrival can pass 1440).
 * [minutes]: minutes after the first day's midnight, by ride stop index: the start leaves, every
 * other stop of the day is reached (the overnight stop that ends a day is reached on that day).
 * [shiftable]: the stops whose planned times move when the day is moved earlier or later.
 */
class DayPlan(
    val day: Int,
    val startMinutes: Int?,
    val arriveMinutes: Int?,
    val minutes: Map<Int, Int?>,
    val shiftable: List<Int>,
    val end: LatLon,
    val endIndex: Int?,
    /** The ride stop the day starts at; null when the day starts on the road. */
    val startIndex: Int? = null,
) {
    /** The ride stop indices reached on this day, the day's start excluded. */
    val arrivals: Map<Int, Int?> get() = minutes.filterKeys { it !in startOnly }
    private val startOnly: Set<Int> get() = if (day == 1) setOf(0) else emptySet()
    val hasTimes: Boolean get() = startMinutes != null

    companion object {
        private const val DAY = StopPlan.MINUTES_PER_DAY

        /** The days of [ride]: one without overnights or a cap, else one per stage of [Stages.split] (with the [towns] its ends were named for). */
        fun of(ride: Ride, table: Timetable, towns: List<Town> = emptyList()): List<DayPlan> {
            val stages = if (Stages.active(ride)) Stages.split(ride, towns = towns) else emptyList()
            if (stages.size <= 1) return listOf(single(ride, table))
            return multi(ride, table, stages)
        }

        private fun single(ride: Ride, table: Timetable): DayPlan {
            val first = table.rows.firstOrNull()
            val minutes = table.rows.associate { it.index to (if (it.index == 0) it.departure ?: it.arrival else it.arrival) }
            val last = ride.stops.lastIndex
            return DayPlan(
                1, first?.let { it.departure ?: it.arrival }, table.finish, minutes,
                ride.stops.indices.filter { ride.stops[it].plan?.time != null },
                ride.stops.lastOrNull()?.point ?: LatLon(0.0, 0.0), last.takeIf { it >= 0 }, 0.takeIf { ride.stops.isNotEmpty() },
            )
        }

        private fun multi(ride: Ride, table: Timetable, stages: List<Stage>): List<DayPlan> {
            val geo = Polyline(ride.line)
            val scale = if (geo.length > 1e-9) ride.lengthKm / geo.length else 1.0
            val km = Stages.stopPositions(ride, geo).map { it * scale }
            val firstStart = table.rows.firstOrNull()?.let { it.departure ?: it.arrival }
            var previousStart: Int? = null
            return stages.mapIndexed { d, stage ->
                val eps = 1e-3
                // A stop belongs to the stage it is reached in; the start of the ride to the first.
                val inside = ride.stops.indices.filter { i ->
                    if (i == 0) d == 0 else km[i] > stage.startKm + eps && km[i] <= stage.endKm + eps
                }
                val startIndex = stage.startStop
                val planned = startIndex?.let { ride.stops[it].plan?.time }
                val start = planned ?: if (d == 0) firstStart else previousStart
                previousStart = start
                var pauses = 0
                val minutes = LinkedHashMap<Int, Int?>()
                for (i in inside) {
                    val into = if (stage.km > eps) ((km[i] - stage.startKm) / stage.km * stage.seconds / 60.0) else 0.0
                    val time = ride.stops[i].plan?.time
                    val at = when {
                        start == null -> null
                        i == 0 -> start
                        time != null && time >= start && i != stage.endStop -> time
                        else -> (start + into + pauses).toInt()
                    }
                    minutes[i] = at?.let { d * DAY + it }
                    if (i != 0 && i != stage.endStop) pauses += ride.stops[i].plan?.pauseMinutes ?: 0
                }
                val arrive = start?.let { (it + stage.seconds / 60.0 + pauses).toInt() }
                val shiftable = buildList {
                    startIndex?.takeIf { ride.stops[it].plan?.time != null }?.let { add(it) }
                    inside.filter { it != stage.endStop && it != 0 && ride.stops[it].plan?.time != null }.forEach { add(it) }
                    if (stage.endStop == ride.stops.lastIndex && ride.stops[stage.endStop].plan?.time != null) add(stage.endStop)
                    if (d == 0 && ride.stops.firstOrNull()?.plan?.time != null && 0 !in this) add(0)
                }.distinct().sorted()
                DayPlan(stage.day, start, arrive, minutes, shiftable, stage.stops.last().point, stage.endStop, startIndex)
            }
        }
    }
}

/** Moving the times of a day earlier so the ride gets there in the light (#231). */
object LeaveEarlier {
    /** The shift is a multiple of this, in minutes: a time a rider can say and remember. */
    const val STEP_MINUTES = 15

    /** A suggestion needing more than this is not offered: it is no longer "leave a bit earlier". */
    const val MAX_MINUTES = 180

    private const val MINUTE_MILLIS = 60_000L

    /**
     * How many minutes earlier the group must leave so the arrival at [arriveMillis] is [leadMinutes]
     * before [sunsetMillis] or more: rounded up to [STEP_MINUTES]. Null when it is already fine or
     * the shift would pass [MAX_MINUTES].
     */
    fun minutes(arriveMillis: Long, sunsetMillis: Long, leadMinutes: Int): Int? {
        val lateMillis = arriveMillis + leadMinutes * MINUTE_MILLIS - sunsetMillis
        if (lateMillis <= 0) return null
        val late = ceil(lateMillis / MINUTE_MILLIS.toDouble()).toInt()
        val steps = (late + STEP_MINUTES - 1) / STEP_MINUTES
        return (steps * STEP_MINUTES).takeIf { it <= MAX_MINUTES }
    }

    /** [time] (minutes after midnight) moved by [by] minutes, wrapping around midnight. */
    fun shifted(time: Int, by: Int): Int = (time + by).mod(StopPlan.MINUTES_PER_DAY)
}
