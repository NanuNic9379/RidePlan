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
    fun largeTextKeepsAtMostTwoColumns() {
        fun large(count: Int, columns: Int? = null) = choiceGridLayout(count, columns, largeText = true).map { it.size }
        assertEquals(listOf(2), large(2))
        assertEquals(listOf(2, 1), large(3))
        assertEquals(listOf(2, 2, 2), large(6))
        assertEquals(listOf(2, 2), large(4, columns = 4))
        assertEquals(listOf(1, 1, 1), large(3, columns = 1))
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

    @Test
    fun barCellsAreEqualAndFillTheRowWhenTheyFit() {
        // 4 cells, 3 dividers of 1 px, 403 px: 400 px shared out evenly.
        assertEquals(listOf(100, 100, 100, 100), choiceBarWidths(listOf(60, 90, 70, 80), 1, 403))
        val odd = choiceBarWidths(listOf(10, 10, 10), 0, 100)
        assertEquals(100, odd.sum())
        assertTrue(odd.max() - odd.min() <= 1)
    }

    @Test
    fun barSharesOutSpareRoomWhenEqualCellsDoNotFit() {
        // The widest (150) times 3 does not fit in 300, but the cells' own 250 does.
        assertEquals(listOf(67, 167, 66).sum(), choiceBarWidths(listOf(50, 150, 50), 0, 300).sum())
        assertEquals(listOf(67, 167, 66), choiceBarWidths(listOf(50, 150, 50), 0, 300))
    }

    @Test
    fun barKeepsItsOwnWidthsAndScrollsWhenTooWide() {
        assertEquals(listOf(200, 200, 200), choiceBarWidths(listOf(200, 200, 200), 1, 300))
        assertEquals(emptyList(), choiceBarWidths(emptyList(), 1, 300))
    }

    @Test
    fun scrollingBarNeverEndsOnACellEdge() {
        // Four cells of 100 in 300: the bar would end exactly after the third. The first two grow
        // so the third shows half of itself.
        assertEquals(listOf(125, 125, 100, 100), choiceBarWidths(listOf(100, 100, 100, 100), 0, 300))
        // The fourth would show 60 of 80: the first three grow until it shows 40, half.
        assertEquals(listOf(87, 87, 86, 80), peek(listOf(80, 80, 80, 80), 0, 300))
        // Already cut about in half: left alone.
        assertEquals(listOf(100, 100, 100, 100), peek(listOf(100, 100, 100, 100), 0, 250))
        // The first cell alone is wider than the screen: nothing to grow.
        assertEquals(listOf(400, 100), peek(listOf(400, 100), 0, 300))
    }
}
