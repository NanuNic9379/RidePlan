package io.github.nanunic9379.rideplan.ride

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.posix.arc4random_buf

/** arc4random on Apple platforms is backed by the kernel's CSPRNG. */
@OptIn(ExperimentalForeignApi::class)
internal actual fun secureRandomBytes(size: Int): ByteArray {
    val out = ByteArray(size)
    if (size > 0) out.usePinned { arc4random_buf(it.addressOf(0), size.convert()) }
    return out
}
