package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The validation bench (#296 A6): anonymized recordings, expected results, reference series. */
class LeanBenchTest {
    private val sim = RideSimulation.simulate(5)
    private val recorded = RecordedData(
        // Bearings on every fix, from the track itself, so that their turning can be checked.
        sim.fixes.mapIndexed { i, f ->
            val next = sim.fixes.getOrNull(i + 1) ?: return@mapIndexed f.copy(bearing = 90.0)
            val dy = next.point.lat - f.point.lat
            val dx = (next.point.lon - f.point.lon) * kotlin.math.cos(f.point.lat * kotlin.math.PI / 180)
            f.copy(bearing = (kotlin.math.atan2(dx, dy) * 180 / kotlin.math.PI + 360) % 360)
        },
        sim.samples,
        complete = true,
    )

    @Test
    fun anonymizingMovesThePlaceButKeepsTheShape() {
        val anon = RecordingAnonymizer.anonymize(recorded, Random(1))
        val a = recorded.fixes
        val b = anon.fixes
        assertEquals(a.size, b.size)
        assertTrue(distanceKm(a.first().point, b.first().point) > 100, "moved ${distanceKm(a.first().point, b.first().point)} km")
        for (i in 1 until a.size) {
            val da = distanceKm(a[i - 1].point, a[i].point)
            val db = distanceKm(b[i - 1].point, b[i].point)
            assertTrue(abs(da - db) < 1e-6, "step $i: $da vs $db km")
        }
        // Far apart points too: the whole shape, not only the steps.
        assertTrue(abs(distanceKm(a.first().point, a[a.size / 2].point) - distanceKm(b.first().point, b[b.size / 2].point)) < 1e-6)
        // The bearings turn with the track: the change from one fix to the next is the same.
        for (i in 1 until a.size) {
            val turnA = angleDiff(a[i].bearing!!, a[i - 1].bearing!!)
            val turnB = angleDiff(b[i].bearing!!, b[i - 1].bearing!!)
            // Not exact: north itself turns a little from one point to the next (meridians meet).
            assertTrue(abs(turnA - turnB) < 1e-3, "fix $i: turn $turnA vs $turnB")
        }
        // And still point along the track.
        for (i in 0 until b.size - 1) {
            val dy = b[i + 1].point.lat - b[i].point.lat
            val dx = (b[i + 1].point.lon - b[i].point.lon) * kotlin.math.cos(b[i].point.lat * kotlin.math.PI / 180)
            if (dx * dx + dy * dy < 1e-14) continue
            val along = (kotlin.math.atan2(dx, dy) * 180 / kotlin.math.PI + 360) % 360
            assertTrue(abs(angleDiff(along, b[i].bearing!!)) < 0.5, "fix $i: bearing ${b[i].bearing} vs track $along")
        }
        // Times start at zero and keep their gaps; altitude is relative to the start.
        assertEquals(0L, minOf(b.first().timeMs, anon.motion.timeMs(0)))
        assertEquals(a.last().timeMs - a.first().timeMs, b.last().timeMs - b.first().timeMs)
        assertEquals(0.0, b.first().altitudeM)
        assertEquals(sim.samples.size, anon.motion.size)
        // Speeds, accuracy and the motion samples are untouched.
        assertEquals(a.map { it.speedMps }, b.map { it.speedMps })
        assertEquals(sim.samples.gyro(100, 1), anon.motion.gyro(100, 1))
    }

    @Test
    fun twoAnonymizationsOfTheSameRideLandInDifferentPlaces() {
        val one = RecordingAnonymizer.anonymize(recorded, Random(1)).fixes.first().point
        val two = RecordingAnonymizer.anonymize(recorded, Random(2)).fixes.first().point
        assertTrue(distanceKm(one, two) > 100)
        assertTrue(abs(one.lat) <= RecordingAnonymizer.MAX_ORIGIN_LAT + 1e-9)
    }

    @Test
    fun theAnalysisGivesTheSameCurvesAfterAnonymizingAndAFileRoundTrip() {
        val before = LeanAnalysis.analyze(sim.samples, sim.fixes).summary
        val anon = RecordingAnonymizer.anonymize(RecordedData(sim.fixes, sim.samples, true), Random(3))
        val back = assertNotNull(RecordingCodec.decode(RecordingCodec.encode(anon)))
        assertTrue(back.complete)
        // Positions and times are stored exactly; speed, bearing, accuracy and altitude as 32-bit floats.
        assertEquals(anon.fixes.map { it.point to it.timeMs }, back.fixes.map { it.point to it.timeMs })
        val after = LeanAnalysis.analyze(back.motion, back.fixes).summary
        assertEquals(LeanStatus.OK, after.status)
        assertEquals(before.curves.map { Triple(it.t, it.right, it.maxLean) }, after.curves.map { Triple(it.t, it.right, it.maxLean) })
        assertTrue(LeanBench.compare(LeanExpectation.of(before), after).isEmpty())
    }

    @Test
    fun theBenchSaysWhatChanged() {
        val summary = LeanAnalysis.analyze(sim.samples, sim.fixes).summary
        val expected = LeanExpectation.of(summary)
        assertEquals(listOf("L", "R", "L"), expected.curves.map { it.side })
        assertTrue(LeanBench.compare(expected, summary).isEmpty())
        // Within tolerance: still a match.
        val nudged = expected.copy(curves = expected.curves.map { it.copy(maxLean = it.maxLean + 2, t = it.t - 3) })
        assertTrue(LeanBench.compare(nudged, summary).isEmpty())
        // Beyond it: one message per change.
        val off = expected.copy(curves = expected.curves.mapIndexed { i, c -> if (i == 1) c.copy(maxLean = c.maxLean + 3) else c })
        assertEquals(1, LeanBench.compare(off, summary).size, "${LeanBench.compare(off, summary)}")
        val sides = expected.copy(curves = expected.curves.dropLast(1))
        assertEquals(listOf("3 curves, expected 2", "sides LRL, expected LR"), LeanBench.compare(sides, summary))
        val status = expected.copy(status = LeanStatus.NOT_MOUNTED)
        assertEquals(1, LeanBench.compare(status, summary).size)
        // The sidecar file round-trips.
        assertEquals(expected, LeanExpectation.json.decodeFromString(LeanExpectation.serializer(), LeanExpectation.json.encodeToString(LeanExpectation.serializer(), expected)))
    }

    @Test
    fun theReferenceCsvIsRead() {
        val csv = "# from a datalogger\ntime_s,lean_deg\n\n0.0,1.5\n0.1;-2\n0.2\t3.25\n"
        val samples = LeanReference.parse(csv)
        assertEquals(listOf(0.0, 0.1, 0.2), samples.map { it.timeS })
        assertEquals(listOf(1.5, -2.0, 3.25), samples.map { it.leanDeg })
        assertFailsWith<IllegalArgumentException> { LeanReference.parse("0.0,1\nnope,2\n") }
        assertFailsWith<IllegalArgumentException> { LeanReference.parse("1.0,1\n0.5,2\n") }
    }

    @Test
    fun aTrueReferenceMatchesEveryCurveAndAWrongOneDoesNot() {
        val result = LeanAnalysis.analyze(sim.samples, sim.fixes)
        val truth = truth()
        val report = LeanReference.compare(result.summary, truth)
        assertEquals(3, report.covered.size, "$report")
        assertEquals(1.0, report.withinShare, "$report")
        report.covered.forEach { assertTrue(abs(it.error!!) <= 3, "$report") }
        // A logger reading 8° more: no curve within ±5°.
        val high = truth.map { LeanReference.Sample(it.timeS, it.leanDeg + 8 * kotlin.math.sign(it.leanDeg)) }
        assertEquals(0.0, LeanReference.compare(result.summary, high).withinShare)
        // A reference that covers only the first minute: the other curves are left out, not failed.
        val part = LeanReference.compare(result.summary, truth.filter { it.timeS < 60 })
        assertEquals(1, part.covered.size, "$part")
        assertEquals(1.0, part.withinShare)
        assertEquals(null, LeanReference.compare(result.summary, emptyList()).withinShare)
    }

    @Test
    fun aReferenceOnAnotherClockIsLinedUp() {
        val result = LeanAnalysis.analyze(sim.samples, sim.fixes)
        // The logger started 7.3 s after the first fix: its times are 7.3 s too small.
        val late = truth().map { LeanReference.Sample(it.timeS - 7.3, it.leanDeg) }
        val offset = assertNotNull(LeanReference.bestOffsetS(result, sim.fixes.first().timeMs, late))
        assertTrue(abs(offset - 7.3) <= 0.3, "offset $offset")
        assertEquals(1.0, LeanReference.compare(result.summary, late, offset).withinShare)
    }

    /** The simulated ride's true lean at 10 Hz, from the first fix. */
    private fun truth() = (0..(RideSimulation.total * 10).toInt()).map { k ->
        LeanReference.Sample(k / 10.0, RideSimulation.trueLeanDeg(k / 10.0))
    }

    private fun angleDiff(a: Double, b: Double): Double {
        var d = a - b
        while (d > 180) d -= 360
        while (d < -180) d += 360
        return d
    }
}
