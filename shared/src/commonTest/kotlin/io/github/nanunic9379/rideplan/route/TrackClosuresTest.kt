package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** #145: an imported track over a pass closed on the ride day is flagged in the track-ban block. */
class TrackClosuresTest {
    private fun north(from: Double, to: Double, lon: Double = 10.0): List<LatLon> {
        val n = kotlin.math.round(abs(to - from) / 0.01).toInt()
        return (0..n).map { LatLon(from + it * (to - from) / n, lon) }
    }

    private fun closure(id: String, line: List<LatLon>, name: String, tags: Map<String, String>) =
        Closure(id, "secondary", line, tags, mapOf("name" to name))

    private val winter = mapOf("motor_vehicle:conditional" to "no @ (Nov-May)")
    private val stelvio = closure("w1", north(46.2, 46.3), "Passo dello Stelvio", winter)

    /** The track, matched like a ride: same function the sheet runs on an imported track. */
    private fun found(track: List<LatLon>, vararg roads: Closure) = RoadNotesAlong.closures(track, roads.toList())

    private val december = MonthDay(12, 22)
    private val july = MonthDay(7, 15)

    @Test
    fun trackOverTheStelvioInDecemberIsFlagged() {
        val flagged = TrackClosures.closedOn(found(north(46.0, 46.5), stelvio), december)
        assertEquals(listOf("Passo dello Stelvio"), flagged.map { it.closure.name("it") })
    }

    @Test
    fun sameTrackInJulyIsNotFlagged() {
        assertTrue(TrackClosures.closedOn(found(north(46.0, 46.5), stelvio), july).isEmpty())
    }

    @Test
    fun theLastAndFirstDaysOfThePeriodAreClosed() {
        val track = found(north(46.0, 46.5), stelvio)
        assertEquals(1, TrackClosures.closedOn(track, MonthDay(11, 1)).size)
        assertEquals(1, TrackClosures.closedOn(track, MonthDay(5, 31)).size)
        assertTrue(TrackClosures.closedOn(track, MonthDay(6, 1)).isEmpty())
        assertTrue(TrackClosures.closedOn(track, MonthDay(10, 31)).isEmpty())
    }

    @Test
    fun aTrackThatOnlyTouchesTheClosedRoadIsNotFlagged() {
        // Rides 40 m of a closed road 10 km long, then turns away; and a crossing at 46.2.
        val ride = north(46.0, 46.2) + listOf(LatLon(46.2004, 10.0), LatLon(46.2004, 10.05))
        val long = closure("w4", north(46.2, 46.29), "Passo lungo", winter)
        val across = closure("w3", listOf(LatLon(46.1, 9.98), LatLon(46.1, 10.02)), "Strada", winter)
        assertTrue(TrackClosures.closedOn(found(ride, long, across), december).isEmpty())
    }

    @Test
    fun aRoadNextToTheTrackIsNotFlagged() {
        val parallel = closure("w2", north(46.2, 46.3, lon = 10.0013), "Passo vicino", winter)
        assertTrue(TrackClosures.closedOn(found(north(46.0, 46.5), parallel), december).isEmpty())
    }

    @Test
    fun aRuleThatCannotBeReadIsNotFlagged() {
        val snow = closure("w5", north(46.2, 46.3), "Passo nevoso", mapOf("motor_vehicle:conditional" to "no @ snow"))
        assertTrue(TrackClosures.closedOn(found(north(46.0, 46.5), snow), december).isEmpty())
    }

    @Test
    fun aRoadClosedAllYearIsNotInvented() {
        val open = closure("w6", north(46.2, 46.3), "Passo libero", mapOf("opening_hours" to "24/7"))
        assertTrue(TrackClosures.closedOn(found(north(46.0, 46.5), open), december).isEmpty())
    }

    @Test
    fun multiDayRideIsCheckedOnTheDayItReachesThePass() {
        val track = found(north(46.0, 46.5), stelvio)
        val passKm = track.single().fromKm
        // Day 1 starts the last open day, day 2 (from km 20) falls in the closed period.
        val first = MonthDay(10, 31)
        assertTrue(passKm > 20.0)
        assertEquals(1, TrackClosures.closedOn(track, first, listOf(0.0, 20.0)).size)
        // The pass is on day 1 when day 2 starts beyond it: day 1 is open, day 2 holds none of it.
        assertTrue(TrackClosures.closedOn(track, first, listOf(0.0, 50.0)).isEmpty())
    }

    @Test
    fun aPassSpanningTwoDaysIsFlaggedWhenEitherDayIsClosed() {
        val track = found(north(46.0, 46.5), stelvio)
        val mid = (track.single().fromKm + track.single().toKm) / 2
        // Day 1 is 31 May (closed), day 2 is 1 June (open): the pass is ridden over both.
        assertEquals(1, TrackClosures.closedOn(track, MonthDay(5, 31), listOf(0.0, mid)).size)
        // Day 1 is 30 Oct (open), day 2 is 31 Oct (open): not flagged.
        assertTrue(TrackClosures.closedOn(track, MonthDay(10, 30), listOf(0.0, mid)).isEmpty())
    }

    @Test
    fun theYearEndRollsOverForLaterDays() {
        // Day 3 of a ride that starts on 30 Dec is 1 Jan: still closed; a summer-only closure is not.
        val track = found(north(46.0, 46.5), stelvio)
        assertEquals(1, TrackClosures.closedOn(track, MonthDay(12, 30), listOf(0.0, 10.0, 20.0)).size)
    }

    @Test
    fun noClosuresMeansNothingToFlag() {
        assertTrue(TrackClosures.closedOn(emptyList(), december).isEmpty())
    }

    @Test
    fun aFlaggedClosureIsNotListedTwice() {
        val other = closure("w7", north(46.4, 46.45), "Passo estivo", mapOf("motor_vehicle:conditional" to "no @ (Jun-Aug)"))
        val all = found(north(46.0, 46.5), stelvio, other)
        val flagged = TrackClosures.closedOn(all, december)
        assertEquals(listOf("Passo dello Stelvio"), flagged.map { it.closure.name("it") })
        // The separate closures card keeps only what the ban block does not show.
        assertEquals(listOf("Passo estivo"), TrackClosures.without(all, flagged).map { it.closure.name("it") })
        assertEquals(all, TrackClosures.without(all, emptyList()))
    }
}
