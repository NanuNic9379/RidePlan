package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.distanceKm
import io.github.nanunic9379.rideplan.route.Curves
import io.github.nanunic9379.rideplan.route.RouteOptions

/**
 * A detour from the group's route during a group ride (#407). The planned route is put on hold
 * while it lasts; "Back to group route" (or reaching the rider) picks it up again.
 */
sealed interface Detour {
    /** To another rider's live position, [target] the last one known: it moves, the road follows. */
    data class ToRider(val id: String, val nickname: String, val target: LatLon) : Detour

    /** Off the group's route, to the finish by the fastest roads. */
    data object Fastest : Detour
}

/** The rules of the detours (#407), without any platform. */
object GroupDetour {
    /** The rider moved at least this far from where the road was computed to: compute it again. */
    const val MOVED_M = 150.0

    /** At most one new road to a moving rider in this time, so the voice does not keep changing. */
    const val FOLLOW_EVERY_MS = 30_000L

    /** Closer than this to the rider counts as reached: the group route comes back. */
    const val REACHED_M = 80.0

    /**
     * The options of a detour: the same bike and the same "avoid" choices (tolls, ferries, unpaved,
     * motorways the bike may not use), without what makes a road longer on purpose: curves, going
     * around towns and the riding mode.
     */
    fun options(planned: RouteOptions): RouteOptions =
        planned.copy(curves = Curves.NORMAL, avoidTowns = false, mode = null)

    /** Where a detour goes: the rider, or the finish of the planned ride. */
    fun stops(detour: Detour, plannedStops: List<Stop>): List<Stop> = when (detour) {
        is Detour.ToRider -> listOf(Stop(detour.nickname, detour.target))
        Detour.Fastest -> listOfNotNull(plannedStops.lastOrNull())
    }

    /**
     * Whether the road to a moving rider is computed again: they moved [MOVED_M] from [routedTo]
     * and the last road is at least [FOLLOW_EVERY_MS] old.
     */
    fun shouldFollow(routedTo: LatLon?, now: LatLon, routedAtMs: Long, nowMs: Long): Boolean {
        if (routedTo == null) return true
        if (nowMs - routedAtMs < FOLLOW_EVERY_MS) return false
        return distanceKm(routedTo, now) * 1000 >= MOVED_M
    }

    /** The rider is reached: close enough to them. */
    fun reached(me: LatLon, rider: LatLon): Boolean = distanceKm(me, rider) * 1000 <= REACHED_M
}
