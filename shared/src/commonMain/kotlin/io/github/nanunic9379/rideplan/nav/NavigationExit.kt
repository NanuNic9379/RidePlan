package io.github.nanunic9379.rideplan.nav

/** An early-exit completion prompt applies only before arrival and to rides that can be saved. */
internal fun shouldAskCompletionAfterEarlyExit(arrived: Boolean, canMarkDone: Boolean): Boolean =
    !arrived && canMarkDone

/** The recording of a ride that cannot be marked done is handed over once, at its end (#978); a saved ride keeps its mark-done path. */
internal fun shouldHandOverUnsavedRecording(canMarkDone: Boolean, alreadyHandedOver: Boolean): Boolean =
    !canMarkDone && !alreadyHandedOver
