package io.github.nanunic9379.rideplan.route

/**
 * Seasonal closures on an imported track drawn as it is (#145): the ones the rider would find
 * closed on the day of the ride. Same matching as a computed ride ([RoadNotesAlong.closures]),
 * shown in the track-ban block next to the roads not allowed for the bike.
 */
object TrackClosures {
    /** The [found] closures that the track-ban block does not already list ([flagged]): shown once, not twice (#145). */
    fun without(found: List<ClosureOnRide>, flagged: List<ClosureOnRide>): List<ClosureOnRide> =
        if (flagged.isEmpty()) found else found.filter { c -> flagged.none { it === c } }

    /**
     * What the ride finds on [c]: the worst verdict over every day the ride is on its stretch
     * (CLOSED, then PART_OF_DAY, then OUTSIDE, then UNKNOWN). [first]: the day the ride starts.
     * [dayStartsKm]: the km at which each day of a multi-day ride starts (the first is 0).
     * The one rule of "which day" for closures: the sheet, the notes section and the track block all use it.
     */
    fun statusOn(c: ClosureOnRide, first: MonthDay, dayStartsKm: List<Double> = listOf(0.0)): ClosedOn {
        val starts = dayStartsKm.sorted().ifEmpty { listOf(0.0) }
        val verdicts = starts.indices.mapNotNull { i ->
            val from = starts[i]
            val to = starts.getOrNull(i + 1) ?: Double.POSITIVE_INFINITY
            // The stretch [fromKm, toKm] overlaps the day [from, to); the first day also holds km before 0.
            val touches = c.toKm >= from && c.fromKm < to
            if (touches) c.rule.on(MonthDay.ofIndex((first.index + i) % MonthDay.YEAR_DAYS)) else null
        }
        return listOf(ClosedOn.CLOSED, ClosedOn.PART_OF_DAY, ClosedOn.OUTSIDE).firstOrNull { it in verdicts } ?: ClosedOn.UNKNOWN
    }

    /**
     * The closures of [found] that are closed (or closed at some hours) on a day the ride is on
     * them: a closure counts on every day its stretch touches. Closures whose rule cannot be
     * read, and roads open that day, are left out: this block warns only about a closure it can date.
     */
    fun closedOn(found: List<ClosureOnRide>, first: MonthDay, dayStartsKm: List<Double> = listOf(0.0)): List<ClosureOnRide> =
        found.filter { c -> statusOn(c, first, dayStartsKm).let { it == ClosedOn.CLOSED || it == ClosedOn.PART_OF_DAY } }
}
