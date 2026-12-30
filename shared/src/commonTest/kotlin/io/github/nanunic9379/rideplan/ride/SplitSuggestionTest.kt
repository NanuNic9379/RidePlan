package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.RouteInfo
import io.github.nanunic9379.rideplan.route.StationOnRide
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SplitSuggestionTest {
    private fun at(km: Double) = LatLon(0.0, 10.0 + km / KM_PER_DEG)

    /** A straight road of [km] that takes [hours] on the map, with stops at [stopsKm] (start and finish included). */
    private fun ride(
        km: Double,
        hours: Double,
        stopsKm: List<Double> = listOf(0.0, km),
        overnight: Set<Int> = emptySet(),
        cap: DayCap? = null,
    ) = Ride(
        name = "Modugno - Albino",
        track = (0..(km / 5).toInt()).map { at(it * 5.0) } + at(km),
        stops = stopsKm.mapIndexed { i, k -> Stop("S$i", at(k), Stop.Kind.STOP, overnight = i in overnight) },
        source = Ride.Source.PLANNED,
        route = RouteInfo(km, hours * 3600, "it", "2026-12-01", "valhalla"),
        dayCap = cap,
    )

    private val on = SplitPrefs()
    private val noSun = SplitContext(startMinutes = 9 * 60)

    @Test
    fun thresholdEdges() {
        assertNull(SplitSuggestion.evaluate(ride(500.0, 6.9), on, noSun))
        assertNull(SplitSuggestion.evaluate(ride(500.0, 7.0), on, noSun))
        val p = assertNotNull(SplitSuggestion.evaluate(ride(500.0, 7.1), on, noSun))
        assertEquals(2, p.days)
        assertTrue(p.byTime)
        assertFalse(p.bySunset)
    }

    @Test
    fun modugnoAlbinoIsThreeDaysOfAboutFiveHours() {
        val r = ride(1214.0, 15 + 47 / 60.0)
        val p = assertNotNull(SplitSuggestion.evaluate(r, on, noSun))
        assertEquals(3, p.days)
        assertTrue(abs(p.daySeconds - (15 * 3600 + 47 * 60) / 3.0) < 1)
        // The cap is the existing splitter's: the same days come out of Stages.
        assertEquals(DayCap.Unit.HOURS, p.cap.unit)
        assertEquals(3, Stages.split(r.copy(dayCap = p.cap)).size)
    }

    @Test
    fun winterSunsetAddsADay() {
        // 20 h at 7 h a day is 3 days; with only 6 h of daylight to ride (09:00 to 15:45 minus the margin) it is 4.
        val r = ride(1500.0, 20.0)
        assertEquals(3, SplitSuggestion.evaluate(r, on, noSun)!!.days)
        val winter = SplitContext(startMinutes = 9 * 60, sunsetMinutes = 15 * 60 + 45, month = 1)
        val p = assertNotNull(SplitSuggestion.evaluate(r, on, winter))
        assertEquals(4, p.days)
        assertTrue(p.bySunset)
    }

    @Test
    fun sunsetAloneAsksForAShortRide() {
        // 6 h is under the threshold, but leaving at 12:00 in January the day ends after dark.
        val ctx = SplitContext(startMinutes = 12 * 60, sunsetMinutes = 16 * 60 + 45, month = 1)
        val p = assertNotNull(SplitSuggestion.evaluate(ride(400.0, 6.0), on, ctx))
        assertFalse(p.byTime)
        assertTrue(p.bySunset)
        assertTrue(p.days >= 2)
    }

    @Test
    fun pausesOfTheTimeModelCount() {
        // 6.5 h of riding ends at 15:30 from 09:00; with 90 min of pauses it ends at 17:00, past 16:45 minus 45 min.
        val r = ride(400.0, 6.5)
        assertNull(SplitSuggestion.evaluate(r, on, SplitContext(startMinutes = 9 * 60, sunsetMinutes = 16 * 60 + 45)))
        assertNotNull(SplitSuggestion.evaluate(r, on, SplitContext(startMinutes = 9 * 60, pauseMinutes = 90, sunsetMinutes = 16 * 60 + 45)))
    }

    @Test
    fun missingPaceHistoryUsesTheMap() {
        val r = ride(500.0, 6.8)
        assertNull(SplitSuggestion.evaluate(r, on, noSun))
        // 6 % slower than the map: 7.2 h, long for one day.
        val p = assertNotNull(SplitSuggestion.evaluate(r, on, noSun.copy(paceFactor = 1.06)))
        assertTrue(abs(p.ridingSeconds - 6.8 * 3600 * 1.06) < 1)
        // A broken factor falls back to the map.
        assertNull(SplitSuggestion.evaluate(r, on, noSun.copy(paceFactor = Double.NaN)))
    }

    @Test
    fun noCardWhenDaysAreAlreadyThere() {
        assertNull(SplitSuggestion.evaluate(ride(1000.0, 14.0, listOf(0.0, 500.0, 1000.0), overnight = setOf(1)), on, noSun))
        assertNull(SplitSuggestion.evaluate(ride(1000.0, 14.0, cap = DayCap.DEFAULT_HOURS), on, noSun))
    }

    @Test
    fun switchOffAndKeepOneDay() {
        val r = ride(1000.0, 14.0)
        assertNull(SplitSuggestion.evaluate(r, on.copy(enabled = false), noSun))
        assertNull(SplitSuggestion.evaluate(r, on.copy(keptRoutes = setOf(SplitSuggestion.routeKey(r))), noSun))
        // A much longer road is a new decision.
        assertNotNull(SplitSuggestion.evaluate(ride(1100.0, 15.0), on.copy(keptRoutes = setOf(SplitSuggestion.routeKey(r))), noSun))
    }

    @Test
    fun thresholdComesFromSettingsInRange() {
        assertEquals(4.0, SplitSuggestion.threshold(1.0))
        assertEquals(10.0, SplitSuggestion.threshold(12.0))
        assertEquals(6.5, SplitSuggestion.threshold(6.4))
        assertNull(SplitSuggestion.evaluate(ride(500.0, 9.0), on.copy(thresholdHours = 9.5), noSun))
        assertNotNull(SplitSuggestion.evaluate(ride(500.0, 9.0), on.copy(thresholdHours = 8.0), noSun))
    }

    @Test
    fun keptRoutesStayBounded() {
        var kept = emptyList<String>()
        repeat(SplitSuggestion.MAX_KEPT + 10) { kept = SplitSuggestion.keep(kept, "r$it") }
        assertEquals(SplitSuggestion.MAX_KEPT, kept.size)
        assertEquals("r${SplitSuggestion.MAX_KEPT + 9}", kept.last())
        assertEquals(listOf("a", "b"), SplitSuggestion.keep(listOf("b", "a"), "b"))
    }

    /** The reported ride: Barletta to the far east, 12,051 km in 142 h 52, two stops on the way. */
    private fun farEast() = ride(12051.0, 142.0 + 52.0 / 60, listOf(0.0, 2000.0, 7000.0, 12051.0))

    private fun days(r: Ride, p: SplitProposal) = Stages.split(r, p.cap)

    @Test
    fun aRideOfManyDaysIsStillSplit() {
        val r = farEast()
        val p = assertNotNull(SplitSuggestion.evaluate(r, on, noSun))
        assertTrue(p.days >= 21, "${p.days}")
        val stages = days(r, p)
        assertEquals(p.days, stages.size)
        stages.forEach { assertTrue(it.seconds <= 7 * 3600 * 1.02, "day ${it.day}: ${it.seconds / 3600} h") }
    }

    @Test
    fun shortWinterDaysMakeMoreDaysThatEndInTheLight() {
        val r = farEast()
        val p = assertNotNull(SplitSuggestion.evaluate(r, on, SplitContext(startMinutes = 9 * 60, sunsetMinutes = 15 * 60 + 45)))
        assertTrue(p.days in 24..Stages.MAX_DAYS, "${p.days}")
        assertTrue(p.bySunset && p.endsInLight)
        days(r, p).forEach { assertTrue(9 * 60 + it.seconds / 60 <= 15 * 60 + 1, "day ${it.day}") }
    }

    @Test
    fun whenNoNumberOfDaysEndsInTheLightTheHoursDecide() {
        // Two hours of light and three hours of pauses a day: 60 days are still too few.
        val ctx = SplitContext(startMinutes = 9 * 60, pauseMinutes = 180 * 60, sunsetMinutes = 11 * 60 + 45)
        val p = assertNotNull(SplitSuggestion.evaluate(farEast(), on, ctx))
        assertEquals(21, p.days)
        assertFalse(p.endsInLight)
    }

    @Test
    fun aRideThatFitsOneDayIsNotCutForASunsetNoSplitCanMeet() {
        val ctx = SplitContext(startMinutes = 9 * 60, pauseMinutes = 200 * 60, sunsetMinutes = 11 * 60 + 45)
        assertNull(SplitSuggestion.evaluate(ride(300.0, 5.0), on, ctx))
    }

    @Test
    fun anUnknownSunsetPromisesNoLight() {
        assertFalse(assertNotNull(SplitSuggestion.evaluate(ride(1000.0, 14.0), on, noSun)).endsInLight)
    }

    @Test
    fun aRideOverTheLimitGetsAllTheDaysThereAre() {
        // 700 h at 7 h a day would be 100 days.
        val stops = listOf(0.0) + (1..40).map { it * 430.0 } + 18000.0
        val r = ride(18000.0, 700.0, stops)
        val p = assertNotNull(SplitSuggestion.evaluate(r, on, SplitContext(startMinutes = 9 * 60, sunsetMinutes = 20 * 60)))
        val stages = days(r, p)
        assertTrue(p.days in 45..Stages.MAX_DAYS, "${p.days}")
        assertEquals(p.days, stages.size)
        assertFalse(p.endsInLight)
        // No day takes what is left over: each is within the cap.
        stages.forEach { assertTrue(it.seconds <= p.cap.value * 3600 * 1.001, "day ${it.day}: ${it.seconds / 3600} h") }
        assertTrue(p.cap.value <= 700.0 / 60 * 1.36, "${p.cap.value}")
    }

    @Test
    fun dayOptionsStopAtTheSplitterLimit() {
        assertEquals(listOf(20, 21, 22), SplitSuggestion.dayOptions(21))
        assertEquals(listOf(58, 59, 60), SplitSuggestion.dayOptions(59))
        assertEquals(listOf(58, 59, 60), SplitSuggestion.dayOptions(Stages.MAX_DAYS))
    }

    @Test
    fun dayOptionsAroundTheSuggestion() {
        assertEquals(listOf(2, 3, 4), SplitSuggestion.dayOptions(3))
        assertEquals(listOf(2, 3, 4), SplitSuggestion.dayOptions(2))
        assertEquals(listOf(4, 5, 6), SplitSuggestion.dayOptions(5))
    }

    @Test
    fun fuelReserveIsTheReasonBeforeTheEnd() {
        val r = ride(900.0, 12.0)
        val stages = Stages.split(r, SplitSuggestion.capFor(r, 2))
        assertEquals(2, stages.size)
        val stations = listOf(100.0, 300.0, 420.0, 470.0, 520.0, 700.0).map { km ->
            StationOnRide(FuelStation(at(km), name = "F$km"), km, 0.1)
        }
        // Full tank 300 km to the reserve: reserve at 300 (fill at 300), then at 600 > end 450 of day 1.
        // With 430 km: reserve at 430 inside day 1, filled at 420; next morning's first station 20 km after the start.
        val reasons = DayEndReasons.of(stages, emptyList(), emptyList(), 0, FuelLegs(stations, 430.0, 300.0))
        val fuel = assertNotNull(reasons.single().fuel)
        assertEquals(420.0, fuel.fillKm)
        assertEquals("F420.0", fuel.fillName)
        assertTrue(abs(fuel.reserveBeforeEndKm - (stages[0].endKm - 430.0)) < 1e-6)
        assertTrue(abs(fuel.nextFuelKm!! - (470.0 - stages[0].endKm)) < 1e-6)
        // Without a fuel layer nothing is said about fuel.
        assertNull(DayEndReasons.of(stages, emptyList(), emptyList(), 0).single().fuel)
    }

    @Test
    fun coldPassAtTheStartOfTheNextDay() {
        val r = ride(800.0, 11.0, listOf(0.0, 500.0, 800.0))
        val stages = Stages.split(r, SplitSuggestion.capFor(r, 2))
        val plans = DayPlan.of(r.copy(dayCap = SplitSuggestion.capFor(r, 2)), Timetable.of(r.copy(dayCap = SplitSuggestion.capFor(r, 2))))
        assertEquals(2, plans.size)
        val midnight = 0L
        val forecast = listOf(StopWeather(1, midnight + 86_400_000L + 8 * 3_600_000L, 2.0))
        val verdicts = DayVerdicts.of(plans, r.stops, midnight, 0, 0, forecast, WarnThresholds.of(5, 0))
        val stopKm = listOf(0.0, 500.0, 800.0)
        val cold = assertNotNull(DayEndReasons.of(stages, verdicts, stopKm, 0).single().cold)
        assertEquals(2, cold.nextDay)
        assertEquals(1, cold.stop)
        assertEquals(2.0, cold.tempC)
        assertEquals(8 * 60, cold.forecastMinutes)
        assertTrue(abs(cold.kmAfterStart - (500.0 - stages[1].startKm)) < 1e-6)
    }

    @Test
    fun aMarginThatWasNotKeptIsNoReason() {
        val base = ride(800.0, 11.0)
        val first = base.stops.first().copy(plan = StopPlan(time = 8 * 60))
        val r = base.copy(stops = listOf(first) + base.stops.drop(1))
        val cap = SplitSuggestion.capFor(r, 2)
        val stages = Stages.split(r, cap)
        val plans = DayPlan.of(r.copy(dayCap = cap), Timetable.of(r.copy(dayCap = cap)))
        val verdicts = DayVerdicts.of(plans, r.stops, 0L, 0, 0, emptyList(), WarnThresholds.of(5, 0))
        val margin = assertNotNull(DayEndReasons.of(stages, verdicts, emptyList(), 0, minMarginMinutes = 0).single().daylight).marginMinutes
        assertNull(DayEndReasons.of(stages, verdicts, emptyList(), 0, minMarginMinutes = margin + 1).single().daylight)
    }

    /** The quick search of the leg lengths finds the point a full look finds. */
    @Test
    fun nearestPointSkipsOnlyFartherPoints() {
        val line = (0..3000).map { LatLon(45.0 + 2.0 * kotlin.math.sin(it / 90.0), 10.0 + it * 0.03) }
        val geo = Polyline(line)
        for ((i, from) in listOf(0 to 0, 700 to 0, 1500 to 1200, 200 to 900, 3000 to 0)) {
            val p = LatLon(line[i].lat + 0.4, line[i].lon + 0.2)
            val full = (from..line.lastIndex).minByOrNull { distanceKm(line[it], p) }
            assertEquals(full, geo.nearestPoint(p, from))
        }
    }

    @Test
    fun paceReasonOnlyWithHistory() {
        val r = ride(800.0, 11.0)
        val stages = Stages.split(r, SplitSuggestion.capFor(r, 2))
        assertNull(DayEndReasons.of(stages, emptyList(), emptyList(), 0).single().pace)
        val pace = assertNotNull(DayEndReasons.of(stages, emptyList(), emptyList(), 0, paceFactor = 1.06).single().pace)
        assertEquals(6, pace.percent)
        assertTrue(abs(pace.seconds - stages[0].seconds * 1.06) < 1e-6)
    }

    @Test
    fun movingTheEndUsesTheOvernightMachinery() {
        val stopKm = listOf(0.0, 400.0, 480.0, 900.0)
        val r = ride(900.0, 12.0, stopKm).let { it.copy(dayCap = SplitSuggestion.capFor(it, 2)) }
        val stages = Stages.split(r)
        assertEquals(2, stages.size)
        // Ending at 400 km would leave 500 km for one day: the cap widens and day 1 ends at 480 km.
        assertEquals(2, stages[0].endStop)
        val c = DayMoves.candidates(r, stages, 1, stopKm)
        assertEquals(listOf(1, 2), c.map { it.index })
        assertTrue(c.first { it.index == 2 }.current)
        // Earlier: the day moves, the ride stays two days.
        val moved = DayMoves.moved(r, stages, 1, c.first { it.index == 1 })
        assertTrue(moved.stops[1].overnight)
        val again = Stages.split(moved)
        assertEquals(2, again.size)
        assertEquals(1, again[0].endStop)
        // The last day ends at the finish: nothing to move.
        assertTrue(DayMoves.candidates(r, stages, 2, stopKm).isEmpty())
    }

    private companion object {
        const val KM_PER_DEG = 111.19508
    }
}
