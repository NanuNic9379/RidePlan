package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A simulated ride (#296): a bike leaning as physics asks in each curve, with a phone mounted at
 * an odd angle, noisy sensors, a gyroscope bias and a 1 Hz GPS. The analysis must find the curves,
 * their side and their lean within a few degrees, without knowing how the phone was mounted.
 */
class LeanAnalysisTest {
    private val g = 9.81
    private val deg = PI / 180

    /** One piece of the ride: speed from [v0] to [v1] linearly; lean ramps in and out over 1.5 s. */
    private data class Piece(val s: Double, val v0: Double, val v1: Double, val leanDeg: Double = 0.0)

    private val ride = listOf(
        Piece(10.0, 0.0, 0.0),
        Piece(10.0, 0.0, 20.0),
        Piece(30.0, 20.0, 20.0),
        Piece(9.0, 20.0, 20.0, -30.0), // left
        Piece(20.0, 20.0, 20.0),
        Piece(3.0, 20.0, 12.0),
        Piece(10.0, 12.0, 12.0),
        Piece(8.0, 12.0, 12.0, 40.0), // right
        Piece(20.0, 12.0, 12.0),
        Piece(5.0, 12.0, 25.0),
        Piece(20.0, 25.0, 25.0),
        Piece(9.0, 25.0, 25.0, -20.0), // left
        Piece(20.0, 25.0, 25.0),
        Piece(10.0, 25.0, 0.0),
        Piece(10.0, 0.0, 0.0),
    )

    private fun state(t: Double): Triple<Double, Double, Double> {
        var start = 0.0
        for (p in ride) {
            if (t < start + p.s) {
                val f = (t - start) / p.s
                val v = p.v0 + (p.v1 - p.v0) * f
                val dv = (p.v1 - p.v0) / p.s
                val inS = t - start
                val ramp = 1.5
                val k = when {
                    p.leanDeg == 0.0 -> 0.0
                    inS < ramp -> smooth(inS / ramp)
                    inS > p.s - ramp -> smooth((p.s - inS) / ramp)
                    else -> 1.0
                }
                return Triple(v, dv, p.leanDeg * k * deg)
            }
            start += p.s
        }
        return Triple(0.0, 0.0, 0.0)
    }

    private fun smooth(x: Double) = x * x * (3 - 2 * x)

    private val total = ride.sumOf { it.s }

    /** Columns: the phone's axes in the bike's frame (x forward, y left, z up). */
    private fun mount(extraTiltDeg: Double = 0.0): Array<DoubleArray> {
        // Portrait, screen towards the rider: phone x = bike right, y = up, z = backwards.
        val m0 = arrayOf(doubleArrayOf(0.0, -1.0, 0.0), doubleArrayOf(0.0, 0.0, 1.0), doubleArrayOf(-1.0, 0.0, 0.0))
        // Tilted back 23° + extra, turned 7° on the bars.
        val tilt = rotY(-(23.0 + extraTiltDeg) * deg)
        val turn = rotZ(7 * deg)
        return Array(3) { c -> mul(turn, mul(tilt, m0[c])) }
    }

    private class Sim(val samples: MotionSamples, val fixes: List<Fix>)

    private fun simulate(seed: Int, mountDrift: Double = 0.0, sensorStart: Double = 0.0): Sim {
        val rnd = Random(seed)
        fun noise(sd: Double) = (rnd.nextDouble() + rnd.nextDouble() + rnd.nextDouble() - 1.5) * 2 * sd
        val samples = MotionSamples()
        val fixes = ArrayList<Fix>()
        val bias = doubleArrayOf(0.012, -0.006, 0.009)
        var x = 0.0
        var y = 0.0
        var psi = 0.3
        val dt = 0.05
        val t0 = 1_000_000L
        var step = 0
        while (step * dt <= total) {
            val t = step * dt
            val (v, dv, phi) = state(t)
            val phiRate = (state(t + 0.01).third - state(t - 0.01).third) / 0.02
            val yawRate = if (v > 1) -g * tan(phi) / v else 0.0
            if (step % 20 == 0) {
                fixes += Fix(
                    LatLon(45.0 + y / 111_195.0, 9.0 + x / (111_195.0 * cos(45 * deg))),
                    t0 + step * 50L,
                    speedMps = v,
                    accuracyM = 5.0,
                    altitudeM = 300.0,
                )
            }
            if (t >= sensorStart) {
                val tangent = doubleArrayOf(cos(psi), sin(psi), 0.0)
                val normal = doubleArrayOf(-sin(psi), cos(psi), 0.0)
                val fWorld = DoubleArray(3) { dv * tangent[it] + v * yawRate * normal[it] } .also { it[2] += g }
                val wWorld = DoubleArray(3) { phiRate * tangent[it] }.also { it[2] += yawRate }
                // World to bike: undo the heading, then the lean.
                val toBike = { w: DoubleArray -> mulT(rotX(phi), mulT(rotZ(psi), w)) }
                val m = mount(mountDrift * t / total)
                val f = mulT(m, toBike(fWorld))
                val w = mulT(m, toBike(wWorld))
                // Engine vibration on the accelerometer while moving.
                val vib = if (v > 0.5) 0.6 else 0.05
                samples.add(
                    t0 + step * 50L,
                    (w[0] + bias[0] + noise(0.01)).toFloat(), (w[1] + bias[1] + noise(0.01)).toFloat(), (w[2] + bias[2] + noise(0.01)).toFloat(),
                    (f[0] + noise(vib)).toFloat(), (f[1] + noise(vib)).toFloat(), (f[2] + noise(vib)).toFloat(),
                )
            }
            x += v * cos(psi) * dt
            y += v * sin(psi) * dt
            psi += yawRate * dt
            step++
        }
        return Sim(samples, fixes)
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

    private fun rotX(a: Double) = arrayOf(doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, cos(a), sin(a)), doubleArrayOf(0.0, -sin(a), cos(a)))
    private fun rotY(a: Double) = arrayOf(doubleArrayOf(cos(a), 0.0, -sin(a)), doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(sin(a), 0.0, cos(a)))
    private fun rotZ(a: Double) = arrayOf(doubleArrayOf(cos(a), sin(a), 0.0), doubleArrayOf(-sin(a), cos(a), 0.0), doubleArrayOf(0.0, 0.0, 1.0))

    /** Matrices are stored by columns: m[c] is column c. */
    private fun mul(m: Array<DoubleArray>, v: DoubleArray) = DoubleArray(3) { r -> (0..2).sumOf { c -> m[c][r] * v[c] } }
    private fun mulT(m: Array<DoubleArray>, v: DoubleArray) = DoubleArray(3) { c -> (0..2).sumOf { r -> m[c][r] * v[r] } }
}
