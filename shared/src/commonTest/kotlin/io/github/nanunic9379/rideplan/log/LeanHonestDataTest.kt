package io.github.nanunic9379.rideplan.log

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Phase 0 of the riding telemetry (#296): what is shown must be what was measured. A missing lean
 * is absent, never 0°, and "lean changes" count exactly what their KDoc says.
 */
class LeanHonestDataTest {
    private fun series(vararg lean: Float) = lean

    @Test
    fun goingInAndComingOutIsNoLeanChange() {
        val lean = series(0f, 3f, 8f, 15f, 22f, 25f, 25f, 25f, 20f, 12f, 5f, 0f)
        assertEquals(0, LeanAnalysis.countCorrections(lean, 0, lean.lastIndex))
    }

    @Test
    fun eachTimeTheLeanComesOffAndGoesInAgainCountsOnce() {
        // In, off a little, in again, off, in again, out: two lean changes.
        val lean = series(5f, 15f, 25f, 22f, 19f, 24f, 28f, 24f, 20f, 26f, 30f, 20f, 10f)
        assertEquals(2, LeanAnalysis.countCorrections(lean, 0, lean.lastIndex))
    }

    @Test
    fun theSideOfTheCurveDoesNotMatterOnlyTheSizeOfTheLean() {
        val right = series(5f, 15f, 25f, 22f, 19f, 24f, 28f, 20f, 10f)
        val left = FloatArray(right.size) { -right[it] }
        assertEquals(1, LeanAnalysis.countCorrections(right, 0, right.lastIndex))
        assertEquals(1, LeanAnalysis.countCorrections(left, 0, left.lastIndex))
    }

    @Test
    fun changesSlowerThanTheThresholdAreIgnored() {
        // Wobbles of 0.2° per 100 ms are 2 °/s, under the 3 °/s threshold: noise, not lean changes.
        val lean = FloatArray(40) { 25f + if (it % 2 == 0) 0f else -0.2f }
        assertEquals(0, LeanAnalysis.countCorrections(lean, 0, lean.lastIndex))
        // Steps of 0.4° (4 °/s) are counted: the rule has no other minimum size.
        val faster = FloatArray(40) { 25f + if (it % 2 == 0) 0f else -0.4f }
        assertEquals(19, LeanAnalysis.countCorrections(faster, 0, faster.lastIndex))
    }

    @Test
    fun aSteadyStretchBetweenComingOffAndGoingInStillCounts() {
        // Slow steps in between do not reset the last direction.
        val lean = series(20f, 25f, 20f, 20.1f, 20.2f, 20.1f, 26f, 20f)
        assertEquals(1, LeanAnalysis.countCorrections(lean, 0, lean.lastIndex))
    }

    @Test
    fun onlyTheGivenRangeIsCounted() {
        val lean = series(20f, 10f, 20f, 25f, 20f, 25f, 10f)
        assertEquals(1, LeanAnalysis.countCorrections(lean, 2, lean.lastIndex))
        assertEquals(2, LeanAnalysis.countCorrections(lean, 0, lean.lastIndex))
    }

    @Test
    fun trackPointsOutsideTheSensorDataHaveNoLeanNotZero() {
        // Lean every 100 ms from 10 s to 20 s after the start, always 12°.
        val start = 1_000_000L
        val times = LongArray(101) { start + 10_000 + it * 100L }
        val s = LeanSeries(times, FloatArray(times.size) { 12f }, FloatArray(times.size) { 15f }, FloatArray(times.size))
        val result = LeanResult(LeanSummary(LeanStatus.OK), s)
        val points = (0..30 step 2).map { TrackPoint(45.0, 9.0 + it * 1e-4, it) }
        val lean = result.withLeanAt(points, start).leanPoints()!!
        assertEquals(points.size, lean.size)
        points.forEachIndexed { i, p ->
            // The series answers up to 1 s outside its ends.
            if (p.t in 9..21) assertEquals(12, lean[i], "t=${p.t}") else assertNull(lean[i], "t=${p.t}")
        }
        assertFalse(lean.contains(0))
    }

    @Test
    fun aGapIsStoredSoThatOlderVersionsStillReadTheLine() {
        val start = 0L
        val times = LongArray(11) { it * 100L }
        val s = LeanSeries(times, FloatArray(times.size) { -30f }, FloatArray(times.size), FloatArray(times.size))
        val summary = LeanResult(LeanSummary(LeanStatus.OK), s).withLeanAt(listOf(TrackPoint(0.0, 0.0, 0), TrackPoint(0.0, 0.0, 5)), start)
        // The old field keeps one value per point (0 where absent); the gaps say which are absent.
        assertEquals(listOf(-30, 0), TrackCodec.decodeSeries(summary.leanAt))
        assertEquals(listOf(1), TrackCodec.decodeSeries(summary.leanGaps))
        assertEquals(listOf(-30, null), summary.leanPoints())
    }

    @Test
    fun aSummarySavedBeforeGapsExistedReadsAsBefore() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val old = """{"status":"OK","curves":[],"bucketsS":[1,2,0,0,0],"leanAt":"${TrackCodec.encodeInts(listOf(0, 14, -22))}"}"""
        val summary = json.decodeFromString(LeanSummary.serializer(), old)
        assertEquals(listOf(0, 14, -22), summary.leanPoints())
        assertNull(summary.leanUntilS)
        assertNull(LeanSummary(LeanStatus.OK).leanPoints())
        // And a new one survives the round trip.
        val now = summary.copy(leanGaps = TrackCodec.encodeInts(listOf(0)), leanUntilS = 21600)
        val back = json.decodeFromString(LeanSummary.serializer(), json.encodeToString(LeanSummary.serializer(), now))
        assertEquals(listOf(null, 14, -22), back.leanPoints())
        assertEquals(21600, back.leanUntilS)
    }

    @Test
    fun aFullSensorBufferSaysSo() {
        val m = MotionSamples(capacity = 3)
        repeat(3) { m.add(it * 50L, 0f, 0f, 0f, 0f, 0f, 9.81f) }
        assertFalse(m.truncated)
        m.add(150L, 0f, 0f, 0f, 0f, 0f, 9.81f)
        assertTrue(m.truncated)
        assertEquals(3, m.size)
        m.clear()
        assertFalse(m.truncated)
    }
}
