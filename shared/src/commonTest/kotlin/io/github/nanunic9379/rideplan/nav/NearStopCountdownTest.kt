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

    /** A countdown for a stop the rider is riding towards. */
    private fun onTheWay() = NearStopCountdown().also { it.update(-20 * s, vieste, 2_000.0, null, moving = true); it.update(-10 * s, vieste, 1_500.0, null, moving = true) }

    @Test
    fun parkedInTheNextStreetItCountsDown() {
        val c = onTheWay()
        assertNull(c.update(0, vieste, 180.0, 220.0, moving = true))
        assertNull(c.update(7 * s, vieste, 180.0, 220.0, moving = false))
        assertEquals(60, c.update(8 * s, vieste, 180.0, 220.0, moving = false))
        // The position of a parked phone wanders: no new start.
        assertEquals(42, c.update(26 * s, vieste, 140.0, null, moving = false))
        assertEquals(0, c.update(68 * s, vieste, 180.0, 220.0, moving = false))
    }

    @Test
    fun slowTrafficTowardsTheStopNeverCounts() {
        val c = onTheWay()
        for (t in 0..100) assertNull(c.update(t * 3 * s, vieste, 500.0 - t * 4, null, moving = true), "at $t")
    }

    @Test
    fun aRoadThatFirstLeadsAwayIsStillOnItsWay() {
        val c = onTheWay()
        for (t in 0..60) assertNull(c.update(t * 2 * s, vieste, 200.0 + t * 4, 900.0 - t * 12, moving = true), "at $t")
    }

    @Test
    fun ridingOnTowardsItStartsOver() {
        val c = onTheWay()
        c.update(0, vieste, 300.0, null, moving = false)
        assertNotNull(c.update(40 * s, vieste, 300.0, null, moving = false))
        assertNull(c.update(41 * s, vieste, 270.0, null, moving = true))
        assertNull(c.update(45 * s, vieste, 270.0, null, moving = false))
    }

    @Test
    fun ridingAwayGoesOnCountingForAWhile() {
        val c = onTheWay()
        c.update(0, vieste, 300.0, null, moving = false)
        assertEquals(60, c.update(8 * s, vieste, 300.0, null, moving = false))
        assertEquals(28, c.update(40 * s, vieste, 300.0, null, moving = false))
        assertEquals(18, c.update(50 * s, vieste, 700.0, null, moving = true))
        // Beyond a kilometre it is dropped.
        assertNull(c.update(60 * s, vieste, 1_100.0, null, moving = true))
        // Passing by at 700 m never starts it.
        assertNull(onTheWay().let { it.update(0, vieste, 700.0, null, true); it.update(60 * s, vieste, 700.0, null, false) })
    }

    @Test
    fun notYetKeepsQuietThenAsksAgain() {
        val c = onTheWay()
        c.update(0, vieste, 100.0, null, moving = false)
        assertNotNull(c.update(20 * s, vieste, 100.0, null, moving = false))
        c.notYet(20 * s)
        assertNull(c.update(300 * s, vieste, 100.0, null, moving = false))
        assertNull(c.update(620 * s, vieste, 100.0, null, moving = false))
        assertEquals(60, c.update(628 * s, vieste, 100.0, null, moving = false))
        // Another stop starts from scratch.
        assertNull(c.update(640 * s, LatLon(41.9, 16.0), 100.0, null, moving = false))
    }

    @Test
    fun parkedAtOneStopTheNextOneNearbyIsNotSkipped() {
        val c = onTheWay()
        val restaurant = LatLon(41.883, 16.172)
        // The first stop is reached and the bike parked: the restaurant, 300 m away, is the next one.
        for (t in 0..300) assertNull(c.update(t * s, restaurant, 300.0, 400.0, moving = false), "at $t")
        // Riding there and parking short of it counts.
        assertNull(c.update(301 * s, restaurant, 240.0, 330.0, moving = true))
        assertNotNull(c.update(315 * s, restaurant, 200.0, 300.0, moving = false))
    }

    @Test
    fun afterASleepTheCountdownIsStillShownInFull() {
        val c = onTheWay()
        assertNull(c.update(0, vieste, 180.0, null, moving = false))
        // The phone slept for ten minutes before anything was shown: the rider can still say "Not yet".
        assertEquals(60, c.update(600 * s, vieste, 180.0, null, moving = false))
        assertEquals(20, c.update(640 * s, vieste, 180.0, null, moving = false))
        assertEquals(0, c.update(660 * s, vieste, 180.0, null, moving = false))
    }
}
