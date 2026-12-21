package io.github.nanunic9379.rideplan.ui

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpeningIntroTimelineTest {
    private fun near(expected: Double, actual: Double, tolerance: Double = 1e-6) =
        assertTrue(abs(expected - actual) <= tolerance, "expected $expected, got $actual")

    private fun gate(
        coldStart: Boolean = true,
        fromLauncher: Boolean = true,
        enabled: Boolean = true,
        reducedMotion: Boolean = false,
        powerSaving: Boolean = false,
        screenReader: Boolean = false,
        navigating: Boolean = false,
    ) = OpeningIntroGate.shouldPlay(coldStart, fromLauncher, enabled, reducedMotion, powerSaving, screenReader, navigating)

    @Test
    fun playsOnAColdStartFromTheLauncher() = assertTrue(gate())

    @Test
    fun neverOnAWarmStartOrARecreatedActivity() = assertFalse(gate(coldStart = false))

    @Test
    fun neverWhenALinkOrNotificationOpensTheApp() = assertFalse(gate(fromLauncher = false))

    @Test
    fun theSwitchReducedMotionBatterySaverAndScreenReaderSkipIt() {
        assertFalse(gate(enabled = false))
        assertFalse(gate(reducedMotion = true))
        assertFalse(gate(powerSaving = true))
        assertFalse(gate(screenReader = true))
    }

    @Test
    fun neverDuringNavigation() = assertFalse(gate(navigating = true))

    @Test
    fun easingsStartAtZeroAndEndAtOne() {
        val curves = listOf<(Double) -> Double>(
            IntroEasing::power1Out, IntroEasing::power1InOut, IntroEasing::power2Out, IntroEasing::power2InOut,
            IntroEasing::power3In, IntroEasing::power3Out, IntroEasing::sineIn, IntroEasing::sineOut, { IntroEasing.backOut(it) },
        )
        curves.forEach { near(0.0, it(0.0)); near(1.0, it(1.0)) }
    }

    @Test
    fun theNodOvershootsAndSettles() {
        // Peak of the nod when its first half ends, then past zero on the way back, then still.
        near(9.0, IntroFrame(3.48).nod)
        assertTrue((3490..3980).any { IntroFrame(it / 1000.0).nod < 0 })
        near(0.0, IntroFrame(4.0).nod)
    }

    @Test
    fun theVisorIsRaisedUntilItClosesAfterTheNod() {
        near(-26.0, IntroFrame(0.0).visor)
        near(-26.0, IntroFrame(3.62).visor)
        near(0.0, IntroFrame(3.94).visor)
    }

    @Test
    fun beatsFollowTheVideo() {
        val start = IntroFrame(0.0)
        assertEquals(0.0, start.wheel(0))
        assertEquals(0.0, start.roadReveal)
        assertEquals(0.0, start.logoAlpha)
        assertEquals(0.0, start.wordAlpha)
        // The bike is complete before it leaves, then gone inside the helmet.
        val ready = IntroFrame(1.45)
        assertEquals(1.0, ready.wheel(1))
        assertEquals(1.0, ready.stroke(IntroFrame.FRAME_STROKES - 1))
        assertEquals(0.0, ready.bikeTravel)
        assertEquals(0.0, IntroFrame(2.8).bikeAlpha)
        // The logo's road and the pin have landed before the nod; the name is up at the end.
        assertEquals(1.0, IntroFrame(3.2).logoRoad)
        assertEquals(1.0, IntroFrame(3.4).pinAlpha)
        assertEquals(0.0, IntroFrame(3.2).perspectiveAlpha)
        assertEquals(1.0, IntroFrame(4.5).wordAlpha)
        near(0.0, IntroFrame(4.55).letterX(0, 8))
        assertEquals(1.0, IntroFrame(4.5).sceneAlpha)
    }

    @Test
    fun itEndsWithAFadeUnderFiveSeconds() {
        assertFalse(IntroFrame(IntroFrame.FADE_START).finished)
        assertTrue(IntroFrame(IntroFrame.TOTAL).finished)
        near(0.0, IntroFrame(IntroFrame.TOTAL).sceneAlpha)
        assertTrue(IntroFrame.TOTAL <= 5.0)
    }

    @Test
    fun theRoadNarrowsToTheLogoRoad() {
        near(IntroRoad.W0, IntroRoad.width(0.0))
        near(IntroRoad.W1, IntroRoad.width(1.0))
        val end = IntroRoad.centre.last()
        // The perspective road ends where the logo's road starts (icon point 44.5, 80).
        val logoRoad = IntroLogo.toVideo(44.5, 80.0)
        assertTrue(abs(end.x - logoRoad.x) < 6 && abs(end.y - logoRoad.y) < 6, "road ends at $end, logo road at $logoRoad")
    }

    @Test
    fun theDashesShrinkWithDistance() {
        val dashes = IntroRoad.dashes
        assertTrue(dashes.size > 5)
        val lengths = dashes.map { it.end - it.start }
        assertTrue(lengths.zipWithNext().all { (a, b) -> b < a })
        assertTrue(dashes.last().end <= 0.93)
    }

    @Test
    fun theOutlineGrowsAsTheRoadUnrolls() {
        assertTrue(IntroRoad.outline(0.0).isEmpty())
        assertTrue(IntroRoad.outline(0.3).size < IntroRoad.outline(1.0).size)
    }

    @Test
    fun theBikeSlowsAndShrinksAsItRecedes() {
        near(IntroRoad.bikeStart, IntroRoad.bikeShare(0.0))
        near(1.0, IntroRoad.bikeShare(1.0))
        val start = IntroRoad.bikePose(0.0)
        val end = IntroRoad.bikePose(1.0)
        assertTrue(start.at.x >= IntroRoad.BIKE_X - 3)
        near(1.0, start.facing)
        // It ends as wide as the logo road it rides into.
        near(IntroRoad.W1 / IntroRoad.W0, end.scale)
        assertTrue(end.scale < 0.5 * start.scale)
        val poses = (0..10).map { IntroRoad.bikePose(it / 10.0) }
        poses.forEach { assertTrue(abs(it.angle) <= 28.0) }
    }

    @Test
    fun theSceneFitsTheScreen() {
        near(1.0, IntroLogo.fit(1080.0, 2400.0))
        // Landscape: the height decides, so the bike stays on screen.
        assertTrue(IntroLogo.fit(2400.0, 1080.0) < 1.0)
    }
}
