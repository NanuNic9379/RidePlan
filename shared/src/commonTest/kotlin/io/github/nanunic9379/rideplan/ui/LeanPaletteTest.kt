package io.github.nanunic9379.rideplan.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.nanunic9379.rideplan.log.LeanScale
import kotlin.test.Test
import kotlin.test.assertTrue

/** The lean colours of the track (#296 B1): readable in both themes, sequential, never red. */
class LeanPaletteTest {
    private fun surfaces(s: ColorScheme) = listOf(s.surface, s.surfaceContainer, s.surfaceContainerLow)

    private fun check(scheme: ColorScheme, dark: Boolean) {
        val colors = (0 until LeanScale.bands).map { Color(LeanScale.argb(it, dark)) }
        for ((band, c) in colors.withIndex()) {
            for (bg in surfaces(scheme)) {
                val ratio = contrastRatio(c, bg)
                assertTrue(ratio >= 3.0, "Band $band on ${if (dark) "dark" else "light"}: $ratio")
            }
            // No red: blue to violet, the red channel never dominates both others.
            assertTrue(c.blue > c.red && c.blue > c.green, "Band $band is not blue-violet: $c")
        }
        // Sequential: each band stands out more from the surface than the one before.
        val contrast = colors.map { contrastRatio(it, scheme.surfaceContainer) }
        assertTrue(contrast.zipWithNext { a, b -> b >= a }.all { it }, "$contrast")
        // Neighbouring bands can be told apart.
        assertTrue(colors.zipWithNext { a, b -> distance(a, b) > 0.08f }.all { it })
    }

    private fun distance(a: Color, b: Color): Float =
        kotlin.math.sqrt((a.red - b.red) * (a.red - b.red) + (a.green - b.green) * (a.green - b.green) + (a.blue - b.blue) * (a.blue - b.blue))

    @Test
    fun lightTheme() = check(Light, dark = false)

    @Test
    fun darkTheme() = check(Dark, dark = true)

    @Test
    fun darkPaletteGetsBrighterLightPaletteDarker() {
        val light = LeanScale.light.map { Color(it).luminance() }
        val dark = LeanScale.dark.map { Color(it).luminance() }
        assertTrue(light.zipWithNext { a, b -> b < a }.all { it })
        assertTrue(dark.zipWithNext { a, b -> b > a }.all { it })
    }
}
