package io.github.nanunic9379.rideplan.nav

/** The now playing controls fold back to their round icon this long after the last touch (#431). */
internal const val NOW_PLAYING_COLLAPSE_MS = 30_000L

/**
 * The now playing bubble during navigation (#431): a small round icon until it is tapped, then the
 * controls until [NOW_PLAYING_COLLAPSE_MS] pass without a touch on them, or until the rider folds them.
 *
 * There is no clock in here on purpose. Every touch makes a new value ([touches] counts them), the
 * screen waits [NOW_PLAYING_COLLAPSE_MS] for each value with the same clock that runs its effects and
 * then folds unconditionally. The first version compared a second clock after the wait and did
 * nothing when the two disagreed: the value did not change, so the wait never started again and the
 * controls stayed open for good.
 */
internal data class NowPlayingFold(val expanded: Boolean = false, val touches: Int = 0) {
    /** A tap on the icon or any touch on the open controls: open, and the wait starts again. */
    fun touched(): NowPlayingFold = NowPlayingFold(expanded = true, touches = touches + 1)

    /** The wait is over, or the rider tapped the fold button: back to the round icon. */
    fun folded(): NowPlayingFold = copy(expanded = false)
}

/** What identifies a track for [NowPlayingHide]: title and artist, as shown. */
internal fun NowPlayingInfo.trackKey(): String = title + "\u0000" + artist.orEmpty()

/**
 * Hiding the bubble for a while (#431): a long press on the round icon hides it until another track
 * starts, then it comes back folded. Turning it off for good is the switch in Settings.
 */
internal data class NowPlayingHide(val hiddenTrack: String? = null) {
    fun hide(info: NowPlayingInfo): NowPlayingHide = NowPlayingHide(info.trackKey())

    fun shows(info: NowPlayingInfo?): Boolean = info != null && info.trackKey() != hiddenTrack
}
