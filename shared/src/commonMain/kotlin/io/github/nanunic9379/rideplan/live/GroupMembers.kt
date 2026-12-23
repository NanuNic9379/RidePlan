package io.github.nanunic9379.rideplan.live

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock

/** A member of a group (#835) who is sharing right now, as the map and the group page need them. */
data class GroupMember(val groupId: String, val view: FriendView)

/**
 * The members of [groupIds] who are sharing now, from [hub]: the newest position of each, aged and
 * dropped like friends on a ride ([FriendsState]), refreshed every few seconds. Each group is
 * listened to only while it is in [groupIds] and this composable is on screen; with no [hub] (no
 * relay, no platform support) nobody is listed. Marker ids are prefixed with the group id and
 * coloured by it, so two groups never clash on the map. [me]: where the rider is, for distances.
 */
@Composable
fun rememberGroupMembers(hub: LiveShareHub?, groupIds: List<String>, me: () -> LatLon? = { null }): List<GroupMember> {
    val states = remember(hub) { mutableStateMapOf<String, List<FriendView>>() }
    val currentMe = rememberUpdatedState(me)
    // A new link of a group changes its key: the listening must start again with it, or it goes on with the old one (#856).
    val keyIds = groupIds.map { hub?.keyIdOf(it) }
    LaunchedEffect(hub, groupIds, keyIds) {
        if (hub == null) return@LaunchedEffect
        coroutineScope {
            groupIds.forEach { id ->
                launch {
                    val state = FriendsState()
                    val arrived = Channel<Unit>(Channel.CONFLATED)
                    launch { hub.positionsOf(id).collect { state.receive(it); arrived.trySend(Unit) } }
                    launch { hub.picturesOf(id).collect { state.pictures(it); arrived.trySend(Unit) } }
                    try {
                        while (true) {
                            val snapshot = state.update(currentMe.value(), null, null, Clock.System.now().toEpochMilliseconds())
                            states[id] = snapshot.friends.map { it.copy(id = "$id:${it.id}", colorSeed = id) }
                            withTimeoutOrNull(REFRESH_MS) { arrived.receive() }
                        }
                    } finally {
                        states.remove(id)
                    }
                }
            }
        }
    }
    return groupIds.flatMap { id -> states[id].orEmpty().map { GroupMember(id, it) } }
}

private const val REFRESH_MS = 5_000L
