package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.unrouted

/**
 * Undo for the stop edits of a ride that is not being planned (#104): add, move, remove and
 * reorder each push the stops as they were. Like [PlanDraft], one step back at a time, at most
 * [MAX_UNDO] steps. It remembers the stops its last edit produced: if the ride was changed some
 * other way since (a fuel stop added, another ride opened), the old steps no longer fit and are dropped.
 */
class StopUndoStack {
    private val history = ArrayDeque<List<Stop>>()
    private var latest: List<Stop>? = null

    val canUndo: Boolean get() = history.isNotEmpty()

    /** An edit turned the stops [before] into [after]. */
    fun record(before: List<Stop>, after: List<Stop>) {
        if (before == after) return
        if (latest != null && latest != before) history.clear()
        history.addLast(before)
        if (history.size > MAX_UNDO) history.removeFirst()
        latest = after
    }

    /** The stops to go back to from [current], or null when there is nothing (valid) to undo. */
    fun undo(current: List<Stop>): List<Stop>? {
        if (latest != current) history.clear()
        val back = history.removeLastOrNull() ?: return null
        latest = back
        return back
    }

    fun clear() {
        history.clear()
        latest = null
    }

    companion object {
        const val MAX_UNDO = PlanDraft.MAX_UNDO
    }
}

/** The ride with its stops put back to [stops]: the road is dropped and routed again, as after any edit. */
fun Ride.withStopsRestored(stops: List<Stop>): Ride =
    if (!stopsEditable) this else copy(stops = stops).unrouted()
