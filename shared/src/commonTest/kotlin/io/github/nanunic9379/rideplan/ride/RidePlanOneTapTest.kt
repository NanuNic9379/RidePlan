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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * One tap on "Add to the ride" (#894), on a long ride: 1234 km, 7 stops. What the app computes after the tap, on the
 * ride routed again a little longer, must have nothing new to suggest.
 */
class RidePlanOneTapTest {
    private val clock = PlanClock(1_800_000_000_000L, 60)
    private fun at(km: Double, scale: Double = 1.0) = LatLon(0.0, 10.0 + km * scale / KM_PER_DEG)
    private val placeholder = { d: Int -> "End of day $d" }

    private fun stationsOnRoad(scale: Double) = (1..100).map {
        val km = it * 12.0 - 5.0
        StationOnRide(FuelStation(at(km, scale), name = "F$it"), km * scale, 0.1)
    }

    private fun ride(stops: List<Stop>, scale: Double = 1.0, cap: DayCap? = null) = Ride(
        name = "A - B",
        track = (0..(1234 / 5)).map { at(it * 5.0, scale) } + at(1234.0, scale),
        stops = stops,
        source = Ride.Source.PLANNED,
        route = RouteInfo(1234.0 * scale, 17.6 * 3600 * scale, "it", "2026-12-01", "valhalla"),
        dayCap = cap,
    )

    /** What the app derives from a ride: the proposal, the planned days, the fuel plan and whether it offers to add. */
    private class Outcome(val proposal: SplitProposal?, val days: PlannedDays?, val fuel: RidePlan, val offersAdd: Boolean)

    private fun outcome(ride: Ride, scale: Double, legKm: Double, reserveKm: Double = 40.0, splitOn: Boolean = true): Outcome {
        val onRide = stationsOnRoad(scale)
        val priced = onRide.mapIndexed { i, s -> PricedStation(s, StationPrice(i + 1, s.station.point, 1.9 - (i % 7) * 0.01, "2026-12-01", "Q8"), 0) }
        val inputs = PlanInputs(fuel = FuelLegs(onRide, legKm, legKm), clock = clock)
        val proposal = rideSplitProposal(ride, SplitPrefs(enabled = splitOn), inputs)
        val planRide = proposal?.let { ride.copy(dayCap = it.cap) } ?: ride
        val days = PlanDays.of(planRide, inputs)
        val fuel = RidePlanAdvisor.plan(
            stations = priced, days = days?.spans() ?: RidePlanAdvisor.days(planRide), fullLegKm = legKm,
            riderStops = RidePlanAdvisor.riderFuelStops(ride, priced), reserveZoneKm = reserveKm,
        )
        val offers = fuel.suggested.isNotEmpty() || proposal != null || (days != null && days.ride.stops != ride.stops)
        return Outcome(proposal, days, fuel, offers)
    }

    /** The tap, as the app does it. */
    private fun tap(before: Ride, leg: Double, splitOn: Boolean = true, plannedLost: Boolean = false): Ride {
        val first = outcome(before, 1.0, leg, splitOn = splitOn)
        assertTrue(first.offersAdd && first.fuel.suggested.isNotEmpty(), "the ride needs fuel stops")
        val withDays = PlanDays.forTap(before, first.days.takeUnless { plannedLost }, first.proposal?.cap, first.fuel.suggested.isNotEmpty(), emptyList(), placeholder)
        return RidePlanApply.apply(before, withDays, first.fuel.suggested.map { it.station.station })
    }

    /** The ride routed again [grow] longer: every stop and the road move the same way. */
    private fun reroute(fresh: Ride, grow: Double): Ride = fresh.copy(
        track = (0..(1234 / 5)).map { at(it * 5.0, 1 + grow) } + at(1234.0, 1 + grow),
        stops = fresh.stops.map { it.copy(point = LatLon(it.point.lat, 10.0 + (it.point.lon - 10.0) * (1 + grow))) },
        route = RouteInfo(1234.0 * (1 + grow), 17.6 * 3600 * (1 + grow), "it", "2026-12-01", "valhalla"),
    )

    private fun assertNothingNew(after: Outcome, what: String) {
        assertNull(after.proposal, "days again $what")
        assertTrue(after.fuel.suggested.isEmpty(), "fuel again $what: ${after.fuel.suggested.map { it.km }} all=${after.fuel.stops.map { it.km to it.kept }} days=${after.fuel.days.map { it.startKm to it.endKm }}")
        assertTrue(!after.offersAdd, "an Add offer $what")
    }

    private val reportStops = listOf(0.0, 150.0, 400.0, 620.0, 800.0, 1000.0, 1234.0).mapIndexed { i, k -> Stop("S$i", at(k)) }
    private val bareStops = listOf(0.0, 1234.0).mapIndexed { i, k -> Stop("S$i", at(k)) }

    @Test
    fun theLongRideNeedsDaysAndFuelStops() {
        val first = outcome(ride(reportStops), 1.0, 230.0)
        assertNotNull(first.proposal)
        assertTrue(first.fuel.suggested.size >= 3, "${first.fuel.suggested.size}")
    }

    @Test
    fun afterTheTapAndAReRouteThereIsNothingNewToSuggest() {
        for (stops in listOf(reportStops, bareStops)) {
            val fresh = tap(ride(stops), 230.0)
            for (grow in listOf(0.0, 0.03, 0.05, 0.07, 0.10)) assertNothingNew(outcome(reroute(fresh, grow), 1 + grow, 230.0), "at +$grow, ${stops.size} stops")
        }
    }

    @Test
    fun aRiderCapIsWrittenAsOvernightsWhenTheTapAddsFuelStops() {
        val base = ride(bareStops)
        val own = ride(bareStops, cap = SplitSuggestion.capFor(base, 3))
        val fresh = tap(own, 230.0, splitOn = false)
        assertNull(fresh.dayCap)
        assertTrue(Stages.overnightIndices(fresh).size >= 2)
        for (grow in listOf(0.0, 0.03, 0.10)) assertNothingNew(outcome(reroute(fresh, grow), 1 + grow, 230.0, splitOn = false), "at +$grow")
    }

    @Test
    fun withoutPlannedDaysAProposalIsStillWrittenAsOvernights() {
        val fresh = tap(ride(bareStops), 230.0, plannedLost = true)
        assertNull(fresh.dayCap)
        assertTrue(Stages.overnightIndices(fresh).size >= 2)
        assertNothingNew(outcome(reroute(fresh, 0.03), 1.03, 230.0), "at +0.03")
    }

    @Test
    fun aDayEndWithNoTownGetsAName() {
        val fresh = tap(ride(bareStops), 230.0)
        val ends = fresh.stops.filter { it.overnight }
        assertTrue(ends.isNotEmpty())
        assertTrue(ends.all { !it.name.isNullOrBlank() })
        assertTrue(ends.any { it.name!!.startsWith("End of day") })
    }

    @Test
    fun aSmallerTankIsANewNeed() {
        val fresh = reroute(tap(ride(reportStops), 230.0), 0.03)
        assertTrue(outcome(fresh, 1.03, 230.0).fuel.suggested.isEmpty())
        // A bike that goes half as far: the fuel stops added are not enough any more.
        val smaller = outcome(fresh, 1.03, 120.0)
        assertTrue(smaller.fuel.suggested.isNotEmpty() && smaller.offersAdd)
    }

    private companion object { const val KM_PER_DEG = 111.19508 }
}
