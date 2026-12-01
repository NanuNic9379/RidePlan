package io.github.nanunic9379.rideplan.social

/** [size] bytes from the platform's cryptographic random generator (keys and nonces). */
internal expect fun secureRandomBytes(size: Int): ByteArray
