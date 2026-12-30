package io.github.nanunic9379.rideplan.ride

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrivateEndsTest {
    // A line heading north: 0.01° of latitude ≈ 1.11 km.
    private val line = (0..10).map { LatLon(40.0 + it * 0.01, 16.0) }
    private val home = line.first()
    private val garage = line.last()

    private fun near(expectedKm: Double, actualKm: Double) = assertTrue(abs(expectedKm - actualKm) < 0.01, "$actualKm instead of $expectedKm")

    @Test
    fun trackWithoutHome() {
        val ride = Ride("ride", line, listOf(Stop("Home", home), Stop("Bar", line[5]), Stop("Garage", garage)), Ride.Source.GPX)
        val out = PrivateEnds.trim(ride)
        near(1.0, distanceKm(home, out.track.first()))
        near(1.0, distanceKm(garage, out.track.last()))
        assertTrue(out.track.none { distanceKm(it, home) < 0.99 || distanceKm(it, garage) < 0.99 })
        assertEquals(listOf(null, "Bar", null), out.stops.map { it.name })
        assertEquals(out.track.first(), out.stops.first().point)
    }

    @Test
    fun stopsOnly() {
        val ride = Ride(null, emptyList(), listOf(Stop("Home", home), Stop("Nearby", line[0].copy(lat = 40.005)), Stop("Garage", garage)), Ride.Source.GOOGLE_LINK)
        val out = PrivateEnds.trim(ride)
        assertTrue(out.straightLines)
        // The stop 550 m from home disappears.
        assertEquals(2, out.stops.size)
        near(1.0, distanceKm(home, out.stops.first().point))
    }

    @Test
    fun variantsNearTheEndsDoNotGoOutAndTheOthersKeepTheirStops() {
        fun at(km: Double, east: Double = 0.0) = LatLon(45.0 + km / 111.195, 9.0 + east)
        val stops = listOf(Stop("Home", at(0.0)), Stop("Baker", at(0.5)), Stop("A", at(20.0)), Stop("B", at(40.0)), Stop("End", at(60.0)))
        val home = Variant("v1", "Short", 0, 2, listOf(Stop("My garage", at(0.3))))
        val lost = Variant("v2", "Long", 1, 3, listOf(Stop("C", at(10.0, 0.1))))
        val far = Variant("v3", "Long", 2, 3, listOf(Stop("D", at(30.0, 0.1))))
        val out = PrivateEnds.trim(Ride(null, emptyList(), stops, Ride.Source.GPX, variants = listOf(home, lost, far)))
        assertEquals(listOf(null, "A", "B", null), out.stops.map { it.name })
        assertEquals(listOf(far.copy(fromStop = 1, toStop = 2)), out.variants)
        assertTrue("garage" !in GpxExport.write(out, "x"))
    }

    @Test
    fun shortRide() {
        val short = listOf(home, LatLon(40.02, 16.0)) // 2,2 km
        val out = PrivateEnds.trim(Ride(null, short, emptyList(), Ride.Source.GPX))
        // At most a quarter on each side: half the ride remains.
        near(distanceKm(home, short.last()) / 2, distanceKm(out.track.first(), out.track.last()))
        assertNull(out.route)
    }
}
