package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.math.cos
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Road data and map fetched along the road while navigating (#521): what comes next, what goes. */
class BackgroundDataTest {
    /** About [km] of road east from Turin, a point every 100 m (like a calculated route). */
    private fun east(km: Int, lat: Double = 45.07, lon: Double = 7.68): List<LatLon> =
        (0..km * 10).map { LatLon(lat, lon + it * 0.1 / (111.32 * cos(lat * PI / 180))) }

    private fun at(road: List<LatLon>, km: Int) = road[km * 10]

    // --- The road in stretches ---

    @Test
    fun noRoadNoStretches() {
        assertTrue(BackgroundData.stretches(emptyList()).isEmpty())
        assertTrue(BackgroundData.stretches(listOf(LatLon(45.0, 7.0))).isEmpty())
    }

    @Test
    fun aShortRideIsOneStretch() {
        val s = BackgroundData.stretches(east(25))
        assertEquals(1, s.size)
        assertEquals(0.0, s[0].fromKm, 0.001)
        assertEquals(25.0, s[0].toKm, 0.2)
    }

    @Test
    fun stretchesFollowEachOtherWithoutGaps() {
        val road = east(130)
        val s = BackgroundData.stretches(road)
        assertEquals(3, s.size)
        assertEquals(listOf(0, 1, 2), s.map { it.index })
        // Each one starts where the one before ends, and together they are the whole road.
        for (i in 1 until s.size) assertEquals(s[i - 1].points.last(), s[i].points.first())
        assertEquals(road.first(), s.first().points.first())
        assertEquals(road.last(), s.last().points.last())
        assertEquals(road.size, s.sumOf { it.points.size } - (s.size - 1))
        // About 40 km each: the last one takes what is left.
        assertEquals(40.0, s[0].toKm - s[0].fromKm, 0.2)
        assertEquals(130.0, s.last().toKm, 0.5)
    }

    @Test
    fun aShortRestJoinsTheLastStretch() {
        // 45 km: a cut at 40 km would leave a stretch of 5 km, so the road stays in one.
        assertEquals(1, BackgroundData.stretches(east(45)).size)
        assertEquals(2, BackgroundData.stretches(east(55)).size)
    }

    // --- Where the rider is ---

    @Test
    fun progressIsTheNearestPointOfTheRoad() {
        val road = east(130)
        val s = BackgroundData.stretches(road)
        assertEquals(0.0, BackgroundData.progressKm(s, at(road, 0)), 0.2)
        assertEquals(30.0, BackgroundData.progressKm(s, at(road, 30), from = 20.0), 0.2)
        // No fix yet: where it was.
        assertEquals(12.0, BackgroundData.progressKm(s, null, from = 12.0), 0.001)
    }

    @Test
    fun progressNeverGoesBack() {
        val road = east(130)
        val s = BackgroundData.stretches(road)
        assertEquals(60.0, BackgroundData.progressKm(s, at(road, 55), from = 60.0), 0.001)
    }

    @Test
    fun aLoopBackAtItsStartIsNotTakenForFinished() {
        // Out 60 km east and back to the same start: at the start, the rider is at 0, not at 120.
        val out = east(60)
        val loop = out + out.reversed().drop(1)
        val s = BackgroundData.stretches(loop)
        assertEquals(0.0, BackgroundData.progressKm(s, out.first(), from = 0.0), 0.3)
        // Well into the way back, the rider is near the end.
        val back = BackgroundData.progressKm(s, at(out, 5), from = 112.0)
        assertTrue(back in 112.0..116.0)
    }

    // --- What to fetch next ---

    @Test
    fun theStretchOfTheRiderComesFirstThenTheOthersInOrder() {
        val s = BackgroundData.stretches(east(130))
        assertEquals(0, BackgroundData.next(s, emptySet(), 5.0, metered = false, onMobile = true)?.index)
        assertEquals(1, BackgroundData.next(s, setOf(0), 5.0, metered = false, onMobile = true)?.index)
        assertEquals(2, BackgroundData.next(s, setOf(0, 1), 5.0, metered = false, onMobile = true)?.index)
        assertNull(BackgroundData.next(s, setOf(0, 1, 2), 5.0, metered = false, onMobile = true))
    }

    @Test
    fun stretchesAlreadyRiddenAreNotFetched() {
        val s = BackgroundData.stretches(east(130))
        // The rider is at 70 km: stretch 0 (0-40) is behind.
        assertEquals(1, BackgroundData.next(s, emptySet(), 70.0, metered = false, onMobile = true)?.index)
        assertNull(BackgroundData.next(s, setOf(1, 2), 70.0, metered = false, onMobile = true))
        assertTrue(BackgroundData.finished(s, setOf(1, 2), 70.0))
        assertFalse(BackgroundData.finished(s, setOf(1), 70.0))
    }

    @Test
    fun mobileDataHonoursTheSwitch() {
        val s = BackgroundData.stretches(east(130))
        assertNull(BackgroundData.next(s, emptySet(), 0.0, metered = true, onMobile = false))
        assertEquals(0, BackgroundData.next(s, emptySet(), 0.0, metered = true, onMobile = true)?.index)
        // The switch is about mobile data only.
        assertEquals(0, BackgroundData.next(s, emptySet(), 0.0, metered = false, onMobile = false)?.index)
    }

    @Test
    fun mobileDataOnlyFetchesAFewStretchesAhead() {
        val s = BackgroundData.stretches(east(400))
        // From 0 km: stretches up to 120 km ahead, the next one waits for the rider.
        val reachable = (0 until s.size).takeWhile { s[it].fromKm <= BackgroundData.AHEAD_MOBILE_KM }
        val done = reachable.toSet()
        assertNull(BackgroundData.next(s, done, 0.0, metered = true, onMobile = true))
        assertFalse(BackgroundData.finished(s, done, 0.0))
        // Once the rider has moved on, the next one is released; on Wi-Fi it never waited.
        assertEquals(reachable.last() + 1, BackgroundData.next(s, done, 60.0, metered = true, onMobile = true)?.index)
        assertEquals(reachable.last() + 1, BackgroundData.next(s, done, 0.0, metered = false, onMobile = true)?.index)
    }

    // --- No signal: try again, gently ---

    @Test
    fun retriesBackOffAndStop() {
        assertEquals(0L, BackgroundData.retryMs(0))
        assertEquals(15_000L, BackgroundData.retryMs(1))
        assertEquals(30_000L, BackgroundData.retryMs(2))
        assertEquals(60_000L, BackgroundData.retryMs(3))
        assertEquals(120_000L, BackgroundData.retryMs(4))
        assertEquals(120_000L, BackgroundData.retryMs(50))
    }

    // --- What goes ---

    @Test
    fun mapsGoAtTheEndOfNavigationAndAllAtStart() {
        val temporary = RideMapInfo("a", null, 14, 100, 1_000, temporary = true)
        val saved = RideMapInfo("b", "Colle", 14, 100, 1_000, complete = true)
        // End of navigation: only what this feature fetched.
        assertTrue(BackgroundData.removableMap(temporary, atStart = false))
        assertFalse(BackgroundData.removableMap(saved, atStart = false))
        // Next start of the app (also after a crash): nothing stays, old saved maps included.
        assertTrue(BackgroundData.removableMap(temporary, atStart = true))
        assertTrue(BackgroundData.removableMap(saved, atStart = true))
    }

    @Test
    fun stretchPointsAreWhereTheyShouldBe() {
        val s = BackgroundData.stretches(east(130))
        assertEquals(distanceKm(s[1].points.first(), s[1].points.last()), s[1].toKm - s[1].fromKm, 0.3)
    }
}
