package io.github.nanunic9379.rideplan.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChoiceGridTest {
    private fun shape(count: Int, columns: Int? = null) = choiceGridLayout(count, columns).map { row -> row.size }

    @Test
    fun columnsFollowTheOptionCount() {
        assertEquals(listOf(1), shape(1))
        assertEquals(listOf(3), shape(3))
        assertEquals(listOf(2, 2), shape(4))
        assertEquals(listOf(3, 2), shape(5))
        assertEquals(listOf(3, 3), shape(6))
        assertEquals(listOf(3, 3, 1), shape(7))
        assertEquals(emptyList(), shape(0))
    }

    @Test
    fun columnsCanBeForcedAndAreClamped() {
        assertEquals(listOf(1, 1, 1), shape(3, columns = 1))
        assertEquals(listOf(4, 3), shape(7, columns = 4))
        assertEquals(listOf(2), shape(2, columns = 5))
    }

    @Test
    fun aShortLastRowStretchesAcrossTheBlock() {
        val last = choiceGridLayout(5).last()
        assertTrue(last.all { it.rowSize == 2 })
        assertEquals(listOf(3, 4), last.map { it.index })
    }

    @Test
    fun onlyTheOuterCornersOfTheBlockAreRounded() {
        val cells = choiceGridLayout(5).flatten()
        fun corners(i: Int) = cells[i].let { listOf(it.topStart, it.topEnd, it.bottomStart, it.bottomEnd) }
        assertEquals(listOf(true, false, false, false), corners(0))
        assertEquals(listOf(false, false, false, false), corners(1))
        assertEquals(listOf(false, true, false, false), corners(2))
        assertEquals(listOf(false, false, true, false), corners(3))
        assertEquals(listOf(false, false, false, true), corners(4))
        assertEquals(4, cells.sumOf { c -> listOf(c.topStart, c.topEnd, c.bottomStart, c.bottomEnd).count { it } })
    }

    @Test
    fun aSingleRowIsASegmentedButton() {
        val row = choiceGridLayout(3).single()
        assertEquals(listOf(true, false, false), row.map { it.topStart && it.bottomStart })
        assertEquals(listOf(false, false, true), row.map { it.topEnd && it.bottomEnd })
        val single = choiceGridLayout(1).single().single()
        assertTrue(single.topStart && single.topEnd && single.bottomStart && single.bottomEnd)
    }
}
