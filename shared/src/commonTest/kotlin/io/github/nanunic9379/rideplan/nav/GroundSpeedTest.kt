package io.github.nanunic9379.rideplan.nav

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GroundSpeedTest {
    @Test
    fun theReceiverWinsWhenItSaysItIsMoving() {
        assertEquals(12.0, GroundSpeed.choose(12.0, movedM = 30.0, dtS = 1.0, accuracyM = 5.0))
        assertEquals(12.0, GroundSpeed.choose(12.0, movedM = null, dtS = null, accuracyM = 5.0))
        assertEquals(1.5, GroundSpeed.choose(1.5, movedM = 30.0, dtS = 1.0, accuracyM = 5.0))
    }

    @Test
    fun aReportedZeroLosesToClearMovement() {
        // 25 m in a second (90 km/h) with a 5 m error: riding, whatever the receiver says.
        assertEquals(25.0, GroundSpeed.choose(0.0, movedM = 25.0, dtS = 1.0, accuracyM = 5.0))
        assertEquals(15.0, GroundSpeed.choose(0.3, movedM = 30.0, dtS = 2.0, accuracyM = 8.0))
    }

    @Test
    fun jitterStandingStillKeepsTheZero() {
        // Moved less than the error of the fix: GPS noise, not riding.
        assertEquals(0.0, GroundSpeed.choose(0.0, movedM = 8.0, dtS = 1.0, accuracyM = 10.0))
        // Without an accuracy the error is taken as 10 m.
        assertEquals(0.0, GroundSpeed.choose(0.0, movedM = 9.0, dtS = 1.0, accuracyM = null))
        // A huge error does not raise the bar past 20 m.
        assertEquals(22.0, GroundSpeed.choose(0.0, movedM = 22.0, dtS = 1.0, accuracyM = 60.0))
        // Beyond the error but too slow to mean anything.
        assertEquals(0.0, GroundSpeed.choose(0.0, movedM = 12.0, dtS = 6.0, accuracyM = 5.0))
    }

    @Test
    fun missingOrImpossibleReportsFallBackToTheComputedSpeed() {
        assertEquals(20.0, GroundSpeed.choose(null, movedM = 100.0, dtS = 5.0, accuracyM = 5.0))
        assertEquals(20.0, GroundSpeed.choose(-1.0, movedM = 100.0, dtS = 5.0, accuracyM = 5.0))
        assertEquals(20.0, GroundSpeed.choose(Double.NaN, movedM = 100.0, dtS = 5.0, accuracyM = 5.0))
        assertEquals(20.0, GroundSpeed.choose(250.0, movedM = 100.0, dtS = 5.0, accuracyM = 5.0))
        // A tiny computed speed still replaces a missing report.
        assertEquals(0.5, GroundSpeed.choose(null, movedM = 0.5, dtS = 1.0, accuracyM = 5.0))
    }

    @Test
    fun ofComparesAFixWithThePreviousOne() {
        val a = io.github.nanunic9379.rideplan.ride.LatLon(45.0, 9.0)
        // 0.0002° of latitude is about 22 m.
        val b = io.github.nanunic9379.rideplan.ride.LatLon(45.0002, 9.0)
        assertNull(GroundSpeed.of(Fix(a, 0), null))
        assertEquals(0.0, GroundSpeed.of(Fix(a, 0, speedMps = 0.0), null))
        val moving = GroundSpeed.of(Fix(b, 1000, speedMps = 0.0, accuracyM = 5.0), Fix(a, 0, speedMps = 0.0))
        assertEquals(22.2, moving!!, 0.1)
    }

    @Test
    fun unusableGapsGiveNoComputedSpeed() {
        assertNull(GroundSpeed.choose(null, movedM = null, dtS = null, accuracyM = 5.0))
        assertNull(GroundSpeed.choose(null, movedM = 100.0, dtS = 0.0, accuracyM = 5.0))
        assertNull(GroundSpeed.choose(null, movedM = 100.0, dtS = 30.0, accuracyM = 5.0))
        // A GPS jump: 2 km in a second.
        assertNull(GroundSpeed.choose(null, movedM = 2000.0, dtS = 1.0, accuracyM = 5.0))
        // The reported zero stays when the computed speed is unusable.
        assertEquals(0.0, GroundSpeed.choose(0.0, movedM = 2000.0, dtS = 1.0, accuracyM = 5.0))
        assertEquals(0.0, GroundSpeed.choose(0.0, movedM = 50.0, dtS = 30.0, accuracyM = 5.0))
    }
}
