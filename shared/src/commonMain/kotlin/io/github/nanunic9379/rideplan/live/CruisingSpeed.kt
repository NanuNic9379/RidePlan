package io.github.nanunic9379.rideplan.live

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A friend's cruising speed (#433): the typical speed while actually riding, worked out on this
 * phone from the speeds the friend already shares with the group (nothing new is sent).
 *
 * The speeds arrive in [PositionCodec.SPEED_BUCKET_KMH]-wide buckets, so each one counts as the
 * middle of its bucket. Only moving positions count: "stopped" and the slowest bucket (traffic
 * lights, walking the bike) are left out, so stops do not drag the figure down. Each speed weighs
 * as long as it held, up to the next position: the phone sends more often when fast, and a plain
 * average would lean that way. The fastest and slowest [trim] of the riding time are dropped,
 * so a GPS spike or a crawl through a village does not move it.
 */
class CruisingSpeed(
    /** Only the last part of the ride counts: the figure follows the kind of road. */
    private val windowMs: Long = 20 * 60_000L,
    /** No figure before this much riding time: two positions say nothing. */
    private val minRidingMs: Long = 2 * 60_000L,
    /** A gap longer than this (lost signal, private zone) counts as this much at most. */
    private val maxGapMs: Long = 90_000L,
    /** Share of the riding time dropped at each end. */
    private val trim: Double = 0.1,
) {
    private class Sample(val atMs: Long, val kmh: Double?)

    private val samples = ArrayDeque<Sample>()

    /** A position received at [atMs] (this phone's clock): [speedKmh] is the bucket's lower bound. */
    fun add(speedKmh: Int?, stopped: Boolean, atMs: Long) {
        val last = samples.lastOrNull()
        if (last != null && atMs <= last.atMs) return
        val moving = !stopped && speedKmh != null && speedKmh >= MIN_MOVING_KMH
        samples.addLast(Sample(atMs, if (moving) bucketMidKmh(speedKmh!!) else null))
    }

    /** The cruising speed in km/h, whole; null until there is enough riding to tell. */
    fun kmh(nowMs: Long): Int? {
        val from = nowMs - windowMs
        // The oldest sample is kept while it still covers part of the window.
        while (samples.size > 1 && samples[1].atMs <= from) samples.removeFirst()
        val weighted = ArrayList<Pair<Double, Long>>()
        for (i in samples.indices) {
            val s = samples[i]
            val speed = s.kmh ?: continue
            val start = maxOf(s.atMs, from)
            val end = min(samples.getOrNull(i + 1)?.atMs ?: nowMs, s.atMs + maxGapMs)
            if (end > start) weighted += speed to (end - start)
        }
        val total = weighted.sumOf { it.second }
        if (total < minRidingMs) return null
        weighted.sortBy { it.first }
        val cut = total * trim
        var skipped = 0.0
        var kept = 0.0
        var sum = 0.0
        for ((speed, w) in weighted) {
            // The part of this weight inside [cut, total - cut].
            val lo = maxOf(skipped, cut)
            val hi = min(skipped + w, total - cut)
            if (hi > lo) {
                sum += speed * (hi - lo)
                kept += hi - lo
            }
            skipped += w
        }
        return if (kept > 0) (sum / kept).roundToInt() else null
    }

    companion object {
        /** Lower bound of the first bucket that counts as riding. */
        const val MIN_MOVING_KMH = PositionCodec.SPEED_BUCKET_KMH

        /** The middle of the speed bucket starting at [lowerKmh]. */
        fun bucketMidKmh(lowerKmh: Int): Double = lowerKmh + PositionCodec.SPEED_BUCKET_KMH / 2.0
    }
}
