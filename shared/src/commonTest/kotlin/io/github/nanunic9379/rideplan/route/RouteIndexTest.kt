package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RouteIndexTest {
    /** Straight north along 12°E, a point every 0.01° of latitude (about 1.1 km). */
    private val line = (0..200).map { LatLon(41.0 + it * 0.01, 12.0) }
    private val index = RouteIndex(line)

    private fun near(a: Double, b: Double, tol: Double) = assertTrue(abs(a - b) <= tol, "$a is not about $b")

    @Test
    fun cumulativeDistancesNeverDecreaseAndEndAtTheLength() {
        val cum = index.cumulativeM
        assertEquals(line.size, cum.size)
        assertEquals(0.0, cum[0])
        for (i in 1 until cum.size) assertTrue(cum[i] >= cum[i - 1])
        assertEquals(index.lengthM, cum.last(), 1e-6)
        near(index.lengthM, distanceKm(line.first(), line.last()) * 1000, 5.0)
    }

    @Test
    fun alongOfProjectsAPointToMetresAlongThePolyline() {
        val p = LatLon(41.5, 12.001)
        val hit = assertNotNull(index.alongOf(p))
        near(hit.alongM, distanceKm(line.first(), LatLon(41.5, 12.0)) * 1000, 10.0)
        near(hit.offKm, 0.084, 0.02)
    }

    @Test
    fun alongOfRespectsMaxOffAndPointAtRoundTrips() {
        assertNull(index.alongOf(LatLon(41.5, 12.2), maxOffKm = 1.0))
        for (m in listOf(0.0, 1234.0, 55_000.0, index.lengthM)) {
            val back = assertNotNull(index.alongOf(assertNotNull(index.pointAt(m))))
            near(back.alongM, m, 5.0)
        }
        assertEquals(line.first(), index.pointAt(-10.0))
    }

    @Test
    fun alongOfFindsFarPointsEvenOutsideTheGrid() {
        val hit = assertNotNull(index.alongOf(LatLon(41.5, 12.5)))
        assertTrue(hit.offKm > 30)
    }

    /** The old mismatch: a router 1% longer than the polyline scaled the stations' km but not the rider's alongM. */
    @Test
    fun stationKmAreUnscaledSoTheyCompareWithTheRidersAlong() {
        val station = FuelStation(LatLon(42.0, 12.0))
        val polylineKm = distanceKm(line.first(), line.last())
        val routerKm = polylineKm * 1.01
        val scaled = FuelAlong.report(line, listOf(station), routerKm).stations.single()
        val unscaled = FuelAlong.report(index, listOf(station)).stations.single()
        val riderAlongM = assertNotNull(index.alongOf(station.point)).alongM
        // Unscaled: the station is exactly where the rider's alongM says it is.
        assertEquals(riderAlongM, unscaled.km * 1000, 1e-6)
        // Scaled (the old convention): about 1% off, i.e. ~500 m on a 50 km ride.
        assertTrue(abs(scaled.km * 1000 - riderAlongM) > 400)
    }

    @Test
    fun lowRangeWarningUsesTheSameMetresAsTheRider() {
        val station = FuelStation(LatLon(42.0, 12.0))
        val report = FuelAlong.report(index, listOf(station))
        val stationKm = report.stations.single().km
        // A rider 5 km before the station with little range: the warning fires, with the true distance.
        val w = assertNotNull(FuelRange.warning(report.stations, report.totalKm, stationKm - 5.0, 6.0))
        near(w.toStationKm, 5.0, 1e-6)
    }

    @Test
    fun aRouteTooShortToIndexIsEmpty() {
        val one = RouteIndex(listOf(LatLon(41.0, 12.0)))
        assertNull(one.alongOf(LatLon(41.0, 12.0)))
        assertEquals(LatLon(41.0, 12.0), one.pointAt(10.0))
        assertNull(RouteIndex(emptyList()).pointAt(0.0))
    }
}
