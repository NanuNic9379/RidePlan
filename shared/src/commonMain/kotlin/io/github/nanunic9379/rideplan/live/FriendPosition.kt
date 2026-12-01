package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import kotlinx.coroutines.flow.Flow

/**
 * One position of a friend riding with you (#16, #200), as received from the group.
 * [id]: stable for the friend during the ride (e.g. their key in the group). [nickname]: the name
 * they chose for the group. [speedKmh]: null when their phone did not send it. [stopped]: the
 * friend's phone says the bike is standing still. [receivedAtMs]: wall clock (epoch ms) of this
 * phone when the position arrived, not the sender's clock: the two phones may disagree.
 */
data class FriendPosition(
    val id: String,
    val nickname: String,
    val lat: Double,
    val lon: Double,
    val speedKmh: Int?,
    val stopped: Boolean,
    val receivedAtMs: Long,
) {
    val point: LatLon get() = LatLon(lat, lon)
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
}
