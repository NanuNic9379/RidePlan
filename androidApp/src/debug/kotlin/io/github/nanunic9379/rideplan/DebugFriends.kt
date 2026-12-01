package io.github.nanunic9379.rideplan

import android.content.Intent
import io.github.nanunic9379.rideplan.live.FriendPosition
import io.github.nanunic9379.rideplan.live.FriendsFeed
import io.github.nanunic9379.rideplan.nav.RouteLine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

/**
 * Debug builds only (#200): fake friends riding the opened ride, to try the friends on the map
 * without the group transport. Off unless the app is started with
 * `adb shell am start -S -n io.github.nanunic9379.rideplan/.MainActivity --ez rideplan.fakeFriends true`.
 * The release source set has a stub that returns null.
 */
internal object DebugFriends {
    private const val EXTRA = "rideplan.fakeFriends"
    private const val UPDATE_MS = 15_000L

    fun feed(intent: Intent?): FriendsFeed? {
        if (intent?.getBooleanExtra(EXTRA, false) != true) return null
        return FriendsFeed { ride, _ ->
            flow {
                val line = RouteLine(ride.line)
                val start = System.currentTimeMillis()
                while (true) {
                    val now = System.currentTimeMillis()
                    val minutes = (now - start) / 60_000.0
                    val out = ArrayList<FriendPosition>()
                    // Anna leads at 70 km/h, then her phone goes quiet after 4 minutes: she fades, then disappears.
                    if (minutes < 4) out += at(line, "anna", "Anna", 1_500 + minutes * 70_000 / 60, 70, false, now)
                    // Luca stops for good 500 m from the start after one minute: "Luca stopped".
                    val lucaStopped = minutes >= 1
                    out += at(line, "luca", "Luca", 500.0 + if (lucaStopped) 0.0 else minutes * 30_000 / 60, if (lucaStopped) 0 else 30, lucaStopped, now)
                    // Marco rides slowly behind: he falls behind the group.
                    out += at(line, "marco", "Marco", minutes * 25_000 / 60, 25, false, now)
                    emit(out)
                    delay(UPDATE_MS)
                }
            }
        }
    }

    private fun at(line: RouteLine, id: String, name: String, alongM: Double, kmh: Int, stopped: Boolean, now: Long): FriendPosition {
        val p = line.pointAt(alongM.coerceAtMost(line.length))!!
        return FriendPosition(id, name, p.lat, p.lon, kmh, stopped, now)
    }
}
