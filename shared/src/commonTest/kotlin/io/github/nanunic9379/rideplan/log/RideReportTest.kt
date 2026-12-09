package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

/** What of a ride goes in the profile once the report question is answered (#344). */
class RideReportTest {
    private val fixes = (0..300).map { s ->
        Fix(LatLon(45.0 + s * 20.0 / 111_195.0, 9.0), 10_000L + s * 1000L, speedMps = 20.0, accuracyM = 5.0)
    }
    private val plain = TrackRecorder.build(fixes, "", 0, 0)!!
    private val withLean = plain.copy(storedLean = LeanSummary(LeanStatus.OK, storedBucketsS = listOf(100, 50, 10, 0, 0)))

    @Test
    fun curvesAndLeanStayOnlyWhenTheRiderKeepsTheSummary() {
        assertSame(withLean, RideReport.stored(withLean, keepSummary = true))
        val dropped = RideReport.stored(withLean, keepSummary = false)
        assertNull(dropped.lean)
        // The road itself is always kept: only curves and lean go.
        assertEquals(withLean.points, dropped.points)
        assertEquals(withLean.summary, dropped.summary)
    }

    @Test
    fun aRideWithoutLeanFiguresKeepsItsNote() {
        // Sensors on but phone not fixed: the note says why there is no lean, and it stays.
        val noted = plain.copy(storedLean = LeanSummary(LeanStatus.values().first { it != LeanStatus.OK }))
        assertSame(noted, RideReport.stored(noted, keepSummary = false))
        assertSame(plain, RideReport.stored(plain, keepSummary = false))
    }

    @Test
    fun longLabelsWrapOnSeveralLinesInsteadOfBeingCut() {
        val measure = { t: String -> t.length * 4f }
        val lines = RideReport.wrap("Strongest slowing down (from the entry)", 80f, measure)
        assertEquals(true, lines.size > 1)
        assertEquals(true, lines.all { measure(it) <= 80f })
        assertEquals("Strongest slowing down (from the entry)", lines.joinToString(" "))
        assertEquals(listOf("abcd", "efgh", "i"), RideReport.wrap("abcdefghi", 16f, measure))
        assertEquals(listOf("Short"), RideReport.wrap("Short", 80f, measure))
    }
}
