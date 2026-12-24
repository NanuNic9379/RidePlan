package io.github.nanunic9379.rideplan

import org.junit.Test
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class SaveGenerationTest {
    @Test
    fun aSaveStartedBeforeTheDiscardIsNoLongerValid() {
        val saves = SaveGeneration()
        val before = saves.current()
        assertTrue(saves.valid(before))
        saves.discard()
        assertFalse(saves.valid(before))
        assertTrue(saves.valid(saves.current()))
    }
}
