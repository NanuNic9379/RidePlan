package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.RouteInfo
import io.github.nanunic9379.rideplan.route.StationOnRide
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SplitShiftTest {
    private fun at(km: Double) = LatLon(0.0, 10.0 + km / 111.19508)

    private fun ride(km: Double, hours: Double, stopsKm: List<Double> = listOf(0.0, km)) = Ride(
        name = "Modugno - Albino",
        track = (0..(km / 5).toInt()).map { at(it * 5.0) } + at(km),
        stops = stopsKm.mapIndexed { i, k -> Stop("S$i", at(k), Stop.Kind.STOP) },
        source = Ride.Source.PLANNED,
        route = RouteInfo(km, hours * 3600, "it", "2026-12-01", "valhalla"),
    )

    private fun stations(vararg km: Double) = km.map { StationOnRide(FuelStation(at(it), name = "F$it"), it, 0.1) }

    private fun twoDays(r: Ride) = Stages.split(r, SplitSuggestion.capFor(r, 2))

    @Test
    fun reserveBeforeTheEndWithNoStopMovesTheEndEarlier() {
        val r = ride(900.0, 12.0)
        val stages = twoDays(r)
        assertEquals(2, stages.size)
        assertTrue(abs(stages[0].endKm - 450.0) < 1.0)
        // Reserve at 400 km; the only station is at 470: the day cannot end at 450 without a fuel stop.
        val fuel = FuelLegs(stations(470.0), 400.0, 300.0)
        val plan = SplitShift.adjust(stages, listOf(380.0), fuel)
        assertEquals(listOf(380.0), plan.endsKm)
        val note = plan.notes.single() as ShiftNote.FuelMovedEarlier
        assertEquals(1, note.endDay)
        assertEquals(400.0, note.reserveKm)
        assertTrue(plan.endsKm.single() <= note.reserveKm)
        // Without a stop near the reserve point the day ends on the road at the reserve point.
        assertEquals(listOf(400.0), SplitShift.adjust(stages, emptyList(), fuel).endsKm)
        // The reason carries the note.
        val reasons = DayEndReasons.of(stages, emptyList(), emptyList(), 0, shift = plan)
        assertEquals(listOf<ShiftNote>(note), reasons.single().shifts)
        assertTrue(!reasons.single().isEmpty)
    }

    @Test
    fun aFuelStopBeforeTheEndKeepsTheDayAndSaysIt() {
        val stages = twoDays(ride(900.0, 12.0))
        val fuel = FuelLegs(stations(100.0, 390.0, 470.0), 400.0, 300.0)
        val plan = SplitShift.adjust(stages, emptyList(), fuel)
        assertEquals(stages.dropLast(1).map { it.endKm }, plan.endsKm)
        val note = plan.notes.filterIsInstance<ShiftNote.FuelStopAdded>().single()
        assertEquals(390.0, note.stationKm)
        assertEquals("F390.0", note.name)
        assertTrue(plan.notes.none { it is ShiftNote.FuelMovedEarlier })
    }

    @Test
    fun noFuelLayerNoShift() {
        val stages = twoDays(ride(900.0, 12.0))
        assertTrue(SplitShift.adjust(stages).isEmpty)
        // The fuel lasts the whole ride: nothing to move.
        assertTrue(SplitShift.adjust(stages, emptyList(), FuelLegs(stations(100.0), 1000.0, 1000.0)).isEmpty)
    }

    /** Forecast: day 1 afternoon warm everywhere, day 2 cold until 08:59 at km 440, warm after 10:00; km 500 always warm. */
    private fun coldLayer(latest: Int?): ColdLayer {
        val day = 86_400_000L
        val hour = 3_600_000L
        val from = 12 * hour
        val temps = (0..23).map { h ->
            val abs = 12 + h
            when {
                abs < 24 -> 12.0
                abs < 33 -> 1.0
                abs == 33 -> 3.0
                else -> 12.0
            }
        }
        val weather = WeatherModel(
            listOf(
                RoutePointWeather(440_000.0, from, temps),
                RoutePointWeather(500_000.0, from, List(24) { 12.0 }),
            ),
        )
        val time = TimeModel(listOf(TimeModel.Knot(0.0, 0.0), TimeModel.Knot(900_000.0, 12 * 3600.0)), dayStartMinutes = 8 * 60)
        return ColdLayer(weather, time, { d -> (d - 1) * day }, 3.0, latest)
    }

    @Test
    fun coldPassAtTheStartShiftsTheDayStartLater() {
        val stages = twoDays(ride(900.0, 12.0))
        val plan = SplitShift.adjust(stages, emptyList(), cold = coldLayer(latest = null))
        val note = plan.notes.single() as ShiftNote.ColdStartLater
        assertEquals(1, note.endDay)
        assertEquals(2, note.nextDay)
        assertEquals(30, note.delayMinutes)
        assertEquals(8 * 60 + 30, note.newStartMinutes)
        assertEquals(listOf(8 * 60, 8 * 60 + 30), plan.startMinutes)
        assertTrue(note.tempC <= 3.0)
        // The ends stay where they were.
        assertEquals(stages.dropLast(1).map { it.endKm }, plan.endsKm)
    }

    @Test
    fun coldPassMovesThePreviousEndWhenALaterStartDoesNotFitTheDaylight() {
        val stages = twoDays(ride(900.0, 12.0))
        val base = stages[0].endKm
        // Day 2 from the old end takes 6 h: 08:00 -> 14:00; a start 30 min later no longer arrives by 14:10.
        val plan = SplitShift.adjust(stages, listOf(460.0), cold = coldLayer(latest = 14 * 60 + 10))
        val note = plan.notes.single() as ShiftNote.ColdEndMoved
        assertEquals(1, note.endDay)
        assertEquals(base, note.fromKm)
        assertEquals(460.0, note.toKm)
        assertEquals(listOf(460.0), plan.endsKm)
        assertEquals(listOf(8 * 60, 8 * 60), plan.startMinutes)
        val reason = DayEndReasons.of(stages, emptyList(), emptyList(), 0, shift = plan).single()
        assertEquals(listOf<ShiftNote>(note), reason.shifts)
    }

    @Test
    fun coldPassThatCannotBeAvoidedIsKeptAndSaid() {
        val stages = twoDays(ride(900.0, 12.0))
        // No stop and no later start in reach: the end would have to pass the window of the day.
        val plan = SplitShift.adjust(stages, emptyList(), cold = coldLayer(latest = 14 * 60 + 10).let {
            ColdLayer(it.weather, it.timeModel, it.dayMidnightMs, 12.5, 14 * 60 + 10)
        })
        assertNotNull(plan.notes.singleOrNull { it is ShiftNote.ColdKept })
        assertEquals(stages.dropLast(1).map { it.endKm }, plan.endsKm)
    }

    @Test
    fun evaluateCarriesTheShiftAndStaysCompatibleWithoutLayers() {
        val r = ride(900.0, 12.0, listOf(0.0, 420.0, 900.0))
        val plain = assertNotNull(SplitSuggestion.evaluate(r, SplitPrefs(), SplitContext(startMinutes = 8 * 60)))
        assertNull(plain.shift)
        val fuel = FuelLegs(stations(470.0), 400.0, 300.0)
        val shifted = assertNotNull(SplitSuggestion.evaluate(r, SplitPrefs(), SplitContext(startMinutes = 8 * 60, fuel = fuel)))
        val plan = assertNotNull(shifted.shift)
        assertEquals(1, plan.endsKm.size)
        assertTrue(abs(plan.endsKm.single() - 400.0) < 1e-6)
    }
}
