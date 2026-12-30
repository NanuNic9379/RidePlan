package io.github.nanunic9379.rideplan.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LastWhileTest {
    @Test
    fun whatComesAfterTheEndIsNotTaken() {
        val drawn = LastWhile<String>()
        assertNull(drawn.of(false, "never live"))
        assertEquals("ridden", drawn.of(true, "ridden"))
        assertEquals("ridden", drawn.of(false, null))
        assertEquals("ridden", drawn.of(false, "received"))
        assertEquals("next", drawn.of(true, "next"))
    }
}
