package io.github.nanunic9379.rideplan.nav

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class NowPlayingFoldTest {
    @Test
    fun startsFoldedToTheIcon() {
        assertFalse(NowPlayingFold().expanded)
    }

    @Test
    fun aTapOpensTheControls() {
        assertTrue(NowPlayingFold().touched().expanded)
    }

    @Test
    fun everyTouchIsANewValueSoTheWaitStartsAgain() {
        // The screen waits once per value: two touches must never compare equal.
        val first = NowPlayingFold().touched()
        val second = first.touched()
        assertNotEquals(first, second)
        assertTrue(second.expanded)
    }

    @Test
    fun foldingAlwaysGoesBackToTheIcon() {
        val open = NowPlayingFold().touched().touched()
        assertFalse(open.folded().expanded)
        // Folding a folded bubble changes nothing.
        assertEquals(NowPlayingFold().folded(), NowPlayingFold())
        // Opening it again after a fold is a new value too.
        assertNotEquals(open, open.folded().touched())
        assertTrue(open.folded().touched().expanded)
    }

    @Test
    fun hiddenUntilAnotherTrackStarts() {
        val song = NowPlayingInfo("Song", "Artist", isPlaying = true)
        val hide = NowPlayingHide().hide(song)
        assertFalse(hide.shows(song))
        // Play/pause or the controls changing is still the same track.
        assertFalse(hide.shows(song.copy(isPlaying = false, canSkipNext = false)))
        assertTrue(hide.shows(NowPlayingInfo("Next song", "Artist", isPlaying = true)))
        assertTrue(hide.shows(NowPlayingInfo("Song", "Someone else", isPlaying = true)))
    }

    @Test
    fun shownUnlessHiddenAndOnlyWithMedia() {
        val song = NowPlayingInfo("Song", null, isPlaying = true)
        assertTrue(NowPlayingHide().shows(song))
        assertFalse(NowPlayingHide().shows(null))
    }
}
