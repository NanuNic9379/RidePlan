package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.profile.emergencyPlace
import io.github.nanunic9379.rideplan.profile.normalizePhone
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Crash detection (#229): crashes are found, normal riding, potholes and stops are not. */
class CrashDetectorTest {
    private val g = 9.81
    // The phone on its mount, leaning back: "up" is mostly along its screen.
    private val mounted = unit(0.0, 0.55, 0.83)

    private fun unit(x: Double, y: Double, z: Double): DoubleArray {
        val n = sqrt(x * x + y * y + z * z)
        return doubleArrayOf(x / n, y / n, z / n)
    }

    /** [reportsZero]: a receiver that always reports a speed of 0, even while riding. */
    private class Ride(seed: Int, val reportsZero: Boolean = false, val fixEveryMs: Long = 1000) {
        val d = CrashDetector()
        val rnd = Random(seed)
        var t = 0L
        var lat = 45.0
        var detectedAt: Long? = null

        /** [seconds] of samples at 20 Hz with gravity along [upDir]; a fix every [fixEveryMs] at [speed]. */
        fun run(seconds: Double, upDir: DoubleArray, speed: Double, noise: Double, spin: Double = 0.0, force: Double = 9.81) {
            val n = (seconds * 20).toInt()
            repeat(n) {
                t += 50
                if (t % fixEveryMs == 0L) {
                    lat += speed / 111_000.0 * fixEveryMs / 1000
                    d.onFix(Fix(LatLon(lat, 9.0), t, speedMps = if (reportsZero) 0.0 else speed, accuracyM = 5.0))
                }
                fun nz() = (rnd.nextDouble() * 2 - 1) * noise
                val hit = d.onSample(
                    t,
                    (spin + nz() * 0.2).toFloat(), (nz() * 0.2).toFloat(), (nz() * 0.2).toFloat(),
                    (upDir[0] * force + nz()).toFloat(), (upDir[1] * force + nz()).toFloat(), (upDir[2] * force + nz()).toFloat(),
                )
                if (hit && detectedAt == null) detectedAt = t
            }
        }
    }

    @Test
    fun aCrashIsFound() {
        for (seed in 1..3) {
            val r = Ride(seed)
            r.run(60.0, mounted, 20.0, noise = 1.5)
            // The hit and the tumble.
            r.run(0.3, unit(1.0, 0.2, 0.1), 15.0, noise = 3.0, spin = 6.0, force = 40.0)
            r.run(1.0, unit(0.5, 0.5, 0.2), 5.0, noise = 3.0, spin = 3.0)
            // The bike on its side, the phone still on the mount.
            r.run(30.0, unit(0.95, 0.25, 0.1), 0.0, noise = 0.1)
            val at = assertNotNull(r.detectedAt, "seed $seed")
            assertTrue(at in 70_000L..75_000L, "seed $seed: $at")
        }
    }

    /** Outside navigation a position comes every 5 seconds: a crash is found at any moment between two of them. */
    @Test
    fun aCrashIsFoundWithAFixEveryFiveSeconds() {
        for (tenths in 0 until 50 step 5) {
            val r = Ride(11 + tenths, fixEveryMs = 5000)
            r.run(35.0 + tenths / 10.0, mounted, 20.0, noise = 1.5)
            r.run(0.3, unit(1.0, 0.2, 0.1), 0.0, noise = 3.0, spin = 6.0, force = 40.0)
            r.run(1.0, unit(0.5, 0.5, 0.2), 0.0, noise = 3.0, spin = 3.0)
            r.run(30.0, unit(0.95, 0.25, 0.1), 0.0, noise = 0.1)
            assertNotNull(r.detectedAt, "$tenths tenths after a fix")
        }
    }

    @Test
    fun aPotholeAndANormalStopAreNotACrashWithAFixEveryFiveSeconds() {
        val r = Ride(12, fixEveryMs = 5000)
        r.run(60.0, mounted, 20.0, noise = 1.5)
        r.run(0.1, mounted, 20.0, noise = 1.5, force = 35.0)
        r.run(8.0, mounted, 10.0, noise = 1.5)
        r.run(120.0, unit(0.05, 0.6, 0.8), 0.0, noise = 0.1)
        assertNull(r.detectedAt)
        // Parked for a while, then the phone falls.
        r.run(0.3, unit(1.0, 0.0, 0.0), 0.0, noise = 3.0, spin = 6.0, force = 40.0)
        r.run(60.0, unit(0.0, 0.0, 1.0), 0.0, noise = 0.1)
        assertNull(r.detectedAt)
    }

    @Test
    fun thePhoneTakenOffTheMountAtAStopIsNotACrash() {
        for (after in listOf(1.0, 1.5, 3.0)) {
            val r = Ride(13, fixEveryMs = 5000)
            r.run(60.0, mounted, 20.0, noise = 1.5)
            r.run(4.9, mounted, 8.0, noise = 1.0)
            // The next position says that the bike stands still; then the phone is pulled off and laid flat.
            r.run(after, mounted, 0.0, noise = 0.3)
            r.run(0.4, unit(1.0, 0.2, 0.1), 0.0, noise = 1.0, spin = 5.0)
            r.run(40.0, unit(1.0, 0.0, -0.2), 0.0, noise = 0.05)
            assertNull(r.detectedAt, "$after s after the stop")
        }
    }

    @Test
    fun aCrashIsFoundWhenTheGpsReportsZeroWhileRiding() {
        val r = Ride(7, reportsZero = true)
        r.run(60.0, mounted, 20.0, noise = 1.5)
        r.run(0.3, unit(1.0, 0.2, 0.1), 15.0, noise = 3.0, spin = 6.0, force = 40.0)
        r.run(1.0, unit(0.5, 0.5, 0.2), 5.0, noise = 3.0, spin = 3.0)
        r.run(30.0, unit(0.95, 0.25, 0.1), 0.0, noise = 0.1)
        assertNotNull(r.detectedAt)
    }

    @Test
    fun droppingThePhoneWhileParkedIsNotACrashWithAZeroReportingGps() {
        val r = Ride(8, reportsZero = true)
        r.run(60.0, mounted, 0.0, noise = 0.5)
        r.run(0.3, unit(1.0, 0.0, 0.0), 0.0, noise = 3.0, spin = 6.0, force = 40.0)
        r.run(60.0, unit(0.0, 0.0, 1.0), 0.0, noise = 0.1)
        assertNull(r.detectedAt)
    }

    @Test
    fun aPotholeAndANormalStopAreNotACrash() {
        val r = Ride(4)
        r.run(60.0, mounted, 20.0, noise = 1.5)
        r.run(0.1, mounted, 20.0, noise = 1.5, force = 35.0)
        r.run(8.0, mounted, 10.0, noise = 1.5)
        // Stopped at the lights, phone upright on the mount.
        r.run(120.0, unit(0.05, 0.6, 0.8), 0.0, noise = 0.1)
        assertNull(r.detectedAt)
    }

    @Test
    fun ridingOnAfterAHardHitIsNotACrash() {
        val r = Ride(5)
        r.run(60.0, mounted, 20.0, noise = 1.5)
        r.run(0.3, unit(1.0, 0.0, 0.0), 20.0, noise = 3.0, spin = 6.0, force = 40.0)
        r.run(120.0, mounted, 20.0, noise = 1.5)
        assertNull(r.detectedAt)
    }

    @Test
    fun droppingThePhoneWhileParkedIsNotACrash() {
        val r = Ride(6)
        r.run(60.0, mounted, 0.0, noise = 0.5)
        r.run(0.3, unit(1.0, 0.0, 0.0), 0.0, noise = 3.0, spin = 6.0, force = 40.0)
        r.run(60.0, unit(0.0, 0.0, 1.0), 0.0, noise = 0.1)
        assertNull(r.detectedAt)
    }

    @Test
    fun aGpsGlitchInAShopIsNotARideSoABumpIsNotACrash() {
        val d = CrashDetector()
        var t = 0L
        var hit = false
        var lat = 45.0
        // Walking: a few seconds of samples, with two jumpy fixes that look like 20 m/s.
        fun samples(sec: Double, up: DoubleArray, force: Double = 9.81, spin: Float = 0f) = repeat((sec * 20).toInt()) {
            t += 50
            hit = d.onSample(t, spin, 0f, 0f, (up[0] * force).toFloat(), (up[1] * force).toFloat(), (up[2] * force).toFloat()) || hit
        }
        for (i in 1..3) {
            samples(1.0, mounted)
            lat += 20.0 / 111_000.0
            d.onFix(Fix(LatLon(lat, 9.0), t, speedMps = 20.0, accuracyM = 5.0))
        }
        samples(20.0, mounted)
        samples(0.3, unit(1.0, 0.0, 0.0), force = 40.0, spin = 6f)
        samples(30.0, unit(0.0, 0.0, -1.0), force = 9.81)
        assertTrue(!hit)
    }

    @Test
    fun inaccurateFixesNeverCountAsRiding() {
        val d = CrashDetector()
        var t = 0L
        var hit = false
        var lat = 45.0
        repeat(30) {
            repeat(20) {
                t += 50
                hit = d.onSample(t, 0f, 0f, 0f, 0f, 5f, 8f) || hit
            }
            lat += 20.0 / 111_000.0
            d.onFix(Fix(LatLon(lat, 9.0), t, speedMps = 20.0, accuracyM = 120.0))
        }
        repeat(6) { t += 50; d.onSample(t, 6f, 0f, 0f, 40f, 0f, 0f) }
        repeat(600) { t += 50; hit = d.onSample(t, 0f, 0f, 0f, 0f, 0f, -9.81f) || hit }
        assertTrue(!hit)
    }

    @Test
    fun phoneNumbersAndPlace() {
        assertEquals("+393331234567", normalizePhone("+39 333 123 4567"))
        assertEquals("+393331234567", normalizePhone("0039 333-123.4567"))
        assertEquals("3331234567", normalizePhone("(333) 123 4567"))
        assertNull(normalizePhone("12"))
        assertNull(normalizePhone("call me"))
        assertEquals(
            "https://maps.google.com/?q=45.12346,-9.00001 (45.12346, -9.00001)",
            emergencyPlace(45.123456, -9.000012),
        )
    }
}
