package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.Maneuver
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Satnav-safe GPX (#93): shaping points, turns, XML shape and round trip. */
class GpxShapingTest {
    private val start = LatLon(45.0, 11.0)
    private val kmLat = 1 / 111.195
    private val kmLon = 1 / (111.195 * cos(45.0 * PI / 180))

    /** [northKm] straight north, then [eastKm] east: one right-angle turn. Points every 100 m. */
    private fun lTrack(northKm: Int, eastKm: Int): List<LatLon> = buildList {
        for (i in 0..northKm * 10) add(round(LatLon(start.lat + i * 0.1 * kmLat, start.lon)))
        val corner = last()
        for (i in 1..eastKm * 10) add(round(LatLon(corner.lat, corner.lon + i * 0.1 * kmLon)))
    }

    /** 7 decimals, as in the file: the round trip compares exact points. */
    private fun round(p: LatLon) = LatLon(GpxExport.coord(p.lat).toDouble(), GpxExport.coord(p.lon).toDouble())

    private fun ride(track: List<LatLon>, stops: List<Stop> = listOf(Stop("Start", track.first()), Stop("End", track.last()))) =
        Ride("Pass ride", track, stops, Ride.Source.PLANNED)

    @Test
    fun spacing() {
        // 58 km: 11 points, at most 5 km apart (60 km would be right on the limit).
        val track = lTrack(58, 0)
        val cum = GpxShaping.cumulativeKm(track)
        val shaping = GpxShaping.indices(track, listOf(0.0, cum.last()))
        val km = listOf(0.0) + shaping.map { cum[it] } + cum.last()
        km.zipWithNext { a, b ->
            assertTrue(b - a <= GpxShaping.SPACING_KM + 0.1, "gap $a..$b")
            assertTrue(b - a >= GpxShaping.MIN_GAP_KM - 0.1, "too close $a..$b")
        }
        assertEquals(11, shaping.size)
    }

    @Test
    fun turnFromShape() {
        val track = lTrack(20, 20)
        val cum = GpxShaping.cumulativeKm(track)
        val turns = GpxShaping.sharpBends(track, cum)
        assertEquals(1, turns.size)
        assertEquals(20.0, turns.single(), 0.15)
        // A shaping point right after the turn, on the new road.
        val shaping = GpxShaping.indices(track, listOf(0.0, cum.last()))
        assertTrue(shaping.any { abs(cum[it] - 20.0 - GpxShaping.AFTER_TURN_KM) < 0.11 })
    }

    @Test
    fun gentleCurveIsNotATurn() {
        // 10° every km: a sweeping road, no junction.
        val track = buildList {
            var p = start
            var heading = 0.0
            repeat(200) {
                if (it % 10 == 0) heading += 10.0
                val h = heading * PI / 180
                p = LatLon(p.lat + 0.1 * kmLat * cos(h), p.lon + 0.1 * kmLon * kotlin.math.sin(h))
                add(p)
            }
        }
        assertTrue(GpxShaping.sharpBends(track, GpxShaping.cumulativeKm(track)).isEmpty())
    }

    @Test
    fun turnInstructionsWin() {
        // With turn instructions, only those count: here a right turn at km 10 on a straight road.
        val track = lTrack(30, 0)
        val cum = GpxShaping.cumulativeKm(track)
        val turns = GpxShaping.turnKm(track, cum, listOf(Maneuver(1, "Go", 0, 1), Maneuver(10, "Right", 100, 101)))
        assertEquals(listOf(cum[100]), turns)
    }

    @Test
    fun cappedOnLongRides() {
        val track = lTrack(1500, 1500)
        val cum = GpxShaping.cumulativeKm(track)
        val shaping = GpxShaping.indices(track, listOf(0.0, cum.last()))
        assertTrue(shaping.size <= GpxShaping.MAX_POINTS, "${shaping.size}")
        assertTrue(shaping.size > GpxShaping.MAX_POINTS / 2)
    }

    @Test
    fun routeXml() {
        val track = lTrack(20, 20)
        val pass = Stop("Bar Centrale", track[150], kind = Stop.Kind.PASS)
        val coffee = Stop("Coffee", track[250], plan = StopPlan(pauseMinutes = 20))
        val r = ride(track, listOf(Stop("Start", track.first()), pass, coffee, Stop("End", track.last())))
        val gpx = GpxExport.write(r, "x", GpxMode.ROUTE)
        assertTrue("""xmlns:gpxx="http://www.garmin.com/xmlschemas/GpxExtensions/v3"""" in gpx)
        assertTrue("""xmlns:trp="http://www.garmin.com/xmlschemas/TripExtensions/v1"""" in gpx)
        assertTrue("<trp:Trip><trp:TransportationMode>Motorcycling</trp:TransportationMode></trp:Trip>" in gpx)
        assertFalse("<trk>" in gpx)
        assertFalse("<wpt" in gpx)
        val rtepts = Regex("""<rtept [^>]*>.*?</rtept>""").findAll(gpx).map { it.value }.toList()
        // Start, coffee and end are via points; the pass-by stop and the road points shape.
        assertEquals(3, rtepts.count { "<trp:ViaPoint>" in it })
        assertTrue("<trp:ViaPoint>" in rtepts.first() && "<name>Start</name>" in rtepts.first())
        assertTrue("<trp:ViaPoint>" in rtepts.last() && "<name>End</name>" in rtepts.last())
        val bar = rtepts.single { "Bar Centrale" in it }
        assertTrue("<trp:ShapingPoint/>" in bar && """kind="pass"""" in bar)
        assertTrue(rtepts.single { "Coffee" in it }.contains("<trp:StopDuration>PT20M</trp:StopDuration>"))
        assertTrue(rtepts.count { "<trp:ShapingPoint/>" in it } >= 8)
        // GPX 1.1 order in a route point: name, desc..., then extensions; rte: name, extensions, rtept.
        rtepts.forEach { assertTrue(it.indexOf("</name>") < it.indexOf("<extensions>")) }
        assertTrue(gpx.indexOf("<gpxx:RouteExtension>") < gpx.indexOf("<rtept"))
        assertBalanced(gpx)
    }

    @Test
    fun modes() {
        val r = ride(lTrack(20, 0))
        val track = GpxExport.write(r, "x", GpxMode.TRACK)
        assertFalse("<rte>" in track)
        assertTrue("<trk>" in track && "<wpt" in track)
        val both = GpxExport.write(r, "x", GpxMode.BOTH)
        assertTrue("<rte>" in both && "<trk>" in both && "<trp:ShapingPoint/>" in both)
        // No road: only the stops, whatever was chosen.
        val lines = r.copy(track = emptyList())
        for (mode in GpxMode.entries) {
            val gpx = GpxExport.write(lines, "x", mode)
            assertTrue("<rte>" in gpx, "$mode")
            assertFalse("<trk>" in gpx || "<trp:ShapingPoint/>" in gpx, "$mode")
        }
    }

    @Test
    fun routeRoundTrip() {
        val track = lTrack(20, 20)
        val pass = Stop("Bar Centrale", track[150], kind = Stop.Kind.PASS)
        val r = ride(track, listOf(Stop("Start", track.first()), pass, Stop("Coffee", track[250]), Stop("End", track.last())))
        val back = RideImport.parse(GpxExport.write(r, "x", GpxMode.ROUTE))
        // The road comes back from gpxx:rpt; the shaping points are not stops.
        assertEquals(track, back.track)
        assertEquals(listOf("Start", "Bar Centrale", "Coffee", "End"), back.stops.map { it.name })
        assertEquals(Stop.Kind.PASS, back.stops[1].kind)
        assertEquals(Stop.Kind.STOP, back.stops[2].kind)
    }

    @Test
    fun bothRoundTrip() {
        val track = lTrack(20, 20)
        val r = ride(track, listOf(Stop("Start", track.first()), Stop(null, track[200], kind = Stop.Kind.VIA), Stop("End", track.last())))
        val back = RideImport.parse(GpxExport.write(r, "x", GpxMode.BOTH))
        assertEquals(track, back.track)
        assertEquals(3, back.stops.size)
        assertEquals(Stop.Kind.VIA, back.stops[1].kind)
        // Track only, as before.
        assertEquals(track, RideImport.parse(GpxExport.write(r, "x", GpxMode.TRACK)).track)
    }

    @Test
    fun foreignShapingPointsWithoutRoadStayAsPassPoints() {
        // A route from another app with shaping points but no road: they still shape the road.
        val gpx = """<?xml version="1.0"?><gpx version="1.1" xmlns="http://www.topografix.com/GPX/1/1" xmlns:trp="http://www.garmin.com/xmlschemas/TripExtensions/v1"><rte>
            <rtept lat="45" lon="11"><name>A</name><extensions><trp:ViaPoint/></extensions></rtept>
            <rtept lat="45.1" lon="11"><name>S</name><extensions><trp:ShapingPoint/></extensions></rtept>
            <rtept lat="45.2" lon="11"><name>B</name><extensions><trp:ViaPoint/></extensions></rtept>
            </rte></gpx>"""
        val back = RideImport.parse(gpx)
        assertEquals(listOf("A", "S", "B"), back.stops.map { it.name })
        assertEquals(Stop.Kind.VIA, back.stops[1].kind)
        assertTrue(back.straightLines)
    }

    /** Every opened element is closed, in order. */
    private fun assertBalanced(xml: String) {
        val stack = ArrayDeque<String>()
        Regex("""<(/?)([\w:]+)[^>]*?(/?)>""").findAll(xml).forEach { m ->
            val (close, name, self) = m.destructured
            when {
                self == "/" -> Unit
                close == "/" -> assertEquals(name, stack.removeLast())
                else -> stack.addLast(name)
            }
        }
        assertTrue(stack.isEmpty())
    }
}
