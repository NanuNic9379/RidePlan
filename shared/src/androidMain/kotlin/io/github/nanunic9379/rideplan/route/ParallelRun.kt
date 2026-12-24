package io.github.nanunic9379.rideplan.route

import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException

/** Runs a queue of tasks on [width] threads (#898): the road data packs of one download. */
object ParallelRun {
    /**
     * Runs [task] for each of [items], [width] at a time, and returns when every worker has
     * stopped (nothing is left running that could still write files). The first failure stops
     * new items from starting (running ones finish) and is rethrown. Returns how many items were never started, which is more than
     * zero only after a failure or when [isActive] turned false.
     */
    fun <T> run(items: List<T>, width: Int, isActive: () -> Boolean, task: (T, () -> Boolean) -> Unit): Int {
        val failure = AtomicReference<Throwable?>(null)
        val queue = ConcurrentLinkedQueue(items)
        val pool = Executors.newFixedThreadPool(maxOf(1, minOf(width, items.size)))
        var interrupted = false
        try {
            repeat(maxOf(1, minOf(width, items.size))) {
                pool.execute {
                    try {
                        // A failure stops new items only: those already running finish and stay installed.
                        while (failure.get() == null && isActive()) task(queue.poll() ?: break, isActive)
                    } catch (e: Throwable) {
                        failure.compareAndSet(null, e)
                    }
                }
            }
        } finally {
            pool.shutdown()
            // Workers may take long (a pack is tens of MB): wait as long as it takes, only stopping them if interrupted.
            while (true) {
                try {
                    if (pool.awaitTermination(1, TimeUnit.SECONDS)) break
                } catch (e: InterruptedException) {
                    interrupted = true
                    failure.compareAndSet(null, CancellationException())
                }
            }
            if (interrupted) Thread.currentThread().interrupt()
        }
        failure.get()?.let { throw it }
        return queue.size
    }
}
