package io.github.nanunic9379.rideplan.ride

import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ElevationTest {
    /** A tile whose height is [f] of (row, col). */
    private fun tile(south: Int, west: Int, side: Int, f: (Int, Int) -> Int): HgtTile {
        val h = ShortArray(side * side)
        for (r in 0 until side) for (c in 0 until side) h[r * side + c] = f(r, c).toShort()
        return HgtTile(south, west, side, h)
    }

    @Test
    fun parsesBothSizesAndRejectsOthers() {
        for (side in listOf(Hgt.SIDE_3_ARC, Hgt.SIDE_1_ARC)) {
            val t = tile(46, 10, side) { r, c -> if (r == 0 && c == 1) Hgt.VOID else r + c }
            val bytes = Hgt.toBytes(t)
            val back = assertNotNull(Hgt.parse("N46E010", bytes))
            assertEquals(side, back.side)
            assertNull(back.sample(0, 1))
            assertEquals(5 + 7, back.sample(5, 7))
        }
        assertNull(Hgt.parse("N46E010", ByteArray(1000)))
        assertNull(Hgt.parse("bad", Hgt.toBytes(tile(0, 0, Hgt.SIDE_3_ARC) { _, _ -> 1 })))
    }

    @Test
    fun negativeHeightsKeepTheirSign() {
        val bytes = Hgt.toBytes(tile(0, 0, Hgt.SIDE_3_ARC) { _, _ -> -120 })
        assertEquals(-120, Hgt.parse("N00E000", bytes)!!.sample(3, 3))
    }

    @Test
    fun tileNames() {
        assertEquals("N46E010", Hgt.name(46.5, 10.45))
        assertEquals("S01W001", Hgt.name(-0.5, -0.5))
        assertEquals("N00E000", Hgt.name(0.0, 0.0))
        assertEquals(46 to 10, Hgt.corner("N46E010"))
        assertEquals(-34 to -58, Hgt.corner("S34W058"))
        assertNull(Hgt.corner("X46E010"))
        assertNull(Hgt.corner("N4E010"))
    }

    @Test
    fun interpolatesBilinearlyAndSkipsVoids() {
        // Height grows with the column: 10 m per grid step eastwards.
        val t = tile(45, 10, Hgt.SIDE_3_ARC) { _, c -> c * 10 }
        val mid = 1200 / 2
        assertEquals(mid * 10.0, t.heightAt(45.5, 10.5)!!, 1e-6)
        // Half a step east of a sample: halfway between two samples.
        assertEquals(mid * 10 + 5.0, t.heightAt(45.5, 10.5 + 0.5 / 1200)!!, 1e-6)
        // A void next to the point is left out and the rest is re-weighted.
        val v = tile(45, 10, Hgt.SIDE_3_ARC) { r, c -> if (r == 600 && c == 601) Hgt.VOID else 100 }
        assertEquals(100.0, v.heightAt(45.5 - 0.5 / 1200, 10.5 + 0.4 / 1200)!!, 1e-6)
        // All four corners void: no height.
        val all = tile(45, 10, Hgt.SIDE_3_ARC) { _, _ -> Hgt.VOID }
        assertNull(all.heightAt(45.5, 10.5))
        // Outside the tile.
        assertNull(t.heightAt(46.5, 10.5))
        // The far edges belong to the tile's grid.
        assertEquals(1200 * 10.0, t.heightAt(45.5, 11.0)!!, 1e-6)
    }

    @Test
    fun hysteresisIgnoresNoiseAndKeepsRealClimbs() {
        // A flat road with 2 m wiggles: no gain.
        val noise = List(200) { 500.0 + if (it % 2 == 0) 0.0 else 2.0 }
        assertEquals(0.0, Elevation.gainOf(noise), 1e-9)
        // A clean climb of 300 m with a 2 m dip inside it still counts as one climb.
        val climb = (0..300).map { 100.0 + it - if (it in 100..101) 2.0 else 0.0 }
        assertEquals(300.0, Elevation.gainOf(climb), 2.0)
        // Up 100, down 50, up 100: 200 climbed.
        val updown = (0..100).map { it.toDouble() } + (1..50).map { 100.0 - it } + (1..100).map { 50.0 + it }
        assertEquals(200.0, Elevation.gainOf(updown), 1e-9)
        // Only descending: nothing.
        assertEquals(0.0, Elevation.gainOf((0..100).map { 500.0 - it }), 1e-9)
        assertEquals(0.0, Elevation.gainOf(listOf(5.0)), 1e-9)
    }

    @Test
    fun samplesAreAboutTheSpacingApart() {
        val line = listOf(LatLon(46.0, 10.0), LatLon(46.0, 10.1))
        val pts = Elevation.samples(line, 40.0)
        val km = distanceKm(line[0], line[1])
        assertEquals(line.first(), pts.first())
        assertEquals(line.last(), pts.last())
        assertTrue(abs(pts.size - (km * 1000 / 40.0 + 1)) <= 2)
        assertEquals(1, Elevation.samples(listOf(LatLon(1.0, 2.0))).size)
        assertTrue(Elevation.samples(emptyList()).isEmpty())
    }

    @Test
    fun tilesAlongRouteInTheOrderMet() {
        val shape = listOf(LatLon(45.9, 9.9), LatLon(45.9, 10.1), LatLon(46.1, 10.1))
        assertEquals(listOf("N45E009", "N45E010", "N46E010"), Elevation.tilesAlong(shape))
    }

    /** A road climbing from 900 to 2757 m over 24 km on a 1 degree tile, with noise of a metre or two. */
    @Test
    fun stelvioLikeClimbIsWithinTenPercent() {
        val lat0 = 46.5
        val t = tile(46, 10, Hgt.SIDE_3_ARC) { r, c ->
            // Heights depend on the longitude only: 900 m at 10.40, 2757 m at 10.62 (about 17 km).
            val lon = 10 + c / 1200.0
            val base = 900 + (lon - 10.40) / (10.62 - 10.40) * (2757 - 900)
            (base + 2 * sin(r * 0.9 + c * 1.3)).toInt()
        }
        val shape = listOf(LatLon(lat0, 10.40), LatLon(lat0, 10.62))
        val stats = assertNotNull(Elevation.stats(shape) { if (it == "N46E010") t else null })
        assertTrue(abs(stats.gainM - 1857) <= 186, "gain ${stats.gainM}")
        assertTrue(abs(stats.maxM - 2757) <= 100, "max ${stats.maxM}")
    }

    @Test
    fun descendingRoadHasNoGainButKeepsTheMax() {
        val t = tile(46, 10, Hgt.SIDE_3_ARC) { _, c -> 3000 - c }
        val shape = listOf(LatLon(46.5, 10.1), LatLon(46.5, 10.5))
        val stats = assertNotNull(Elevation.stats(shape) { t })
        assertEquals(0, stats.gainM)
        assertTrue(stats.maxM in 2870..2880)
    }

    @Test
    fun anyMissingTileHidesTheStats() {
        val t = tile(46, 10, Hgt.SIDE_3_ARC) { _, _ -> 1000 }
        val shape = listOf(LatLon(46.5, 10.5), LatLon(46.5, 11.5))
        assertNull(Elevation.stats(shape) { if (it == "N46E010") t else null })
        assertNull(Elevation.stats(listOf(LatLon(46.5, 10.5))) { t })
    }

    @Test
    fun asksForEachTileOnlyWhenTheRouteEntersIt() {
        val a = tile(46, 10, Hgt.SIDE_3_ARC) { _, _ -> 1000 }
        val b = tile(46, 11, Hgt.SIDE_3_ARC) { _, _ -> 1000 }
        val asked = mutableListOf<String>()
        val shape = listOf(LatLon(46.5, 10.9), LatLon(46.5, 11.1), LatLon(46.5, 10.9))
        assertNotNull(Elevation.stats(shape) { asked += it; if (it == "N46E010") a else b })
        // In, across, and back: three lookups, not one per sample, and nothing kept beyond the tile in use.
        assertEquals(listOf("N46E010", "N46E011", "N46E010"), asked)
    }

    @Test
    fun voidsAreFilledButAMostlyVoidRouteIsNotReported() {
        val some = tile(46, 10, Hgt.SIDE_3_ARC) { r, c -> if (c in 600..602) Hgt.VOID else 1000 }
        val shape = listOf(LatLon(46.5, 10.3), LatLon(46.5, 10.7))
        assertEquals(0, Elevation.stats(shape) { some }!!.gainM)
        val allVoid = tile(46, 10, Hgt.SIDE_3_ARC) { _, _ -> Hgt.VOID }
        assertNull(Elevation.stats(shape) { allVoid })
    }

    @Test
    fun decimatedStorageKeepsEdgesAndShape() {
        val side = Hgt.SIDE_1_ARC
        assertEquals(1201, Hgt.decimatedSide(side, 3))
        val row = ByteArray(side * 2)
        for (c in 0 until side) { row[c * 2] = (c shr 8).toByte(); row[c * 2 + 1] = c.toByte() }
        val out = Hgt.decimateRow(row, side, 3)
        assertEquals(0, out[0].toInt())
        assertEquals(3, out[1].toInt())
        assertEquals(3600, out.last().toInt())
    }

    @Test
    fun textUsesThousandsSeparatorAndFeet() {
        assertEquals("+1,240\u00A0m", Elevation.gainText(1240, false, "en"))
        assertEquals("+1.240\u00A0m", Elevation.gainText(1240, false, "it"))
        assertEquals("2,757\u00A0m", Elevation.lengthText(2757, false, "en"))
        assertEquals("9,045\u00A0ft", Elevation.lengthText(2757, true, "en"))
        assertEquals("+4,068\u00A0ft", Elevation.gainText(1240, true, "en"))
    }

    @Test
    fun sharedTextCarriesTheLineOnlyWhenGiven() {
        val ride = Ride(
            name = "R", track = listOf(LatLon(46.0, 10.0), LatLon(46.1, 10.1)),
            stops = listOf(Stop("A", LatLon(46.0, 10.0)), Stop("B", LatLon(46.1, 10.1))),
            source = Ride.Source.PLANNED,
        )
        val labels = RideSheet.Labels(
            title = { "" }, distance = { "$it km" }, duration = { "$it s" }, totals = { a, b -> "$a/$b" },
            purpose = { it.name }, pause = { "$it min" }, stop = { "Stop $it" }, privatePlace = "private", start = "Start",
            finish = "Finish", approx = "~", late = "late", updated = { it },
            elevation = { e -> "Elevation gain +${e.gainM} m · Max altitude ${e.maxM} m" },
        )
        val with = RideSheet.text(ride, "R", labels, km = 10.0, seconds = 600.0, elevation = ElevationStats(1240, 2757))
        assertTrue("Elevation gain +1240 m · Max altitude 2757 m" in with)
        assertTrue("Elevation" !in RideSheet.text(ride, "R", labels, km = 10.0, seconds = 600.0))
    }
}
