package io.github.nanunic9379.rideplan

import java.util.concurrent.ConcurrentHashMap

/** One lock per key (#906): work on the same key runs one at a time, different keys do not wait for each other. */
class AreaLocks<K : Any> {
    private val locks = ConcurrentHashMap<K, Any>()

    fun <T> withLock(key: K, block: () -> T): T = synchronized(locks.computeIfAbsent(key) { Any() }, block)
}
