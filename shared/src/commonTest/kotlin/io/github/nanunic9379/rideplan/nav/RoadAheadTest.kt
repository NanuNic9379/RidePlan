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
        pieces(atM, line.length, atM).any { piece -> RouteLine(piece).snap(at(northM, eastM))!!.offset < 5.0 }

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
    fun aShortSpurToAStopAndBack() {
        // 1 km north, 120 m into a side road and back, 1 km further north.
        val spur = (0..10).map { at(it * 100.0) } + listOf(at(1_000.0, 60.0), at(1_000.0, 120.0), at(1_000.0, 60.0)) + (10..20).map { at(it * 100.0) }
        val road = RoadAhead(RouteLine(spur))
        // Riding in: behind is ridden, although the way out is seconds away.
        assertFalse(road.shows(1_100.0, 1_000.0, 50.0))
        assertTrue(road.shows(1_060.0, 1_000.0, 100.0))
        // Riding out: the rest of the spur is to ride.
        assertTrue(road.shows(1_140.0, 1_000.0, 60.0))
        assertFalse(road.shows(1_180.0, 1_000.0, 110.0))
    }

    @Test
    fun aRoadRiddenThreeTimes() {
        // North, back, north again.
        val road = RoadAhead(RouteLine((0..100).map { at(it * 100.0) } + (99 downTo 0).map { at(it * 100.0) } + (1..100).map { at(it * 100.0) }))
        assertFalse(road.shows(4_000.0, 3_000.0))
        assertTrue(road.shows(4_000.0, 5_000.0))
        // After the second turn, at 20 km.
        assertTrue(road.shows(20_050.0, 200.0))
        assertFalse(road.shows(20_500.0, 400.0))
    }

    @Test
    fun aNewRoadRemembersTheOneRiddenBefore() {
        // Ridden from 0 to 5 km, then a new road: on to 6 km and back to the start.
        val back = RouteLine((50..60).map { at(it * 100.0) } + (59 downTo 0).map { at(it * 100.0) })
        assertTrue(RoadAhead(back).shows(0.0, 4_800.0))
        val ridden = RiddenBefore.NONE.then(RouteLine((0..100).map { at(it * 100.0) }), 5_000.0, emptyList(), 0.0)
        val road = RoadAhead(back, ridden)
        assertFalse(road.shows(0.0, 4_800.0))
        assertTrue(road.shows(0.0, 5_300.0))
        assertFalse(road.shows(900.0, 4_800.0))
        // After turning round the way back is to ride.
        assertTrue(road.shows(1_100.0, 4_800.0))
    }

    @Test
    fun onlyTheLastPartRiddenIsKept() {
        val line = RouteLine((0..200).map { at(it * 1_000.0) })
        assertEquals(100_000.0, RouteLine(RiddenBefore.NONE.then(line, 150_000.0, emptyList(), 0.0).points).length, 50.0)
        // Joined at 140 km: the part before was not ridden.
        assertEquals(10_000.0, RouteLine(RiddenBefore(emptyList(), 140_000.0).then(line, 150_000.0, emptyList(), 0.0).points).length, 50.0)
    }

    @Test
    fun theReturnIsBesideTheRoadToRideFirst() {
        // Out and back over 10 km, the rider at 4 km.
        val beside = outAndBack.returns(4_000.0, 20_000.0).single()
        assertEquals(6_000.0, RouteLine(beside).length, 60.0)
        // In the direction of the ride now, from the rider on.
        assertTrue(beside.first().lat < beside.last().lat)
        assertEquals(at(4_000.0).lat, beside.first().lat, 0.0003)
        // On the road itself only the pass to ride first.
        val length = outAndBack.pieces(4_000.0, 20_000.0, 4_000.0).sumOf { RouteLine(it).length }
        assertEquals(6_000.0, length, 100.0)
        // On the way back there is nothing left to tell apart.
        assertTrue(outAndBack.returns(12_000.0, 20_000.0).isEmpty())
        assertTrue(outAndBack.shows(12_000.0, 5_000.0))
    }

    @Test
    fun ofThreePassesTheReturnIsDrawnOnce() {
        val road = RoadAhead(RouteLine((0..100).map { at(it * 100.0) } + (99 downTo 0).map { at(it * 100.0) } + (1..100).map { at(it * 100.0) }))
        assertEquals(6_000.0, road.returns(4_000.0, 30_000.0).sumOf { RouteLine(it).length }, 60.0)
        // Riding back at 15 km: the third pass is beside the second.
        assertEquals(5_000.0, road.returns(15_000.0, 30_000.0).sumOf { RouteLine(it).length }, 60.0)
    }

    @Test
    fun noHoleWhereTheReturnLeavesTheRoad() {
        // 2 km north and on to the north-east; the way back turns off at 1 km, at a narrow angle, to the north-west.
        val out = (0..40).map { at(it * 50.0) }
        val back = (39 downTo 20).map { at(it * 50.0) } + (1..20).map { at(1_000.0 - it * 45.0, -it * 20.0) }
        val road = RoadAhead(RouteLine(out + back))
        for (m in 1..15) assertTrue(road.shows(300.0, 1_000.0 - m * 9.0, -m * 4.0), "$m")
    }

    @Test
    fun aLoopHasNoReturn() {
        val loop = RouteLine((0..50).map { at(it * 100.0) } + (0..50).map { at(5_000.0, it * 100.0) } + (50 downTo 0).map { at(it * 100.0, 5_000.0) })
        assertTrue(RoadAhead(loop).returns(0.0, loop.length).isEmpty())
    }

    @Test
    fun theLegsOfAHairpinAreTwoRoads() {
        // Two legs 16 m apart.
        val road = RoadAhead(RouteLine((0..30).map { at(it * 20.0) } + (30 downTo 0).map { at(it * 20.0, 16.0) }))
        assertTrue(road.shows(560.0, 500.0, 16.0))
        assertEquals(1, road.pieces(560.0, 5_000.0, 560.0).size)
    }

    @Test
    fun farAwayTheRiderMayBeAnywhereInTheStep() {
        // Computed for the rider between 4 and 5 km: the way back over any of it stays out.
        val far = outAndBack.pieces(6_500.0, 20_000.0, 4_000.0, 5_000.0)
        assertFalse(far.any { RouteLine(it).snap(at(4_900.0))!!.offset < 5.0 })
        assertTrue(far.any { RouteLine(it).snap(at(9_000.0))!!.offset < 5.0 })
    }

    @Test
    fun aCrossingIsNotTheSameRoad() {
        val eight = (0..20).map { at(it * 100.0) } + (1..10).map { at(2_000.0, it * 100.0) } + (1..10).map { at(2_000.0 - it * 100, 1_000.0) } +
            (9 downTo -10).map { at(1_000.0, it * 100.0) }
        val road = RoadAhead(RouteLine(eight))
        assertEquals(1, road.pieces(1_500.0, 10_000.0, 1_500.0).size)
    }

    @Test
    fun withoutRepeatsItIsTheRestOfTheLine() {
        val line = RouteLine((0..100).map { at(it * 100.0) })
        val rest = RoadAhead(line).pieces(2_550.0, line.length, 2_550.0).single()
        assertTrue(abs(RouteLine(rest).length - 7_450.0) < 1.0)
        assertEquals(line.points.last(), rest.last())
        assertTrue(RoadAhead(line).pieces(line.length, line.length, line.length).isEmpty())
        assertTrue(line.between(50.0, 50.0).isEmpty())
        assertEquals(3, line.between(50.0, 150.0).size)
    }

    @Test
    fun aRideAcrossEuropeIsStillQuick() {
        val line = RouteLine((0..200_000).map { at(it * 20.0) })
        val began = kotlin.time.TimeSource.Monotonic.markNow()
        RoadAhead(line).pieces(100_000.0, line.length, 97_000.0, 98_000.0)
        assertTrue(began.elapsedNow().inWholeSeconds < 5, "took ${began.elapsedNow()}")
    }
}
