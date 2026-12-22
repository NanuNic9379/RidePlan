package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Stop
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Junction selection on the real catalogue (#663): the outlines in the .poly files in data/outlines and the
 * areas in data/routing-areas.json, not the synthetic fixtures of [CrossAreaTest]. Four rides
 * across areas: how the legs split, that the junctions stay hidden from the rider (no stop of the
 * ride, none in the stop list) and that each lies at least [CrossArea.DEEP_KM] inside both outlines.
 */
class CrossAreaRealOutlinesTest {
    private val dataDir: File = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
        .map { File(it, "data") }
        .first { File(it, "routing-areas.json").isFile }

    private val areas: List<RoutingArea> = Json.parseToJsonElement(File(dataDir, "routing-areas.json").readText())
        .jsonObject.getValue("areas").jsonArray.filter { it.jsonObject.getValue("id").jsonPrimitive.content != "planet" }.map { item ->
            val o = item.jsonObject
            val id = o.getValue("id").jsonPrimitive.content
            val bbox = o.getValue("bbox").jsonArray.map { it.jsonPrimitive.double }
            val poly = o["poly"]?.jsonPrimitive?.content?.let { File(dataDir.parentFile, it) }?.takeIf { it.isFile }
            RoutingArea(id, id, "routing-$id", bbox, poly?.let(::readPoly).orEmpty())
        }
    private val byId = areas.associateBy { it.id }

    /** Osmosis .poly: sections of "name, ring points, END"; a name with "!" is a hole (the even-odd rule handles it). */
    private fun readPoly(file: File): List<RoutingArea.Ring> {
        val rings = ArrayList<RoutingArea.Ring>()
        var lats = ArrayList<Double>()
        var lons = ArrayList<Double>()
        var open = false
        for (line in file.readLines().drop(1).map { it.trim() }.filter { it.isNotEmpty() }) {
            when {
                line == "END" && open -> {
                    rings += RoutingArea.Ring(lats.toDoubleArray(), lons.toDoubleArray())
                    lats = ArrayList()
                    lons = ArrayList()
                    open = false
                }
                line == "END" -> {}
                line[0].isLetter() || line[0] == '!' || (line.all { it.isDigit() } && !open) -> open = true
                else -> {
                    val (lon, lat) = line.split(Regex("\\s+")).map { it.toDouble() }
                    lons += lon
                    lats += lat
                }
            }
        }
        return rings
    }

    private val milan = LatLon(45.46, 9.19)
    private val bolzano = LatLon(46.50, 11.35)
    private val innsbruck = LatLon(47.27, 11.39)
    private val munich = LatLon(48.14, 11.58)
    private val paris = LatLon(48.86, 2.35)
    private val bordeaux = LatLon(44.84, -0.58)
    private val madrid = LatLon(40.42, -3.70)
    private val trieste = LatLon(45.65, 13.78)
    private val ljubljana = LatLon(46.06, 14.51)
    private val zagreb = LatLon(45.81, 15.98)
    private val lyon = LatLon(45.76, 4.84)
    private val turin = LatLon(45.07, 7.69)

    @Test
    fun theCatalogueIsRead() {
        assertTrue(areas.size > 80)
        for (id in listOf("it", "alps", "germany-south", "france-north", "france-south", "iberia", "balkans")) {
            assertTrue(byId.getValue(id).hasOutline, id)
        }
    }

    @Test
    fun milanToMunichChangesAreaTwiceOnTheWayThroughAustria() {
        val ride = listOf(milan, bolzano, innsbruck, munich)
        val legs = checked(ride)
        assertEquals(listOf("it", "austria-hungary", "germany-south"), legs.map { it.area })
        assertEquals(listOf(0 to 1, 2 to 2, 3 to 3), legs.map { it.first to it.last })
        assertEquals(2, legs.count { it.after != null })
    }

    @Test
    fun milanToMunichWithNoStopInTheAlpsIsBridgedThroughTheAlps() {
        // Italy and Germany South do not overlap: only the Alps (no stop of the ride) bridge them.
        assertTrue(byId.getValue("it").covers(milan) && byId.getValue("germany-south").covers(munich))
        val legs = checked(listOf(milan, munich))
        assertEquals(listOf("it", "alps", "germany-south"), legs.map { it.area })
        assertEquals(listOf(false, true, false), legs.map { it.bridge })
        assertEquals(listOf(0 to 0, 1 to 0, 1 to 1), legs.map { it.first to it.last })
    }

    @Test
    fun parisToMadridChangesAreaInTheSouthOfFrance() {
        val ride = listOf(paris, bordeaux, madrid)
        val legs = checked(ride)
        assertEquals(listOf("france-north", "france-south", "iberia"), legs.map { it.area })
        assertEquals(listOf(0 to 0, 1 to 1, 2 to 2), legs.map { it.first to it.last })
        assertEquals(2, legs.count { it.after != null })
    }

    @Test
    fun parisToMadridWithNoStopInSouthernFranceIsBridgedThroughSouthernFrance() {
        val legs = checked(listOf(paris, madrid))
        assertEquals(listOf("france-north", "france-south", "iberia"), legs.map { it.area })
        assertEquals(listOf(false, true, false), legs.map { it.bridge })
    }

    @Test
    fun aStopInTheMiddleOfNowhereStillCannotBeSplit() {
        // Milan to Tokyo: no stop-less chain of areas joins them, so the fallback (no split) stays.
        assertNull(CrossArea.split(areas, listOf(milan, LatLon(35.68, 139.69))))
    }

    @Test
    fun triesteLjubljanaZagrebIsOneLegInTheBalkans() {
        // Trieste is in Italy and the Balkans: the whole ride stays in one build, no junction.
        val legs = checked(listOf(trieste, ljubljana, zagreb))
        assertEquals(listOf(AreaLeg("balkans", 0, 2)), legs)
    }

    @Test
    fun lyonToTurinChangesAreaInTheWesternAlps() {
        val ride = listOf(lyon, turin)
        val legs = checked(ride)
        assertEquals(listOf("france-south", "alps"), legs.map { it.area })
        val junction = assertNotNull(legs.first().after)
        // Between the two cities, not off in another country.
        assertTrue(junction.lon in lyon.lon..turin.lon, "$junction")
    }

    /**
     * Splits the ride and checks what every ride must keep: the legs cover every stop in order, each
     * leg's points are inside its own area, every junction is shared by the two legs around it,
     * hidden (not one of the ride's stops, unnamed in the stops routed) and at least
     * [CrossArea.DEEP_KM] inside both outlines.
     */
    private fun checked(ride: List<LatLon>): List<AreaLeg> {
        val legs = assertNotNull(CrossArea.split(areas, ride))
        assertEquals(0, legs.first().first)
        assertEquals(ride.lastIndex, legs.last().last)
        assertNull(legs.first().before)
        assertNull(legs.last().after)
        for ((a, b) in legs.zipWithNext()) {
            assertTrue(b.first == a.last || b.first == a.last + 1, "$a then $b")
            // A junction exists only where the ride passes between two stops; at a shared stop there is none.
            assertEquals(b.first == a.last + 1, a.after != null, "$a then $b")
            assertEquals(a.after, b.before)
            a.after?.let { j ->
                val from = byId.getValue(a.area)
                val into = byId.getValue(b.area)
                val depth = CrossArea.depth(from, into, j)
                assertTrue(depth >= CrossArea.DEEP_KM, "junction ${a.area} - ${b.area} only $depth km deep")
                // The same distance to the edge of each outline, measured on its own.
                assertTrue(CrossArea.edgeKm(from, j) >= CrossArea.DEEP_KM && CrossArea.edgeKm(into, j) >= CrossArea.DEEP_KM)
                assertTrue(from.covers(j) && into.covers(j))
                assertFalse(j in ride, "the junction is a stop of the ride")
            }
        }
        val stops = ride.mapIndexed { i, p -> Stop("Stop $i", p) }
        for (leg in legs) {
            val area = byId.getValue(leg.area)
            assertTrue(leg.points(ride).all(area::covers), "$leg")
            // The engine gets the junctions as unnamed stops; the ride's own stops keep their names.
            val routed = leg.stops(stops)
            val own = routed.filter { it.name != null }
            assertEquals(stops.subList(leg.first, leg.last + 1), own)
            assertEquals(routed.size - own.size, listOfNotNull(leg.before, leg.after).size)
        }
        // None of the stops of the ride is lost or repeated by a junction.
        assertEquals(ride.size, legs.sumOf { it.last - it.first + 1 } - legs.zipWithNext().count { (a, b) -> b.first == a.last })
        return legs
    }
}
