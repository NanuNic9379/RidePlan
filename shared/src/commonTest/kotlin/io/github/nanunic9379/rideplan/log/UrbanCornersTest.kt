package io.github.nanunic9379.rideplan.log

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UrbanCornersTest {
    private fun curve(t: Int, limit: Int? = null) = CurveStat(
        t = t, durS = 4.0, lat = 0.0, lon = 0.0, right = true, maxLean = 20, meanLean = 15, physicsLean = 20,
        entryKmh = 40, apexKmh = 30, exitKmh = 40, brake = 0.0, brakeAt = null, trailBraking = false,
        reopenS = null, corrections = 0, leanSeries = "", kmhSeries = "", limitKmh = limit,
    )

    @Test fun fiftyAndUnderIsUrbanUnknownIsNot() {
        assertTrue(UrbanCorners.isUrban(30))
        assertTrue(UrbanCorners.isUrban(50))
        assertFalse(UrbanCorners.isUrban(70))
        assertFalse(UrbanCorners.isUrban(null))
    }

    @Test fun tagsCurvesWithTheLimitInForce() {
        val limits = listOf(UrbanCorners.Limit(1_000, 50), UrbanCorners.Limit(61_000, 90), UrbanCorners.Limit(121_000, null))
        val out = UrbanCorners.tag(listOf(curve(10), curve(70), curve(130)), limits, startMs = 0)
        assertEquals(listOf(50, 90, null), out.map { it.limitKmh })
        assertTrue(out[0].urban)
    }

    @Test fun noLimitsLeavesCurvesUntagged() {
        val curves = listOf(curve(10))
        assertNull(UrbanCorners.tag(curves, emptyList(), 0).single().limitKmh)
    }

    @Test fun countedLeavesOutTownOnlyWhenAsked() {
        val curves = listOf(curve(1, 50), curve(2, 90), curve(3))
        assertEquals(3, UrbanCorners.counted(curves, true).size)
        assertEquals(2, UrbanCorners.counted(curves, false).size)
    }
}
