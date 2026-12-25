package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.RidePlanAdvisor
import io.github.nanunic9379.rideplan.route.StationOnRide
import io.github.nanunic9379.rideplan.route.RouteInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every day of a long ride stitched from several legs has its distance (#912). */
class PlanDayKmTest {
    private companion object { const val KM_PER_DEG = 111.19508 }

    private fun at(km: Double) = LatLon(0.0, 10.0 + km / KM_PER_DEG)

    /** Three legs joined at the junctions 1000 and 2000 km: each leg starts on the point where the one before ended. */
    private fun stitched(overnights: Boolean, cap: DayCap? = null): Ride {
        val legs = listOf(0.0..1000.0, 1000.0..2000.0, 2000.0..3000.0)
        val track = legs.flatMap { leg -> generateSequence(leg.start) { it + 10.0 }.takeWhile { it <= leg.endInclusive }.map(::at).toList() }
        val marks = listOf(0.0, 700.0, 1000.0, 1500.0, 2000.0, 2300.0, 3000.0)
        val stops = marks.mapIndexed { i, k ->
            val inner = i != 0 && i != marks.lastIndex
            Stop("Town $i", at(k), Stop.Kind.STOP, overnight = overnights && inner && k in listOf(700.0, 1500.0, 2300.0))
        }
        return Ride(
            name = "A - B", track = track, stops = stops, source = Ride.Source.PLANNED,
            route = RouteInfo(3000.0, 40.0 * 3600, "it", "2026-12-01", "valhalla"), dayCap = cap,
        )
    }

    private fun assertEveryDayHasKm(ride: Ride, days: Int, fuel: Boolean = false) {
        val onRide = (1..300).map { StationOnRide(FuelStation(at(it * 10.0 - 5.0), name = "F$it"), it * 10.0 - 5.0, 0.1) }
        val inputs = PlanInputs(fuel = if (fuel) FuelLegs(onRide, 230.0, 230.0) else null, clock = PlanClock(1_800_000_000_000L, 60))
        val planned = PlanDays.of(ride, inputs)
        assertTrue(planned != null && planned.days.size == days, "days: ${planned?.days?.size}")
        planned.days.forEach { assertTrue(it.km > 1.0 && it.km.isFinite(), "day ${it.day} km ${it.km}") }
        assertEquals(3000.0, planned.days.sumOf { it.km }, 1.0)
        val spans = RidePlanAdvisor.days(ride)
        assertEquals(days, spans.size)
        spans.forEach { assertTrue(it.endKm - it.startKm > 1.0, "span ${it.day}") }
        assertEquals(3000.0, spans.sumOf { it.endKm - it.startKm }, 1.0)
    }

    @Test
    fun daysEndingAtOvernightStopsAllHaveKm() = assertEveryDayHasKm(stitched(overnights = true), 4)

    @Test
    fun daysFromACapAllHaveKm() = assertEveryDayHasKm(stitched(overnights = false, cap = DayCap(DayCap.Unit.KM, 800.0)), 4)

    @Test
    fun daysMovedByTheFuelLayerAllHaveKm() = assertEveryDayHasKm(stitched(overnights = false, cap = DayCap(DayCap.Unit.KM, 800.0)), 4, fuel = true)
}
