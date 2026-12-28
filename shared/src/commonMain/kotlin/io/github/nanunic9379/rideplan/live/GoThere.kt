package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.route.RouteState

/**
 * "Go there" on a member's card on the map (#974), when it also shares with the member's group:
 * navigation starts towards [target], sharing with [groupId] only, and follows [memberId].
 * [memberId] is the id the group's feed uses in navigation (no group prefix).
 */
data class GoThereTarget(val groupId: String, val memberId: String, val nickname: String, val target: LatLon)

/** The pure rules of "Go there shares with the group" (#974). */
object GoThere {
    /**
     * The group a "Go there" shares with: the member's own group, and only when the switch is on and
     * the member belongs to a group of this phone. Null = a plain route to the fixed position, no sharing.
     */
    fun shareGroup(switchOn: Boolean, info: MemberCardInfo): String? = info.groupId?.takeIf { switchOn && it.isNotBlank() }

    /**
     * The id whose group a navigation shares with and shows on the map (#988): the group of "Go there",
     * else the ride the rider is taken to the start of ([approachTo]), else the ride itself, else the group
     * still being shared with after the last ride ([sharedNow]). Without any group, [savedId].
     */
    fun navigationGroup(goThere: String?, approachTo: String?, savedId: String?, sharedNow: String?, hasGroup: (String) -> Boolean): String? =
        goThere ?: listOfNotNull(approachTo, savedId, sharedNow).firstOrNull(hasGroup) ?: savedId

    /** The id of a marker as the group's feed names it: markers of a group on its own are prefixed with "<groupId>:". */
    fun memberKey(markerId: String, groupId: String): String = markerId.removePrefix("$groupId:")

    /** What "Go there" starts for [info], or null when it must stay a plain route. */
    fun targetFor(switchOn: Boolean, info: MemberCardInfo): GoThereTarget? {
        val group = shareGroup(switchOn, info) ?: return null
        return GoThereTarget(group, memberKey(info.view.id, group), info.view.nickname, MemberCard.routeTarget(info.view))
    }
}

/**
 * What a pending "Take me there" / "Go there" (#401, #974) does on each change of the plan, the ride and
 * the route. Pure, so the order of events is tested instead of watched on a phone.
 */
object PendingTrip {
    enum class Step {
        /** Nothing pending: leave everything as it is. */
        NONE,
        /** The road is not ready yet. */
        WAIT,
        /** The road is ready: keep the ride and start navigation. */
        NAVIGATE,
        /** Routing failed: the trip is over, the rider stays in the plan. */
        ABANDON,
        /** The rider pressed Done before the road was ready: navigation is theirs to start, sharing stays. */
        FINISHED_BY_HAND,
        /** The rider left planning: the trip is over. */
        CANCELLED,
    }

    fun step(pending: Boolean, hasPlan: Boolean, hasRide: Boolean, straightLines: Boolean, route: RouteState): Step = when {
        !pending -> Step.NONE
        !hasPlan -> if (hasRide) Step.FINISHED_BY_HAND else Step.CANCELLED
        route is RouteState.Failed || route is RouteState.NotCovered -> Step.ABANDON
        hasRide && !straightLines && route == RouteState.Idle -> Step.NAVIGATE
        else -> Step.WAIT
    }

    /** Whether "Go there" sharing must be dropped: only when the trip is really over, not when Done was pressed. */
    fun dropsSharing(step: Step): Boolean = step == Step.ABANDON || step == Step.CANCELLED
}
