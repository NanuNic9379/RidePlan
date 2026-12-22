package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.profile.SavedRide

/**
 * "Arrived on <day>" per saved ride (#418): once the finish of a ride was reached, its road data is
 * not fetched again for that day, e.g. at the next app start. Changing the ride's stops or day
 * ends the mark, as it is a different ride then.
 */
data class ArrivalMarks(val marks: Map<String, Mark> = emptyMap()) {
    data class Mark(val day: Int, val signature: Int)

    /** The finish of [ride] was reached on [today]. */
    fun arrived(ride: SavedRide, today: Int): ArrivalMarks = copy(marks = marks + (ride.id to Mark(today, signature(ride))))

    /** True when [ride] must not be fetched again: arrived today and not changed since. */
    fun skips(ride: SavedRide, today: Int): Boolean = marks[ride.id]?.let { it.day == today && it.signature == signature(ride) } == true

    /** Drops the marks of days gone by and of rides that were deleted. */
    fun pruned(rides: List<SavedRide>, today: Int): ArrivalMarks {
        val ids = rides.mapTo(HashSet()) { it.id }
        return copy(marks = marks.filter { (id, m) -> id in ids && m.day >= today })
    }

    fun encode(): String = marks.entries.joinToString(";") { (id, m) -> "$id|${m.day}|${m.signature}" }

    companion object {
        /** What makes it the same ride: its stops and its day. */
        fun signature(ride: SavedRide): Int = 31 * ride.stops.hashCode() + (ride.date ?: Int.MIN_VALUE)

        fun decode(text: String?): ArrivalMarks = ArrivalMarks(
            text.orEmpty().split(";").mapNotNull { part ->
                val f = part.split("|")
                val day = f.getOrNull(1)?.toIntOrNull()
                val sig = f.getOrNull(2)?.toIntOrNull()
                if (f.size == 3 && f[0].isNotEmpty() && day != null && sig != null) f[0] to Mark(day, sig) else null
            }.toMap(),
        )
    }
}
