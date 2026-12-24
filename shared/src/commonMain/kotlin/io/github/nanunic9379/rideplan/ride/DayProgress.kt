package io.github.nanunic9379.rideplan.ride

/**
 * Day by day (#821): which days of a multi-day ride are done and which one can be started. Days are ridden in
 * order, so the progress is one number: how many days from the first are done.
 */
object DayProgress {
    enum class State { DONE, NEXT, LATER }

    /** Progress that cannot be right (negative, or all [days] done: a finished trip starts over) counts as none. */
    fun normalized(daysDone: Int, days: Int): Int = if (daysDone in 0 until days) daysDone else 0

    /** The state of [day] (1 = first) when [daysDone] days are done and the ride has [days]. */
    fun stateOf(day: Int, daysDone: Int, days: Int): State {
        val done = normalized(daysDone, days)
        return when {
            day <= done -> State.DONE
            day == done + 1 -> State.NEXT
            else -> State.LATER
        }
    }

    /** The first day that is not done; null only for a ride without days. */
    fun next(daysDone: Int, days: Int): Int? = (normalized(daysDone, days) + 1).takeIf { it <= days }

    /** Only the next day gets "Go day N": a later day cannot be ridden before the one before it is done. */
    fun canGo(day: Int, daysDone: Int, days: Int): Boolean = stateOf(day, daysDone, days) == State.NEXT

    /**
     * The days done after navigation reached the end of [day]: that day counts only when it is the next one (riding a
     * done day again or a later one changes nothing). The end of the last day closes the trip: back to none.
     */
    fun afterArrival(daysDone: Int, day: Int, days: Int): Int {
        val done = normalized(daysDone, days)
        return when {
            day >= days && done >= days - 1 -> 0
            day == done + 1 -> day
            else -> done
        }
    }
}
