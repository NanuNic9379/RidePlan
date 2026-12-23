package io.github.nanunic9379.rideplan.nav.hints

import io.github.nanunic9379.rideplan.nav.NavWarning
import io.github.nanunic9379.rideplan.nav.NavWarnings
import io.github.nanunic9379.rideplan.nav.RideMotion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HintArbiterTest {
    private fun h(kind: NavWarning, id: String = kind.name) = Hint(id, kind)

    @Test
    fun nothingShowsNothing() {
        val s = HintArbiter.arbitrate(emptyList(), RideMotion.MOVING)
        assertNull(s.shown)
        assertEquals(0, s.more)
    }

    @Test
    fun criticalBeatsSafetyBeatsTrip() {
        val all = listOf(h(NavWarning.SUNSET), h(NavWarning.LOW_RANGE), h(NavWarning.SPEED_CAMERA))
        val s = HintArbiter.arbitrate(all, RideMotion.MOVING)
        assertEquals(NavWarning.SPEED_CAMERA, s.shown?.kind)
        assertEquals(2, s.more)
        assertFalse(s.canCycle)
    }

    @Test
    fun aSafetyHintCannotBeCycledAway() {
        val all = listOf(h(NavWarning.SUNSET), h(NavWarning.LOW_RANGE))
        for (c in -2..5) assertEquals(NavWarning.LOW_RANGE, HintArbiter.arbitrate(all, RideMotion.SLOW, c).shown?.kind)
    }

    @Test
    fun tripHintsCycle() {
        val all = listOf(h(NavWarning.SUNSET), h(NavWarning.ZTL), h(NavWarning.BREAK))
        val s0 = HintArbiter.arbitrate(all, RideMotion.MOVING, 0)
        assertTrue(s0.canCycle)
        assertEquals(NavWarning.ZTL, s0.shown?.kind)
        assertEquals(NavWarning.BREAK, HintArbiter.arbitrate(all, RideMotion.MOVING, 1).shown?.kind)
        assertEquals(NavWarning.ZTL, HintArbiter.arbitrate(all, RideMotion.MOVING, 3).shown?.kind)
    }

    @Test
    fun infoHintsOnlyWhenStoppedOrSlow() {
        val cheap = listOf(h(NavWarning.CHEAP_FUEL, "cheap:1"))
        assertNull(HintArbiter.arbitrate(cheap, RideMotion.MOVING).shown)
        assertEquals(NavWarning.CHEAP_FUEL, HintArbiter.arbitrate(cheap, RideMotion.SLOW).shown?.kind)
        assertEquals(NavWarning.CHEAP_FUEL, HintArbiter.arbitrate(cheap, RideMotion.STOPPED).shown?.kind)
    }

    @Test
    fun aWaitingInfoHintIsNotCounted() {
        val all = listOf(h(NavWarning.SUNSET), h(NavWarning.CHEAP_FUEL, "cheap:1"))
        assertEquals(0, HintArbiter.arbitrate(all, RideMotion.MOVING).more)
        assertEquals(1, HintArbiter.arbitrate(all, RideMotion.STOPPED).more)
    }

    @Test
    fun sameIdIsOneHint() {
        val s = HintArbiter.arbitrate(listOf(h(NavWarning.COLD, "cold:2"), h(NavWarning.COLD, "cold:2")), RideMotion.MOVING)
        assertEquals(0, s.more)
    }

    @Test
    fun voiceOnlyForTheShownHintOrCritical() {
        val cold = h(NavWarning.COLD, "cold:1")
        val sunset = h(NavWarning.SUNSET, "sunset:x")
        val camera = h(NavWarning.SPEED_CAMERA)
        val s = HintArbiter.arbitrate(listOf(cold, sunset), RideMotion.MOVING)
        assertEquals(sunset, s.shown)
        assertTrue(s.mayVoice(sunset))
        assertFalse(s.mayVoice(cold))
        val s2 = HintArbiter.arbitrate(listOf(cold, camera, sunset), RideMotion.MOVING)
        assertTrue(s2.mayVoice(camera))
        assertFalse(s2.mayVoice(sunset))
    }

    @Test
    fun theHintIdSurvivesAnIndexShift() {
        val before = h(NavWarning.COLD, "cold:3")
        val after = h(NavWarning.COLD, "cold:3")
        assertEquals(before, after)
    }

    @Test
    fun navWarningsFollowsTheArbiterAndMotion() {
        val w = NavWarnings()
        w.report(NavWarning.CHEAP_FUEL, "cheap:1")
        w.motion = RideMotion.MOVING
        assertNull(w.shown)
        w.motion = RideMotion.SLOW
        assertEquals(NavWarning.CHEAP_FUEL, w.shown)
        w.report(NavWarning.SUNSET, "sunset:a")
        assertEquals(NavWarning.SUNSET, w.shown)
        assertEquals(1, w.hidden)
    }
}
