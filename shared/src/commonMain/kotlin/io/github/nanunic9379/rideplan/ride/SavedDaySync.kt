package io.github.nanunic9379.rideplan.ride

/**
 * Keeps the day of the ride on the map in step with the saved one (#79), one way only: the map
 * follows a day changed elsewhere (the ride's page), and nothing else. The saved day also changes
 * because the map itself was just saved, and is still missing for a moment after a new ride gets its
 * id; copying it back then made the two chase each other without end, and the route start over each time.
 * One instance per saved ride; [known] is the saved day when the ride came on screen.
 */
class SavedDaySync(private var known: Int?) {
    /** The saved day is now [saved]: whether the ride on the map, whose day is [shown], takes it. */
    fun follows(shown: Int?, saved: Int?): Boolean {
        val before = known
        known = saved
        return saved != before && shown == before
    }
}
