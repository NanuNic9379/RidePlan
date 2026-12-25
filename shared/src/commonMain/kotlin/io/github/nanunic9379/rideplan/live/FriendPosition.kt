package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * One position of a friend riding with you (#16, #200), as received from the group.
 * [id]: stable for the friend during the ride (e.g. their key in the group). [nickname]: the name
 * they chose for the group. [speedKmh]: null when their phone did not send it. [stopped]: the
 * friend's phone says the bike is standing still. [receivedAtMs]: wall clock (epoch ms) of this
 * phone when the position arrived, not the sender's clock: the two phones may disagree.
 * [sequence]: the sender's counter, the same over the relays and over Bluetooth (#201); null when
 * unknown. [nearby]: this copy came over Bluetooth from a bike in range.
 */
data class FriendPosition(
    val id: String,
    val nickname: String,
    val lat: Double,
    val lon: Double,
    val speedKmh: Int?,
    val stopped: Boolean,
    val receivedAtMs: Long,
    val sequence: Long? = null,
    val nearby: Boolean = false,
    /** This friend navigates to you (#967); null when not, or when it is for someone else. */
    val ridingToMe: RidingToMe? = null,
) {
    val point: LatLon get() = LatLon(lat, lon)

    /**
     * True when this position should replace [old] of the same friend. With both sequence numbers
     * known the higher one wins, whichever channel brought it (#201): a relay copy arriving after
     * the Bluetooth one, or an older frame heard late, never moves the friend back. Otherwise the
     * one received last wins.
     */
    /** The same position as [old] heard once more, as when a "riding to you" notice (#893) arrives after it. */
    fun sameFixAs(old: FriendPosition): Boolean = sequence != null && sequence == old.sequence && receivedAtMs == old.receivedAtMs

    fun newerThan(old: FriendPosition): Boolean =
        if (sequence != null && old.sequence != null) sequence > old.sequence else receivedAtMs >= old.receivedAtMs
}

/**
 * Where friends' positions come from during a navigation: the encrypted group transport (#198),
 * or a fake in debug builds. Only collected while navigating [ride]; cancelling the flow stops it.
 */
fun interface FriendsFeed {
    /**
     * Positions as they arrive. An emission can hold one position or several: they are merged by
     * [FriendPosition.id], the most recent one per friend wins. [savedId]: the saved ride being
     * shown, which tells the ride group (#197); null for a ride that is not saved.
     */
    fun positions(ride: Ride, savedId: String?): Flow<List<FriendPosition>>

    /**
     * The profile pictures the friends of the group share, by [FriendPosition.id], each time one
     * arrives or goes; empty by default. Friends without one are drawn with their initials.
     */
    fun pictures(ride: Ride, savedId: String?): Flow<Map<String, RiderPicture>> = emptyFlow()

    /**
     * True once the group heard that the organiser renewed its link (the rider's copy no longer
     * reaches the group); empty by default.
     */
    fun renewed(ride: Ride, savedId: String?): Flow<Boolean> = emptyFlow()
}
