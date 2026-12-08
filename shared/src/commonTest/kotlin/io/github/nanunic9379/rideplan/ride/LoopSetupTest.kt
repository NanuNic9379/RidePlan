package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.route.LoopCandidate
import io.github.nanunic9379.rideplan.route.LoopOutcome
import io.github.nanunic9379.rideplan.route.LoopTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class LoopSetupTest {
    private val como = LatLon(45.81, 9.08)
    private val lecco = LatLon(45.85, 9.39)
    private val loop = LoopCandidate(listOf(como, lecco, como), 150.0, 9000.0, listOf(como, lecco, como), 0.0, 0.0)

    @Test
    fun targetFollowsTheChoice() {
        val s = LoopSetup()
        assertEquals(LoopTarget.Distance(150.0), s.target)
        assertEquals(LoopTarget.Duration(180.0), s.withByTime(true).target)
    }

    @Test
    fun kmSliderStepsInTheRidersUnit() {
        assertEquals(150.0, LoopSetup.kmFromSlider(153.0, Units.KM), 1e-9)
        assertEquals(400.0, LoopSetup.kmFromSlider(999.0, Units.KM), 1e-9)
        // 100 miles.
        assertEquals(160.934, LoopSetup.kmFromSlider(101.0, Units.MILES), 0.01)
        assertEquals(100.0, LoopSetup.sliderFromKm(160.934, Units.MILES), 0.01)
        // Every slider end fits in the km bounds.
        for (units in Units.entries) {
            val (min, max, _) = LoopSetup.sliderRange(units)
            for (v in listOf(min, max)) {
                val km = LoopSetup.kmFromSlider(v, units)
                assertEquals(km, LoopSetup().withKm(km).km, 1e-9)
            }
        }
    }

    @Test
    fun minutesByQuarterHours() {
        assertEquals(180, LoopSetup.minutesFromSlider(187f))
        assertEquals(195, LoopSetup.minutesFromSlider(190f))
        assertEquals(LoopSetup.MIN_MINUTES, LoopSetup.minutesFromSlider(0f))
    }

    @Test
    fun resultsBelongToTheirStart() {
        val s = LoopSetup().withOutcome(como, LoopOutcome.Found(listOf(loop)))
        assertEquals(listOf(loop), s.found(como)?.loops)
        assertNull(s.found(lecco))
        assertNull(s.found(null))
    }

    @Test
    fun changingTheAskClearsTheResults() {
        val s = LoopSetup().withOutcome(como, LoopOutcome.Found(listOf(loop)))
        assertEquals(LoopSetup.Phase.Setup, s.withKm(100.0).phase)
        assertEquals(LoopSetup.Phase.Setup, s.withMinutes(60).phase)
        assertEquals(LoopSetup.Phase.Setup, s.withByTime(true).phase)
        assertEquals(LoopSetup.Phase.Setup, s.reset().phase)
        // The same choice again changes nothing.
        assertSame(s, s.withByTime(false))
    }

    @Test
    fun selectingALoop() {
        val s = LoopSetup().withOutcome(como, LoopOutcome.Found(listOf(loop, loop.copy(km = 140.0))))
        assertEquals(140.0, s.withSelected(1).found(como)?.chosen?.km)
        assertSame(s, s.withSelected(5))
    }

    @Test
    fun otherLoopsTurnTheDirections() {
        assertEquals(60.0, LoopSetup().turned().turn)
        assertEquals(0.0, LoopSetup(turn = 300.0).turned().turn)
    }

    @Test
    fun outcomesWithoutLoops() {
        assertEquals(LoopSetup.Phase.NotCovered, LoopSetup().withOutcome(como, LoopOutcome.NotCovered).phase)
        assertEquals(LoopSetup.Phase.NoRoute, LoopSetup().withOutcome(como, LoopOutcome.NoRoute).phase)
    }
}
