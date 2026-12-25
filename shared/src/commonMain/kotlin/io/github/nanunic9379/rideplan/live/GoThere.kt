package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.ride.LatLon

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

    /** The id of a marker as the group's feed names it: markers of a group on its own are prefixed with "<groupId>:". */
    fun memberKey(markerId: String, groupId: String): String = markerId.removePrefix("$groupId:")

    /** What "Go there" starts for [info], or null when it must stay a plain route. */
    fun targetFor(switchOn: Boolean, info: MemberCardInfo): GoThereTarget? {
        val group = shareGroup(switchOn, info) ?: return null
        return GoThereTarget(group, memberKey(info.view.id, group), info.view.nickname, MemberCard.routeTarget(info.view))
    }

}
