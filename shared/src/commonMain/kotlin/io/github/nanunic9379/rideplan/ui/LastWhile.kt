package io.github.nanunic9379.rideplan.ui

/** The last value seen while live: a screen fading out keeps drawing what it had, not what came after. */
class LastWhile<T : Any> {
    private var last: T? = null

    fun of(live: Boolean, value: T?): T? {
        if (live) last = value
        return last
    }
}
