package io.github.nanunic9379.rideplan.live

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CruisingSpeedTest {
    private val min = 60_000L

    /** One position every [everyMs] from [fromMs], each with the speed bucket [kmh] gives. */
    private fun CruisingSpeed.ride(fromMs: Long, toMs: Long, everyMs: Long, stopped: Boolean = false, kmh: (Long) -> Int?) {
        var t = fromMs
        while (t < toMs) {
            add(kmh(t), stopped, t)
            t += everyMs
        }
    }

    @Test fun steadyRideIsTheMiddleOfItsBucket() {
        val c = CruisingSpeed()
        c.ride(0, 10 * min, 15_000) { 80 }
        assertEquals(85, c.kmh(10 * min))
    }

    @Test fun nothingUntilEnoughRiding() {
        val c = CruisingSpeed()
        assertNull(c.kmh(0))
        c.add(80, false, 0)
        c.add(80, false, 15_000)
        assertNull(c.kmh(30_000))
        c.ride(30_000, 3 * min, 15_000) { 80 }
        assertNotNull(c.kmh(3 * min))
    }

    @Test fun stopsAndCrawlingDoNotPullItDown() {
        val c = CruisingSpeed()
        c.ride(0, 5 * min, 15_000) { 70 }
        // A ten-minute coffee stop, then a red light crawl in the slowest bucket.
        c.ride(5 * min, 15 * min, 60_000, stopped = true) { 0 }
        c.ride(15 * min, 16 * min, 30_000) { 0 }
        c.ride(16 * min, 20 * min, 15_000) { 70 }
        assertEquals(75, c.kmh(20 * min))
    }

    @Test fun aGpsSpikeIsTrimmedAway() {
        val c = CruisingSpeed()
        // 60 km/h with one absurd reading of 250 km/h.
        c.ride(0, 10 * min, 15_000) { t -> if (t == 5 * min) 250 else 60 }
        assertEquals(65, c.kmh(10 * min))
    }

    @Test fun timeWeightedNotSampleWeighted() {
        val c = CruisingSpeed(trim = 0.0)
        // Fast road: positions every 15 s; slow road: every 60 s; five minutes each.
        c.ride(0, 5 * min, 15_000) { 100 }
        c.ride(5 * min, 10 * min, 60_000) { 40 }
        // Both roads took the same time: halfway between 105 and 45.
        assertEquals(75, c.kmh(10 * min))
    }

    @Test fun aLongSilenceCountsOnlyUpToTheCap() {
        val c = CruisingSpeed(trim = 0.0)
        c.ride(0, 5 * min, 15_000) { 50 }
        // One fast position, then nothing for ten minutes (lost signal), then 50 again.
        c.add(120, false, 5 * min)
        c.ride(15 * min, 20 * min, 15_000) { 50 }
        val kmh = c.kmh(20 * min)!!
        // 90 s of 125 against ~10 min of 55: well under the middle.
        assertTrue(kmh in 60..70, "was $kmh")
    }

    @Test fun followsTheRoadOfTheLastMinutes() {
        val c = CruisingSpeed()
        c.ride(0, 30 * min, 15_000) { 110 }
        c.ride(30 * min, 60 * min, 15_000) { 50 }
        assertEquals(55, c.kmh(60 * min))
    }

    @Test fun olderOrRepeatedPositionsAreIgnored() {
        val c = CruisingSpeed(trim = 0.0)
        c.ride(0, 5 * min, 15_000) { 60 }
        c.add(200, false, 60_000)
        c.add(200, false, 5 * min - 15_000)
        assertEquals(65, c.kmh(5 * min))
    }

    @Test fun unknownSpeedDoesNotCount() {
        val c = CruisingSpeed()
        c.ride(0, 10 * min, 15_000) { null }
        assertNull(c.kmh(10 * min))
    }

    @Test fun friendsStateCarriesTheCruisingAndNowSpeed() {
        val s = FriendsState()
        var t = 0L
        while (t <= 5 * min) {
            s.receive(listOf(FriendPosition("anna", "Anna", 0.0, 0.0, 70, false, t)))
            t += 15_000
        }
        val f = s.update(null, null, null, 5 * min + 1_000).friends.single()
        assertEquals(75, f.cruiseKmh)
        assertEquals(75.0, f.nowKmh)
        s.receive(listOf(FriendPosition("anna", "Anna", 0.0, 0.0, 0, true, 6 * min)))
        val stopped = s.update(null, null, null, 6 * min + 1_000).friends.single()
        assertNull(stopped.nowKmh)
        assertEquals(75, stopped.cruiseKmh)
    }
}
