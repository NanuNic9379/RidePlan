package io.github.nanunic9379.rideplan.nav

/** The now playing controls fold back to their round icon this long after the last touch (#431). */
internal const val NOW_PLAYING_COLLAPSE_MS = 30_000L

/**
 * The now playing bubble during navigation (#431): a small round icon until it is tapped, then the
 * controls until [NOW_PLAYING_COLLAPSE_MS] pass without a touch on them. [lastTouchMs] is null while folded.
 */
internal data class NowPlayingFold(val lastTouchMs: Long? = null) {
    val expanded: Boolean get() = lastTouchMs != null

    /** A tap on the icon or any touch on the open controls: open, and the wait starts again. */
    fun touched(nowMs: Long): NowPlayingFold = NowPlayingFold(nowMs)

    /** How long the controls stay open from [nowMs]; null while folded. */
    fun collapseInMs(nowMs: Long): Long? =
        lastTouchMs?.let { (it + NOW_PLAYING_COLLAPSE_MS - nowMs).coerceAtLeast(0L) }

    /** Folded again once the wait is over, otherwise unchanged. */
    fun at(nowMs: Long): NowPlayingFold = if (collapseInMs(nowMs) == 0L) NowPlayingFold() else this
}
