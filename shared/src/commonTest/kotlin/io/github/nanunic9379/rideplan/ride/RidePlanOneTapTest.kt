package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.FuelStation
import io.github.nanunic9379.rideplan.route.PricedStation
import io.github.nanunic9379.rideplan.route.RidePlan
import io.github.nanunic9379.rideplan.route.RidePlanAdvisor
import io.github.nanunic9379.rideplan.route.RidePlanApply
import io.github.nanunic9379.rideplan.route.RouteInfo
import io.github.nanunic9379.rideplan.route.StationOnRide
import io.github.nanunic9379.rideplan.route.StationPrice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * One tap on "Add to the ride" (#894), on a ride like the owner's: Modugno to Albino, 1234 km, 7 stops. What the app
 * computes after the tap, on the ride routed again a little longer, must have nothing new to suggest.
 */
class RidePlanOneTapTest {
    private val clock = PlanClock(1_800_000_000_000L, 60)
    private fun at(km: Double, scale: Double = 1.0) = LatLon(0.0, 10.0 + km * scale / KM_PER_DEG)

    /** A straight road of [km] x [scale] with the stops at [stopsKm]; fuel stations every 12 km. */
    private class Road(val km: Double, val scale: Double, val stops: List<Stop>, val stations: List<StationOnRide>)

    private fun road(scale: Double = 1.0, stops: List<Stop>? = stopsOfTheReport, extra: List<Stop> = emptyList()): Road {
        val own = stops ?: stopsOfTheReport
        val stations = (1..100).map { StationOnRide(FuelStation(at(it * 12.0 - 5.0), name = "F$it"), it * 12.0 - 5.0, 0.1) }
        return Road(1234.0, scale, own + extra, stations)
    }

    private fun ride(r: Road, cap: DayCap? = null): Ride = Ride(
        name = "Modugno - Albino",
        track = (0..(r.km / 5).toInt()).map { at(it * 5.0, r.scale) } + at(r.km, r.scale),
        stops = r.stops.map { it },
        source = Ride.Source.PLANNED,
        route = RouteInfo(r.km * r.scale, 17.6 * 3600, "it", "2026-12-01", "valhalla"),
    ).let { if (cap != null) it.copy(dayCap = cap) else it }

    /** What the app derives from a ride: the proposal, the planned days, the fuel plan and whether it offers to add. */
    private class Outcome(val proposal: SplitProposal?, val days: PlannedDays?, val fuel: RidePlan, val offersAdd: Boolean)

    private fun outcome(ride: Ride, scale: Double, legKm: Double, firstKm: Double = legKm, fuelSwitch: Boolean = true): Outcome {
        val onRide = road(scale).stations.map { it.copy(km = it.km * scale, station = FuelStation(at(it.km, scale), name = it.station.name)) }
        val priced = onRide.mapIndexed { i, s -> PricedStation(s, StationPrice(i + 1, s.station.point, 1.9 - (i % 7) * 0.01, "2026-12-01", "Q8"), 0) }
        val inputs = PlanInputs(fuel = FuelLegs(onRide, firstKm, legKm), clock = clock)
        val proposal = rideSplitProposal(ride, SplitPrefs(), inputs)
        val planRide = proposal?.let { ride.copy(dayCap = it.cap) } ?: ride
        val days = PlanDays.of(planRide, inputs)
        val fuel = RidePlanAdvisor.plan(
            stations = priced, days = days?.spans() ?: RidePlanAdvisor.days(planRide), fullLegKm = legKm,
            riderStops = RidePlanAdvisor.riderFuelStops(ride, priced), enabled = fuelSwitch,
        )
        val offers = fuel.suggested.isNotEmpty() || proposal != null || (days != null && days.ride.stops != ride.stops)
        return Outcome(proposal, days, fuel, offers)
    }

    /** The tap, then the road routed again [grow] longer (the stops stay where they are on it). */
    private fun tapThenReroute(grow: Double, leg: Double, stops: List<Stop> = stopsOfTheReport): Ride {
        val before = ride(road(stops = stops))
        val first = outcome(before, 1.0, leg)
        assertTrue(first.offersAdd && first.fuel.suggested.isNotEmpty(), "the ride needs days and fuel stops")
        val withDays = first.days?.let { if (first.proposal != null) PlanDays.committed(it, emptyList()) else it.ride } ?: first.proposal?.let { before.copy(dayCap = it.cap) } ?: before
        val fresh = RidePlanApply.apply(before, withDays, first.fuel.suggested.map { it.station.station })
        // Every stop and the road move the same way on the longer road.
        val longer = Ride(
            name = fresh.name,
            track = (0..(1234 / 5)).map { at(it * 5.0, 1 + grow) } + at(1234.0, 1 + grow),
            stops = fresh.stops.map { it.copy(point = LatLon(it.point.lat, 10.0 + (it.point.lon - 10.0) * (1 + grow))) },
            source = fresh.source, route = RouteInfo(1234.0 * (1 + grow), 17.6 * 3600 * (1 + grow), "it", "2026-12-01", "valhalla"),
            dayCap = fresh.dayCap,
        )
        return longer
    }

    @Test
    fun theTripOfTheReportNeedsDaysAndFuelStops() {
        val first = outcome(ride(road()), 1.0, 230.0)
        assertNotNull(first.proposal)
        assertTrue(first.fuel.suggested.size >= 3, "${first.fuel.suggested.size}")
    }

    @Test
    fun afterTheTapAndAReRouteThereIsNothingNewToSuggest() {
        for (grow in listOf(0.0, 0.03, 0.05)) {
            val after = outcome(tapThenReroute(grow, 230.0), 1 + grow, 230.0)
            assertEquals(null, after.proposal, "days again at +$grow")
            assertTrue(after.fuel.suggested.isEmpty(), "fuel again at +$grow: ${after.fuel.suggested.map { it.km }} all=${after.fuel.stops.map { it.km to it.kept }} days=${after.fuel.days.map { it.startKm to it.endKm }}")
            assertTrue(!after.offersAdd, "an Add offer at +$grow")
        }
    }

    @Test
    fun aRideWithOnlyItsEndsHasNothingNewAfterTheTapEither() {
        for (grow in listOf(0.0, 0.02, 0.05)) {
            val after = outcome(tapThenReroute(grow, 230.0, bareStops), 1 + grow, 230.0)
            assertEquals(null, after.proposal, "days again at +$grow")
            assertTrue(after.fuel.suggested.isEmpty(), "fuel again at +$grow: ${after.fuel.suggested.map { it.km }} all=${after.fuel.stops.map { it.km to it.kept }} days=${after.fuel.days.map { it.startKm to it.endKm }}")
            assertTrue(!after.offersAdd, "an Add offer at +$grow")
        }
    }

    @Test
    fun aSmallerTankIsANewNeed() {
        val longer = tapThenReroute(0.03, 230.0)
        assertTrue(outcome(longer, 1.03, 230.0).fuel.suggested.isEmpty())
        // The same ride with a bike that goes half as far: the fuel stops added are not enough any more.
        val smaller = outcome(longer, 1.03, 120.0)
        assertTrue(smaller.fuel.suggested.isNotEmpty() && smaller.offersAdd)
    }

    private val stopsOfTheReport = listOf(0.0, 150.0, 400.0, 620.0, 800.0, 1000.0, 1234.0).mapIndexed { i, k -> Stop("S$i", at(k), Stop.Kind.STOP) }
    private val bareStops = listOf(0.0, 1234.0).mapIndexed { i, k -> Stop("S$i", at(k), Stop.Kind.STOP) }

    private companion object { const val KM_PER_DEG = 111.19508 }
}
