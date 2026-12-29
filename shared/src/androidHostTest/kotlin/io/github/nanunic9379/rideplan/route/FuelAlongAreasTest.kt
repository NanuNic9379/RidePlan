package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Fuel stops added along the road of a ride across areas (#1023): same areas, same corridors. */
class FuelAlongAreasTest {
    private val index = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
        .map { File(it, "shared/src/androidHostTest/fixtures/published-areas-2026-12-24.json") }
        .first { it.isFile }
    private val areas = RoutingAreas.parse(index.readText())
    private val byId = areas.associateBy { it.id }

    private val udine = LatLon(46.06, 13.24)
    private val bamberg = LatLon(49.89, 10.89)
    private val odense = LatLon(55.40, 10.40)
    private val stockholm = LatLon(59.33, 18.07)
    private val ride = listOf(udine, bamberg, odense, stockholm)
    private val base = assertNotNull(CrossArea.split(areas, ride))

    /** The ride with [fuel] after the stop at each key, and the legs it is split into. */
    private fun with(fuel: Map<Int, List<LatLon>>): Pair<List<LatLon>, List<AreaLeg>> {
        val all = ride.flatMapIndexed { i, p -> listOf(p) + fuel[i].orEmpty() }
        val added = fuel.values.flatten().toSet()
        return all to assertNotNull(CrossArea.split(areas, all, all.indices.filterTo(HashSet()) { all[it] in added }))
    }

    private fun check(all: List<LatLon>, legs: List<AreaLeg>) {
        assertEquals(base.map { it.area }, legs.map { it.area })
        // Every stop is on a leg, in order; one where the area changes is on both.
        assertEquals(all, legs.flatMap { it.points(all).filter(all::contains) }.distinct())
        for (leg in legs) {
            assertTrue(leg.points(all).size > 1, "$leg")
            assertTrue(leg.points(all).all(byId.getValue(leg.area)::covers), "$leg leaves its area")
        }
        for ((a, b) in legs.zipWithNext()) {
            assertEquals(a.after, b.before)
            if (a.after == null) assertEquals(a.last, b.first)
        }
        // Without the fuel stops the corridor of each leg is the one it had.
        legs.zip(base).forEach { (leg, old) ->
            val data = leg.dataPoints(all)
            assertEquals(old.points(ride), data.points.filterIndexed { i, _ -> i !in data.fuel })
        }
    }

    @Test
    fun fuelStopsInsideTheAreasKeepTheLegs() {
        val (all, legs) = with(mapOf(0 to listOf(LatLon(46.50, 11.35), LatLon(47.98, 10.18)), 1 to listOf(LatLon(52.1, 10.5)), 2 to listOf(LatLon(56.3, 13.0), LatLon(58.4, 15.6))))
        check(all, legs)
        assertEquals(base.map { it.after }, legs.map { it.after })
    }

    @Test
    fun theAreaChangesAtAFuelStopThatIsInBoth() {
        val change = base.indexOfFirst { it.after != null }
        val junction = base[change].after!!
        // Next to the hidden junction, so that it could be before or after it.
        val near = LatLon(junction.lat, junction.lon + 0.02)
        val (all, legs) = with(mapOf(0 to listOf(near)))
        check(all, legs)
        assertEquals(null, legs[change].after)
        assertEquals(near, all[legs[change].last])
        assertEquals(near, all[legs[change + 1].first])
        assertEquals(near to junction, legs[change].dataPoints(all).links.single())
    }

    @Test
    fun aFuelStopFarFromTheChangeLeavesTheJunction() {
        val change = base.indexOfFirst { it.after != null }
        val junction = base[change].after!!
        val a = byId.getValue(base[change].area)
        val b = byId.getValue(base[change + 1].area)
        // In both areas, but far enough from the junction to know its side.
        val far = (-30..30).flatMap { y -> (-30..30).map { x -> LatLon(junction.lat + y * 0.1, junction.lon + x * 0.1) } }
            .firstOrNull { distanceKm(it, junction) > CrossArea.CHANGE_KM + 5 && CrossArea.depth(a, b, it) > CrossArea.MIN_DEPTH_KM }
        val (all, legs) = with(mapOf(0 to listOf(assertNotNull(far))))
        check(all, legs)
        assertEquals(junction, legs[change].after)
    }

    @Test
    fun aFuelStopInNoneOfTheAreasIsAPlainStop() {
        val lyon = LatLon(45.76, 4.84)
        val all = listOf(udine, lyon, bamberg)
        assertEquals(CrossArea.split(areas, all), CrossArea.split(areas, all, setOf(1)))
    }

    @Test
    fun aRideInOneAreaStaysInOne() {
        val all = listOf(LatLon(41.12, 16.87), LatLon(42.46, 14.21), LatLon(43.62, 13.51))
        assertEquals(1, assertNotNull(CrossArea.split(areas, all, setOf(1))).size)
    }
}
