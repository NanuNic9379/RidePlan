package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FastestRouteTest {
    private fun route(seconds: Double, vararg lons: Double, km: Double = 10.0, alternatives: List<ValhallaRoute.Result> = emptyList()) =
        ValhallaRoute.Result(shape = lons.map { LatLon(41.0, it) }, km = km, seconds = seconds, alternatives = alternatives)

    private val bari = Stop("Bari", LatLon(41.1035, 16.8610))
    private val modugno = Stop("Modugno", LatLon(41.0872, 16.7716))

    @Test
    fun theQuickestCandidateWinsOverTheEngineDefault() {
        val motorway = route(948.0, 16.86, 16.80, 16.77)
        val ss96 = route(906.0, 16.86, 16.82, 16.77)
        val picked = FastestRoute.pick(listOf(motorway, ss96), withAlternatives = true)
        assertEquals(ss96.shape, picked.shape)
        assertEquals(listOf(motorway.shape), picked.alternatives.map { it.shape })
    }

    @Test
    fun amongRoutesAboutAsQuickTheShortestWins() {
        // Bari to Modugno: the motorway is 42 s slower but 1.3 km longer than the SS96.
        val motorway = route(948.0, 16.86, 16.80, 16.77, km = 15.3)
        val ss96 = route(906.0, 16.86, 16.82, 16.77, km = 14.0)
        // Via Buozzi is shorter still, but its 30 km/h stretch makes it 2 minutes slower.
        val buozzi = route(1020.0, 16.86, 16.84, 16.77, km = 12.9)
        assertEquals(ss96.shape, FastestRoute.pick(listOf(motorway, ss96, buozzi), withAlternatives = false).shape)

        // A detour that saves 30 s over 1.5 km more is not worth it.
        val direct = route(930.0, 1.0, 2.0, km = 12.0)
        val detour = route(900.0, 1.0, 3.0, km = 13.5)
        assertEquals(direct.shape, FastestRoute.pick(listOf(detour, direct), withAlternatives = false).shape)

        // One leg of many has its part of that time (#989), so it does not add up at every stop.
        val slower = route(955.0, 1.0, 2.0, km = 12.0)
        assertEquals(slower.shape, FastestRoute.pick(listOf(detour, slower), withAlternatives = false).shape)
        val leg = route(300.0, 1.0, 3.0, km = 5.0)
        val slowerLeg = route(350.0, 1.0, 2.0, km = 4.0)
        assertEquals(leg.shape, FastestRoute.pick(listOf(leg, slowerLeg), withAlternatives = false, tieS = FastestRoute.TIE_S / 10).shape)

        // On a long leg the tie grows with the time: 5% of an hour.
        val fast = route(3600.0, 1.0, 2.0, km = 110.0)
        val short = route(3750.0, 1.0, 3.0, km = 95.0)
        assertEquals(short.shape, FastestRoute.pick(listOf(fast, short), withAlternatives = false).shape)
    }

    @Test
    fun equalRoutesKeepTheEngineDefault() {
        val default = route(948.0, 16.86, 16.80, 16.77)
        val same = route(948.0, 16.86, 16.82, 16.77)
        assertEquals(default.shape, FastestRoute.pick(listOf(default, same), withAlternatives = false).shape)
    }

    @Test
    fun alternativesAreDistinctSortedAndOnlyWhenAsked() {
        val a = route(1000.0, 1.0, 2.0)
        val b = route(900.0, 1.0, 3.0, alternatives = listOf(route(1100.0, 1.0, 4.0), route(950.0, 1.0, 2.0)))
        val c = route(1200.0, 1.0, 3.0)
        val picked = FastestRoute.pick(listOf(a, b, c), withAlternatives = true)
        assertEquals(b.shape, picked.shape)
        assertEquals(listOf(listOf(1.0, 2.0), listOf(1.0, 4.0)), picked.alternatives.map { r -> r.shape.map { it.lon } })
        assertTrue(FastestRoute.pick(listOf(a, b, c), withAlternatives = false).alternatives.isEmpty())
    }

    @Test
    fun onlyFastModeOnShortLegsWithMotorwaysAllowed() {
        val short = listOf(bari, modugno)
        assertTrue(FastestRoute.applies(short, RidingMode.FAST.options))
        assertFalse(FastestRoute.applies(short, RidingMode.BALANCED.options))
        assertFalse(FastestRoute.applies(short, RidingMode.FAST.options.copy(noMotorways = true)))
        val long = listOf(bari, Stop("Padula", LatLon(40.338, 15.656)))
        assertFalse(FastestRoute.applies(long, RidingMode.FAST.options))
    }
}
