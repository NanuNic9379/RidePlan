package io.github.nanunic9379.rideplan.ui

import androidx.compose.runtime.Composable
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled

@Composable
actual fun reducedMotion(): Boolean = UIAccessibilityIsReduceMotionEnabled()
