package io.github.nanunic9379.rideplan.nav

/** An early-exit completion prompt applies only before arrival and to rides that can be saved. */
internal fun shouldAskCompletionAfterEarlyExit(arrived: Boolean, canMarkDone: Boolean): Boolean =
    !arrived && canMarkDone
