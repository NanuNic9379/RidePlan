package io.github.nanunic9379.rideplan.ride

/**
 * The days of the Ride plan of [ride]: the "Long for one day" [proposal] and the days as the plan shows them,
 * [planned], of [planRide] (the ride with the proposed cap, else the ride itself).
 */
internal class RideDaysPlan(val ride: Ride, val planRide: Ride, val proposal: SplitProposal?, val planned: PlannedDays?)

/**
 * The split engine ([SplitSuggestion]) with the layers of the ride day (#829): the start and pauses of the [Timetable],
 * the sunset of [SolarTimes], the rider's pace, the towns along the road and the fuel and cold shifts. Reads the phone's
 * clock through [PlanInputs.clock], so it lives here and not in the pure engine. Slow on a very long road: not for the
 * main thread.
 */
internal fun rideDaysPlan(ride: Ride, prefs: SplitPrefs?, inputs: PlanInputs): RideDaysPlan {
    val proposal = prefs?.takeIf { it.enabled && ride.line.size >= 2 && !ride.straightLines }
        ?.let { SplitSuggestion.evaluate(ride, it, planContext(ride, inputs)) }
    val planRide = proposal?.let { ride.copy(dayCap = it.cap) } ?: ride
    val planned = PlanDays.of(planRide, inputs)
    // What the card says about the light is what the days of the plan say.
    return RideDaysPlan(ride, planRide, proposal?.copy(endsInLight = planned?.endsInLight == true), planned)
}
