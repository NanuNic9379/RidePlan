package io.github.nanunic9379.rideplan.ride

/**
 * The "Long for one day" proposal of the Ride plan card, from the split engine ([SplitSuggestion]) with the layers of
 * the ride day (#829): the start and pauses of the [Timetable], the sunset of [SolarTimes] mid-ride, the rider's pace,
 * the towns along the road and the fuel and cold shifts. Reads the phone's clock through [PlanInputs.clock], so it
 * lives here and not in the pure engine. Null when there is nothing to propose.
 */
internal fun rideSplitProposal(ride: Ride, prefs: SplitPrefs, inputs: PlanInputs): SplitProposal? {
    if (!prefs.enabled || ride.line.size < 2) return null
    return SplitSuggestion.evaluate(ride, prefs, planContext(ride, inputs))
}
