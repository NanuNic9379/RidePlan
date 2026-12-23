package io.github.nanunic9379.rideplan.nav.hints

import io.github.nanunic9379.rideplan.nav.RideMotion

/** What the arbiter decided: the one [shown] card, how many [more] wait, and whether a tap on "+N" can change it. */
data class HintState(val shown: Hint?, val more: Int, val canCycle: Boolean) {
    /** Voice only for the shown hint, and for CRITICAL ones whatever is shown. */
    fun mayVoice(hint: Hint): Boolean = hint == shown || hint.priority == HintPriority.CRITICAL

    companion object {
        val Empty = HintState(null, 0, false)
    }
}

/**
 * Picks which of the hints the cards want to show is on screen: one at a time, most urgent first
 * (priority, then the order of [io.github.nanunic9379.rideplan.nav.NavWarning]). INFO hints wait
 * while the bike is moving. CRITICAL and SAFETY hints cannot be cycled away; [cycle] (the rider's
 * taps on "+N") walks through the rest.
 */
object HintArbiter {
    fun ordered(hints: Collection<Hint>, motion: RideMotion): List<Hint> =
        hints.filter { eligible(it, motion) }
            .distinctBy { it.id }
            .sortedWith(compareBy<Hint>({ it.priority }, { it.kind.ordinal }, { it.id }))

    fun arbitrate(hints: Collection<Hint>, motion: RideMotion, cycle: Int = 0): HintState {
        val list = ordered(hints, motion)
        if (list.isEmpty()) return HintState.Empty
        val locked = list.first().priority <= HintPriority.SAFETY
        val shown = if (locked) list.first() else list[cycle.mod(list.size)]
        return HintState(shown, list.size - 1, canCycle = list.size > 1 && !locked)
    }

    /** INFO hints only when the bike is STOPPED or SLOW. */
    private fun eligible(h: Hint, motion: RideMotion) = h.priority != HintPriority.INFO || motion != RideMotion.MOVING
}
