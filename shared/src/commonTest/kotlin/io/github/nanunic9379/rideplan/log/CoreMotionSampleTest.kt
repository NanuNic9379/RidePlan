package io.github.nanunic9379.rideplan.log

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CoreMotionSampleTest {
    private class Last : MotionSink {
        var count = 0
        var t = 0L
        val v = FloatArray(6)
        override fun add(timeMs: Long, gx: Float, gy: Float, gz: Float, ax: Float, ay: Float, az: Float) {
            count++; t = timeMs
            v[0] = gx; v[1] = gy; v[2] = gz; v[3] = ax; v[4] = ay; v[5] = az
        }
    }

    private fun near(expected: Double, actual: Float, tol: Double = 1e-4) =
        assertTrue(abs(expected - actual) < tol, "expected $expected, got $actual")

    @Test
    fun faceUpAtRestReadsLikeAndroid() {
        // CoreMotion: gravity (0, 0, -1) g face up; Android: +9.81 m/s² on z.
        val s = Last()
        CoreMotionSample.push(s, 12.5, 0.0, 0.0, 0.0, 0.0, 0.0, -1.0, 0.0, 0.0, 0.0)
        near(0.0, s.v[3]); near(0.0, s.v[4]); near(9.80665, s.v[5])
    }

    @Test
    fun uprightPortraitPointsUpAlongY() {
        // Held upright: gravity (0, -1, 0) g, so the specific force is +g on y as on Android.
        val s = Last()
        CoreMotionSample.push(s, 1.0, 0.0, 0.0, 0.0, 0.0, -1.0, 0.0, 0.0, 0.0, 0.0)
        near(9.80665, s.v[4]); near(0.0, s.v[5])
    }

    @Test
    fun userAccelerationAddsToGravity() {
        // Braking pushes the phone forward: user acceleration and gravity sum, then flip sign.
        assertEquals((-(-1.0 + 0.3) * 9.80665).toFloat(), CoreMotionSample.specificForce(-1.0, 0.3))
        near(-0.5 * 9.80665, CoreMotionSample.specificForce(0.0, 0.5))
    }

    @Test
    fun rotationPassesThroughUnchanged() {
        val s = Last()
        CoreMotionSample.push(s, 2.0, 0.25, -1.5, 3.0, 0.0, 0.0, -1.0, 0.0, 0.0, 0.0)
        near(0.25, s.v[0]); near(-1.5, s.v[1]); near(3.0, s.v[2])
    }

    @Test
    fun timestampIsUptimeInMilliseconds() {
        val s = Last()
        CoreMotionSample.push(s, 86_400.0494, 0.0, 0.0, 0.0, 0.0, 0.0, -1.0, 0.0, 0.0, 0.0)
        assertEquals(86_400_049L, s.t)
        assertEquals(50L, CoreMotionSample.timeMs(0.05 + 1e-9))
    }

    @Test
    fun nonFiniteTimestampIsDropped() {
        val s = Last()
        CoreMotionSample.push(s, Double.NaN, 0.0, 0.0, 0.0, 0.0, 0.0, -1.0, 0.0, 0.0, 0.0)
        assertEquals(0, s.count)
    }

    @Test
    fun samplesFeedMotionSamplesInOrder() {
        val m = MotionSamples()
        for (i in 0 until 40) CoreMotionSample.push(m, 100.0 + i / 20.0, 0.1, 0.0, 0.0, 0.0, 0.0, -1.0, 0.0, 0.0, 0.0)
        assertEquals(40, m.size)
        assertEquals(100_000L, m.timeMs(0))
        assertEquals(101_950L, m.timeMs(39))
        near(9.80665, m.accel(0, 2).toFloat())
    }
}
