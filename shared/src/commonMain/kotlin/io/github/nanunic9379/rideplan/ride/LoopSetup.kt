package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.Units
import io.github.nanunic9379.rideplan.profile.of
import io.github.nanunic9379.rideplan.route.LoopCandidate
import io.github.nanunic9379.rideplan.route.LoopOutcome
import io.github.nanunic9379.rideplan.route.LoopTarget
import kotlin.math.roundToInt

/**
 * The loop generator while planning (#168): what the rider asks for and where the search is.
 * Lengths are kept in km; the slider shows the rider's own unit ([sliderRange]).
 */
data class LoopSetup(
    val byTime: Boolean = false,
    val km: Double = DEFAULT_KM,
    val minutes: Int = DEFAULT_MINUTES,
    /** Degrees every direction is turned by, see [turned]. */
    val turn: Double = 0.0,
    val phase: Phase = Phase.Setup,
) {
    sealed interface Phase {
        data object Setup : Phase

        /** [done]: engine calls so far, out of [io.github.nanunic9379.rideplan.route.LoopSearch.MAX_ATTEMPTS]. */
        data class Searching(val done: Int = 0) : Phase

        /** The loops found from [start]; [selected] is drawn on top and saved with "Use this loop". */
        data class Found(val start: LatLon, val loops: List<LoopCandidate>, val selected: Int = 0) : Phase {
            val chosen: LoopCandidate? get() = loops.getOrNull(selected)
        }

        data object NotCovered : Phase

        data object NoRoute : Phase
    }

    val target: LoopTarget get() = if (byTime) LoopTarget.Duration(minutes.toDouble()) else LoopTarget.Distance(km)

    val searching: Boolean get() = phase is Phase.Searching

    /** The loops found, or none (also when the search found loops from another start). */
    fun found(start: LatLon?): Phase.Found? = (phase as? Phase.Found)?.takeIf { it.start == start }

    fun withOutcome(start: LatLon, outcome: LoopOutcome): LoopSetup = copy(
        phase = when (outcome) {
            is LoopOutcome.Found -> Phase.Found(start, outcome.loops)
            LoopOutcome.NotCovered -> Phase.NotCovered
            LoopOutcome.NoRoute -> Phase.NoRoute
        },
    )

    /** The length changed: earlier results no longer answer it. */
    fun withKm(value: Double): LoopSetup = copy(km = value.coerceIn(MIN_KM, MAX_KM), phase = Phase.Setup)

    fun withMinutes(value: Int): LoopSetup = copy(minutes = value.coerceIn(MIN_MINUTES, MAX_MINUTES), phase = Phase.Setup)

    fun withByTime(value: Boolean): LoopSetup = if (value == byTime) this else copy(byTime = value, phase = Phase.Setup)

    fun withSelected(index: Int): LoopSetup {
        val found = phase as? Phase.Found ?: return this
        return if (index !in found.loops.indices) this else copy(phase = found.copy(selected = index))
    }

    /** "Other loops": the circles move to the directions between the ones just tried. */
    fun turned(): LoopSetup = copy(turn = (turn + TURN_STEP) % 360)

    /** Back to the form, e.g. after the start moved or the riding mode changed. */
    fun reset(): LoopSetup = if (phase == Phase.Setup) this else copy(phase = Phase.Setup)

    companion object {
        const val DEFAULT_KM = 150.0
        /** Bounds of any length asked, in km: the slider ends in either unit fit inside. */
        const val MIN_KM = 15.0
        const val MAX_KM = 410.0
        const val DEFAULT_MINUTES = 180
        const val MIN_MINUTES = 30
        const val MAX_MINUTES = 480
        const val MINUTES_STEP = 15

        /** Half the angle between two of the three directions: "Other loops" lands in between. */
        const val TURN_STEP = 60.0

        /** The length slider in the rider's unit: range and step, km 20–400 by 10, miles 10–250 by 5. */
        fun sliderRange(units: Units): Triple<Double, Double, Double> =
            if (units == Units.MILES) Triple(10.0, 250.0, 5.0) else Triple(20.0, 400.0, 10.0)

        /** The km of a slider position in [units], rounded to the slider's step. */
        fun kmFromSlider(value: Double, units: Units): Double {
            val (min, max, step) = sliderRange(units)
            val stepped = (min + ((value - min) / step).roundToInt() * step).coerceIn(min, max)
            return stepped / units.of(1.0)
        }

        /** Where [km] sits on the slider in [units]. */
        fun sliderFromKm(km: Double, units: Units): Double {
            val (min, max, _) = sliderRange(units)
            return units.of(km).coerceIn(min, max)
        }

        /** Minutes of a time slider position, by quarters of an hour. */
        fun minutesFromSlider(value: Float): Int =
            ((value / MINUTES_STEP).roundToInt() * MINUTES_STEP).coerceIn(MIN_MINUTES, MAX_MINUTES)
    }
}
