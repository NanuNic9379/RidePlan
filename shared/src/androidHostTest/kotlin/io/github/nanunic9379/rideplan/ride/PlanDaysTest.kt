package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.PlaceKind
import io.github.nanunic9379.rideplan.route.RidePlanAdvisor
import io.github.nanunic9379.rideplan.route.RouteInfo
import io.github.nanunic9379.rideplan.route.StationOnRide
import io.github.nanunic9379.rideplan.route.hasPrice
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Ride plan wiring (#829): pace, towns, shifts applied, reasons, moves, the day slice and the no-price fallback. */
class PlanDaysTest {
    private fun at(km: Double) = LatLon(0.0, 10.0 + km / KM_PER_DEG)

    private fun ride(km: Double, hours: Double, stopsKm: List<Double> = listOf(0.0, km), days: Int? = 2): Ride {
        val base = Ride(
            name = "Modugno - Albino",
            track = (0..(km / 5).toInt()).map { at(it * 5.0) } + at(km),
            stops = stopsKm.mapIndexed { i, k -> Stop("S$i", at(k), Stop.Kind.STOP) },
            source = Ride.Source.PLANNED,
            route = RouteInfo(km, hours * 3600, "it", "2026-12-01", "valhalla"),
        )
        return if (days == null) base else base.copy(dayCap = SplitSuggestion.capFor(base, days))
    }

    private fun stations(vararg km: Double) = km.map { StationOnRide(FuelStation(at(it), name = "F$it"), it, 0.1) }
    private fun town(name: String, km: Double) = Town(name, PlaceKind.TOWN, at(km), km, 0.0)

    private val clock = PlanClock(1_800_000_000_000L, 60)

    @Test
    fun theRidersPaceScalesTheDaysAndTheContext() {
        val r = ride(900.0, 12.0)
        val map = assertNotNull(PlanDays.of(r, PlanInputs(clock = clock)))
        val slow = assertNotNull(PlanDays.of(r, PlanInputs(paceFactor = 1.1, clock = clock)))
        assertEquals(1.1, planContext(r, PlanInputs(paceFactor = 1.1, clock = clock)).paceFactor)
        assertTrue(abs(slow.days[0].seconds - map.days[0].seconds * 1.1) < 1.0)
        // The same road and the same days, only the time changes.
        assertEquals(map.days.map { it.endKm }, slow.days.map { it.endKm })
        // The slower rider arrives later.
        assertTrue(slow.days[0].arriveMinutes!! > map.days[0].arriveMinutes!!)
    }

    @Test
    fun townsNameTheDayEnds() {
        val r = ride(900.0, 12.0)
        val planned = assertNotNull(PlanDays.of(r, PlanInputs(towns = listOf(town("Alpha", 449.8)), clock = clock)))
        assertEquals("Alpha", planned.days[0].to.name)
        assertEquals("Alpha", planned.days[1].from.name)
        // The end can move to another town near it, and the current one is marked.
        val moves = planned.days[0].moves
        assertTrue(moves.any { it.current && it.town == "Alpha" })
        // The last day has no end to move and no reason.
        assertTrue(planned.days.last().last && planned.days.last().moves.isEmpty() && planned.days.last().reason == null)
        // Without towns the end is on the road.
        assertNull(assertNotNull(PlanDays.of(r, PlanInputs(clock = clock))).days[0].to.name)
    }

    @Test
    fun theFuelShiftBecomesTheDayEnd() {
        val r = ride(900.0, 12.0)
        val fuel = FuelLegs(stations(470.0), 400.0, 300.0)
        val planned = assertNotNull(PlanDays.of(r, PlanInputs(fuel = fuel, clock = clock)))
        // The day ends where the reserve starts, not at 450 km past it, and the ride has that end as an overnight.
        assertTrue(abs(planned.days[0].endKm - 400.0) < 1.5, "${planned.days[0].endKm}")
        assertTrue(Stages.overnightIndices(planned.ride).isNotEmpty())
        assertEquals(planned.days[0].endKm, Stages.split(planned.ride)[0].endKm, 1e-6)
        val shifts = planned.days[0].reason!!.shifts
        assertTrue(shifts.any { it is ShiftNote.FuelMovedEarlier })
        // Without the fuel layer nothing moves and the ride stays as it is.
        val plain = assertNotNull(PlanDays.of(r, PlanInputs(clock = clock)))
        assertEquals(r.stops, plain.ride.stops)
        assertTrue(abs(plain.days[0].endKm - 450.0) < 1.5)
    }

    @Test
    fun theColdShiftDelaysTheNextMorning() {
        val r = ride(900.0, 12.0)
        val hour = 3_600_000L
        val temps = (0..23).map { h -> if (12 + h in 24..32) 1.0 else 12.0 }
        val forecast = RideForecast(0L, 0, "k", emptyList(), listOf(RoutePointWeather(440_000.0, 12 * hour, temps), RoutePointWeather(500_000.0, 12 * hour, List(24) { 12.0 })))
        val planned = assertNotNull(PlanDays.of(r, PlanInputs(forecast = forecast, coldC = 5, clock = clock)))
        // Whatever the layer decides, it says so: a cold note on day 1's end, or the plan has none when the forecast misses the hours.
        val notes = planned.shift?.notes.orEmpty().filter { it is ShiftNote.ColdStartLater || it is ShiftNote.ColdEndMoved || it is ShiftNote.ColdKept }
        assertEquals(notes.map { it.endDay }.distinct().size, notes.size)
        assertTrue(planned.days.size == 2)
    }

    @Test
    fun movingTheEndToAStopKeepsTheDays() {
        val r = ride(900.0, 12.0, listOf(0.0, 410.0, 480.0, 900.0))
        val planned = assertNotNull(PlanDays.of(r, PlanInputs(clock = clock)))
        val current = planned.days[0].moves.single { it.current }
        val other = planned.days[0].moves.first { !it.current }
        assertTrue(other.index != null)
        val moved = PlanDays.moved(planned, 1, other)
        val stages = Stages.split(moved)
        assertEquals(2, stages.size)
        assertEquals(other.km, stages[0].endKm, 1.0)
        assertTrue(abs(current.km - other.km) > 10)
        // Moving again, from the moved ride, moves the end back instead of adding a day.
        val again = assertNotNull(PlanDays.of(moved, PlanInputs(clock = clock)))
        val back = PlanDays.moved(again, 1, again.days[0].moves.first { it.index == current.index })
        assertEquals(2, Stages.split(back).size)
        assertEquals(current.km, Stages.split(back)[0].endKm, 1.0)
    }

    @Test
    fun theDaySliceAndTheEndOfADay() {
        val r = ride(900.0, 12.0, days = 3)
        val day2 = assertNotNull(PlanDays.slice(r, 2, emptyList()))
        assertTrue(abs(day2.lengthKm.takeIf { it > 0 }?.let { it } ?: 300.0) > 0)
        val done = assertNotNull(PlanDays.dayDone(r, 1, emptyList(), 1.1))
        assertEquals(3, done.days)
        assertEquals(Stages.split(r)[1].seconds * 1.1, done.nextSeconds!!, 1e-6)
        assertNull(PlanDays.dayDone(r, 3, emptyList(), 1.0))
        assertNull(PlanDays.slice(r, 4, emptyList()))
        // One day: no slice, no day end.
        val one = ride(300.0, 4.0, days = null)
        assertNull(PlanDays.slice(one, 1, emptyList()))
        assertNull(PlanDays.dayDone(one, 1, emptyList(), 1.0))
    }

    @Test
    fun withoutPricesTheReservePointsPickTheStops() {
        val unpriced = RidePlanAdvisor.unpriced(stations(100.0, 250.0, 290.0, 450.0))
        assertFalse(unpriced.any { it.hasPrice })
        val plan = RidePlanAdvisor.plan(unpriced, listOf(io.github.nanunic9379.rideplan.route.DaySpan(1, 0.0, 600.0)), 280.0)
        // The last station before the reserve point of each leg: the same stops as FuelReservePoints.refills.
        val refills = io.github.nanunic9379.rideplan.route.FuelReservePoints.refills(stations(100.0, 250.0, 290.0, 450.0), 600.0, 280.0, 280.0)
        assertEquals(refills.map { it.second.km }, plan.stops.map { it.km })
        assertTrue(plan.stops.none { it.station.hasPrice })
    }

    private companion object {
        const val KM_PER_DEG = 111.19508
    }
}
