package io.github.nanunic9379.rideplan.widget

/**
 * One slot a widget draws, as far as the empty-state rules care. Pure data, so any preset (and the fuel-tank
 * slots to come) plugs into the same rules by saying what each of its slots is.
 */
sealed interface WidgetSlotState {
    /** The slot shows a real value. */
    data object Filled : WidgetSlotState

    /** The slot has nothing to show, for [reason]. */
    data class Empty(val reason: WidgetEmpty) : WidgetSlotState

    /** The slot is an action itself (a "Go to" tile, a button): a collapse would hide it, so it stops the collapse. */
    data object Pinned : WidgetSlotState
}

/** The one thing a collapsed widget offers: what is missing, and where to fix it. */
enum class WidgetEmptyAction {
    /** No ride was ever saved: plan the first one. */
    PLAN_FIRST_RIDE,

    /** Nothing is planned: plan a ride. */
    PLAN_RIDE,

    /** No bike (or no odometer) in the Garage. */
    ADD_BIKE,

    /** The tank or the consumption is missing in the Garage. */
    SET_UP_GARAGE,
    ;

    companion object {
        /** The action that fixes [reason]; null when the rider cannot fix it from one tap (no service plan, no price, no refuel yet). */
        fun of(reason: WidgetEmpty): WidgetEmptyAction? = when (reason) {
            WidgetEmpty.NO_RIDES -> PLAN_FIRST_RIDE
            WidgetEmpty.NOTHING_PLANNED, WidgetEmpty.NO_NEXT_RIDE -> PLAN_RIDE
            WidgetEmpty.NO_BIKE -> ADD_BIKE
            WidgetEmpty.NO_FUEL_DATA -> SET_UP_GARAGE
            // "–" for the fuel left: it needs a fill-up and the odometer from rides, nothing one tap fixes (a missing tank is NO_FUEL_DATA).
            WidgetEmpty.NO_SERVICE, WidgetEmpty.NO_PRICE, WidgetEmpty.NO_REFUEL, WidgetEmpty.NO_ESTIMATE, WidgetEmpty.UNKNOWN_SLOT -> null
        }
    }
}

/** When a widget stops drawing its empty slots one by one and says it once instead. */
object WidgetEmptyStates {
    /** "Nothing planned" and "no ride to work out fuel for" are the same missing fact. */
    private fun key(reason: WidgetEmpty): WidgetEmpty = if (reason == WidgetEmpty.NO_NEXT_RIDE) WidgetEmpty.NOTHING_PLANNED else reason

    /**
     * The reason to say once when the whole widget collapses, else null. It collapses only when every slot drawn is
     * empty for the same reason and that reason has an action; a [WidgetSlotState.Pinned] slot or a filled one stops it.
     * [anyReason] (Custom, where the rider chose each slot): the reasons may differ and the first slot's reason is told.
     */
    fun collapse(slots: List<WidgetSlotState>, anyReason: Boolean = false): WidgetEmpty? {
        if (slots.isEmpty() || slots.any { it !is WidgetSlotState.Empty }) return null
        val reasons = slots.map { (it as WidgetSlotState.Empty).reason }
        val first = reasons.first()
        if (!anyReason && reasons.any { key(it) != key(first) }) return null
        return first.takeIf { WidgetEmptyAction.of(it) != null }
    }

    /**
     * The reason a group of [details] under a filled [lead] is missing, else null: two or more details, all empty for
     * the same reason (three "No ride" under a real range). The group is then replaced by one line.
     */
    fun group(lead: WidgetSlotState, details: List<WidgetSlotState>): WidgetEmpty? {
        if (lead !is WidgetSlotState.Filled || details.size < 2) return null
        val reasons = details.map { (it as? WidgetSlotState.Empty)?.reason ?: return null }
        return reasons.first().takeIf { r -> reasons.all { key(it) == key(r) } }
    }
}
