package io.github.nanunic9379.rideplan.route

import kotlin.test.Test
import kotlin.test.assertEquals

class EngineFailureTest {
    @Test
    fun knownCodesMapToRiderMessages() {
        assertEquals(EngineFailure.TOO_MANY_STOPS, EngineFailure.of("ValhallaError(code=150, Exceeded max locations: 50)"))
        assertEquals(EngineFailure.TOO_LONG, EngineFailure.of("ValhallaError(code=154, Path distance exceeds the max distance limit)"))
        assertEquals(EngineFailure.TOO_LONG, EngineFailure.of("code=151"))
        assertEquals(EngineFailure.TOO_MANY_AVOIDS, EngineFailure.of("code=155, too many avoid locations"))
        assertEquals(EngineFailure.TOO_MANY_AVOIDS, EngineFailure.of("code=156"))
        assertEquals(EngineFailure.NO_ROAD, EngineFailure.of("ValhallaError(code=171, No suitable edges near location)"))
        assertEquals(EngineFailure.NO_ROAD, EngineFailure.of("code=442, No path could be found"))
        assertEquals(EngineFailure.NO_ROAD, EngineFailure.of("code=444"))
    }

    @Test
    fun unknownOrMissingCodesFallBackToGeneric() {
        assertEquals(EngineFailure.GENERIC, EngineFailure.of(null))
        assertEquals(EngineFailure.GENERIC, EngineFailure.of(""))
        assertEquals(EngineFailure.GENERIC, EngineFailure.of("IllegalStateException"))
        assertEquals(EngineFailure.GENERIC, EngineFailure.of("ValhallaError(code=999, boom)"))
        assertEquals(EngineFailure.GENERIC, EngineFailure.of("code=1500"))
    }
}
