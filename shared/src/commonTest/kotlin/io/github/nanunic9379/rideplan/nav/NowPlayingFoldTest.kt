package io.github.nanunic9379.rideplan.nav

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NowPlayingFoldTest {
    @Test
    fun startsFoldedToTheIcon() {
        val fold = NowPlayingFold()
        assertFalse(fold.expanded)
        assertNull(fold.collapseInMs(1_000))
        assertEquals(fold, fold.at(1_000_000))
    }

    @Test
    fun aTapOpensTheControlsForThirtySeconds() {
        val open = NowPlayingFold().touched(1_000)
        assertTrue(open.expanded)
        assertEquals(30_000L, open.collapseInMs(1_000))
        assertEquals(1_000L, open.collapseInMs(30_000))
        assertTrue(open.at(30_999).expanded)
        assertFalse(open.at(31_000).expanded)
        assertEquals(0L, open.collapseInMs(90_000))
    }

    @Test
    fun everyTouchRestartsTheWait() {
        val open = NowPlayingFold().touched(0).touched(20_000)
        assertTrue(open.at(45_000).expanded)
        assertEquals(5_000L, open.collapseInMs(45_000))
        assertFalse(open.at(50_000).expanded)
    }
}
