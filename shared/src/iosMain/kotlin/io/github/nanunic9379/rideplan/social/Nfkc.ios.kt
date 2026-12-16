package io.github.nanunic9379.rideplan.social

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.precomposedStringWithCompatibilityMapping

@OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)
internal actual fun normalizeNfkc(text: String): String =
    NSString.create(string = text).precomposedStringWithCompatibilityMapping
