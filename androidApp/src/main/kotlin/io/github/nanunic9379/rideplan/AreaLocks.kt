package io.github.nanunic9379.rideplan

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** One lock per key (#906): work on the same key runs one at a time, different keys do not wait for each other. */
class AreaLocks<K : Any> {
    private val locks = ConcurrentHashMap<K, ReentrantLock>()

    private fun of(key: K) = locks.computeIfAbsent(key) { ReentrantLock() }

    fun <T> withLock(key: K, block: () -> T): T = of(key).withLock(block)

    /** [block] only if nobody else holds the lock of [key] now; null, without waiting, if somebody does. */
    fun <T : Any> ifFree(key: K, block: () -> T): T? {
        val lock = of(key)
        if (!lock.tryLock()) return null
        return try {
            block()
        } finally {
            lock.unlock()
        }
    }
}
