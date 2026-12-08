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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RidingTrendsTest {
    private val day = 86_400_000L
    private val ride = SavedRide(id = "r", name = "r", savedAt = 0, km = 40.0, source = "GPX", stops = emptyList())
    private val good = RecordingQuality(accM = 4, acc90M = 8, sensorPct = 100, sensorHz = 20, mountDeg = 1, forward = true)
    private val poor = good.copy(sensorPct = 50)

    /** Monday 2 November 2026, 00:00 UTC. */
    private val monday = 20_759 * day

    private fun curve(lean: Int, right: Boolean, corrections: Int = 1, trail: Boolean = false) =
        CurveStat(0, 5.0, 45.0, 9.0, right, if (right) lean else -lean, lean - 5, if (right) lean else -lean, 60, 50, 60, 2.0, -1.0, trail, 1.0, corrections, "", "")

    private fun outing(
        d: Long,
        curves: List<CurveStat>,
        quality: RecordingQuality? = good,
        status: LeanStatus = LeanStatus.OK,
        bike: String? = "Tracer",
        surface: RoadSurface? = RoadSurface.DRY,
    ) = Outing(d, ride, bike, track = OutingTrack("r", d, d, "", TrackSummary(40.0, 3000, 3600, 100.0), LeanSummary(status, curves), quality), surface = surface)

    private fun sides(left: List<Int>, right: List<Int>) = left.map { curve(it, false) } + right.map { curve(it, true) }

    @Test
    fun emptyDataGivesNoBuckets() {
        val r = RidingTrends.of(emptyList(), HistoryFilter(), TrendSpan.WEEK)
        assertTrue(r.buckets.isEmpty())
        assertFalse(r.enough)
        assertEquals(0, r.outings)
        assertEquals(0, r.leftOut)
    }

    @Test
    fun outingsWithoutLeanAreIgnoredNotCountedAsZero() {
        val noTrack = Outing(monday, ride, "Tracer")
        val notMounted = outing(monday, emptyList(), status = LeanStatus.NOT_MOUNTED)
        val r = RidingTrends.of(listOf(noTrack, notMounted), HistoryFilter(), TrendSpan.MONTH)
        assertTrue(r.buckets.isEmpty())
        assertEquals(0, r.leftOut)
    }

    @Test
    fun poorRecordingsAreLeftOutAndCounted() {
        val r = RidingTrends.of(
            listOf(outing(monday, sides(listOf(20, 22, 24), listOf(25, 26, 27))), outing(monday + day, sides(listOf(40), listOf(40)), quality = poor)),
            HistoryFilter(), TrendSpan.WEEK,
        )
        assertEquals(1, r.buckets.size)
        assertEquals(1, r.leftOut)
        assertEquals(6, r.buckets[0].curves)
        // Outings saved before the quality check existed still count.
        assertTrue(RidingTrends.usable(outing(monday, sides(listOf(20), emptyList()), quality = null).track))
    }

    @Test
    fun weeksStartOnMondayAndMonthsOnTheFirst() {
        // Sunday 8 November 2026 belongs to the week of Monday 2 November.
        assertEquals(monday, RidingTrends.periodStart(monday + 6 * day + 3_600_000, TrendSpan.WEEK))
        assertEquals(monday + 7 * day, RidingTrends.periodStart(monday + 7 * day, TrendSpan.WEEK))
        assertEquals(monday - day, RidingTrends.periodStart(monday + 10 * day, TrendSpan.MONTH))
        val (d, m, y) = civilDate(RidingTrends.periodStart(monday + 10 * day, TrendSpan.MONTH))
        assertEquals(Triple(1, 11, 2026), Triple(d, m, y))
    }

    @Test
    fun outingsAreGroupedOldestFirst() {
        val week1 = outing(monday + day, sides(listOf(20, 21, 22), listOf(30, 31, 32)))
        val week1b = outing(monday + 3 * day, sides(listOf(23), listOf(33)))
        val week3 = outing(monday + 15 * day, sides(listOf(25, 26, 27), listOf(28, 29, 30)))
        val r = RidingTrends.of(listOf(week3, week1, week1b), HistoryFilter(), TrendSpan.WEEK)
        assertEquals(listOf(monday, monday + 14 * day), r.buckets.map { it.start })
        assertEquals(listOf(2, 1), r.buckets.map { it.outings })
        assertEquals(listOf(8, 6), r.buckets.map { it.curves })
        assertEquals(3, r.outings)
        assertTrue(r.enough)
        // The same outings by month: one period.
        assertEquals(1, RidingTrends.of(listOf(week3, week1, week1b), HistoryFilter(), TrendSpan.MONTH).buckets.size)
    }

    @Test
    fun leftAndRightAreKeptApart() {
        val b = RidingTrends.bucket(monday, 1, sides(listOf(10, 20, 30, 40), listOf(15, 17, 19)))
        assertEquals(SideTrend(4, 40, 25), b.left)
        assertEquals(SideTrend(3, 19, 17), b.right)
    }

    @Test
    fun aSideWithTooFewCurvesHasNoLean() {
        val b = RidingTrends.bucket(monday, 1, sides(listOf(30, 35), listOf(20, 21, 22)))
        assertEquals(SideTrend(2, null, null), b.left)
        assertEquals(21, b.right.typical)
        // Five curves in all: shares and medians are given.
        assertEquals(0.0, b.leanedSlowing)
    }

    @Test
    fun sharesAndMediansNeedEnoughCurves() {
        val few = RidingTrends.bucket(monday, 1, listOf(curve(20, true, trail = true), curve(20, false)))
        assertNull(few.leanedSlowing)
        assertNull(few.corrections)
        val curves = listOf(
            curve(20, true, corrections = 0, trail = true),
            curve(20, false, corrections = 1),
            curve(20, true, corrections = 1, trail = true),
            curve(20, false, corrections = 3),
            curve(20, true, corrections = 4),
        )
        val b = RidingTrends.bucket(monday, 1, curves)
        assertEquals(0.4, b.leanedSlowing!!, 1e-9)
        assertEquals(1.0, b.corrections!!, 1e-9)
    }

    @Test
    fun highLeanIgnoresASingleOddCurveWhenThereAreMany() {
        // 40 curves around 25°, one at 48°: the high is the 95th percentile, not the odd one.
        val leans = List(39) { 20 + it % 8 } + 48
        assertEquals(27, RidingTrends.high(leans))
        // With few curves the greatest is the high.
        assertEquals(33, RidingTrends.high(listOf(20, 33, 25)))
        assertNull(RidingTrends.high(emptyList()))
    }

    @Test
    fun implausibleLeansAreSetAside() {
        val o = outing(monday, sides(listOf(20, 22, 24, 75), listOf(25, 26, 27, 80)))
        val r = RidingTrends.of(listOf(o), HistoryFilter(), TrendSpan.WEEK)
        assertEquals(2, r.setAside)
        assertEquals(6, r.buckets.single().curves)
        assertEquals(24, r.buckets.single().left.high)
        assertEquals(27, r.buckets.single().right.high)
    }

    @Test
    fun onlyTheLatestPeriodsAreKept() {
        val outings = (0 until 15).map { outing(monday + it * 7 * day, sides(listOf(20, 21, 22), listOf(23, 24, 25))) }
        val r = RidingTrends.of(outings, HistoryFilter(), TrendSpan.WEEK)
        assertEquals(RidingTrends.MAX_BUCKETS, r.buckets.size)
        assertEquals(monday + 14 * 7 * day, r.buckets.last().start)
        assertEquals(RidingTrends.MAX_BUCKETS, r.outings)
    }

    @Test
    fun filterKeepsBikeAndSurfaceApart() {
        val dry = outing(monday, sides(listOf(20, 21, 22), listOf(23, 24, 25)))
        val wet = outing(monday + 8 * day, sides(listOf(10, 11, 12), listOf(13, 14, 15)), surface = RoadSurface.WET)
        val r = RidingTrends.of(listOf(dry, wet), HistoryFilter(surface = SurfaceFilter.DRY), TrendSpan.WEEK)
        assertEquals(listOf(monday), r.buckets.map { it.start })
        val other = RidingTrends.of(listOf(dry, wet), HistoryFilter(bike = "other"), TrendSpan.WEEK)
        assertTrue(other.buckets.isEmpty())
    }
}
