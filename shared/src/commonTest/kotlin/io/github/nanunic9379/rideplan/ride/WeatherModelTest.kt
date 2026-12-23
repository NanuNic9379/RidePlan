package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.RouteIndex
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WeatherModelTest {
    private val hour = 3_600_000L

    /** A point with a temperature per hour starting at hour 10 of the epoch day. */
    private fun point(along: Double, vararg t: Double?) = RoutePointWeather(along, 10 * hour, t.toList())

    @Test
    fun temperatureFollowsTheHourOfTheEta() {
        val p = point(0.0, 10.0, 6.0, 2.0)
        assertEquals(10.0, p.tempAt(10 * hour)!!, 1e-9)
        assertEquals(6.0, p.tempAt(11 * hour)!!, 1e-9)
        assertEquals(8.0, p.tempAt(10 * hour + hour / 2)!!, 1e-9)
        // Within 90 minutes of the run it is clamped to its edge, farther away there is no answer.
        assertEquals(2.0, p.tempAt(13 * hour)!!, 1e-9)
        assertNull(p.tempAt(20 * hour))
        assertNull(p.tempAt(5 * hour))
    }

    @Test
    fun missingHoursUseTheNeighbour() {
        val p = point(0.0, null, 6.0)
        assertEquals(6.0, p.tempAt(10 * hour + hour / 4)!!, 1e-9)
        assertNull(point(0.0, null, null).tempAt(10 * hour))
    }

    @Test
    fun temperatureIsInterpolatedAlongTheRoute() {
        val m = WeatherModel(listOf(point(100_000.0, 0.0, 0.0), point(0.0, 10.0, 10.0)))
        assertEquals(5.0, m.tempAt(50_000.0, 10 * hour)!!, 1e-9)
        assertEquals(10.0, m.tempAt(-5.0, 10 * hour)!!, 1e-9)
        assertEquals(0.0, m.tempAt(500_000.0, 10 * hour)!!, 1e-9)
    }

    @Test
    fun coldAlongFindsThePassBetweenStops() {
        // Warm at both ends, 1 degree at 60 km (a point between stops).
        val m = WeatherModel(listOf(point(0.0, 12.0), point(60_000.0, 1.0), point(120_000.0, 12.0)))
        val eta = { _: Double -> 10 * hour }
        val first = assertNotNull(m.coldAlongM(0.0, 5.0, eta))
        assertTrue(first in 35_000.0..60_000.0, "first cold place $first")
        assertEquals(60_000.0, assertNotNull(m.coldestAhead(0.0, 5.0, eta, 100_000.0)).alongM, 1e-9)
        assertNull(m.coldestAhead(0.0, 5.0, eta, 20_000.0), "too far ahead")
        assertNull(m.coldAlongM(100_000.0, 5.0, eta, 20_000.0), "the pass is behind")
    }

    @Test
    fun aLateRiderReadsALaterHour() {
        val m = WeatherModel(listOf(point(0.0, 12.0, 12.0, 2.0)))
        assertNull(m.coldAlongM(0.0, 5.0, { 10 * hour }))
        assertEquals(0.0, assertNotNull(m.coldAlongM(0.0, 5.0, { 12 * hour })), 1e-9)
    }

    @Test
    fun forecastWithoutRouteHasNoModel() {
        assertNull(RideForecast(0, 0, "k", emptyList()).model())
        assertNotNull(RideForecast(0, 0, "k", emptyList(), listOf(point(0.0, 1.0))).model())
    }

    @Test
    fun oldKeptForecastsStillDecode() {
        val old = """{"fetchedAt":1,"date":2,"key":"k","stops":[]}"""
        assertEquals(emptyList(), Json.decodeFromString<RideForecast>(old).route)
        val f = RideForecast(1, 2, "k", emptyList(), listOf(point(5.0, 1.0, null)))
        assertEquals(f, Json.decodeFromString<RideForecast>(Json.encodeToString(RideForecast.serializer(), f)))
    }

    // ---- samples between the stops ----------------------------------------------------------

    private val a = LatLon(45.0, 9.0)
    private val b = LatLon(45.0, 10.0) // ~78 km east
    private val c = LatLon(45.0, 11.0)
    private val line = (0..40).map { LatLon(45.0, 9.0 + it * 0.05) }
    private val stops = listOf(Stop("A", a), Stop("B", b, plan = StopPlan(pauseMinutes = 60)), Stop("C", c))
    private val minutes = mapOf(0 to 8 * 60, 1 to 10 * 60, 2 to 13 * 60)

    @Test
    fun samplesAreEvenByDistanceAtTheirEta() {
        val samples = RouteWeather.samples(RouteIndex(line), stops, minutes, 0L, emptyList())
        // ~157 km at one point per 20 km.
        assertEquals(7, samples.size)
        assertTrue(samples.all { it.stop == RouteWeather.ROUTE_ONLY && it.alongM != null })
        val alongs = samples.map { it.alongM!! }
        val gaps = alongs.zipWithNext { x, y -> y - x }
        assertTrue(gaps.max() - gaps.min() < 1.0, "even spacing")
        // Before B (78 km, arrival 10:00) the ETA is in the first leg, after it past the 1 h pause.
        val times = samples.map { it.at / 60_000.0 }
        assertTrue(times.zipWithNext().all { (x, y) -> y > x })
        assertTrue(times.first() in 8 * 60.0..10 * 60.0)
        assertTrue(times.last() > 11 * 60.0 && times.last() < 13 * 60.0)
        // The ETA agrees with the TimeModel at the stop: leaves B at 11:00.
        val (model, start) = RouteWeather.timeModel(stops, listOf(0.0, RouteIndex(line).alongOf(b)!!.alongM, RouteIndex(line).alongOf(c)!!.alongM), minutes)!!
        assertEquals(10 * 60.0 + 60.0, model.clockAt(start, 0.0, model.lengthM / 2 + 1.0) - ridingBeyondB(model), 5.0)
    }

    private fun ridingBeyondB(model: TimeModel): Double = model.ridingSeconds(model.stops.first().alongM, model.lengthM / 2 + 1.0) / 60

    @Test
    fun routeSamplesStayOutOfPrivateZones() {
        val all = RouteWeather.samples(RouteIndex(line), stops, minutes, 0L, emptyList())
        val mid = RouteIndex(line).pointAt(all[2].alongM!!)!!
        val zone = PrivateZone("z", "home", mid.lat, mid.lon, 3000)
        val kept = RouteWeather.samples(RouteIndex(line), stops, minutes, 0L, listOf(zone))
        assertEquals(all.size - 1, kept.size)
        assertTrue(kept.none { it.alongM == all[2].alongM })
    }

    @Test
    fun noTimeNoPoints() {
        assertTrue(RouteWeather.samples(RouteIndex(line), stops, mapOf(1 to 600), 0L, emptyList()).isEmpty())
    }

    @Test
    fun theCountIsCappedAndSamplesAreCoarse() {
        val long = (0..400).map { LatLon(45.0, 9.0 + it * 0.05) }
        val st = listOf(Stop("A", long.first()), Stop("B", long.last()))
        val s = RouteWeather.samples(RouteIndex(long), st, mapOf(0 to 480, 1 to 900), 0L, emptyList())
        assertEquals(RouteWeather.MAX_POINTS, s.size)
        assertTrue(s.all { RideWeather.round(it.lat, RideWeather.FINE_STEP) == it.lat })
    }

    @Test
    fun oneRequestCarriesStopsAndRoutePoints() {
        val index = RouteIndex(line)
        val stopSamples = RideWeather.samplesAt(minutes, stops, 0L, alongs = { i -> index.alongOf(stops[i].point)?.alongM })
        val between = RouteWeather.samples(index, stops, minutes, 0L, emptyList())
        val all = stopSamples + between
        val url = assertNotNull(RideWeather.url(all))
        assertTrue(url.startsWith(RideWeather.BASE_URL + "?latitude="))
        assertEquals(1, url.split("?").size - 1, "a single GET")
        assertTrue(!url.contains("name") && !url.contains("id="), "only coordinates and times")
        // pick keeps the stops as before, pickRoute adds every point with a place on the route.
        val series = RideWeather.points(all).map { (lat, _) ->
            RideWeather.Series(LongArray(48) { it * hour }, DoubleArray(48) { 20.0 - lat * 0 }, DoubleArray(48), DoubleArray(48), DoubleArray(48), DoubleArray(48), null)
        }
        assertEquals(stopSamples.size, RideWeather.pick(all, series).size)
        val route = RideWeather.pickRoute(all, series)
        assertEquals(all.size, route.size)
        assertEquals(route.sortedBy { it.alongM }, route)
        assertTrue(route.all { it.temps.size in 2..13 })
    }
}
