package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.Stages

/**
 * The end of one day of a multi-day ride on the navigated line (#821): where it is, which day it
 * closes and how long tomorrow's riding is.
 *
 * [day]: 1 for the first day. [days]: how many days the ride has. [alongM]: metres from the start of the
 * line. [nextSeconds]: riding time and pauses of the next day, from the time model; null without time.
 */
data class DayDone(val day: Int, val days: Int, val alongM: Double, val nextSeconds: Double?)

/**
 * The days' ends of the ride on the line the rider is navigating (#821). They come from the active
 * [Stages] of the original ride (the same days the plan sheet shows) and are found on the current
 * line by place, so a re-route in the middle keeps the numbering: a day end that the new road no
 * longer passes simply is not there.
 *
 * The finish is not a day end: it has its own arrival.
 */
class DayEnds private constructor(val ends: List<DayDone>) {
    val isEmpty: Boolean get() = ends.isEmpty()

    /**
     * The day end the rider has just reached, or null. Only when the rider stands (or rolls slowly)
     * within [ARRIVE_M] of it, never while moving, and each day end only once: [doneDay] is the last
     * day already shown.
     */
    fun arrived(alongM: Double, motion: RideMotion, doneDay: Int): DayDone? {
        if (motion == RideMotion.MOVING) return null
        return ends.firstOrNull { it.day > doneDay && kotlin.math.abs(alongM - it.alongM) <= ARRIVE_M }
    }

    companion object {
        /** Reached within this distance of the day end, metres: hotel car parks are not exactly on the road. */
        const val ARRIVE_M = 80.0

        /** A day end counts as on the line within this offset, metres. */
        const val SNAP_M = 150.0

        val NONE = DayEnds(emptyList())

        fun of(route: NavRoute, original: Ride): DayEnds {
            if (!Stages.active(original)) return NONE
            val stages = Stages.split(original)
            if (stages.size < 2) return NONE
            val line = route.line
            // Each day end is searched after the previous one: a loop passes the same place twice.
            var from = 0.0
            val found = stages.dropLast(1).map { stage ->
                val point = stage.stops.lastOrNull()?.point ?: return@map null
                line.firstNear(point, SNAP_M, from)?.also { from = it.along }
            }
            val model = route.time
            return DayEnds(
                found.mapIndexedNotNull { i, snap ->
                    snap ?: return@mapIndexedNotNull null
                    val toM = if (i == found.lastIndex) line.length else found[i + 1]?.along
                    val seconds = if (toM != null && toM > snap.along) model?.etaSeconds(snap.along, toM) else null
                    DayDone(i + 1, stages.size, snap.along, seconds)
                },
            )
        }
    }
}
