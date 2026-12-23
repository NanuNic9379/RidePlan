package io.github.nanunic9379.rideplan.profile

/** A re-entrant lock, so the profile can be changed from the app, the service and background work. */
internal expect class StoreLock() {
    fun <T> withLock(block: () -> T): T
}
