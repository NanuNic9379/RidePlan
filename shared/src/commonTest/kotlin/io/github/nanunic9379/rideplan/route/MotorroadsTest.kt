package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideLink
import io.github.nanunic9379.rideplan.ride.Stop
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Motorroads under 150 cc (#77): the moped profile for the route and the check of its road. */
class MotorroadsTest {
    private val mPerDegLat = 6371008.8 * PI / 180

    private fun at(north: Double) = LatLon(45.0 + north / mPerDegLat, 9.0)

    /** 3 km north, a point every 100 m. */
    private val line = (0..30).map { at(it * 100.0) }

    private fun edge(from: Double, to: Double, way: Long, roadClass: String, name: String? = null) =
        ValhallaTrackCheck.Edge(from, to, way, roadClass, name)

    private val stops = listOf(Stop("A", at(0.0)), Stop("B", at(3000.0)))

    private fun costing(options: RouteOptions): JsonObject = Json.parseToJsonElement(ValhallaRoute.request(stops, options)).jsonObject

    // The route.

    @Test
    fun aSmallBikeIsRoutedWithTheMopedProfileUnlessSwitchedOff() {
        val small = RouteOptions(curves = Curves.MORE, noMotorways = true, avoidHighways = true)
        val on = costing(small)
        assertEquals("motor_scooter", on.getValue("costing").jsonPrimitive.content)
        val options = on.getValue("costing_options").jsonObject
        assertEquals(setOf("motor_scooter"), options.keys)
        val scooter = options.getValue("motor_scooter").jsonObject
        assertEquals("110", scooter.getValue("top_speed").jsonPrimitive.content)
        assertEquals("true", scooter.getValue("exclude_highways").jsonPrimitive.content)

        // The switch is off: the motorcycle profile, with its curves, as before.
        val off = costing(small.copy(avoidMotorroads = false))
        assertEquals("motorcycle", off.getValue("costing").jsonPrimitive.content)
        val motorcycle = off.getValue("costing_options").jsonObject.getValue("motorcycle").jsonObject
        assertEquals("0.75", motorcycle.getValue("use_curvature").jsonPrimitive.content)
        assertFalse("top_speed" in motorcycle)
    }

    @Test
    fun otherBikesKeepTheMotorcycleProfile() {
        for (o in listOf(RouteOptions(), RouteOptions(curves = Curves.MAX, avoidHighways = true))) {
            assertFalse(o.motorScooter)
            assertEquals("motorcycle", costing(o).getValue("costing").jsonPrimitive.content)
            assertFalse("top_speed" in ValhallaRoute.request(stops, o))
        }
    }

    @Test
    fun theMotorroadChoiceIsNotPartOfTheModeAndSurvivesALink() {
        val off = RidingMode.CURVY.options.copy(avoidMotorroads = false)
        assertFalse(off.custom)
        assertEquals(RidingMode.CURVY, off.copy(mode = null).withInferredMode().mode)
        assertEquals(RidingMode.FAST.options.copy(avoidMotorroads = false), RidingMode.FAST.optionsKeeping(off.copy(curves = Curves.NORMAL)))
        // Shared as a link and kept with a saved ride.
        val back = assertNotNull(RideLink.parseOptions(RideLink.optionsCode(off)))
        assertFalse(back.avoidMotorroads)
        assertTrue(assertNotNull(RideLink.parseOptions(RideLink.optionsCode(RidingMode.CURVY.options))).avoidMotorroads)
        assertEquals("NORMAL", RideLink.optionsCode(RouteOptions()))
    }

    // The check.

    @Test
    fun onlyTrunkAndPrimaryRoadsAreCandidates() {
        val edges = listOf(
            edge(0.0, 500.0, 1, "secondary"),
            edge(500.0, 900.0, 2, "primary", "SP1"),
            edge(900.0, 1000.0, 3, "trunk"),
            edge(1000.0, 1200.0, 4, "motorway"),
            edge(1200.0, 1200.0, 5, "trunk"),
        )
        assertEquals(listOf(2L, 3L), ValhallaMotorroads.candidates(edges).map { it.wayId })
    }

    @Test
    fun theWindowsAddOrdinaryRoadOnBothSidesAndJoinWhenTheyMeet() {
        val c = listOf(edge(1000.0, 1200.0, 1, "trunk"), edge(1400.0, 1600.0, 2, "primary"), edge(2900.0, 3000.0, 3, "trunk"))
        val windows = ValhallaMotorroads.windows(c, lineM = 3000.0)
        assertEquals(2, windows.size)
        assertEquals(700.0..1900.0, windows[0])
        assertEquals(2600.0..3000.0, windows[1])
    }

    @Test
    fun aCandidateTheMopedMatchLeavesOutIsAMotorroad() {
        val candidates = listOf(edge(1000.0, 1400.0, 10, "trunk", "SS36"), edge(2000.0, 2300.0, 11, "primary", "SP5"))
        val windows = listOf(
            ValhallaMotorroads.Window(700.0, 1700.0, ways = setOf(1L, 2L)),
            ValhallaMotorroads.Window(1700.0, 2600.0, ways = setOf(11L)),
        )
        val found = ValhallaMotorroads.classify(candidates, windows)
        assertEquals(1, found.size)
        assertEquals(BanKind.MOTORROAD, found.single().kind)
        assertEquals(1000.0, found.single().fromM)
        assertEquals(1400.0, found.single().toM)
        assertEquals("SS36", found.single().name)
    }

    @Test
    fun aWindowThatCouldNotBeMatchedClaimsNothing() {
        val candidates = listOf(edge(1000.0, 1400.0, 10, "trunk"))
        assertTrue(ValhallaMotorroads.classify(candidates, listOf(ValhallaMotorroads.Window(700.0, 1700.0, ways = null))).isEmpty())
        assertTrue(ValhallaMotorroads.classify(candidates, emptyList()).isEmpty())
    }

    @Test
    fun theMopedMatchGetsOnlyTheWindowAndReadsTheWays() {
        val request = Json.parseToJsonElement(ValhallaMotorroads.request(line.take(5))).jsonObject
        assertEquals("motor_scooter", request.getValue("costing").jsonPrimitive.content)
        assertEquals("map_snap", request.getValue("shape_match").jsonPrimitive.content)
        assertEquals(5, Polyline.decode(request.getValue("encoded_polyline").jsonPrimitive.content, 6).size)
        assertEquals(setOf(7L, 9L), ValhallaMotorroads.parseWays("""{"edges":[{"way_id":7},{"way_id":9},{"length":1.0}]}"""))
    }

    @Test
    fun checkFindsTheMotorroadOfARoute() {
        // 3 km; the primary road from 1000 to 1500 m is a motorroad: the moped match uses way 2 instead.
        val edges = listOf(edge(0.0, 1000.0, 1, "secondary"), edge(1000.0, 1500.0, 7, "primary", "SP1"), edge(1500.0, 3000.0, 3, "secondary"))
        val engine = { request: String ->
            val points = Polyline.decode(Json.parseToJsonElement(request).jsonObject.getValue("encoded_polyline").jsonPrimitive.content, 6)
            assertTrue(points.size >= 2)
            """{"edges":[{"way_id":1},{"way_id":2},{"way_id":3}]}"""
        }
        val found = ValhallaMotorroads.check(line, edges, engine)
        assertEquals(listOf(BanKind.MOTORROAD), found.map { it.kind })
        assertEquals(500.0, found.single().lengthM)

        // The moped match uses the same way: it is an ordinary primary road.
        val same = ValhallaMotorroads.check(line, edges) { """{"edges":[{"way_id":7}]}""" }
        assertTrue(same.isEmpty())
        // The engine fails: nothing is claimed.
        assertTrue(ValhallaMotorroads.check(line, edges) { error("down") }.isEmpty())
        // Nothing to check.
        assertTrue(ValhallaMotorroads.check(line, listOf(edge(0.0, 3000.0, 1, "secondary"))) { error("not asked") }.isEmpty())
    }

    @Test
    fun theStretchesOfTheLegsAreJoinedAlongTheWholeRoute() {
        val a = ValhallaRoute.Result(line.take(11), 1.0, 100.0, motorroads = listOf(BanStretch(100.0, 200.0, BanKind.MOTORROAD)))
        val b = ValhallaRoute.Result(line.drop(10), 2.0, 200.0, motorroads = listOf(BanStretch(50.0, 150.0, BanKind.MOTORROAD)))
        val joined = CrossArea.join(listOf(a, b), listOf(AreaLeg("it", 0, 1), AreaLeg("alps", 1, 2)))
        assertEquals(2, joined.motorroads.size)
        // The second leg starts 1 km along the joined line.
        assertEquals(1050.0, joined.motorroads[1].fromM, 5.0)
        assertEquals(1150.0, joined.motorroads[1].toM, 5.0)
    }

    @Test
    fun aNewRouteForgetsTheOldWarnings() {
        val ride = Ride(null, line, stops, Ride.Source.PLANNED, motorroads = listOf(BanStretch(0.0, 100.0, BanKind.MOTORROAD)))
        assertTrue(ride.copy(route = RouteInfo(3.0, 300.0, "r", "d", "e")).unrouted().motorroads.isEmpty())
    }
}
