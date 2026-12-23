package io.github.nanunic9379.rideplan.profile

import platform.Foundation.NSRecursiveLock

internal actual class StoreLock {
    private val lock = NSRecursiveLock()
    actual fun <T> withLock(block: () -> T): T {
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }
}
