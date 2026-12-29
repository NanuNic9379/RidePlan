package io.github.nanunic9379.rideplan

import org.junit.Assert.assertNull
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class AreaLocksTest {
    @Test
    fun sameKeyNeverOverlaps() {
        val locks = AreaLocks<String>()
        val inside = AtomicInteger()
        val worst = AtomicInteger()
        val pool = Executors.newFixedThreadPool(4)
        val done = CountDownLatch(4)
        repeat(4) {
            pool.execute {
                locks.withLock("it") {
                    worst.accumulateAndGet(inside.incrementAndGet(), ::maxOf)
                    Thread.sleep(30)
                    inside.decrementAndGet()
                }
                done.countDown()
            }
        }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        pool.shutdown()
        assertEquals(1, worst.get())
    }

    @Test
    fun differentKeysDoNotWaitForEachOther() {
        val locks = AreaLocks<String>()
        val pool = Executors.newSingleThreadExecutor()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        pool.execute { locks.withLock("a") { entered.countDown(); release.await(10, TimeUnit.SECONDS) } }
        assertTrue(entered.await(10, TimeUnit.SECONDS))
        assertEquals(5, locks.withLock("b") { 5 })
        release.countDown()
        pool.shutdown()
    }

    @Test
    fun aBusyAreaIsNotWaitedForAndAnotherOneIsFree() {
        val locks = AreaLocks<String>()
        val holding = CountDownLatch(1)
        val release = CountDownLatch(1)
        val other = Thread { locks.withLock("alps") { holding.countDown(); release.await() } }.also { it.start() }
        assertTrue(holding.await(5, TimeUnit.SECONDS))
        assertNull(locks.ifFree("alps") { "in" })
        assertEquals("in", locks.ifFree("it") { "in" })
        release.countDown()
        other.join(5_000)
        assertEquals("in", locks.ifFree("alps") { "in" })
    }

    @Test
    fun theSameThreadCanEnterAgain() {
        val locks = AreaLocks<String>()
        assertEquals("in", locks.withLock("alps") { locks.withLock("alps") { locks.ifFree("alps") { "in" } } })
    }
}
