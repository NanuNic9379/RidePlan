package io.github.nanunic9379.rideplan.log

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The per-point CSV of an outing (#296 E7). */
class OutingPointsCsvTest {
    // Straight north, about 111 m per 0.001 degrees.
    private val points = listOf(
        TrackPoint(45.12345, 9.54321, 0, 0, 120),
        TrackPoint(45.12445, 9.54321, 4, 54, 121),
        TrackPoint(45.12545, 9.54321, 9, null, 122),
    )

    private fun rows(csv: String) = csv.trimEnd('\n').split('\n')

    @Test
    fun headerAndOneLinePerPoint() {
        val lines = rows(OutingFacts.pointsCsv(points, listOf(0, -12, 31)))
        assertTrue(lines[0].startsWith("# "), "the first line states the units")
        assertTrue("km/h" in lines[0] && "degrees" in lines[0] && "km" in lines[0])
        assertEquals("t_s,speed_kmh,lean_deg,distance_km", lines[1])
        assertEquals(2 + points.size, lines.size)
        assertEquals("0,0,0,0.000", lines[2])
        assertEquals("4,54,-12,0.111", lines[3])
        assertEquals("9,,31,0.222", lines[4])
    }

    @Test
    fun missingLeanIsAnEmptyCellNotZero() {
        val lines = rows(OutingFacts.pointsCsv(points, listOf(5, null, 7)))
        assertEquals("4,54,,0.111", lines[3])
        // No lean data at all: every lean cell is empty.
        rows(OutingFacts.pointsCsv(points, null)).drop(2).forEach { assertEquals("", it.split(',')[2]) }
        // Lean that does not match the track point for point is left out rather than misaligned.
        rows(OutingFacts.pointsCsv(points, listOf(5))).drop(2).forEach { assertEquals("", it.split(',')[2]) }
    }

    @Test
    fun noPositionsAndNoClockTimes() {
        val csv = OutingFacts.pointsCsv(points, listOf(0, -12, 31))
        val header = rows(csv)[1].split(',')
        assertFalse(header.any { "lat" in it || "lon" in it || "time" in it || "date" in it })
        // Neither the coordinates nor any part of them appear anywhere.
        listOf("45.1", "9.54", "45,1", "9,54", "12345", "54321").forEach { assertFalse(it in csv, "found $it") }
        // Only seconds from the start: the first point is 0.
        assertEquals("0", rows(csv)[2].split(',')[0])
        rows(csv).drop(2).forEach { assertEquals(4, it.split(',').size) }
    }

    @Test
    fun emptyTrackHasJustTheHeader() {
        assertEquals(2, rows(OutingFacts.pointsCsv(emptyList(), null)).size)
    }

    @Test
    fun decimalsAlwaysUseADot() {
        assertEquals("0.000", OutingFacts.decimal(0.0, 3))
        assertEquals("1.235", OutingFacts.decimal(1.23456, 3))
        assertEquals("12.050", OutingFacts.decimal(12.05, 3))
        assertEquals("-0.500", OutingFacts.decimal(-0.5, 3))
        assertEquals("0.000", OutingFacts.decimal(-0.0001, 3))
        assertEquals("3", OutingFacts.decimal(2.6, 0))
        val long = OutingFacts.pointsCsv(List(200) { TrackPoint(45.0 + it * 0.01, 9.0, it * 10, 90) }, null)
        rows(long).drop(2).forEach { line -> assertFalse(',' in line.substringAfterLast(',').trim(), line) }
        assertTrue(rows(long).last().substringAfterLast(',').matches(Regex("""\d+\.\d{3}""")))
    }

    @Test
    fun cellsAreEscaped() {
        assertEquals("plain", OutingFacts.csvCell("plain"))
        assertEquals("\"a,b\"", OutingFacts.csvCell("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", OutingFacts.csvCell("say \"hi\""))
        assertEquals("\"two\nlines\"", OutingFacts.csvCell("two\nlines"))
        // The units line holds commas only inside quotes, so it stays one cell.
        assertEquals(OutingFacts.csvCell(OutingFacts.POINTS_CSV_UNITS), rows(OutingFacts.pointsCsv(points, null))[0])
    }
}
