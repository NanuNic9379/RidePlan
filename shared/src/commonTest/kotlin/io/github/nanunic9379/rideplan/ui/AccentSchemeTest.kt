package io.github.nanunic9379.rideplan.ui

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AccentSchemeTest {
    private val seeds = listOf(
        Color(0xFF9C4400), Brand.Orange, Color(0xFF00677F), Brand.Ink, Color(0xFF4E6B2E),
        Color.White, Color.Black, Color(0xFFFFFF00), Color(0xFF0000FF),
    )

    @Test
    fun onColorIsBlackOrWhiteByLuminance() {
        assertEquals(Color.White, onColorFor(Color(0xFF1C1B26)))
        assertEquals(Color.Black, onColorFor(Color(0xFFFFFF00)))
    }

    @Test
    fun everyAccentKeepsAaContrastInBothThemes() {
        for (dark in listOf(false, true)) {
            val scheme = if (dark) Dark else Light
            for (seed in seeds) {
                val roles = accentRoles(seed, dark, scheme.surface)
                assertTrue(contrastRatio(roles.onPrimary, roles.primary) >= 4.5, "onPrimary $seed dark=$dark")
                assertTrue(contrastRatio(roles.primary, scheme.surface) >= 4.5, "primary on surface $seed dark=$dark")
                assertTrue(contrastRatio(roles.onPrimaryContainer, roles.primaryContainer) >= 4.5, "container $seed dark=$dark")
            }
        }
    }

    @Test
    fun accentLeavesSafetyAndSurfaceColoursAlone() {
        val tinted = Light.withAccent(Color(0xFF00677F), dark = false)
        assertEquals(Light.error, tinted.error)
        assertEquals(Light.errorContainer, tinted.errorContainer)
        assertEquals(Light.surface, tinted.surface)
        assertEquals(Light.secondary, tinted.secondary)
    }
}
