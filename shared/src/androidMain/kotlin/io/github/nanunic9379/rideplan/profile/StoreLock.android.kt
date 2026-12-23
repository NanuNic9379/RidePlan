package io.github.nanunic9379.rideplan.profile

import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

internal actual class StoreLock {
    private val lock = ReentrantLock()
    actual fun <T> withLock(block: () -> T): T = lock.withLock(block)
}
