package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.StopPlan
import kotlin.math.ceil

/**
 * Clock arithmetic for the navigation screen (#107): when the rider gets to the next stop and
 * to the finish, and how that compares with the planned time of the stop.
 * Times are minutes after midnight and may exceed a day; [StopPlan.timeText] wraps them.
 */
object NavEta {
    /** Arrivals within this many minutes of the plan count as on time. */
    const val ON_TIME_MIN = 1

    enum class Status { NONE, ON_TIME, LATE, EARLY }

    /** The clock [seconds] from [nowMinutes] (rounded up to the minute). */
    fun clockAfter(nowMinutes: Int, seconds: Double): Int = nowMinutes + ceil(seconds.coerceAtLeast(0.0) / 60).toInt()

    /**
     * Minutes between the estimate [eta] and the [planned] time of the day: positive = late.
     * The nearest day is used, so 00:05 against a plan of 23:55 is 10 minutes late.
     */
    fun deltaMinutes(eta: Int, planned: Int): Int {
        val day = StopPlan.MINUTES_PER_DAY
        val d = (((eta - planned) % day) + day) % day
        return if (d > day / 2) d - day else d
    }

    fun status(eta: Int, planned: Int?): Status {
        if (planned == null) return Status.NONE
        val d = deltaMinutes(eta, planned)
        return when {
            d > ON_TIME_MIN -> Status.LATE
            d < -ON_TIME_MIN -> Status.EARLY
            else -> Status.ON_TIME
        }
    }

    /** "+10" or "-3" for a late or early arrival, null when on time or without a plan. */
    fun deltaText(eta: Int, planned: Int?): String? {
        if (planned == null) return null
        val d = deltaMinutes(eta, planned)
        return when (status(eta, planned)) {
            Status.LATE -> "+$d"
            Status.EARLY -> "−${-d}"
            else -> null
        }
    }

    /** Pauses still to take at [upcoming] stops: they delay the finish. */
    fun pauseMinutes(upcoming: List<StopMark>): Int = upcoming.sumOf { it.stop.plan?.pauseMinutes ?: 0 }

    /** The finish: riding time left plus the [pauseMinutes] still to take. */
    fun finishClock(nowMinutes: Int, remainingSeconds: Double, pauseMinutes: Int): Int =
        clockAfter(nowMinutes, remainingSeconds + pauseMinutes * 60.0)
}
