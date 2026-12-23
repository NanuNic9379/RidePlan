package io.github.nanunic9379.rideplan

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class RouteGateTest {
    @Test
    fun aNavigationRerouteGoesBeforeQueuedPlanning() {
        val gate = RouteGate()
        val order = java.util.Collections.synchronizedList(ArrayList<String>())
        val holding = CountDownLatch(1)
        val release = CountDownLatch(1)
        val first = Thread { gate.run(RoutePriority.PLANNING, { false }) { holding.countDown(); release.await() } }.also { it.start() }
        assertTrue(holding.await(5, TimeUnit.SECONDS))
        val planning = Thread { gate.run(RoutePriority.PLANNING, { false }) { order += "planning" } }.also { it.start() }
        Thread.sleep(150)
        val navigation = Thread { gate.run(RoutePriority.NAVIGATION, { false }) { order += "navigation" } }.also { it.start() }
        Thread.sleep(150)
        assertTrue(gate.navigationIsWaiting)
        release.countDown()
        listOf(first, planning, navigation).forEach { it.join(5000) }
        assertEquals(listOf("navigation", "planning"), order)
    }

    @Test
    fun aCancelledJobLeavesTheQueue() {
        val gate = RouteGate()
        val holding = CountDownLatch(1)
        val release = CountDownLatch(1)
        val first = Thread { gate.run(RoutePriority.PLANNING, { false }) { holding.countDown(); release.await() } }.also { it.start() }
        assertTrue(holding.await(5, TimeUnit.SECONDS))
        val cancelled = AtomicBoolean(false)
        var failure: Throwable? = null
        val waiter = Thread {
            failure = runCatching { gate.run(RoutePriority.PLANNING, { cancelled.get() }) { } }.exceptionOrNull()
        }.also { it.start() }
        Thread.sleep(100)
        cancelled.set(true)
        waiter.join(5000)
        release.countDown()
        first.join(5000)
        assertTrue(failure is CancellationException)
    }

    @Test
    fun theSameThreadMayEnterAgain() {
        val gate = RouteGate()
        assertEquals(2, gate.run(RoutePriority.PLANNING, { false }) { gate.run(RoutePriority.PLANNING, { false }) { 2 } })
        try { gate.run(RoutePriority.PLANNING, { false }) { error("x") }; fail() } catch (_: IllegalStateException) { }
        assertEquals(1, gate.run(RoutePriority.NAVIGATION, { false }) { 1 })
    }
}
