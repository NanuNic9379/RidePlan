package io.github.nanunic9379.rideplan.ride

import androidx.compose.runtime.Composable
import io.github.nanunic9379.rideplan.resources.Res
import io.github.nanunic9379.rideplan.resources.detail_stop_n
import io.github.nanunic9379.rideplan.resources.fuel_stop_n
import io.github.nanunic9379.rideplan.resources.ride_fuel_stops
import io.github.nanunic9379.rideplan.resources.ride_stops
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What a stop is called on the map and in the lists (#987): a [number] for a place the rider chose, a [letter] for a
 * fuel stop. Fuel stops are not counted in the numbers. Exactly one of the two is set.
 */
data class StopTag(val number: Int?, val letter: String?) {
    val text: String get() = letter ?: number.toString()
}

/** A stop only to fill up. The start and the finish of a ride keep their number whatever is done there: see [stopTags]. */
val Stop.isFuel: Boolean get() = plan?.purpose == StopPlan.Purpose.FUEL

object StopTags {
    /** The letter of the fuel stop at [position] (0 = first): A to Z, then AA, AB and so on. */
    fun letter(position: Int): String =
        if (position < 26) ('A' + position).toString() else letter(position / 26 - 1) + ('A' + position % 26)

    /**
     * What the sign of each stop says when the stops are at [points]: numbered stops at the same place share one sign
     * ("1·5" where a loop starts and ends), as one would cover the other at every zoom.
     */
    fun signs(points: List<LatLon>, tags: List<StopTag>): List<String> = tags.indices.map { i ->
        if (tags[i].number == null) return@map tags[i].text
        tags.indices.filter { tags[it].number != null && distanceKm(points[i], points[it]) <= SAME_PLACE_KM }
            .joinToString("·") { tags[it].text }
    }

    private const val SAME_PLACE_KM = 0.15

    /**
     * The order in which the touch handles are put on the map, the last one on top: where they cover each other a tap
     * goes to the sign the map shows, start and finish first, then the other stops, then the fuel stops (#987).
     */
    fun handleOrder(tags: List<StopTag>): List<Int> {
        val (ends, between) = tags.indices.partition { it == 0 || it == tags.lastIndex }
        val (fuel, numbered) = between.partition { tags[it].letter != null }
        return fuel.asReversed() + numbered.asReversed() + ends.asReversed()
    }

    /** The tags of a ride of which [fuel] says, stop by stop, whether it is a fuel stop. */
    fun of(fuel: List<Boolean>): List<StopTag> {
        var numbers = 0
        var letters = 0
        return fuel.mapIndexed { i, f ->
            if (f && i != 0 && i != fuel.lastIndex) StopTag(null, letter(letters++)) else StopTag(++numbers, null)
        }
    }
}

/** The tag of each stop, in ride order. */
fun stopTags(stops: List<Stop>): List<StopTag> = StopTags.of(stops.map { it.isFuel })

/** "Stop 3" or "Fuel stop A". */
@Composable
internal fun stopTagText(tag: StopTag): String =
    if (tag.letter != null) stringResource(Res.string.fuel_stop_n, tag.letter)
    else stringResource(Res.string.detail_stop_n, tag.number ?: 0)

/** "9 stops · 9 fuel stops": how many of each a ride has, the fuel stops only when there are some. */
@Composable
internal fun stopCountText(stops: List<Stop>): String {
    val fuel = stopTags(stops).count { it.letter != null }
    val places = pluralStringResource(Res.plurals.ride_stops, stops.size - fuel, stops.size - fuel)
    return if (fuel == 0) places else places + " · " + pluralStringResource(Res.plurals.ride_fuel_stops, fuel, fuel)
}
