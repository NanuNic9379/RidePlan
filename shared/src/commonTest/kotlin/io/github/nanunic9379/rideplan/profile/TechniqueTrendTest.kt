package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.log.CurveStat
import io.github.nanunic9379.rideplan.log.LeanStatus
import io.github.nanunic9379.rideplan.log.LeanSummary
import io.github.nanunic9379.rideplan.log.OutingTrack
import io.github.nanunic9379.rideplan.log.RecordingQuality
import io.github.nanunic9379.rideplan.log.TrackSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TechniqueTrendTest {
    private val day = 86_400_000L
    private val ride = SavedRide(id = "r", name = "r", savedAt = 0, km = 40.0, source = "GPX", stops = emptyList())
    private val good = RecordingQuality(accM = 4, acc90M = 8, sensorPct = 100, sensorHz = 20, mountDeg = 1, forward = true)

    private fun curve(i: Int, lean: Int = 25, corrections: Int = 1, entry: Int = 60, apex: Int = 50, trail: Boolean = false) =
        CurveStat(i * 30, 5.0, 45.0 + i * 0.01, 9.0, i % 2 == 0, lean, lean - 5, if (i % 2 == 0) lean else -lean, entry, apex, entry, 2.0, -1.0, trail, 1.0, corrections, "", "")

    private fun track(d: Long, curves: List<CurveStat>, quality: RecordingQuality? = good, status: LeanStatus = LeanStatus.OK) =
        OutingTrack("r", d, d, "", TrackSummary(40.0, 3000, 3600, 100.0), LeanSummary(status, curves), quality)

    private fun outing(n: Int, curves: List<CurveStat>, bike: String? = "Tracer", surface: RoadSurface? = RoadSurface.DRY, quality: RecordingQuality? = good) =
        Outing(n * day, ride, bike, track = track(n * day, curves, quality), surface = surface)

    private fun curves(lean: (Int) -> Int = { 25 }, corrections: (Int) -> Int = { 1 }) =
        (0 until 8).map { curve(it, lean = lean(it), corrections = corrections(it)) }

    // --- Pure statistics ---

    @Test
    fun improvingSeriesHasASignificantSlope() {
        val y = listOf(3.0, 2.9, 2.6, 2.7, 2.3, 2.1, 2.2, 1.8, 1.6, 1.5)
        val fit = TrendStats.fit(y)!!
        assertTrue(fit.slope < 0)
        assertTrue(fit.p < 0.01, "p=${fit.p}")
        assertTrue(fit.slopeHigh < 0, "the interval leaves 0 out: ${fit.slopeLow}..${fit.slopeHigh}")
        assertTrue(fit.slopeLow <= fit.slope && fit.slope <= fit.slopeHigh)
        assertEquals(TrendVerdict.IMPROVING, TrendStats.verdict(fit, y.size, 0.3, higherIsBetter = false))
        assertEquals(TrendVerdict.WORSENING, TrendStats.verdict(fit, y.size, 0.3, higherIsBetter = true))
    }

    @Test
    fun flatSeriesIsStable() {
        val y = listOf(1.0, 1.02, 0.99, 1.01, 1.0, 0.98, 1.01, 1.0, 1.02, 0.99)
        val fit = TrendStats.fit(y)!!
        assertEquals(TrendVerdict.STABLE, TrendStats.verdict(fit, y.size, 0.3, higherIsBetter = false))
    }

    @Test
    fun noisySeriesHasNoClearTrend() {
        val y = listOf(1.0, 3.5, 0.5, 2.8, 1.2, 3.9, 0.4, 2.0, 3.1, 0.9)
        val fit = TrendStats.fit(y)!!
        assertTrue(fit.p > 0.1, "p=${fit.p}")
        assertTrue(fit.slopeLow < 0 && fit.slopeHigh > 0)
        assertEquals(TrendVerdict.UNCLEAR, TrendStats.verdict(fit, y.size, 0.3, higherIsBetter = false))
    }

    @Test
    fun theilSenIgnoresAnOutlier() {
        val y = listOf(1.0, 2.0, 3.0, 4.0, 50.0, 6.0, 7.0)
        val fit = TrendStats.fit(y)!!
        assertEquals(1.0, fit.slope, 1e-9)
        assertEquals(1.0, fit.intercept, 1e-9)
        assertEquals(7.0, fit.at(6), 1e-9)
    }

    @Test
    fun mannKendallMatchesKnownValues() {
        // Strictly rising, n = 5: S = 10, var = 5·4·15/18, z = 9/√var ≈ 2.205, p ≈ 0.0275.
        val fit = TrendStats.fit(listOf(1.0, 2.0, 3.0, 4.0, 5.0))!!
        assertEquals(10, fit.s)
        assertEquals(0.0275, fit.p, 0.001)
        assertEquals(0.5, TrendStats.normalCdf(0.0), 1e-7)
        assertEquals(0.975, TrendStats.normalCdf(1.959964), 1e-6)
        // Ties shrink the variance.
        assertTrue(TrendStats.mannKendallVariance(listOf(1.0, 1.0, 2.0, 2.0, 3.0)) < TrendStats.mannKendallVariance(listOf(1.0, 2.0, 3.0, 4.0, 5.0)))
        assertNull(TrendStats.fit(listOf(1.0, 2.0)))
    }

    // --- Which outings count ---

    @Test
    fun onlyGoodRecordingsWithLeanCount() {
        val c = curves()
        assertTrue(TechniqueTrend.qualifies(track(1, c)))
        assertFalse(TechniqueTrend.qualifies(null))
        assertFalse(TechniqueTrend.qualifies(track(1, c, quality = null)), "quality unknown")
        assertFalse(TechniqueTrend.qualifies(track(1, c, status = LeanStatus.NOT_MOUNTED)))
        assertFalse(TechniqueTrend.qualifies(track(1, c.take(4))), "too few curves")
        assertFalse(TechniqueTrend.qualifies(track(1, c, good.copy(sensorPct = 60))), "sensors limited")
        assertFalse(TechniqueTrend.qualifies(track(1, c, good.copy(accM = 30))), "GPS limited")
        assertTrue(TechniqueTrend.qualifies(track(1, c, good.copy(accM = 10))), "fair is enough")
    }

    @Test
    fun nothingBeforeTheMinimumAndSaysHowManyMore() {
        val few = (1..3).map { outing(it, curves()) } + outing(4, curves(), quality = null)
        val r = TechniqueTrend.of(few, HistoryFilter())
        assertEquals(3, r.qualifying)
        assertEquals(2, r.needed)
        assertTrue(r.metrics.isEmpty())

        val none = TechniqueTrend.of(emptyList(), HistoryFilter())
        assertEquals(TechniqueTrend.MIN_OUTINGS, none.needed)
    }

    @Test
    fun improvingSmoothnessOverOutings() {
        val outings = (0 until 8).map { n -> outing(n, curves(corrections = { (8 - n) / 2 + if (it == 0) 1 else 0 })) }
        val r = TechniqueTrend.of(outings, HistoryFilter())
        assertEquals(0, r.needed)
        val smooth = r.metrics.first { it.metric == TechniqueMetric.SMOOTHNESS }
        assertEquals(8, smooth.points.size)
        assertEquals(TrendVerdict.IMPROVING, smooth.verdict)
        val braking = r.metrics.first { it.metric == TechniqueMetric.BRAKING_BEFORE_LEAN }
        assertEquals(TrendVerdict.STABLE, braking.verdict, "always 100%")
    }

    @Test
    fun consistencyComparesTheSameCurves() {
        // Lean on each curve swings widely at first, then settles on the usual value.
        val swing = listOf(10, -8, 9, -7, 5, -3, 1, 0, 0, 0)
        val outings = swing.mapIndexed { n, s -> outing(n, curves(lean = { 25 + if (it % 2 == 0) s else -s })) }
        val r = TechniqueTrend.of(outings, HistoryFilter())
        val consistency = r.metrics.first { it.metric == TechniqueMetric.CONSISTENCY }
        assertEquals(10, consistency.points.size)
        assertEquals(TrendVerdict.IMPROVING, consistency.verdict)
        // Curves never ridden twice give no consistency figure.
        val apart = (0 until 6).map { n -> outing(n, curves().map { it.copy(lat = it.lat + n) }) }
        assertTrue(TechniqueTrend.of(apart, HistoryFilter()).metrics.first { it.metric == TechniqueMetric.CONSISTENCY }.points.isEmpty())
    }

    @Test
    fun wetAndDryAreNeverMixed() {
        val dry = (0 until 6).map { outing(it, curves(corrections = { 1 })) }
        val wet = (10 until 13).map { outing(it, curves(corrections = { 4 }), surface = RoadSurface.WET) }
        val r = TechniqueTrend.of(dry + wet, HistoryFilter())
        assertEquals(RoadSurface.DRY, r.surface, "the largest group")
        assertEquals(6, r.qualifying)
        assertEquals(3, r.leftOut)
        assertEquals(TrendVerdict.STABLE, r.metrics.first { it.metric == TechniqueMetric.SMOOTHNESS }.verdict, "the wet outings do not look like a worsening")

        val onlyWet = TechniqueTrend.of(dry + wet, HistoryFilter(surface = SurfaceFilter.WET))
        assertEquals(RoadSurface.WET, onlyWet.surface)
        assertEquals(3, onlyWet.qualifying)
        assertEquals(2, onlyWet.needed)
    }

    @Test
    fun bikesAreNeverMixed() {
        val a = (0 until 5).map { outing(it, curves(), bike = "Tracer") }
        val b = (5 until 11).map { outing(it, curves(), bike = "tracer ") } + (20 until 22).map { outing(it, curves(), bike = "Africa") }
        val r = TechniqueTrend.of(a + b, HistoryFilter())
        assertEquals(11, r.qualifying, "names match whatever the case")
        assertEquals(2, r.leftOut)
        val africa = TechniqueTrend.of(a + b, HistoryFilter(bike = "AFRICA"))
        assertEquals("Africa", africa.bike)
        assertEquals(2, africa.qualifying)
    }

    @Test
    fun perOutingValues() {
        val c = listOf(
            curve(0, corrections = 0, entry = 60, apex = 54),
            curve(1, corrections = 2, entry = 80, apex = 60, trail = true),
            curve(2, corrections = 1, entry = 50, apex = 45),
            curve(3, corrections = 5, entry = 10, apex = 8),
        )
        assertEquals(1.5, TechniqueTrend.value(TechniqueMetric.SMOOTHNESS, c))
        assertEquals(0.9, TechniqueTrend.value(TechniqueMetric.SPEED_SET_BEFORE, c)!!, 1e-9)
        assertEquals(0.75, TechniqueTrend.value(TechniqueMetric.BRAKING_BEFORE_LEAN, c))
        assertNull(TechniqueTrend.value(TechniqueMetric.SPEED_SET_BEFORE, c.take(2)), "too few curves: missing, not 0")
        assertNotNull(TechniqueTrend.value(TechniqueMetric.SMOOTHNESS, c.take(3)))
    }
}
