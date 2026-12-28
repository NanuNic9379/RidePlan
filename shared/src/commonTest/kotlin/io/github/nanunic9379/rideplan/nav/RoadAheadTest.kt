package io.github.nanunic9379.rideplan.nav

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What is drawn as "to ride" where a ride uses the same road twice (#1003). */
class RoadAheadTest {
    private fun at(northM: Double, eastM: Double = 0.0) = LatLon(44.0 + northM / 111_195.0, 11.0 + eastM / (111_195.0 * 0.71934))

    /** Whether the place [northM] is drawn as "to ride" with the rider [atM] along. */
    private fun RoadAhead.shows(atM: Double, northM: Double, eastM: Double = 0.0): Boolean =
        from(atM).any { piece -> RouteLine(piece).snap(at(northM, eastM))!!.offset < 5.0 }

    /** 10 km north and back on the same road. */
    private val outAndBack = RoadAhead(RouteLine((0..100).map { at(it * 100.0) } + (99 downTo 0).map { at(it * 100.0) }))

    @Test
    fun theRoadBehindStaysRiddenOnTheWayOut() {
        assertFalse(outAndBack.shows(4_000.0, 3_900.0))
        assertFalse(outAndBack.shows(4_000.0, 1_000.0))
        assertTrue(outAndBack.shows(4_000.0, 4_100.0))
        assertTrue(outAndBack.shows(4_000.0, 9_000.0))
    }

    @Test
    fun theWayBackShowsAsToRide() {
        // 500 m after turning round: all the way back is ahead, the turning point behind.
        assertTrue(outAndBack.shows(10_500.0, 9_000.0))
        assertTrue(outAndBack.shows(10_500.0, 1_000.0))
        assertFalse(outAndBack.shows(10_500.0, 9_900.0))
    }

    @Test
    fun aRoadUsedAgainShowsAsToRideFromHalfway() {
        // 2 km north, a loop of 8 km, the same 2 km back.
        val loop = (0..20).map { at(it * 100.0) } + (1..20).map { at(2_000.0, it * 100.0) } + (1..20).map { at(2_000.0 + it * 100, 2_000.0) } +
            (19 downTo 0).map { at(4_000.0, it * 100.0) } + (39 downTo 0).map { at(it * 100.0) }
        val road = RoadAhead(RouteLine(loop))
        // Just left the shared road: it stays ridden; near the end of the loop it is to ride.
        assertFalse(road.shows(3_000.0, 1_000.0))
        assertTrue(road.shows(9_000.0, 1_000.0))
        assertTrue(road.shows(3_000.0, 3_000.0))
    }

    @Test
    fun theTailNeverCoversTheWayBack() {
        assertEquals(4_775.0, outAndBack.tailFrom(5_000.0, 225.0))
        // 100 m after turning round at 10 km: only those 100 m are behind.
        assertEquals(10_000.0, outAndBack.tailFrom(10_100.0, 225.0), 30.0)
        assertEquals(10_000.0, outAndBack.tailFrom(10_040.0, 225.0), 30.0)
        assertEquals(9_765.0, outAndBack.tailFrom(9_990.0, 225.0))
        assertEquals(10_775.0, outAndBack.tailFrom(11_000.0, 225.0))
        assertEquals(0.0, outAndBack.tailFrom(75.0, 225.0))
    }

    @Test
    fun aCrossingIsNotTheSameRoad() {
        val eight = (0..20).map { at(it * 100.0) } + (1..10).map { at(2_000.0, it * 100.0) } + (1..10).map { at(2_000.0 - it * 100, 1_000.0) } +
            (9 downTo -10).map { at(1_000.0, it * 100.0) }
        val road = RoadAhead(RouteLine(eight))
        assertEquals(1, road.from(1_500.0).size)
    }

    @Test
    fun withoutRepeatsItIsTheRestOfTheLine() {
        val line = RouteLine((0..100).map { at(it * 100.0) })
        val rest = RoadAhead(line).from(2_550.0).single()
        assertTrue(abs(RouteLine(rest).length - 7_450.0) < 1.0)
        assertEquals(line.points.last(), rest.last())
        assertTrue(RoadAhead(line).from(line.length).isEmpty())
        assertTrue(line.between(50.0, 50.0).isEmpty())
        assertEquals(3, line.between(50.0, 150.0).size)
    }

    @Test
    fun aRideAcrossEuropeIsStillQuick() {
        val line = RouteLine((0..200_000).map { at(it * 20.0) })
        val began = kotlin.time.TimeSource.Monotonic.markNow()
        RoadAhead(line).from(100_000.0)
        assertTrue(began.elapsedNow().inWholeSeconds < 5, "took ${began.elapsedNow()}")
    }
}
