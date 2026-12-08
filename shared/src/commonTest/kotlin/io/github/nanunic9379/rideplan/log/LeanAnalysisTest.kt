package io.github.nanunic9379.rideplan.log

import kotlin.math.abs
import kotlin.math.atan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A simulated ride (#296, [RideSimulation]): a bike leaning as physics asks in each curve, with a phone mounted at
 * an odd angle, noisy sensors, a gyroscope bias and a 1 Hz GPS. The analysis must find the curves,
 * their side and their lean within a few degrees, without knowing how the phone was mounted.
 */
class LeanAnalysisTest {
    private val g = RideSimulation.g
    private val deg = RideSimulation.deg
    private val total = RideSimulation.total

    private fun simulate(seed: Int, mountDrift: Double = 0.0, sensorStart: Double = 0.0, keepSample: (Int) -> Boolean = { true }, vibration: Double = 1.0, driftFrom: Double = 0.0) =
        RideSimulation.simulate(seed, mountDrift, sensorStart, keepSample, vibration, driftFrom)

    /**
     * A phone delivering 17 samples a second, unevenly (#399: a moto g86 reported 17 Hz and the
     * lean was refused as "moved too much"): every sixth 20 Hz sample is missing, so the gaps are
     * 50 ms, 50 ms, 50 ms, 50 ms and 100 ms. The analysis counts time, not samples.
     */
    @Test
    fun aPhoneThatSends17IrregularSamplesASecondStillGivesTheLean() {
        for (seed in 1..3) {
            val sim = simulate(seed, keepSample = { it % 6 != 5 })
            val hz = sim.samples.size / total
            assertTrue(hz in 16.0..17.5, "rate $hz")
            val result = LeanAnalysis.analyze(sim.samples, sim.fixes)
            val lean = result.summary
            assertEquals(LeanStatus.OK, lean.status, "seed $seed: mount ${result.sensor?.mountDeg} moved ${result.sensor?.movedDeg}")
            assertEquals(listOf(false, true, false), lean.curves.map { it.right }, "seed $seed: ${lean.curves}")
            lean.curves.zip(listOf(30, 40, 20)).forEach { (c, want) ->
                assertTrue(abs(c.absLean - want) <= 4, "seed $seed: lean ${c.maxLean}, expected $want")
            }
        }
    }

    /** A firmly mounted phone on a rough road: single readings scatter, the phone does not move (#399). */
    @Test
    fun aRoughRoadIsNotAPhoneThatMoved() {
        for (seed in 1..3) {
            val sim = simulate(seed, keepSample = { it % 6 != 5 }, vibration = 2.0)
            val result = LeanAnalysis.analyze(sim.samples, sim.fixes)
            assertEquals(LeanStatus.OK, result.summary.status, "seed $seed: mount ${result.sensor?.mountDeg} moved ${result.sensor?.movedDeg}")
            assertTrue(result.sensor!!.mountDeg!! <= 4, "scatter ${result.sensor?.mountDeg}")
        }
    }

    @Test
    fun aSlowPhoneAt10HzStillGivesTheLean() {
        val sim = simulate(2, keepSample = { it % 2 == 0 })
        val result = LeanAnalysis.analyze(sim.samples, sim.fixes)
        assertEquals(LeanStatus.OK, result.summary.status, "moved ${result.sensor?.movedDeg}")
        assertEquals(listOf(false, true, false), result.summary.curves.map { it.right })
    }

    @Test
    fun findsEveryCurveItsSideAndItsLean() {
        for (seed in 1..3) {
            val sim = simulate(seed)
            val result = LeanAnalysis.analyze(sim.samples, sim.fixes)
            val lean = result.summary
            assertEquals(LeanStatus.OK, lean.status)
            assertEquals(listOf(false, true, false), lean.curves.map { it.right }, "seed $seed: ${lean.curves}")
            val expected = listOf(30, 40, 20)
            lean.curves.zip(expected).forEach { (c, want) ->
                assertTrue(abs(c.absLean - want) <= 3, "seed $seed: lean ${c.maxLean}, expected $want")
                assertTrue(abs(abs(c.physicsLean) - want) <= 4, "seed $seed: physics ${c.physicsLean}, expected $want")
                assertEquals(c.right, c.maxLean > 0)
                assertEquals(c.right, c.physicsLean > 0)
                assertTrue(c.durS in 5.0..11.0, "duration ${c.durS}")
            }
            // Before the second curve the bike slows from 72 to 43 km/h.
            val second = lean.curves[1]
            assertTrue(abs(second.apexKmh - 43) <= 2, "apex ${second.apexKmh}")
            assertEquals(0, second.corrections)
            // Time at lean: most of the ride upright, some time past 30°.
            assertTrue(lean.bucketsS[0] > lean.bucketsS[3])
            assertTrue(lean.bucketsS[3] > 0)
        }
    }

    /**
     * The curve sheet on the simulated ride (#296 C1-C2), and the calibration of its thresholds:
     * the markers sit on the samples whose speeds are the entry, slowest and exit speeds; the
     * sideways acceleration is g·tan(lean); the deceleration trace stays under [CurveSheet.MIN_BRAKE]
     * where the speed is steady; a GPS fix every second is a Good recording.
     */
    @Test
    fun theCurveSheetMatchesTheRide() {
        for (seed in 1..3) {
            val sim = simulate(seed)
            val result = LeanAnalysis.analyze(sim.samples, sim.fixes)
            val track = TrackRecorder.build(sim.fixes, "r", 1, 1_000_000, result, GpsCounters())!!
            listOf(30, 40, 20).zip(result.summary.curves).forEach { (want, c) ->
                val kmh = TrackCodec.decodeSeries(c.kmhSeries)
                val lean = TrackCodec.decodeSeries(c.leanSeries)
                assertEquals(kmh.size, lean.size)
                val m = assertNotNull(c.marks, "seed $seed")
                assertEquals(m, CurveSheet.marks(c, kmh))
                // Two seconds before the entry, on the 5 Hz grid of the chart; times within one sample (0.2 s).
                assertEquals(LeanAnalysis.CHART_HZ * LeanAnalysis.CHART_MARGIN_S, m.entry)
                assertEquals(c.entryKmh, kmh[m.entry], "seed $seed: entry")
                assertTrue(abs(c.apexKmh - kmh[m.apex]) <= 1, "seed $seed: slowest ${kmh[m.apex]} vs ${c.apexKmh}")
                assertTrue(abs(c.exitKmh - kmh[m.exit]) <= 1, "seed $seed: exit ${kmh[m.exit]} vs ${c.exitKmh}")
                assertTrue(abs(CurveSheet.secondsFromEntry(m.exit, m.entry) - c.durS) <= 0.2, "seed $seed: exit at ${m.exit}, ${c.durS} s")
                assertTrue(kmh[m.apex] == kmh.subList(m.entry, m.exit + 1).min(), "seed $seed: slowest is the lowest")
                m.brake?.let { b -> assertTrue(abs(CurveSheet.secondsFromEntry(b, m.entry) - c.brakeAt!!) <= 0.2, "seed $seed: brake at $b") }
                // Sideways acceleration: v·ω = g·tan(lean), within the 4° of the lean.
                val lateral = assertNotNull(c.lateral)
                val asLean = atan(lateral / g) / deg
                assertTrue(abs(asLean - want) <= 4, "seed $seed: lateral $lateral m/s² is $asLean°, expected $want°")
                // The bike keeps its speed through these curves: no slowing down shown.
                val decel = CurveSheet.deceleration(kmh).filterNotNull()
                assertTrue(decel.all { abs(it) < CurveSheet.MIN_BRAKE }, "seed $seed: steady trace $decel")
                assertTrue(c.brake < CurveSheet.MIN_BRAKE || c.brakeAt!! < 0, "seed $seed: brake ${c.brake}")
                // One fix a second: nothing to point out about this curve's own GPS or length.
                assertEquals(1.0, c.gpsGapS)
                assertEquals(CurveQuality(QualityLevel.GOOD, emptyList()), CurveSheet.quality(c, null, 0, null))
                val q = assertNotNull(CurveSheet.quality(c, track.quality, track.summary.totalS, result.summary.status))
                assertTrue(q.notes.none { it == CurveNote.GPS_GAP || it == CurveNote.SHORT || it == CurveNote.GPS }, "seed $seed: $q")
            }
        }
    }

    /** The trace shows a real slowing down: 20 to 12 m/s in 3 s is 2.7 m/s² (#296 C2 calibration). */
    @Test
    fun theDecelerationTraceShowsARealSlowingDown() {
        val ms = (0..60).map { i -> (20.0 - (i - 15).coerceIn(0, 15) * 8.0 / 15) * 3.6 }
        val trace = CurveSheet.deceleration(ms.map { kotlin.math.round(it).toInt() })
        val peak = trace.filterNotNull().max()
        assertTrue(abs(peak - 2.7) <= 0.2, "peak $peak")
        // Steady before and after: well under the threshold.
        assertTrue(trace.subList(5, 10).all { it != null && abs(it) < CurveSheet.MIN_BRAKE })
        assertTrue(trace.subList(36, 55).all { it != null && abs(it) < CurveSheet.MIN_BRAKE })
    }

    @Test
    fun theOutingSaysHowWellTheSensorsRecorded() {
        val sim = simulate(7)
        val result = LeanAnalysis.analyze(sim.samples, sim.fixes)
        val q = TrackRecorder.build(sim.fixes, "r", 1, 1_000_000, result, GpsCounters())!!.quality!!
        assertTrue(q.sensorPct!! >= 97, "coverage ${q.sensorPct}")
        assertEquals(MotionSamples.RATE_HZ, q.sensorHz)
        assertTrue(q.mountDeg!! <= 4, "mount ${q.mountDeg}")
        assertEquals(true, q.forward)
        assertEquals(QualityLevel.GOOD, q.sensorLevel(result.summary.status))
        // Sensors that started late cover only part of the outing.
        val late = simulate(7, sensorStart = total / 2)
        val lq = TrackRecorder.build(late.fixes, "r", 1, 1_000_000, LeanAnalysis.analyze(late.samples, late.fixes), GpsCounters())!!.quality!!
        assertTrue(lq.sensorPct!! in 40..60, "coverage ${lq.sensorPct}")
    }

    @Test
    fun leanAlongTheTrackFollowsTheCurves() {
        val sim = simulate(7)
        val result = LeanAnalysis.analyze(sim.samples, sim.fixes)
        val track = TrackRecorder.build(sim.fixes, "r", 1, 1_000_000, result)!!
        val lean = track.lean!!
        val leanAt = TrackCodec.decodeSeries(lean.leanAt)
        assertEquals(track.decoded().size, leanAt.size)
        assertTrue(leanAt.maxOrNull()!! >= 35)
        assertTrue(leanAt.minOrNull()!! <= -26)
    }

    @Test
    fun aRecordingCutShortSaysWhereTheLeanEndsAndLeavesTheRestBlank() {
        val sim = simulate(7)
        assertNull(LeanAnalysis.analyze(sim.samples, sim.fixes).summary.leanUntilS)
        // The same ride with room for only the first 150 s of sensor data.
        val cut = MotionSamples(capacity = MotionSamples.RATE_HZ * 150)
        for (i in 0 until sim.samples.size) {
            cut.add(
                sim.samples.timeMs(i),
                sim.samples.gyro(i, 0).toFloat(), sim.samples.gyro(i, 1).toFloat(), sim.samples.gyro(i, 2).toFloat(),
                sim.samples.accel(i, 0).toFloat(), sim.samples.accel(i, 1).toFloat(), sim.samples.accel(i, 2).toFloat(),
            )
        }
        assertTrue(cut.truncated)
        val result = LeanAnalysis.analyze(cut, sim.fixes)
        val until = result.summary.leanUntilS
        assertNotNull(until)
        assertTrue(abs(until - 150) <= 1, "until $until")
        val track = TrackRecorder.build(sim.fixes, "r", 1, 1_000_000, result)!!
        val points = track.decoded()
        val lean = track.lean!!.leanPoints()!!
        points.forEachIndexed { i, p ->
            if (p.t > until + 1) assertNull(lean[i], "t=${p.t}") else assertNotNull(lean[i], "t=${p.t}")
        }
    }

    @Test
    fun aPhoneThatMovesDuringTheRideGivesNoLean() {
        val sim = simulate(3, mountDrift = 35.0)
        assertEquals(LeanStatus.NOT_MOUNTED, LeanAnalysis.analyze(sim.samples, sim.fixes).summary.status)
    }

    @Test
    fun aPhoneSteadyForHalfTheRideGivesPartialLeanOnlyForThatHalf() {
        // Fixed for the first half, then it slides 70 degrees: the whole-ride check fails.
        val sim = simulate(3, mountDrift = 70.0, driftFrom = 0.5)
        val summary = LeanAnalysis.analyze(sim.samples, sim.fixes).summary
        assertEquals(LeanStatus.OK, summary.status)
        assertTrue(summary.isPartial)
        assertTrue(summary.steadyKm!! > 0 && summary.steadyKm!! < summary.rideKm!!)
        // The curves found are in the steady half, with the lean they really had.
        assertTrue(summary.curves.isNotEmpty())
        for (c in summary.curves) {
            assertTrue(c.t < total / 2 + 5, "curve at ${c.t}s is in the moving half")
            val truth = RideSimulation.CURVES.minByOrNull { abs(it - c.maxLean) }!!
            assertTrue(abs(truth - c.maxLean) <= 5, "lean ${c.maxLean} against ${RideSimulation.CURVES}")
        }
    }

    @Test
    fun aPhoneThatMovedAllRideGivesNoPartialLeanEither() {
        val sim = simulate(3, mountDrift = 35.0)
        val summary = LeanAnalysis.analyze(sim.samples, sim.fixes).summary
        assertEquals(LeanStatus.NOT_MOUNTED, summary.status)
        assertFalse(summary.isPartial)
        assertTrue(summary.curves.isEmpty())
    }

    @Test
    fun aShortRecordingIsTooShort() {
        val sim = simulate(3, sensorStart = total - 30)
        val result = LeanAnalysis.analyze(sim.samples, sim.fixes).summary
        assertEquals(LeanStatus.TOO_SHORT, result.status)
        assertTrue(result.curves.isEmpty())
    }

    @Test
    fun theoreticalLeanMatchesPhysics() {
        // 20 m/s on a 100 m radius: about 22°.
        val expected = atan(20.0 * 20.0 / 100.0 / g) / deg
        assertTrue(abs(expected - 22.2) < 0.5)
    }
}
