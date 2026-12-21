package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.log.TrackRecorder
import io.github.nanunic9379.rideplan.nav.Fix
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FixPreRollTest {
    private fun fix(t: Long, lon: Double, speed: Double? = null) = Fix(LatLon(45.0, lon), t, speed, null, 5.0, null)

    @Test fun keepsOnlyTheLastSeconds() {
        val roll = FixPreRoll(keepMs = 60_000)
        roll.add(fix(0, 9.0)); roll.add(fix(30_000, 9.0)); roll.add(fix(90_000, 9.0))
        val now = fix(95_000, 9.001)
        assertEquals(listOf(90_000L), roll.before(now).map { it.timeMs })
    }

    @Test fun neverReturnsTheFixItself() {
        val roll = FixPreRoll()
        val f = fix(10_000, 9.0)
        roll.add(f)
        assertTrue(roll.before(f).isEmpty())
    }

    @Test fun clearForgetsEverything() {
        val roll = FixPreRoll()
        roll.add(fix(1_000, 9.0))
        roll.clear()
        assertTrue(roll.before(fix(2_000, 9.0)).isEmpty())
    }

    @Test fun leadInAddsTheRoadBeforeTheFirstFastFix() {
        // 0.01 deg of longitude at 45N is about 786 m: leaving, then the first fast fix 55 s later.
        val leave = fix(0, 9.000, speed = 0.0)
        val first = fix(55_000, 9.010, speed = 14.0)
        val last = fix(95_000, 9.020, speed = 14.0)
        val without = TrackRecorder().apply { add(first); add(last) }.build("", 1L, 1L)!!
        val roll = FixPreRoll().apply { add(leave) }
        val with = TrackRecorder().apply { roll.before(first).forEach { add(it) }; add(first); add(last) }.build("", 1L, 1L)!!
        assertTrue(with.summary.km > without.summary.km + 0.5, "${with.summary.km} vs ${without.summary.km}")
    }
}
