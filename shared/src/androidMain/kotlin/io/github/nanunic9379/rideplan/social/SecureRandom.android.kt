package io.github.nanunic9379.rideplan.social

import java.security.SecureRandom

private val random by lazy { SecureRandom() }

internal actual fun secureRandomBytes(size: Int): ByteArray = ByteArray(size).also { random.nextBytes(it) }
