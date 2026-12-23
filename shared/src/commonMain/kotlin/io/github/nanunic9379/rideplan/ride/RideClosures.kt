package io.github.nanunic9379.rideplan.ride

import androidx.compose.runtime.Composable
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.closure_closed
import io.github.nanunic9379.rideplan.resources.closure_partly_period
import io.github.nanunic9379.rideplan.resources.closure_unknown
import io.github.nanunic9379.rideplan.resources.closure_unnamed
import io.github.nanunic9379.rideplan.route.ClosedOn
import io.github.nanunic9379.rideplan.route.ClosureOnRide
import io.github.nanunic9379.rideplan.route.ClosureRule
import io.github.nanunic9379.rideplan.route.MonthDay
import io.github.nanunic9379.rideplan.route.TrackClosures
import org.jetbrains.compose.resources.stringResource

/** A closure found on the ride and what the ride's day(s) make of it. */
class ClosureVerdict(val closure: ClosureOnRide, val status: ClosedOn) {
    /** Closed, or closed at some hours, on a day the ride is on it. */
    val applies: Boolean get() = status == ClosedOn.CLOSED || status == ClosedOn.PART_OF_DAY
}

/**
 * The one answer to "which closures apply to this ride": the Things to know card, the road-notes
 * section and the track-ban block all read it. Every day of a multi-day ride counts (the days are
 * the ones [DayPlan.of] builds, from [Stages.split]), not just the first.
 */
object RideClosures {
    /** The verdict of each closure of [found] for the ride that starts on [first] with days at [dayStartsKm]. */
    fun forRide(found: List<ClosureOnRide>, first: MonthDay, dayStartsKm: List<Double> = listOf(0.0)): List<ClosureVerdict> =
        found.map { ClosureVerdict(it, TrackClosures.statusOn(it, first, dayStartsKm)) }

    fun forRide(found: List<ClosureOnRide>, ride: Ride): List<ClosureVerdict> =
        forRide(found, rideMonthDay(ride), rideDayStarts(ride))

    /** The closures that apply on a day of the ride. */
    fun applying(verdicts: List<ClosureVerdict>): List<ClosureOnRide> = verdicts.filter { it.applies }.map { it.closure }
}

/** The one sentence about a closure, for the sheet card, the notes section and the track block. */
@Composable
internal fun closureSentence(c: ClosureOnRide, language: String): String {
    val name = c.closure.name(language) ?: stringResource(Res.string.closure_unnamed)
    val rule = c.rule
    return when {
        rule is ClosureRule.Seasonal && rule.closed.isNotEmpty() -> stringResource(Res.string.closure_closed, name, periodsText(rule.closed))
        rule is ClosureRule.Seasonal && rule.partly.isNotEmpty() -> stringResource(Res.string.closure_partly_period, name, periodsText(rule.partly))
        else -> stringResource(Res.string.closure_unknown, name)
    }
}
