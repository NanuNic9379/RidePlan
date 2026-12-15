package io.github.nanunic9379.rideplan.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The colour roles that follow the rider's accent colour (#539). */
internal data class AccentRoles(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val inversePrimary: Color,
)

/** Black or white, whichever reads better on [background] (WCAG contrast). */
internal fun onColorFor(background: Color): Color =
    if (contrastRatio(Color.White, background) >= contrastRatio(Color.Black, background)) Color.White else Color.Black

private data class Hsl(val h: Float, val s: Float, val l: Float)

private fun Color.toHsl(): Hsl {
    val r = red
    val g = green
    val b = blue
    val hi = max(r, max(g, b))
    val lo = min(r, min(g, b))
    val l = (hi + lo) / 2f
    val d = hi - lo
    if (d < 1e-6f) return Hsl(0f, 0f, l)
    val s = d / (1f - abs(2f * l - 1f))
    val sector = when (hi) {
        r -> ((g - b) / d).mod(6f)
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    }
    return Hsl(sector * 60f, s, l)
}

private fun hsl(h: Float, s: Float, l: Float): Color {
    val sat = s.coerceIn(0f, 1f)
    val lig = l.coerceIn(0f, 1f)
    val c = (1f - abs(2f * lig - 1f)) * sat
    val x = c * (1f - abs((h / 60f).mod(2f) - 1f))
    val m = lig - c / 2f
    val rgb = when ((h / 60f).toInt().mod(6)) {
        0 -> floatArrayOf(c, x, 0f)
        1 -> floatArrayOf(x, c, 0f)
        2 -> floatArrayOf(0f, c, x)
        3 -> floatArrayOf(0f, x, c)
        4 -> floatArrayOf(x, 0f, c)
        else -> floatArrayOf(c, 0f, x)
    }
    return Color((rgb[0] + m).coerceIn(0f, 1f), (rgb[1] + m).coerceIn(0f, 1f), (rgb[2] + m).coerceIn(0f, 1f))
}

/** Moves the lightness of [seed] in steps until it reaches [minimum] contrast against [surface]. */
private fun withContrast(seed: Color, surface: Color, minimum: Double, lighten: Boolean): Color {
    val base = seed.toHsl()
    var l = base.l
    var color = seed
    var steps = 0
    while (contrastRatio(color, surface) < minimum && steps++ < 100) {
        l += if (lighten) 0.01f else -0.01f
        color = hsl(base.h, base.s, l)
    }
    return color
}

/**
 * The accent roles for a rider's [seed] colour: the main colour readable as text and icon on the
 * [surface] of the theme (4.5:1), its on-colour black or white by luminance, and a quiet container
 * for selected things with readable text on it. Pure, so it is tested for all the offered colours.
 */
internal fun accentRoles(seed: Color, dark: Boolean, surface: Color): AccentRoles {
    val hsl = seed.toHsl()
    val primary = withContrast(seed, surface, 4.5, lighten = dark)
    val onPrimary = onColorFor(primary)
    val sat = hsl.s
    val container = if (dark) hsl(hsl.h, sat * 0.5f, 0.20f) else hsl(hsl.h, sat * 0.6f, 0.90f)
    val onContainerSeed = if (dark) hsl(hsl.h, sat, 0.88f) else hsl(hsl.h, sat, 0.14f)
    val onContainer = if (contrastRatio(onContainerSeed, container) >= 4.5) onContainerSeed else onColorFor(container)
    // The tone for the opposite theme's surfaces (snackbar, inverse surfaces).
    val inverse = withContrast(seed, if (dark) Color(0xFFF4F1EC) else Color(0xFF322F2B), 4.5, lighten = !dark)
    return AccentRoles(primary, onPrimary, container, onContainer, inverse)
}

/** [this] with its primary roles replaced by the accent of [seed]; every other colour is kept. */
internal fun ColorScheme.withAccent(seed: Color, dark: Boolean): ColorScheme {
    val roles = accentRoles(seed, dark, surface)
    return copy(
        primary = roles.primary,
        onPrimary = roles.onPrimary,
        primaryContainer = roles.primaryContainer,
        onPrimaryContainer = roles.onPrimaryContainer,
        inversePrimary = roles.inversePrimary,
    )
}
