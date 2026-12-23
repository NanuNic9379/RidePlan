package io.github.nanunic9379.rideplan.widget

import org.junit.Assert.assertArrayEquals
import org.junit.Test

/** The exported widget receiver only trusts ids that match what Android has bound to it. */
class WidgetIdsTest {
    @Test
    fun `a delete for ids still bound is ignored`() {
        assertArrayEquals(intArrayOf(), WidgetIds.unbound(intArrayOf(1, 2), bound = intArrayOf(1, 2, 3)))
    }

    @Test
    fun `a delete for ids no longer bound goes through`() {
        assertArrayEquals(intArrayOf(2), WidgetIds.unbound(intArrayOf(1, 2), bound = intArrayOf(1, 3)))
    }

    @Test
    fun `a restore only remaps new ids bound to the provider`() {
        val (old, new) = WidgetIds.restorable(intArrayOf(10, 11, 12), intArrayOf(20, 21, 22), bound = intArrayOf(20, 22))
        assertArrayEquals(intArrayOf(10, 12), old)
        assertArrayEquals(intArrayOf(20, 22), new)
    }

    @Test
    fun `a restore with nothing bound remaps nothing`() {
        val (old, new) = WidgetIds.restorable(intArrayOf(10), intArrayOf(20), bound = intArrayOf())
        assertArrayEquals(intArrayOf(), old)
        assertArrayEquals(intArrayOf(), new)
    }
}
