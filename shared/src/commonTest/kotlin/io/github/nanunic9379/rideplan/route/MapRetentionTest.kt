package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.personal.MapDataItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MapRetentionTest {
    private val day = MapRetention.DAY_MS
    private val now = 1_000 * day

    @Test
    fun neverIsNeverDue() {
        assertFalse(MapRetention.isDue(1, now, 0))
    }

    @Test
    fun dueOnlyAfterTheWholePeriod() {
        assertFalse(MapRetention.isDue(now - 29 * day, now, 30))
        assertTrue(MapRetention.isDue(now - 30 * day, now, 30))
        assertTrue(MapRetention.isDue(now - 90 * day, now, 60))
    }

    @Test
    fun unknownUseIsNeverDue() {
        assertFalse(MapRetention.isDue(null, now, 30))
        assertFalse(MapRetention.isDue(0, now, 30))
    }

    @Test
    fun idleDaysNeverNegative() {
        assertEquals(0, MapRetention.idleDays(now + day, now))
        assertEquals(12, MapRetention.idleDays(now - 12 * day - 5, now))
    }

    @Test
    fun reclaimableSkipsItemsInUseAndFreshOnes() {
        val items = listOf(
            MapDataItem("a", 100, false, lastUsed = now - 40 * day),
            MapDataItem("b", 200, false, lastUsed = now - 40 * day, inUse = true),
            MapDataItem("c", 400, false, lastUsed = now - 5 * day),
            MapDataItem("d", 800, false),
        )
        assertEquals(100, MapRetention.reclaimable(items, now, 30))
        assertEquals(0, MapRetention.reclaimable(items, now, 0))
    }
}
