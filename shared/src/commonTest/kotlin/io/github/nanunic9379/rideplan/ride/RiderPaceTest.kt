package io.github.nanunic9379.rideplan.ride

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class RiderPaceTest {
    private fun s(km: Double, ratio: Double) = RiderPace.Sample(km, 3600 * ratio, 3600.0)

    @Test fun tooLittleData() {
        assertNull(RiderPace.of(emptyList()))
        assertNull(RiderPace.of(listOf(s(100.0, 1.1), s(100.0, 1.1))))
        assertNull(RiderPace.of(listOf(s(20.0, 1.1), s(20.0, 1.1), s(20.0, 1.1))))
    }

    @Test fun slowerRider() {
        val r = assertNotNull(RiderPace.of(listOf(s(80.0, 1.06), s(90.0, 1.06), s(70.0, 1.06))))
        assertEquals(1.06, r.factor, 1e-9)
        assertEquals(6, r.percent)
        assertEquals(3, r.outings)
    }

    @Test fun fasterRider() {
        val r = assertNotNull(RiderPace.of(listOf(s(80.0, 0.92), s(90.0, 0.92), s(70.0, 0.92))))
        assertEquals(-8, r.percent)
    }

    @Test fun outlierBarelyMoves() {
        val r = assertNotNull(RiderPace.of(listOf(s(80.0, 1.05), s(90.0, 1.05), s(70.0, 1.05), s(60.0, 1.9))))
        assertEquals(1.05, r.factor, 1e-9)
    }

    @Test fun faultyRatiosAreDropped() {
        assertNull(RiderPace.of(listOf(s(100.0, 3.0), s(100.0, 0.2), s(100.0, 1.0))))
    }

    @Test fun factorIsClamped() {
        val r = assertNotNull(RiderPace.of(listOf(s(80.0, 1.9), s(90.0, 1.9), s(70.0, 1.9))))
        assertEquals(RiderPace.MAX_FACTOR, r.factor, 1e-9)
    }

    @Test fun switchedOffIsOne() {
        assertEquals(1.0, RiderPace.factor(false, emptyList()), 0.0)
        assertEquals(1.0, RiderPace.factor(true, emptyList()), 0.0)
    }
}
