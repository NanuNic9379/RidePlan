package io.github.nanunic9379.rideplan.route

import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ParallelRunTest {
    @Test
    fun tasksLongerThanOneSecondComplete() {
        val done = AtomicInteger()
        val left = ParallelRun.run((1..4).toList(), 2, { true }) { _, _ ->
            Thread.sleep(1_300)
            done.incrementAndGet()
        }
        assertEquals(4, done.get())
        assertEquals(0, left)
    }

    @Test
    fun runsAtMostWidthAtOnce() {
        val now = AtomicInteger()
        val peak = AtomicInteger()
        ParallelRun.run((1..8).toList(), 3, { true }) { _, _ ->
            peak.accumulateAndGet(now.incrementAndGet()) { a, b -> maxOf(a, b) }
            Thread.sleep(50)
            now.decrementAndGet()
        }
        assertEquals(3, peak.get())
    }

    @Test
    fun firstFailureIsRethrownAndStopsTheRest() {
        val started = AtomicInteger()
        assertFailsWith<IllegalStateException> {
            ParallelRun.run((1..20).toList(), 2, { true }) { i, _ ->
                started.incrementAndGet()
                if (i == 1) throw IllegalStateException("boom") else Thread.sleep(20)
            }
        }
        assert(started.get() < 20)
    }

    @Test
    fun inactiveStopsWithItemsLeft() {
        val left = ParallelRun.run((1..10).toList(), 2, { false }) { _, _ -> }
        assertEquals(10, left)
    }
}
