package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FastestRouteTest {
    private fun route(seconds: Double, vararg lons: Double, alternatives: List<ValhallaRoute.Result> = emptyList()) =
        ValhallaRoute.Result(shape = lons.map { LatLon(41.0, it) }, km = 10.0, seconds = seconds, alternatives = alternatives)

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
    fun aGainOfAFewSecondsKeepsTheDefault() {
        val default = route(948.0, 16.86, 16.80, 16.77)
        val almost = route(940.0, 16.86, 16.82, 16.77)
        assertEquals(default.shape, FastestRoute.pick(listOf(default, almost), withAlternatives = false).shape)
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
