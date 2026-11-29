package io.github.nanunic9379.rideplan.ui

import kotlin.test.Test
import kotlin.test.assertTrue

class ThemeContrastTest {
    @Test
    fun lightPaletteMeetsTextAndIconContrast() = assertPalette(Light)

    @Test
    fun darkPaletteMeetsTextAndIconContrast() = assertPalette(Dark)

    private fun assertPalette(scheme: androidx.compose.material3.ColorScheme) {
        contrastPairs(scheme).forEach { pair ->
            val ratio = contrastRatio(pair.foreground, pair.background)
            assertTrue(
                ratio >= pair.minimum,
                "${pair.name} contrast was $ratio:1; expected at least ${pair.minimum}:1",
            )
        }
    }
}
