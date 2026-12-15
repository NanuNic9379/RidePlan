package io.github.nanunic9379.rideplan.log

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LapAnalysisTest {
    private val line = StartFinishLine(45.0, 9.0, 0.0)

    /** A corner at a fixed place of the loop; [at] seconds from the start of the lap. */
    private fun corner(lapStart: Double, at: Double, lat: Double, right: Boolean, apex: Int, exit: Int, lean: Int, brake: Double = 5.0) =
        CurveStat(
            t = (lapStart + at).toInt(), durS = 6.0, lat = lat, lon = 9.0, right = right,
            maxLean = if (right) lean else -lean, meanLean = lean - 5, physicsLean = lean,
            entryKmh = apex + 40, apexKmh = apex, exitKmh = exit, brake = brake, brakeAt = -1.0,
            trailBraking = false, reopenS = 1.0, corrections = 0, leanSeries = "", kmhSeries = "",
        )

    private fun lap(start: Double, seconds: Double, uncertain: Boolean = false) =
        Lap(LapKind.TIMED, 1, start, seconds, 3.0, uncertain)

    /** Corner A (right) at 20 s, corner B (left) at 60 s, both at fixed places. */
    private fun twoCorners(start: Double, aApex: Int, aExit: Int, bApex: Int, bExit: Int, shift: Double = 0.0) = listOf(
        corner(start, 20 + shift, 45.001, true, aApex, aExit, 40),
        corner(start, 60 + shift, 45.002, false, bApex, bExit, 35),
    )

    private val session = CircuitSession("c", "Test", line, listOf(lap(0.0, 100.0), lap(100.0, 96.0), lap(196.0, 98.0)))

    @Test
    fun cornersAreMatchedAcrossLapsAndNumberedInLapOrder() {
        val curves = twoCorners(0.0, 70, 90, 60, 80) + twoCorners(100.0, 72, 92, 58, 82) + twoCorners(196.0, 68, 88, 62, 78)
        val a = LapAnalysis.analyse(session, curves)
        assertEquals(2, a.corners.size)
        assertEquals(listOf(true, false), a.corners.map { it.right })
        assertEquals(listOf(3, 3), a.corners.map { it.laps })
        a.laps.forEach { assertEquals(listOf(1, 2), it.corners.map { c -> c.slot }) }
    }

    @Test
    fun bestLapIsTheFastestAndHasNoDeltas() {
        val curves = twoCorners(0.0, 70, 90, 60, 80) + twoCorners(100.0, 72, 92, 58, 82) + twoCorners(196.0, 68, 88, 62, 78)
        val a = LapAnalysis.analyse(session, curves)
        assertEquals(2, a.bestLap)
        assertTrue(a.laps[1].isBest)
        assertNull(a.laps[1].behindBestS)
        a.laps[1].corners.forEach { assertNull(it.vsBest) }
        assertEquals(4.0, a.laps[0].behindBestS)
        assertEquals(2.0, a.laps[2].behindBestS)
    }

    @Test
    fun deltasAreAgainstTheBestLapOnEachCorner() {
        val curves = twoCorners(0.0, 70, 90, 60, 80) + twoCorners(100.0, 72, 92, 58, 82) + twoCorners(196.0, 68, 88, 62, 78, shift = 1.0)
        val a = LapAnalysis.analyse(session, curves)
        val first = a.laps[0].corners
        assertEquals(-2, first[0].vsBest?.minKmh)
        assertEquals(-2, first[0].vsBest?.exitKmh)
        assertEquals(2, first[1].vsBest?.minKmh)
        assertEquals(-2, first[1].vsBest?.exitKmh)
        assertEquals(0, first[0].vsBest?.maxLean)
        assertEquals(0.0, first[0].vsBest?.atS)
        assertEquals(1.0, a.laps[2].corners[0].vsBest?.atS, "one second later into the corner")
    }

    @Test
    fun bestLapPerCornerCanDifferFromTheBestLap() {
        val curves = twoCorners(0.0, 70, 90, 60, 90) + twoCorners(100.0, 72, 92, 58, 82) + twoCorners(196.0, 68, 88, 62, 78)
        val a = LapAnalysis.analyse(session, curves)
        assertEquals(2, a.corners[0].bestLap)
        assertEquals(1, a.corners[1].bestLap, "lap 1 left the second corner fastest although it was slower overall")
    }

    @Test
    fun aMissingOrExtraCornerDoesNotShiftTheOthers() {
        // Lap 2 (the best) has only the second corner; lap 3 has an extra one between the two.
        val extra = corner(196.0, 40.0, 45.0015, true, 80, 95, 20)
        val curves = twoCorners(0.0, 70, 90, 60, 80) +
            corner(100.0, 60.0, 45.002, false, 58, 82, 35) +
            twoCorners(196.0, 68, 88, 62, 78) + extra
        val a = LapAnalysis.analyse(session, curves)
        assertEquals(3, a.corners.size)
        assertEquals(listOf(1, 3), a.laps[0].corners.map { it.slot })
        assertEquals(listOf(3), a.laps[1].corners.map { it.slot })
        assertEquals(listOf(1, 2, 3), a.laps[2].corners.map { it.slot })
        assertEquals(2, a.corners[0].laps)
        assertEquals(1, a.corners[1].laps, "the extra corner was ridden once")
        assertEquals(3, a.corners[2].laps)
        assertNull(a.laps[0].corners[0].vsBest, "the best lap has no first corner to compare with")
        assertEquals(2, a.laps[0].corners[1].vsBest?.minKmh)
    }

    @Test
    fun noTrustedBestMeansNoDeltas() {
        val s = CircuitSession("c", "Test", line, listOf(lap(0.0, 100.0, uncertain = true), lap(100.0, 96.0, uncertain = true)))
        val a = LapAnalysis.analyse(s, twoCorners(0.0, 70, 90, 60, 80) + twoCorners(100.0, 72, 92, 58, 82))
        assertNull(a.bestLap)
        a.laps.forEach { l -> assertNull(l.behindBestS); l.corners.forEach { assertNull(it.vsBest) } }
    }

    @Test
    fun cornersOutsideTimedLapsAndWithoutPlaceAreLeftOut() {
        val s = CircuitSession("c", "Test", line, listOf(Lap(LapKind.OUT, 1, 0.0, 30.0, 1.0), lap(30.0, 100.0)))
        val noPlace = corner(30.0, 20.0, 0.0, true, 70, 90, 40).copy(lon = 0.0)
        val a = LapAnalysis.analyse(s, listOf(corner(0.0, 10.0, 45.001, true, 50, 60, 20), noPlace) + twoCorners(30.0, 70, 90, 60, 80))
        assertEquals(1, a.laps.size)
        assertEquals(2, a.laps[0].corners.size)
    }
}
