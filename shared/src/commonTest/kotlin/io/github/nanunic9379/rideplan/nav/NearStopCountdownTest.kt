package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The countdown by a stop that is not reached on its very point (#1001). */
class NearStopCountdownTest {
    private val vieste = LatLon(41.88, 16.17)
    private val s = 1000L

    @Test
    fun parkedInTheNextStreetItCountsDown() {
        val c = NearStopCountdown()
        assertNull(c.update(0, vieste, 180.0, 220.0, moving = true))
        assertNull(c.update(7 * s, vieste, 180.0, 220.0, moving = false))
        assertEquals(60, c.update(8 * s, vieste, 180.0, 220.0, moving = false))
        // The position of a parked phone wanders: no new start.
        assertEquals(42, c.update(26 * s, vieste, 140.0, null, moving = false))
        assertEquals(0, c.update(68 * s, vieste, 180.0, 220.0, moving = false))
    }

    @Test
    fun slowTrafficTowardsTheStopNeverCounts() {
        val c = NearStopCountdown()
        for (t in 0..100) assertNull(c.update(t * 3 * s, vieste, 500.0 - t * 4, null, moving = true), "at $t")
    }

    @Test
    fun aRoadThatFirstLeadsAwayIsStillOnItsWay() {
        val c = NearStopCountdown()
        for (t in 0..60) assertNull(c.update(t * 2 * s, vieste, 200.0 + t * 4, 900.0 - t * 12, moving = true), "at $t")
    }

    @Test
    fun ridingOnTowardsItStartsOver() {
        val c = NearStopCountdown()
        c.update(0, vieste, 300.0, null, moving = false)
        assertNotNull(c.update(40 * s, vieste, 300.0, null, moving = false))
        assertNull(c.update(41 * s, vieste, 270.0, null, moving = true))
        assertNull(c.update(45 * s, vieste, 270.0, null, moving = false))
    }

    @Test
    fun ridingAwayGoesOnCountingForAWhile() {
        val c = NearStopCountdown()
        c.update(0, vieste, 300.0, null, moving = false)
        assertEquals(28, c.update(40 * s, vieste, 300.0, null, moving = false))
        assertEquals(18, c.update(50 * s, vieste, 700.0, null, moving = true))
        // Beyond a kilometre it is dropped.
        assertNull(c.update(60 * s, vieste, 1_100.0, null, moving = true))
        // Passing by at 700 m never starts it.
        assertNull(NearStopCountdown().let { it.update(0, vieste, 700.0, null, true); it.update(60 * s, vieste, 700.0, null, false) })
    }

    @Test
    fun notYetKeepsQuietThenAsksAgain() {
        val c = NearStopCountdown()
        c.update(0, vieste, 100.0, null, moving = false)
        assertNotNull(c.update(20 * s, vieste, 100.0, null, moving = false))
        c.notYet(20 * s)
        assertNull(c.update(300 * s, vieste, 100.0, null, moving = false))
        assertNull(c.update(620 * s, vieste, 100.0, null, moving = false))
        assertEquals(60, c.update(628 * s, vieste, 100.0, null, moving = false))
        // Another stop starts from scratch.
        assertNull(c.update(640 * s, LatLon(41.9, 16.0), 100.0, null, moving = false))
    }
}
