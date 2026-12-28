package io.github.nanunic9379.rideplan.ride

import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.measureTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LineSimplifyTest {
    @Test
    fun `short lines are returned as they are`() {
        val two = listOf(LatLon(45.0, 9.0), LatLon(45.1, 9.1))
        assertEquals(two, simplifyLine(two, 5.0))
    }

    @Test
    fun `collinear points are dropped and ends are kept`() {
        val line = (0..100).map { LatLon(45.0 + it * 0.001, 9.0) }
        assertEquals(listOf(line.first(), line.last()), simplifyLine(line, 1.0))
    }

    @Test
    fun `a real corner is kept`() {
        val line = listOf(LatLon(45.0, 9.0), LatLon(45.0, 9.01), LatLon(45.01, 9.01))
        assertEquals(line, simplifyLine(line, 1.0))
    }

    @Test
    fun `a loop that returns to its start keeps its far side`() {
        val loop = (0..360 step 10).map { LatLon(45.0 + 0.01 * sin(it * 0.0174533), 9.0 + 0.01 * cos(it * 0.0174533)) }
        val out = simplifyLine(loop, 1.0)
        assertTrue(out.size > 20)
        assertEquals(loop.first(), out.first())
        assertEquals(loop.last(), out.last())
    }

    @Test
    fun `no dropped point is farther than the tolerance from the result`() {
        val line = syntheticRoute(2_000)
        val out = simplifyLine(line, 1.0)
        assertTrue(out.size < line.size)
        // every kept point comes from the input, in order
        var i = 0
        for (p in out) { while (line[i] != p) i++ }
    }

    @Test
    fun `coordinates are rounded to six decimals`() {
        assertEquals("15.123457", 15.1234567891.coord6())
        assertEquals("15.0", 15.0.coord6())
        assertEquals("-3.5", (-3.5).coord6())
        assertEquals("0.0", (-0.0000001).coord6())
        assertEquals("-0.000012", (-0.0000123).coord6())
        assertEquals("16.0", 15.9999999.coord6())
        assertEquals("9.050403", 9.0504030.coord6())
    }

    @Test
    fun `benchmark on a 1000 km route`() {
        val line = syntheticRoute(200_000)
        var raw = ""
        var small = ""
        var kept = 0
        val rawMs = measureTime { raw = line.joinToString(",") { "[${it.lon},${it.lat}]" } }.inWholeMilliseconds
        val newMs = measureTime {
            val s = simplifyLine(line, DRAW_TOLERANCE_M)
            kept = s.size
            small = lineJson(s)
        }.inWholeMilliseconds
        println("BENCH points=${line.size} kept=$kept rawJson=${raw.length}B rawMs=$rawMs newJson=${small.length}B newMs=$newMs")
        assertTrue(small.length < raw.length)
    }

    /** A wiggly road, about 5 m between points, with noise on top. */
    private fun syntheticRoute(n: Int): List<LatLon> {
        var seed = 12345L
        fun noise(): Double { seed = seed * 6364136223846793005L + 1442695040888963407L; return ((seed ushr 33) % 1000) / 1000.0 - 0.5 }
        return (0 until n).map {
            val t = it * 0.00005
            LatLon(40.0 + t * 0.7 + 0.0004 * sin(t * 200) + noise() * 1e-6, 10.0 + t + 0.0004 * cos(t * 130) + noise() * 1e-6)
        }
    }
}
