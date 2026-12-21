package io.github.nanunic9379.rideplan.cockpit

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The value model and the registry (#636). */
class CockpitValueTest {
    private val speed = CockpitRegistry.definition(CockpitWidgets.Speed)!!
    private val turn = CockpitRegistry.definition(CockpitWidgets.NextTurn)!!
    private val odometer = CockpitRegistry.definition(CockpitWidgets.Odometer)!!

    @Test
    fun aValueWithoutASourceIsUnavailable() {
        val v = CockpitValue.of(62.0, source = null, atMs = 0L)
        assertEquals(CockpitState.UNAVAILABLE, v.state)
        assertNull(v.value)
        assertNull(v.source)
    }

    @Test
    fun aMissingValueIsUnavailableNotZero() {
        val v = CockpitValue.of<Double>(null, CockpitSource.GPS, 0L)
        assertEquals(CockpitState.UNAVAILABLE, v.state)
        assertNull(v.value)
        assertNull(v.current)
    }

    @Test
    fun availableUntilTheMaxAgeThenStale() {
        val v = CockpitValue.of(NextTurnInfoSample, CockpitSource.ROUTE, atMs = 1_000L)
        val limit = turn.maxAgeMs!!
        assertEquals(CockpitState.AVAILABLE, v.aged(1_000L + limit, turn).state)
        val old = v.aged(1_000L + limit + 1, turn)
        assertEquals(CockpitState.STALE, old.state)
        // It keeps the value to be shown with its age, but it is never "current".
        assertEquals(NextTurnInfoSample, old.value)
        assertNull(old.current)
        assertEquals(limit + 1, old.ageMs(1_000L + limit + 1))
    }

    @Test
    fun aWidgetThatDoesNotKeepOldValuesDropsThem() {
        val v = CockpitValue.of(17.0, CockpitSource.GPS, atMs = 0L)
        assertEquals(CockpitState.AVAILABLE, v.aged(speed.maxAgeMs!!, speed).state)
        val old = v.aged(speed.maxAgeMs!! + 1, speed)
        assertEquals(CockpitState.UNAVAILABLE, old.state)
        assertNull(old.value)
    }

    @Test
    fun aValueWithoutAMaxAgeNeverGoesStale() {
        val v = CockpitValue.of(12_345, CockpitSource.GARAGE, atMs = null, estimated = true)
        assertEquals(CockpitState.AVAILABLE, v.aged(Long.MAX_VALUE / 2, odometer).state)
    }

    @Test
    fun theEstimatedFlagIsKeptAlsoWhenStale() {
        val v = CockpitValue.of(140.0, CockpitSource.GARAGE, atMs = 0L, estimated = true)
        val def = CockpitRegistry.definition(CockpitWidgets.RangeLeft)!!
        assertTrue(v.aged(0L, def).estimated)
        val old = v.aged(def.maxAgeMs!! + 1, def)
        assertEquals(CockpitState.STALE, old.state)
        assertTrue(old.estimated)
    }

    @Test
    fun anErrorAndAnUnavailableValueCarryNothing() {
        val e = CockpitValue.error<Int>(CockpitSource.GPS)
        assertEquals(CockpitState.ERROR, e.state)
        assertNull(e.value)
        assertFalse(CockpitValue.unavailable<Int>().isAvailable)
        // Ageing does not turn them into something else.
        assertEquals(CockpitState.ERROR, e.aged(99_999L, speed).state)
    }

    @Test
    fun theRegistryHasUniqueIds() {
        val ids = CockpitRegistry.widgets.map { it.id.key }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.isNotEmpty())
    }

    @Test
    fun theRegistryHasNoTelemetryTheAppCannotRead() {
        val forbidden = listOf("rpm", "gear", "temp", "tyre", "tire", "pressure", "engine")
        for (id in CockpitRegistry.widgets.map { it.id.key }) {
            for (word in forbidden) assertFalse(id.contains(word), "$id must not exist: the app has no source for it")
        }
    }

    @Test
    fun everyWidgetNeedsASourceAndASize() {
        for (w in CockpitRegistry.widgets) {
            assertTrue(w.sources.isNotEmpty(), "${w.id.key} has no source")
            assertTrue(w.sizes.isNotEmpty(), "${w.id.key} has no size")
        }
    }

    private companion object {
        val NextTurnInfoSample = NextTurnInfo(io.github.nanunic9379.rideplan.route.TurnSign.RIGHT, 300.0, "Via Roma", "Turn right.")
    }
}
