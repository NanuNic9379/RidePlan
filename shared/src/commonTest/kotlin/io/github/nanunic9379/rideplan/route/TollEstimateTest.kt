package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.PI
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Estimated toll cost for motorcycles (#404): toll edges to stretches, stretches to euros. */
class TollEstimateTest {
    private val mPerDegLat = 6371008.8 * PI / 180

    /** A point [north] metres north of 45N 9E (Lombardy, Italy). */
    private fun at(north: Double) = LatLon(45.0 + north / mPerDegLat, 9.0)

    /** 10 km north, a point every 100 m. */
    private val line = (0..100).map { at(it * 100.0) }

    private fun near(expected: Double, actual: Double, tolerance: Double = 0.05) =
        assertTrue(abs(expected - actual) <= tolerance, "expected $expected, got $actual")

    private fun response(shape: List<LatLon>, vararg edges: Triple<Int, Int, String>): String {
        val list = edges.joinToString(",") { (b, e, extra) ->
            val x = if (extra.isEmpty()) "" else "$extra,"
            "{$x\"begin_shape_index\":$b,\"end_shape_index\":$e}"
        }
        val encoded = Polyline.encode(shape, 6).replace("\\", "\\\\")
        return """{"edges":[$list],"shape":"$encoded","units":"kilometers"}"""
    }

    @Test
    fun onlyTollEdgesBecomeStretches() {
        val json = response(
            line,
            Triple(0, 10, "\"toll\":false"),
            Triple(10, 30, "\"toll\":true"),
            Triple(30, 40, ""),
            Triple(40, 60, "\"toll\":true"),
        )
        val stretches = ValhallaRoadToll.parse(json, 500.0)
        assertEquals(2, stretches.size)
        near(1500.0, stretches[0].fromM, 2.0)
        near(3500.0, stretches[0].toM, 2.0)
        near(4500.0, stretches[1].fromM, 2.0)
        near(6500.0, stretches[1].toM, 2.0)
    }

    @Test
    fun touchingStretchesAreJoinedAndEmptyOnesDropped() {
        val tolls = RoadTolls.of(
            listOf(TollStretch(500.0, 900.0), TollStretch(0.0, 500.0), TollStretch(1200.0, 1200.0), TollStretch(2000.0, 2500.0)),
        )
        assertEquals(listOf(TollStretch(0.0, 900.0), TollStretch(2000.0, 2500.0)), tolls.stretches)
        near(1400.0, tolls.tollM, 0.001)
    }

    @Test
    fun costIsTollKmTimesTheRateOfTheCountry() {
        val tolls = RoadTolls(listOf(TollStretch(0.0, 10_000.0)))
        val estimate = assertNotNull(TollEstimator.estimate(tolls, line))
        // The whole line is in Italy: 10 km at 0.08 EUR/km.
        near(10.0, estimate.tollKm, 0.05)
        near(0.8, estimate.cost, 0.01)
        assertEquals("EUR", estimate.currency)
        assertEquals(listOf("IT"), estimate.byCountry.map { it.country })
        near(0.0, estimate.unpricedKm, 0.05)
    }

    @Test
    fun noTollsMeansNoEstimate() {
        assertNull(TollEstimator.estimate(RoadTolls.NONE, line))
        assertNull(TollEstimator.estimate(RoadTolls(listOf(TollStretch(0.0, 10_000.0))), emptyList()))
    }

    @Test
    fun countriesAreSplitAndPricedEach() {
        // First 4 km "in France", the rest "in Italy", whatever the real borders say.
        val split = at(4000.0)
        val byCountry = { piece: List<LatLon> ->
            val km = LinkedHashMap<String, Double>()
            for (i in 1..piece.lastIndex) {
                val code = if (piece[i].lat <= split.lat + 1e-9) "FR" else "IT"
                km[code] = (km[code] ?: 0.0) + distanceKm(piece[i - 1], piece[i])
            }
            km
        }
        val rates = mapOf("FR" to TollRates.Rate(0.10), "IT" to TollRates.Rate(0.08))
        val estimate = assertNotNull(
            TollEstimator.estimate(RoadTolls(listOf(TollStretch(0.0, 10_000.0))), line, rates, byCountry),
        )
        near(0.4 + 0.48, estimate.cost, 0.02)
        near(4.0, estimate.byCountry.first { it.country == "FR" }.km, 0.05)
        near(6.0, estimate.byCountry.first { it.country == "IT" }.km, 0.05)
    }

    @Test
    fun tollsInCountriesWithoutARateAreNotPriced() {
        val rates = mapOf("IT" to TollRates.Rate(0.08))
        val onlyAustria = { piece: List<LatLon> -> mapOf("AT" to distanceKm(piece.first(), piece.last())) }
        assertNull(TollEstimator.estimate(RoadTolls(listOf(TollStretch(0.0, 10_000.0))), line, rates, onlyAustria))

        // Half in Italy, half in Austria: the cost counts only Italy and says so.
        val half = { piece: List<LatLon> -> mapOf("IT" to 3.0, "AT" to 2.0) }
        val estimate = assertNotNull(TollEstimator.estimate(RoadTolls(listOf(TollStretch(0.0, 5_000.0))), line, rates, half))
        near(0.24, estimate.cost, 0.001)
        near(3.0, estimate.pricedKm, 0.001)
        near(2.0, estimate.unpricedKm, 0.1)
    }

    @Test
    fun aFewHundredMetresOfTollAreNotWorthAnEstimate() {
        assertNull(TollEstimator.estimate(RoadTolls(listOf(TollStretch(0.0, 400.0))), line))
    }

    @Test
    fun slicesAreCutAtTheAskedDistances() {
        val along = DoubleArray(line.size).also { for (i in 1 until line.size) it[i] = it[i - 1] + distanceKm(line[i - 1], line[i]) * 1000 }
        val piece = TollEstimator.slice(line, along, 250.0, 1050.0)
        near(0.8, distanceKm(piece.first(), piece.last()), 0.002)
        assertTrue(piece.size >= 9)
        assertEquals(emptyList(), TollEstimator.slice(line, along, 500.0, 500.0))
    }

    @Test
    fun theRateTableOnlyHoldsPositiveRates() {
        assertTrue(TollRates.rates.isNotEmpty())
        assertTrue(TollRates.rates.all { (code, r) -> code.length == 2 && r.perKm > 0.0 && r.perKm < 0.5 && r.currency.length == 3 })
    }
}
