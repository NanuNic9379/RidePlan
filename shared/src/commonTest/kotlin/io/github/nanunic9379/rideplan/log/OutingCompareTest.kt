package io.github.nanunic9379.rideplan.log

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OutingCompareTest {
    private val road = TrackCodec.encodePoints(listOf(TrackPoint(45.0, 9.0, 0, 50), TrackPoint(45.01, 9.0, 60, 60)))
    private val curve = CurveStat(10, 6.0, 45.01, 9.0, true, 31, 20, 30, 70, 50, 65, 3.0, -1.0, false, 1.5, 0, "", "")

    private fun outing(rideId: String, day: Long, lean: LeanSummary? = null, points: String = road, summary: TrackSummary = TrackSummary(12.0, 900, 1200, 90.0)) =
        OutingTrack(rideId, day, day, points, summary, lean)

    @Test
    fun candidatesAreOtherOutingsOfTheSameRideWithARoad() {
        val tracks = listOf(
            outing("a", 100),
            outing("a", 300),
            outing("a", 200),
            outing("b", 400),
            outing("a", 500, points = ""),
            outing("a", 600, points = TrackCodec.encodePoints(listOf(TrackPoint(45.0, 9.0, 0)))),
        )
        assertEquals(listOf(300L, 200L), OutingCompare.candidates(tracks, "a", 100).map { it.day }, "newest first, not itself, not another ride, not without a road")
        assertTrue(OutingCompare.candidates(listOf(outing("a", 100)), "a", 100).isEmpty())
    }

    @Test
    fun factsAreMissingRatherThanZero() {
        val full = OutingCompare.facts(outing("a", 1, LeanSummary(LeanStatus.OK, listOf(curve, curve.copy(maxLean = -38)))))
        assertEquals(1200, full.durationS)
        assertEquals(48.0, full.averageMovingKmh)
        assertEquals(38, full.maxLean, "either side")
        assertEquals(2, full.curveCount)

        val noLean = OutingCompare.facts(outing("a", 1))
        assertNull(noLean.maxLean)
        assertNull(noLean.curveCount, "lean off: the count is unknown, not 0")

        val notMounted = OutingCompare.facts(outing("a", 1, LeanSummary(LeanStatus.NOT_MOUNTED)))
        assertNull(notMounted.curveCount)

        val straight = OutingCompare.facts(outing("a", 1, LeanSummary(LeanStatus.OK)))
        assertEquals(0, straight.curveCount, "recorded and no curves: really 0")
        assertNull(straight.maxLean)

        val still = OutingCompare.facts(outing("a", 1, summary = TrackSummary(0.0, 0, 0, 0.0)))
        assertNull(still.durationS)
        assertNull(still.averageMovingKmh)
    }

    @Test
    fun passagesOldestToNewestWithTheCurrentOne() {
        val near = curve.copy(lat = 45.0102, maxLean = 26, apexKmh = 46, brake = 2.5)
        val current = outing("a", 250, LeanSummary(LeanStatus.OK, listOf(curve)))
        val tracks = listOf(
            outing("a", 300, LeanSummary(LeanStatus.OK, listOf(near, curve.copy(right = false, maxLean = -40)))),
            outing("a", 200, LeanSummary(LeanStatus.OK, listOf(near.copy(maxLean = 22, apexKmh = 40)))),
            outing("a", 100),
            outing("b", 50, LeanSummary(LeanStatus.OK, listOf(curve))),
            current,
        )
        val p = OutingCompare.passages(curve, current, tracks)
        assertEquals(listOf(200L, 250L, 300L), p.map { it.day })
        assertEquals(listOf(22, 31, 26), p.map { it.maxLean })
        assertEquals(listOf(40, 50, 46), p.map { it.minKmh })
        assertEquals(listOf(2.5, 3.0, 2.5), p.map { it.decel })
        assertEquals(listOf(false, true, false), p.map { it.current })
        assertTrue(OutingCompare.listable(p))
        assertTrue(OutingCompare.chartable(p))
    }

    @Test
    fun thresholdsForListAndChart() {
        val current = outing("a", 200, LeanSummary(LeanStatus.OK, listOf(curve)))
        val alone = OutingCompare.passages(curve, current, listOf(current))
        assertEquals(1, alone.size)
        assertFalse(OutingCompare.listable(alone))

        val two = OutingCompare.passages(curve, current, listOf(current, outing("a", 100, LeanSummary(LeanStatus.OK, listOf(curve)))))
        assertTrue(OutingCompare.listable(two))
        assertFalse(OutingCompare.chartable(two), "two points are not a trend")
    }
}
