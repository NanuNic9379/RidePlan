package io.github.nanunic9379.rideplan

import kotlin.coroutines.cancellation.CancellationException

/** Who is asking the routing engine: a navigation reroute goes before any planning or loop search. */
enum class RoutePriority { PLANNING, NAVIGATION }

/** A planning computation stepped aside because a navigation reroute is waiting; it is retried afterwards. */
internal class RoutePreempted : RuntimeException(null, null, false, false)

/**
 * The one door to the routing engine (its JNI calls block and cannot be interrupted). One
 * computation at a time, reentrant for the same thread. [RoutePriority.NAVIGATION] waiters are
 * served before [RoutePriority.PLANNING] ones, and a waiting [cancelled] job leaves the queue.
 */
internal class RouteGate {
    private val lock = Object()
    private var owner: Thread? = null
    private var holds = 0
    private var navigationWaiting = 0

    /** A navigation reroute is queued: planning work may step aside at its next checkpoint. */
    val navigationIsWaiting: Boolean get() = synchronized(lock) { navigationWaiting > 0 }

    fun <T> run(priority: RoutePriority, cancelled: () -> Boolean, block: () -> T): T {
        enter(priority, cancelled)
        try {
            return block()
        } finally {
            leave()
        }
    }

    private fun enter(priority: RoutePriority, cancelled: () -> Boolean) {
        val me = Thread.currentThread()
        synchronized(lock) {
            if (owner === me) { holds++; return }
            val navigation = priority == RoutePriority.NAVIGATION
            if (navigation) navigationWaiting++
            try {
                while (owner != null || (!navigation && navigationWaiting > 0)) {
                    if (cancelled()) throw CancellationException("route cancelled while waiting")
                    lock.wait(WAIT_MS)
                }
            } finally {
                if (navigation) navigationWaiting--
            }
            owner = me
            holds = 1
        }
    }

    private fun leave() = synchronized(lock) {
        if (--holds == 0) {
            owner = null
            lock.notifyAll()
        }
    }

    private companion object {
        const val WAIT_MS = 50L
    }
}
