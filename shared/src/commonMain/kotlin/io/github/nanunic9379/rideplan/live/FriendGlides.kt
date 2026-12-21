package io.github.nanunic9379.rideplan.live

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm

/**
 * Smooth rider markers (#622). Friends' positions arrive every 15-60 s ([SharePolicy]); drawn as
 * they are the markers jump. Each new fix starts a glide from where the marker is drawn now to the
 * fix, lasting about the time since the previous fix (clamped). The marker never goes past the
 * last fix (no extrapolation), and does not glide when the friend is stale or stopped, the jump
 * is large, or [animate] is false (reduced motion, Battery Saver): it is then drawn at the fix.
 *
 * No UI and no clock of its own: callers pass the wall clock ([nowMs]), so it is unit-testable.
 */
class FriendGlides(private val config: GlideConfig = GlideConfig()) {
    private class Glide(val from: LatLon, val to: LatLon, val startMs: Long, val durationMs: Long, val fixAtMs: Long)

    private val glides = HashMap<String, Glide>()

    /** Takes the friends as they are now: starts a glide for each one whose position changed. */
    fun observe(friends: List<FriendView>, nowMs: Long, animate: Boolean) {
        glides.keys.retainAll(friends.mapTo(HashSet()) { it.id })
        for (f in friends) {
            val old = glides[f.id]
            val fixAt = nowMs - f.ageMs
            if (old != null && old.to == f.point) continue
            val shown = old?.let { pointAt(it, nowMs) }
            val still = old == null || shown == null || !animate || f.stale || f.stopped ||
                distanceKm(shown, f.point) * 1000 > config.maxGlideM || fixAt <= old.fixAtMs
            glides[f.id] = if (still) Glide(f.point, f.point, nowMs, 0, fixAt)
            else Glide(shown!!, f.point, nowMs, glideMs(fixAt - old!!.fixAtMs), fixAt)
        }
    }

    /** True while at least one marker is still on its way to its fix. */
    fun active(nowMs: Long): Boolean = glides.values.any { nowMs - it.startMs < it.durationMs }

    /** [friends] with the position drawn at [nowMs]. A friend not yet observed keeps its fix. */
    fun apply(friends: List<FriendView>, nowMs: Long): List<FriendView> =
        friends.map { f ->
            val g = glides[f.id]
            if (g == null || g.to != f.point) f else f.copy(point = pointAt(g, nowMs))
        }

    /** The glide time for a gap of [sinceLastFixMs] between two fixes. */
    fun glideMs(sinceLastFixMs: Long): Long = sinceLastFixMs.coerceIn(config.minGlideMs, config.maxGlideMs)

    private fun pointAt(g: Glide, nowMs: Long): LatLon = interpolate(g.from, g.to, g.startMs, g.durationMs, nowMs)

    companion object {
        /** [from] to [to] over [durationMs] from [startMs], clamped, never beyond [to]. */
        fun interpolate(from: LatLon, to: LatLon, startMs: Long, durationMs: Long, nowMs: Long): LatLon {
            if (durationMs <= 0) return to
            val t = ((nowMs - startMs).toDouble() / durationMs).coerceIn(0.0, 1.0)
            // Linear: a rider moves at a steady pace between two fixes, with no ease at the ends.
            return LatLon(from.lat + (to.lat - from.lat) * t, from.lon + (to.lon - from.lon) * t)
        }
    }
}

/** Limits of the glide, in the same spirit as the 15-60 s of [SharePolicy]. */
data class GlideConfig(
    val minGlideMs: Long = 2_000L,
    val maxGlideMs: Long = 20_000L,
    /** A bigger jump (e.g. a lost signal found again) is not a ride: the marker moves at once. */
    val maxGlideM: Double = 2_000.0,
)
