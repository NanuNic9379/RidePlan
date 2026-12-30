package io.github.nanunic9379.rideplan.nav

/**
 * Movement-only riding time. Short stops pause the clock; stops over 15 minutes reset it.
 * A stop ends only once the bike has been moving for [RESUME_MS]: a parked phone's GPS drifts,
 * and a single "moving" fix must not cut a long stop into short ones.
 */
class BreakReminder(private val intervalMs: Long) {
    private var lastAt: Long? = null
    private var riding = false
    private var movingSince: Long? = null
    private var ridingMs = 0L
    private var stoppedMs = 0L
    var due: Boolean = false
        private set

    fun update(at: Long, moving: Boolean): Boolean {
        val elapsed = lastAt?.let { (at - it).coerceAtLeast(0) } ?: 0L
        lastAt = at
        if (!moving) {
            movingSince = null
            riding = false
            addStopped(elapsed)
            return due
        }
        val since = movingSince ?: at.also { movingSince = it }
        if (!riding) {
            if (stoppedMs > 0 && at - since < RESUME_MS && elapsed <= LONG_STOP_MS) {
                addStopped(elapsed)
                return due
            }
            if (stoppedMs > LONG_STOP_MS || elapsed > LONG_STOP_MS) reset()
            stoppedMs = 0L
            riding = true
            return due
        }
        // No position for this long, as in a garage: a stop, even when the bike moved before and after it.
        if (elapsed > LONG_STOP_MS) {
            reset()
            return due
        }
        ridingMs += elapsed
        if (ridingMs >= intervalMs) due = true
        return due
    }

    fun dismiss() { due = false; ridingMs = 0L }

    private fun addStopped(elapsed: Long) {
        stoppedMs += elapsed
        if (stoppedMs > LONG_STOP_MS) reset()
    }

    private fun reset() {
        ridingMs = 0L
        due = false
    }

    private companion object {
        const val LONG_STOP_MS = 15 * 60 * 1000L
        const val RESUME_MS = 20 * 1000L
    }
}
