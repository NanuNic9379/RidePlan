package io.github.nanunic9379.rideplan.log

import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random

/**
 * A simulated ride (#296): a bike leaning as physics asks in each curve, with a phone mounted at
 * an odd angle, noisy sensors, a gyroscope bias and a 1 Hz GPS. Used by [LeanAnalysisTest] and to
 * build the synthetic fixture of the validation bench ([LeanFixtureBenchTest]).
 *
 * Three curves: left 30°, right 40°, left 20° ([CURVES]).
 */
internal object RideSimulation {
    /** The lean of each curve, degrees, positive to the right, in the order they are ridden. */
    val CURVES = listOf(-30, 40, -20)

    /** Time of the first sample and fix, ms. */
    const val T0_MS = 1_000_000L

    /** The true lean at [t] seconds from the start, degrees, positive to the right. */
    fun trueLeanDeg(t: Double): Double = state(t).third / deg

    val g = 9.81
    val deg = PI / 180

    /** One piece of the ride: speed from [v0] to [v1] linearly; lean ramps in and out over 1.5 s. */
    class Piece(val s: Double, val v0: Double, val v1: Double, val leanDeg: Double = 0.0)

    /** A ride as [Piece]s ridden one after the other. */
    class Course(private val pieces: List<Piece>) {
        val total = pieces.sumOf { it.s }

        /** Speed (m/s), its change (m/s²) and lean (rad, positive to the right) at [t] seconds. */
        fun state(t: Double): Triple<Double, Double, Double> {
            var start = 0.0
            for (p in pieces) {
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
    }

    /** The lean of each curve of [twisty], degrees, positive to the right. */
    val TWISTY_CURVES = listOf(-30, 25, -35, 30, -25, 35, -30, 20, -35, 30)

    /**
     * A long twisty stretch (#455): a standstill, a straight to find the mount, then [TWISTY_CURVES]
     * one into the next at 15 m/s (S-bends with one second upright between them: 95 s without a
     * straight), a straight and a stop. With [gentleStart] the bike speeds up and slows down too
     * gently for the forward axis to be found.
     */
    fun twisty(gentleStart: Boolean = false) = Course(buildList {
        add(Piece(10.0, 0.0, 0.0))
        add(Piece(if (gentleStart) 40.0 else 10.0, 0.0, 15.0))
        add(Piece(25.0, 15.0, 15.0))
        for (lean in TWISTY_CURVES) {
            add(Piece(8.5, 15.0, 15.0, lean.toDouble()))
            add(Piece(1.0, 15.0, 15.0))
        }
        add(Piece(20.0, 15.0, 15.0))
        add(Piece(if (gentleStart) 40.0 else 10.0, 15.0, 0.0))
        add(Piece(10.0, 0.0, 0.0))
    })

    private val ride = Course(listOf(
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
    ))

    private fun state(t: Double) = ride.state(t)

    private fun smooth(x: Double) = x * x * (3 - 2 * x)

    val total = ride.total

    /** Columns: the phone's axes in the bike's frame (x forward, y left, z up). */
    private fun mount(extraTiltDeg: Double = 0.0): Array<DoubleArray> {
        // Portrait, screen towards the rider: phone x = bike right, y = up, z = backwards.
        val m0 = arrayOf(doubleArrayOf(0.0, -1.0, 0.0), doubleArrayOf(0.0, 0.0, 1.0), doubleArrayOf(-1.0, 0.0, 0.0))
        // Tilted back 23° + extra, turned 7° on the bars.
        val tilt = rotY(-(23.0 + extraTiltDeg) * deg)
        val turn = rotZ(7 * deg)
        return Array(3) { c -> mul(turn, mul(tilt, m0[c])) }
    }

    class Sim(val samples: MotionSamples, val fixes: List<Fix>)

    /**
     * [keepSample] decides, by sample number, which of the 20 Hz sensor samples reach the recording: a
     * phone that delivers fewer or irregular samples (#399) is simulated by dropping some. [vibration]
     * scales the engine and road vibration on the accelerometer. The mount drifts by [mountDrift] degrees from the fraction [driftFrom] of the ride to its end.
     *
     * [ridingRollBias] (rad/s) is a gyroscope error around the bike's roll axis that is there only
     * while the bike moves (#455): engine vibration that the phone's gyroscope turns into a steady
     * reading (aliasing, rectification), which a standstill does not show, so it cannot be learned
     * there. A transverse V-twin rocks the bike around exactly that axis.
     */
    fun simulate(
        seed: Int, mountDrift: Double = 0.0, sensorStart: Double = 0.0, keepSample: (Int) -> Boolean = { true },
        vibration: Double = 1.0, driftFrom: Double = 0.0, course: Course = ride, ridingRollBias: Double = 0.0,
    ): Sim {
        val total = course.total
        fun state(t: Double) = course.state(t)
        val rnd = Random(seed)
        fun noise(sd: Double) = (rnd.nextDouble() + rnd.nextDouble() + rnd.nextDouble() - 1.5) * 2 * sd
        val samples = MotionSamples()
        val fixes = ArrayList<Fix>()
        val bias = doubleArrayOf(0.012, -0.006, 0.009)
        var x = 0.0
        var y = 0.0
        var psi = 0.3
        val dt = 0.05
        val t0 = T0_MS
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
            if (t >= sensorStart && keepSample(step)) {
                val tangent = doubleArrayOf(cos(psi), sin(psi), 0.0)
                val normal = doubleArrayOf(-sin(psi), cos(psi), 0.0)
                val fWorld = DoubleArray(3) { dv * tangent[it] + v * yawRate * normal[it] } .also { it[2] += g }
                val wWorld = DoubleArray(3) { phiRate * tangent[it] }.also { it[2] += yawRate }
                // World to bike: undo the heading, then the lean.
                val toBike = { w: DoubleArray -> mulT(rotX(phi), mulT(rotZ(psi), w)) }
                val m = mount(mountDrift * ((t / total - driftFrom) / (1 - driftFrom)).coerceAtLeast(0.0))
                val f = mulT(m, toBike(fWorld))
                val w = mulT(m, toBike(wWorld))
                // Engine vibration on the accelerometer while moving.
                val vib = if (v > 0.5) 0.6 * vibration else 0.05
                val riding = if (v > 0.5) mulT(m, doubleArrayOf(ridingRollBias, 0.0, 0.0)) else DoubleArray(3)
                val b = DoubleArray(3) { bias[it] + riding[it] }
                samples.add(
                    t0 + step * 50L,
                    (w[0] + b[0] + noise(0.01)).toFloat(), (w[1] + b[1] + noise(0.01)).toFloat(), (w[2] + b[2] + noise(0.01)).toFloat(),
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

    private fun rotX(a: Double) = arrayOf(doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, cos(a), sin(a)), doubleArrayOf(0.0, -sin(a), cos(a)))
    private fun rotY(a: Double) = arrayOf(doubleArrayOf(cos(a), 0.0, -sin(a)), doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(sin(a), 0.0, cos(a)))
    private fun rotZ(a: Double) = arrayOf(doubleArrayOf(cos(a), sin(a), 0.0), doubleArrayOf(-sin(a), cos(a), 0.0), doubleArrayOf(0.0, 0.0, 1.0))

    /** Matrices are stored by columns: m[c] is column c. */
    private fun mul(m: Array<DoubleArray>, v: DoubleArray) = DoubleArray(3) { r -> (0..2).sumOf { c -> m[c][r] * v[c] } }
    private fun mulT(m: Array<DoubleArray>, v: DoubleArray) = DoubleArray(3) { c -> (0..2).sumOf { r -> m[c][r] * v[r] } }
}
