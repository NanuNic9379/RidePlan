package io.github.nanunic9379.rideplan.ride

/**
 * A short or long option of a stretch of the ride (#88, see docs/multi-day-trips.md): it leaves the
 * main line at stop [fromStop] and rejoins it at stop [toStop] (indices in [Ride.stops]), and
 * always replaces the main stretch between them.
 * [id]: short stable id ("a1") for links and files. [label]: "Short", "Long" or the leader's text.
 * [stops]: the stops in between, at least one. They are plain points: no overnight, no plan.
 * Its road is computed like the main one and never saved.
 */
data class Variant(
    val id: String,
    val label: String,
    val fromStop: Int,
    val toStop: Int,
    val stops: List<Stop>,
) {
    companion object {
        /** At most this many variants per ride: the QR must stay readable. */
        const val MAX = 3
        const val MAX_LABEL = 40
        const val MAX_ID = 16

        /** The variant as it may be kept for a ride of [stopCount] stops; null when it makes no sense. */
        fun normalized(v: Variant, stopCount: Int): Variant? {
            val id = v.id.trim().take(MAX_ID).takeIf { it.isNotEmpty() } ?: return null
            if (v.fromStop < 0 || v.toStop <= v.fromStop || v.toStop > stopCount - 1) return null
            if (v.stops.isEmpty()) return null
            val stops = v.stops.map { it.copy(overnight = false, plan = null) }
            return Variant(id, v.label.trim().take(MAX_LABEL), v.fromStop, v.toStop, stops)
        }

        /** Valid variants only, unique ids, at most [MAX]: what a ride of [stopCount] stops can carry. */
        fun sanitize(variants: List<Variant>, stopCount: Int): List<Variant> =
            variants.mapNotNull { normalized(it, stopCount) }.distinctBy { it.id }.take(MAX)
    }
}
