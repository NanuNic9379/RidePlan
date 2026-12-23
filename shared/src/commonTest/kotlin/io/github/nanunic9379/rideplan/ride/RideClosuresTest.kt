package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.ClosedOn
import io.github.nanunic9379.rideplan.route.Closure
import io.github.nanunic9379.rideplan.route.ClosureOnRide
import io.github.nanunic9379.rideplan.route.TrackClosures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The Things to know card, the road-notes section and the track-ban block read closures through
 * [RideClosures]: for the same ride they must name the same closures and the same verdicts, on a
 * single-day ride and on every day of a multi-day one.
 */
class RideClosuresTest {
    private val kmPerDeg = 111.19508

    private fun at(km: Double) = LatLon(0.0, 10.0 + km / kmPerDeg)

    private fun ride(date: Int, overnight: Boolean) = Ride(
        name = "Tour",
        track = (0..50).map { at(it * 5.0) },
        stops = listOf(
            Stop("S0", at(0.0), Stop.Kind.STOP),
            Stop("S1", at(100.0), Stop.Kind.STOP, overnight = overnight),
            Stop("S2", at(250.0), Stop.Kind.STOP),
        ),
        source = Ride.Source.GPX,
        date = date,
    )

    /** A road closed from November to May, on the km range [from], [to] of the ride. */
    private fun winter(id: String, from: Double, to: Double) = ClosureOnRide(
        Closure(id, "secondary", listOf(at(from), at(to)), mapOf("motor_vehicle:conditional" to "no @ (Nov-May)")),
        from, to, at((from + to) / 2), listOf(at(from), at(to)),
    )

    private val day1 = winter("day1", 20.0, 40.0)
    private val day2 = winter("day2", 150.0, 180.0)
    private val both = winter("both", 90.0, 120.0)
    private val found = listOf(day1, day2, both)

    private val october31 = 20757
    private val may31 = 20604
    private val july10 = 20644

    /** What each surface sees: the card's list, the notes section's per-closure verdict, the track block. */
    private class Surfaces(val sheet: List<String>, val notes: Map<String, ClosedOn>, val track: List<String>)

    private fun surfaces(ride: Ride): Surfaces {
        val verdicts = RideClosures.forRide(found, ride)
        return Surfaces(
            sheet = verdicts.map { it.closure.closure.id },
            notes = verdicts.associate { it.closure.closure.id to it.status },
            track = RideClosures.applying(verdicts).map { it.closure.id },
        )
    }

    @Test
    fun singleDayRideAgreesOnEverySurface() {
        val s = surfaces(ride(october31, overnight = false))
        assertEquals(listOf("day1", "day2", "both"), s.sheet)
        // One day (31 Oct): open everywhere, nothing flagged on the track.
        assertTrue(s.notes.values.all { it == ClosedOn.OUTSIDE })
        assertTrue(s.track.isEmpty())
        val winterDay = surfaces(ride(may31, overnight = false))
        assertTrue(winterDay.notes.values.all { it == ClosedOn.CLOSED })
        assertEquals(listOf("day1", "day2", "both"), winterDay.track)
    }

    @Test
    fun multiDayRideChecksEachClosureOnTheDayItIsRiddenOn() {
        // 31 Oct (open) then 1 Nov (closed): day 2 closures were wrongly "outside" when only day 1 was read.
        val ride = ride(october31, overnight = true)
        val s = surfaces(ride)
        assertEquals(ClosedOn.OUTSIDE, s.notes["day1"])
        assertEquals(ClosedOn.CLOSED, s.notes["day2"])
        assertEquals(ClosedOn.CLOSED, s.notes["both"])
        assertEquals(listOf("day2", "both"), s.track)
        // 31 May (closed) then 1 June (open): day 2 closures were wrongly "closed".
        val spring = surfaces(ride(may31, overnight = true))
        assertEquals(ClosedOn.CLOSED, spring.notes["day1"])
        assertEquals(ClosedOn.OUTSIDE, spring.notes["day2"])
        assertEquals(ClosedOn.CLOSED, spring.notes["both"])
        assertEquals(listOf("day1", "both"), spring.track)
    }

    @Test
    fun theTrackBlockIsTheSameRuleAsTheTrackClosuresRule() {
        for (overnight in listOf(false, true)) {
            for (date in listOf(october31, may31, july10)) {
                val ride = ride(date, overnight)
                val expected = TrackClosures.closedOn(found, rideMonthDay(ride), rideDayStarts(ride)).map { it.closure.id }
                assertEquals(expected, surfaces(ride).track, "overnight=$overnight date=$date")
            }
        }
    }

    @Test
    fun theDaysAreTheOnesTheDayPlanBuilds() {
        val ride = ride(october31, overnight = true)
        val days = DayPlan.of(ride, Timetable.of(ride))
        assertEquals(days.size, rideDayStarts(ride).size)
        assertEquals(2, days.size)
    }
}
