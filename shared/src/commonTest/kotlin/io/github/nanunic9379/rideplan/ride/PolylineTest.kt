package io.github.nanunic9379.rideplan.ride

import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The short cuts for long roads (#1019) find the same places as a look at every segment. */
class PolylineTest {
    private fun road(seed: Int, lat0: Double, lon0: Double): List<LatLon> {
        val random = Random(seed)
        var lat = lat0; var lon = lon0; var heading = random.nextDouble(6.28)
        return List(3000) {
            heading += random.nextDouble(-0.5, 0.5)
            lat += 0.002 * cos(heading); lon += 0.002 * sin(heading)
            LatLon(lat, lon)
        }
    }

    private fun nearest(line: Polyline, p: LatLon, from: Int): Double {
        // Many points for each segment: near enough to say what the least distance is.
        return (from until line.points.size - 1).minOf { j ->
            val a = line.points[j]; val b = line.points[j + 1]
            (0..20).minOf { distanceKm(p, LatLon(a.lat + (b.lat - a.lat) * it / 20, a.lon + (b.lon - a.lon) * it / 20)) }
        }
    }

    @Test
    fun aPointIsProjectedOnTheNearestPartOfTheRoad() {
        val random = Random(3)
        for ((seed, at) in listOf(LatLon(41.0, 16.0), LatLon(-1.0, -0.5), LatLon(68.0, 20.0), LatLon(10.0, 179.0)).withIndex()) {
            val line = Polyline(road(seed, at.lat, at.lon))
            repeat(25) {
                val around = line.points[random.nextInt(line.points.size)]
                val p = LatLon(around.lat + random.nextDouble(-0.2, 0.2), around.lon + random.nextDouble(-0.2, 0.2))
                val from = random.nextInt(2000)
                val (seg, pos) = line.project(p, from, preferLate = it % 2 == 0)
                assertTrue(seg >= from)
                val found = distanceKm(p, line.pointAt(pos))
                assertTrue(found <= nearest(line, p, from) + 1e-3, "$found km at $p")
            }
        }
    }

    @Test
    fun aLoopEndsAtItsLastPass() {
        val loop = road(1, 41.0, 16.0).let { it + it.reversed() }
        val line = Polyline(loop)
        assertEquals(0.0, line.project(loop.first(), 0).second, 1e-6)
        assertEquals(line.length, line.project(loop.first(), 0, preferLate = true).second, 1e-6)
    }

    @Test
    fun aPlaceAlongTheRoadIsOnItsSegment() {
        val line = Polyline(road(2, 41.0, 16.0))
        for (i in listOf(0, 1, 777, 2998, 2999)) assertTrue(distanceKm(line.points[i], line.pointAt(line.cum[i])) < 1e-6)
        val middle = (line.cum[500] + line.cum[501]) / 2
        assertEquals(distanceKm(line.points[500], line.pointAt(middle)), distanceKm(line.points[501], line.pointAt(middle)), 1e-6)
    }
}
