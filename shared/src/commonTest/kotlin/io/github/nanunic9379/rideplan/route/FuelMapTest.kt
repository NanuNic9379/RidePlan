package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FuelMapTest {
    private fun cell(lon: Int, lat: Int, level: Int = 1, fuel: Boolean = true): RoutingPack {
        val id = "l$level-${(lat + 90) * 360 + (lon + 180)}"
        return RoutingPack(
            id, level, listOf(lon.toDouble(), lat.toDouble(), lon + 1.0, lat + 1.0), "$id-7.zip", 1, 1, "ff",
            fuel = if (fuel) FuelFile("fuel-$id-7.tsv", 100, "ee") else null,
        )
    }

    @Test
    fun areaAroundACentreIsAboutTheRadius() {
        val a = FuelMap.around(LatLon(45.0, 10.0), radiusKm = 30.0)
        assertEquals(60.0 / FuelData.KM_PER_DEG_LAT, a.north - a.south, 1e-9)
        // A degree of longitude is shorter at 45 °N: the box is wider in degrees.
        assertTrue(a.east - a.west > a.north - a.south)
        assertTrue(a.contains(LatLon(45.2, 10.3)))
        assertFalse(a.contains(LatLon(45.5, 10.0)))
    }

    @Test
    fun areaIsCutAtThePolesAndTheAntimeridian() {
        val a = FuelMap.around(LatLon(89.9, 179.9), radiusKm = 50.0)
        assertEquals(90.0, a.north)
        assertEquals(180.0, a.east)
    }

    @Test
    fun loadsAgainOnlyAfterTheMapMovedFarEnough() {
        val start = LatLon(45.0, 10.0)
        assertEquals(start, FuelMap.loadCentre(null, start, 12.0))
        // 5 km away: same stations.
        assertEquals(start, FuelMap.loadCentre(start, LatLon(45.045, 10.0), 12.0))
        // 20 km away: load around the new centre.
        val far = LatLon(45.18, 10.0)
        assertEquals(far, FuelMap.loadCentre(start, far, 12.0))
        // Zoomed out: nothing new, the last load stays.
        assertEquals(start, FuelMap.loadCentre(start, far, 8.0))
        assertNull(FuelMap.loadCentre(null, far, 8.0))
    }

    @Test
    fun onlyLevelOneCellsWithAListTouchingTheArea() {
        val inside = cell(10, 45)
        val noList = cell(11, 45, fuel = false)
        val block = cell(8, 44, level = 0)
        val away = cell(20, 45)
        val cells = RoutingCells("7", "d", "3.9.2", listOf(inside, noList, block, away))
        assertEquals(listOf(inside), FuelMap.cellsIn(cells, FuelMap.around(LatLon(45.5, 10.5), 20.0)))
        // A view across the edge of two cells reads both.
        val west = cell(9, 45)
        val both = RoutingCells("7", "d", "3.9.2", listOf(west, inside))
        assertEquals(listOf(west, inside), FuelMap.cellsIn(both, FuelMap.around(LatLon(45.5, 10.0), 10.0)))
    }

    @Test
    fun keepsTheNearestStationsInsideTheAreaOnceEach() {
        val centre = LatLon(45.0, 10.0)
        val area = FuelMap.around(centre, 30.0)
        val near = FuelStation(LatLon(45.01, 10.0), "A")
        val mid = FuelStation(LatLon(45.1, 10.0), "B")
        val edge = FuelStation(LatLon(45.2, 10.0), "C")
        val outside = FuelStation(LatLon(46.0, 10.0), "D")
        val stations = listOf(edge, outside, mid, near, near)
        assertEquals(listOf(edge, mid, near), FuelMap.nearest(stations, centre, area))
        assertEquals(listOf(near, mid), FuelMap.nearest(stations, centre, area, max = 2))
    }

    @Test
    fun featuresCarryNameAndBrandSafely() {
        val json = FuelMap.featuresJson(
            listOf(
                FuelStation(LatLon(45.5, 10.25), "Eni", "Stazione \"Il Ponte\"\\1"),
                FuelStation(LatLon(45.6, 10.5)),
            ),
        )
        val features = Json.parseToJsonElement(json).jsonObject["features"]!!.jsonArray
        assertEquals(2, features.size)
        val first = features[0].jsonObject
        assertEquals("Eni", first["properties"]!!.jsonObject["brand"]!!.jsonPrimitive.content)
        assertEquals("Stazione \"Il Ponte\"\\1", first["properties"]!!.jsonObject["name"]!!.jsonPrimitive.content)
        val coords = first["geometry"]!!.jsonObject["coordinates"]!!.jsonArray.map { it.jsonPrimitive.content.toDouble() }
        assertEquals(listOf(10.25, 45.5), coords)
        assertTrue(features[1].jsonObject["properties"]!!.jsonObject.isEmpty())
        assertEquals(0, Json.parseToJsonElement(FuelMap.featuresJson(emptyList())).jsonObject["features"]!!.jsonArray.size)
    }
}
