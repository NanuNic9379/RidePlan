package io.github.nanunic9379.rideplan.route

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PackProgressTest {
    @Test
    fun addsUpPacksDownloadedTogether() {
        val seen = ArrayList<Long>()
        val p = PackProgress { seen += it }
        p.update("a", 100)
        p.update("b", 50)
        p.update("a", 200)
        assertEquals(listOf(100L, 150L, 250L), seen)
    }

    @Test
    fun neverGoesBack() {
        val seen = ArrayList<Long>()
        val p = PackProgress { seen += it }
        p.update("a", 1_000)
        // A finished pack counts a little less than what was read: nothing is reported.
        p.finish("a", 990)
        p.update("b", 5)
        assertEquals(1_000L, seen.first())
        assertTrue(seen.zipWithNext().all { (x, y) -> y > x })
    }

    @Test
    fun finishedPackKeepsItsBytes() {
        val seen = ArrayList<Long>()
        val p = PackProgress { seen += it }
        p.update("a", 10)
        p.finish("a", 12)
        p.update("b", 3)
        assertEquals(15L, seen.last())
    }

    @Test
    fun widthFollowsTheSwitch() {
        assertEquals(PackProgress.PACK_PARALLEL, PackProgress.width(true))
        assertEquals(1, PackProgress.width(false))
    }
}
