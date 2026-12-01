package io.github.nanunic9379.rideplan

import android.content.Intent
import io.github.nanunic9379.rideplan.live.FriendsFeed

/** Release builds never carry fake friends (#200): see the debug source set. */
internal object DebugFriends {
    @Suppress("UNUSED_PARAMETER")
    fun feed(intent: Intent?): FriendsFeed? = null
}
