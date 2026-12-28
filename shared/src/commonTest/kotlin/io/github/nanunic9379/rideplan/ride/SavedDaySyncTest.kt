package io.github.nanunic9379.rideplan.ride

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SavedDaySyncTest {
    @Test
    fun aRideImportedWithItsDayKeepsItAndSettles() {
        // The id is known before the saved data: the saved day is still missing at the first look.
        val sync = SavedDaySync(null)
        var shown: Int? = 20814
        var changes = 0
        // The map is saved a moment after each change; the look at the saved day always comes one step late.
        val saved = ArrayDeque(listOf<Int?>(null, shown))
        repeat(20) {
            val day = if (saved.size > 1) saved.removeFirst() else saved.first()
            if (sync.follows(shown, day)) { shown = day; changes++; saved.addLast(shown) }
        }
        assertEquals(20814, shown)
        assertEquals(0, changes)
    }

    @Test
    fun aDayChangedOnTheRidePageReachesTheMap() {
        val sync = SavedDaySync(100)
        assertTrue(sync.follows(shown = 100, saved = 101))
        assertFalse(sync.follows(shown = 101, saved = 101))
        // Taken away on the page.
        assertTrue(sync.follows(shown = 101, saved = null))
    }

    @Test
    fun aDayChangedOnTheMapIsNotTakenBack() {
        val sync = SavedDaySync(100)
        // The map already shows 105 when its save arrives, then an older save: neither is copied back.
        assertFalse(sync.follows(shown = 105, saved = 104))
        assertFalse(sync.follows(shown = 105, saved = 105))
    }
}
