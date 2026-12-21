package io.github.nanunic9379.rideplan.profile

/**
 * The rides picked in the Rides list (#614): a long press starts the selection, a tap adds or
 * removes a ride. The selection is on while at least one ride is picked, so taking the last one
 * away ends it.
 */
data class RideSelection(val ids: Set<String> = emptySet()) {
    val active: Boolean get() = ids.isNotEmpty()
    val count: Int get() = ids.size

    operator fun contains(id: String): Boolean = id in ids

    /** Adds [id] when it is not picked, removes it when it is. */
    fun toggle(id: String): RideSelection = RideSelection(if (id in ids) ids - id else ids + id)

    /** Keeps only the picked rides that are still in [available]: a deleted or filtered-out ride cannot stay picked. */
    fun keepOnly(available: Set<String>): RideSelection =
        if (ids.all { it in available }) this else RideSelection(ids.filterTo(LinkedHashSet()) { it in available })
}
