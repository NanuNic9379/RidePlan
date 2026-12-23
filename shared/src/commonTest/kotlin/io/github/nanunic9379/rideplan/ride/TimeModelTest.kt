package io.github.nanunic9379.rideplan.ride

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TimeModelTest {
    // 10 km in 1000 s (36 km/h), stops at 2 km (15 min pause), 5 km (overnight, 30 min), 8 km (10 min).
    private val model = TimeModel(
        knots = listOf(TimeModel.Knot(0.0, 0.0), TimeModel.Knot(10_000.0, 1000.0)),
        stops = listOf(
            TimeModel.StopPoint(2000.0, 15),
            TimeModel.StopPoint(5000.0, 30, overnight = true),
            TimeModel.StopPoint(8000.0, 10),
        ),
    )

    private companion object { const val START = 960.0 }

    private fun near(expected: Double, actual: Double, tolerance: Double = 1e-6) =
        assertTrue(abs(expected - actual) <= tolerance, "expected $expected, was $actual")

    @Test
    fun paceFactorScalesRidingNotPauses() {
        val slow = TimeModel(
            knots = listOf(TimeModel.Knot(0.0, 0.0), TimeModel.Knot(10_000.0, 1000.0)),
            stops = listOf(TimeModel.StopPoint(5000.0, 30)),
            paceFactor = 1.1,
        )
        near(1100.0, slow.ridingSeconds)
        near(550.0, slow.ridingAt(5000.0))
        near(1100.0 + 30 * 60, slow.etaSeconds(0.0))
        // A bad factor falls back to the map's time.
        near(1000.0, TimeModel(listOf(TimeModel.Knot(0.0, 0.0), TimeModel.Knot(1.0, 1000.0)), paceFactor = Double.NaN).ridingSeconds)
    }

    @Test
    fun ridingIsLinearBetweenKnots() {
        near(500.0, model.ridingAt(5000.0))
        near(300.0, model.ridingSeconds(2000.0, 5000.0))
        near(0.0, model.ridingSeconds(5000.0, 2000.0))
        near(5000.0, model.alongAtRiding(500.0))
    }

    @Test
    fun pausesCountOnlyBeforeTheTargetAndAfterTheFloor() {
        assertEquals(15, model.pauseMinutes(0.0, 5000.0))
        assertEquals(55, model.pauseMinutes(0.0))
        // The next stop is still ahead: its pause counts from just before it.
        assertEquals(40, model.pauseMinutes(4999.0))
        // Standing on a stop already passed.
        assertEquals(40, model.pauseMinutes(2000.0))
    }

    @Test
    fun etaSecondsAddsThePauses() {
        near(1000.0 + 55 * 60.0, model.etaSeconds(0.0))
        near(400.0 + 15 * 60.0, model.etaSeconds(0.0, 4000.0))
        // From the middle of a leg the pause of the stop behind is not counted.
        near(500.0 + 40 * 60.0, model.etaSeconds(5000.0, 10_000.0, floorM = 4999.0))
    }

    @Test
    fun clockIncludesPausesAndTheNightEndsAtDayStart() {
        // Leave at 16:00: 200 s to the first stop, 15 min pause, 300 s to the overnight stop.
        near(16 * 60 + 200 / 60.0 + 15 + 300 / 60.0, model.clockAt(START, 0.0, 5000.0))
        // After the night the clock restarts at 09:00 of the next day.
        val afterNight = model.clockAt(START, 0.0, 6000.0)
        near(24 * 60 + 9 * 60 + 100 / 60.0, afterNight, 0.05)
        val finish = model.clockAt(START, 0.0, 10_000.0)
        near(24 * 60 + 9 * 60 + 500 / 60.0 + 10, finish, 0.05)
    }

    @Test
    fun dayEndIsTheNextOvernightStop() {
        assertEquals(5000.0, assertNotNull(model.dayEndAfter(0.0)).alongM)
        assertNull(model.dayEndAfter(5000.0))
    }

    @Test
    fun alongAtClockIsTheInverseOfClockAtOnTheRoad() {
        listOf(100.0, 1500.0, 2400.0, 4000.0, 6500.0, 9000.0, 9900.0).forEach { along ->
            val clock = model.clockAt(START, 0.0, along)
            near(along, model.alongAtClock(clock, START, 0.0), 0.5)
        }
    }

    @Test
    fun theRiderStaysAtTheStopDuringAPauseAndAtNight() {
        val arriveFirst = START + 200 / 60.0
        near(2000.0, model.alongAtClock(arriveFirst + 7, START, 0.0))
        // The night at the overnight stop.
        val arriveNight = model.clockAt(START, 0.0, 5000.0)
        near(5000.0, model.alongAtClock(arriveNight + 30 + 120, START, 0.0))
        // Before the start and after the end.
        near(0.0, model.alongAtClock(400.0, START, 0.0))
        near(10_000.0, model.alongAtClock(10_000.0, START, 0.0))
    }

    @Test
    fun liveFromTheCurrentPositionUsesTheStopsAhead() {
        // At 3 km at 10:00: only the overnight (30 min) and the last stop (10 min) are ahead.
        val clock = model.clockAt(600.0, 3000.0, 4500.0, floorM = 2999.0)
        near(600.0 + 150 / 60.0, clock, 0.01)
        near(3000.0 + 0.0, model.alongAtClock(600.0, 600.0, 3000.0), 1e-6)
    }

    @Test
    fun planningModelAgreesWithTheTimetable() {
        val ride = Ride(
            "t", emptyList(),
            listOf(
                Stop("A", LatLon(45.0, 9.0), plan = StopPlan(time = 8 * 60)),
                Stop("B", LatLon(45.1, 9.0), plan = StopPlan(pauseMinutes = 20)),
                Stop("C", LatLon(45.2, 9.0), overnight = true, plan = StopPlan(pauseMinutes = 10)),
                Stop("D", LatLon(45.3, 9.0)),
            ),
            Ride.Source.GOOGLE_LINK,
        )
        val legs = listOf(1800.0, 1800.0, 3600.0)
        val table = Timetable.of(ride, km = 33.0, seconds = 7200.0, legs = legs)
        val m = Timetable.planModel(ride, legs, Timetable.legKm(ride))
        // The model, started at the first row's departure, reaches each stop when the table says so.
        val start = table.rows[0].departure!!.toDouble()
        near(table.rows[1].arrival!!.toDouble(), m.clockAt(start, m.stops[0].alongM, m.stops[1].alongM, floorM = m.stops[0].alongM), 1.0)
        near(table.rows[2].arrival!!.toDouble(), m.clockAt(start, m.stops[0].alongM, m.stops[2].alongM, floorM = m.stops[0].alongM), 1.0)
        near(table.rows[3].arrival!!.toDouble(), m.clockAt(start, m.stops[0].alongM, m.stops[3].alongM, floorM = m.stops[0].alongM), 1.0)
        assertTrue(table.rows[3].arrival!! > 24 * 60, "the last day starts the next morning")
    }
}
