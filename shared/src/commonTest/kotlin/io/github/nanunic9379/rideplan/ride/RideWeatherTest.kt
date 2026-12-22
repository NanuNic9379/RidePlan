package io.github.nanunic9379.rideplan.ride

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(ExperimentalTime::class)
class RideWeatherTest {
    private val cet = 60
    private fun utc(text: String) = Instant.parse(text).toEpochMilliseconds()

    private val home = LatLon(45.46427, 9.18951)
    private val pass = LatLon(46.52860, 10.45330)
    private val via = LatLon(45.9, 9.6)
    private val finish = LatLon(46.13696, 9.56789)

    // Leaving home at 08:00, a planned stop at the pass, a map via point and the finish.
    private val ride = Ride(
        "Stelvio",
        emptyList(),
        listOf(
            Stop("Home", home, plan = StopPlan(time = 8 * 60)),
            Stop("Passo dello Stelvio", pass, plan = StopPlan(pauseMinutes = 30)),
            Stop(null, via, kind = Stop.Kind.VIA),
            Stop("Lake", finish),
        ),
        Ride.Source.PLANNED,
    )
    private val table = Timetable.of(ride, km = 300.0, seconds = 6 * 3600.0, legs = listOf(3 * 3600.0, 2 * 3600.0, 3600.0))
    private val day = RideWeather.localDay(utc("2026-12-12T10:00:00Z"), cet)
    private val midnight = RideWeather.midnightOf(day, cet)

    @Test
    fun daysAndDates() {
        assertEquals(utc("2026-12-11T23:00:00Z"), midnight)
        assertEquals("2026-12-12", RideWeather.isoDate(day))
        // Late evening UTC is already the next day on a phone ahead of UTC.
        assertEquals(day, RideWeather.localDay(utc("2026-12-11T23:30:00Z"), cet))
        assertEquals("1970-01-01", RideWeather.isoDate(0))
    }

    @Test
    fun rideDayStaysWithinTheForecast() {
        assertEquals(100, RideWeather.rideDay(null, 100))
        assertEquals(105, RideWeather.rideDay(105, 100))
        assertEquals(115, RideWeather.rideDay(115, 100))
        // Past, or beyond the 16 days: today.
        assertEquals(100, RideWeather.rideDay(99, 100))
        assertEquals(100, RideWeather.rideDay(116, 100))
    }

    @Test
    fun aStopInsideAPrivateZoneIsNotAskedAbout() {
        val zone = PrivateZone("h", "Home", home.lat, home.lon, 500)
        val samples = RideWeather.samples(table, ride.stops, midnight, listOf(zone))
        assertEquals(listOf(1, 3), samples.map { it.stop })
        val url = RideWeather.url(samples)!!
        assertFalse(url.contains("latitude=45.5"), url)
    }

    @Test
    fun roundingSnapsToTheGrid() {
        assertEquals(45.5, RideWeather.round(45.46427, RideWeather.COARSE_STEP))
        assertEquals(9.2, RideWeather.round(9.18951, RideWeather.COARSE_STEP))
        assertEquals(46.55, RideWeather.round(46.5286, RideWeather.FINE_STEP))
        assertEquals(10.45, RideWeather.round(10.4533, RideWeather.FINE_STEP))
        assertEquals(-0.1, RideWeather.round(-0.12, RideWeather.COARSE_STEP))
    }

    @Test
    fun samplesAreRoundedStopsAtTheirTimes() {
        val samples = RideWeather.samples(table, ride.stops, midnight, emptyList())
        // The via point of the map is not a stop of the sheet.
        assertEquals(listOf(0, 1, 3), samples.map { it.stop })
        // Start and finish on the coarse grid, the pass on the fine one: never the exact points.
        assertEquals(RideWeather.Sample(0, 45.5, 9.2, utc("2026-12-12T07:00:00Z")), samples[0])
        assertEquals(RideWeather.Sample(1, 46.55, 10.45, utc("2026-12-12T10:00:00Z")), samples[1])
        // Three hours, the 30 minute pause, three more hours.
        assertEquals(RideWeather.Sample(3, 46.1, 9.6, utc("2026-12-12T13:30:00Z")), samples[2])
        for (s in samples) {
            assertFalse(s.lat == home.lat || s.lat == pass.lat || s.lat == finish.lat)
        }
    }

    @Test
    fun noTimesNoSamples() {
        val plain = ride.copy(stops = ride.stops.map { it.copy(plan = null) })
        assertTrue(RideWeather.samples(Timetable.of(plain, km = 300.0, seconds = 6 * 3600.0), plain.stops, midnight, emptyList()).isEmpty())
    }

    @Test
    fun manyStopsAreThinnedKeepingStartAndFinish() {
        val stops = (0 until 40).map { Stop("S$it", LatLon(45.0 + it * 0.1, 9.0), plan = if (it == 0) StopPlan(time = 480) else null) }
        val long = Ride("Long", emptyList(), stops, Ride.Source.PLANNED)
        val samples = RideWeather.samples(Timetable.of(long, km = 800.0, seconds = 10 * 3600.0), stops, midnight, emptyList())
        assertEquals(RideWeather.MAX_POINTS, samples.size)
        assertEquals(0, samples.first().stop)
        assertEquals(39, samples.last().stop)
    }

    @Test
    fun onlySamplesWithinTheHorizon() {
        val today = midnight
        val s = listOf(
            RideWeather.Sample(0, 45.0, 9.0, today - 1),
            RideWeather.Sample(1, 45.0, 9.0, today + 3_600_000L),
            RideWeather.Sample(2, 45.0, 9.0, today + 16 * 86_400_000L),
        )
        assertEquals(listOf(1), RideWeather.reachable(s, today).map { it.stop })
    }

    @Test
    fun urlCarriesOnlyRoundedPointsAndDays() {
        val samples = RideWeather.samples(table, ride.stops, midnight, emptyList())
        val url = assertNotNull(RideWeather.url(samples))
        assertTrue(url.startsWith(RideWeather.BASE_URL + "?latitude=45.5,46.55,46.1&longitude=9.2,10.45,9.6&"), url)
        assertTrue("&start_date=2026-12-12&end_date=2026-12-12" in url, url)
        assertTrue("timeformat=unixtime" in url && "timezone=GMT" in url, url)
        assertFalse("Stelvio" in url || "Home" in url)
        assertNull(RideWeather.url(emptyList()))
    }

    @Test
    fun theSamePointIsAskedOnce() {
        val s = listOf(
            RideWeather.Sample(0, 45.5, 9.2, 0),
            RideWeather.Sample(1, 45.5, 9.2, 7_200_000),
        )
        val url = assertNotNull(RideWeather.url(s))
        assertTrue("latitude=45.5&longitude=9.2&" in url, url)
    }

    private val t0 = utc("2026-12-12T07:00:00Z") / 1000
    private fun hourly(temps: String, elevation: Double, rain: String = "10, 60, 20", gusts: String = "20, 70, 30") = """
        {"latitude":45.5,"longitude":9.2,"elevation":$elevation,"hourly_units":{"time":"unixtime"},
         "hourly":{"time":[$t0, ${t0 + 3600}, ${t0 + 7200}],
         "temperature_2m":[$temps],
         "precipitation_probability":[$rain],
         "precipitation":[0.0, 1.2, null],
         "wind_speed_10m":[10.0, 30.0, 12.0],
         "weather_code":[0, 61, null],
         "wind_gusts_10m":[$gusts]}}
    """.trimIndent()

    @Test
    fun parsesOneOrManyPoints() {
        val one = assertNotNull(RideWeather.parse(hourly("3.0, 4.0, 5.0", 132.0)))
        assertEquals(1, one.size)
        assertEquals(3, one[0].times.size)
        assertEquals(t0 * 1000, one[0].times[0])
        assertEquals(132.0, one[0].elevation)
        assertTrue(one[0].rainMm[2].isNaN())
        val two = assertNotNull(RideWeather.parse("[" + hourly("1, 2, 3", 2800.0) + "," + hourly("10, 11, 12", 200.0) + "]"))
        assertEquals(2, two.size)
        assertEquals(10.0, two[1].temp[0])
    }

    @Test
    fun rejectsWhatIsNotAForecast() {
        assertNull(RideWeather.parse(""))
        assertNull(RideWeather.parse("<html>offline</html>"))
        assertNull(RideWeather.parse("""{"error":true,"reason":"Parameter start_date is out of range"}"""))
        assertNull(RideWeather.parse("[]"))
        assertNull(RideWeather.parse("""{"hourly":{"time":["2026-12-12T07:00"]}}"""))
    }

    @Test
    fun picksTheHourNearestEachArrival() {
        val samples = listOf(
            RideWeather.Sample(0, 45.5, 9.2, t0 * 1000 + 10 * 60_000L),
            RideWeather.Sample(1, 46.55, 10.45, t0 * 1000 + 70 * 60_000L),
            // Too far from any forecast hour: left out.
            RideWeather.Sample(3, 46.1, 9.6, t0 * 1000 + 6 * 3_600_000L),
        )
        val series = assertNotNull(RideWeather.parse("[" + hourly("8, 9, 10", 150.0) + "," + hourly("-2, -1, 0", 2800.0) + "," + hourly("12, 13, 14", 200.0) + "]"))
        val picked = RideWeather.pick(samples, series)
        assertEquals(listOf(0, 1), picked.map { it.stop })
        assertEquals(8.0, picked[0].tempC)
        assertEquals(10, picked[0].rainChance)
        assertEquals(-1.0, picked[1].tempC)
        assertEquals(60, picked[1].rainChance)
        assertEquals(1.2, picked[1].rainMm)
        assertEquals(70.0, picked[1].gustKmh)
        assertEquals(2800.0, picked[1].elevationM)
        assertEquals(0, picked[0].code)
        assertEquals(61, picked[1].code)
        // A series count that does not match the points asked: nothing rather than a wrong stop.
        assertTrue(RideWeather.pick(samples, series.take(1)).isEmpty())
    }

    private fun w(t: Double, rain: Int? = 0, mm: Double = 0.0, wind: Double = 10.0, gust: Double? = 20.0) =
        StopWeather(stop = 1, at = 0, tempC = t, rainChance = rain, rainMm = mm, windKmh = wind, gustKmh = gust)

    @Test
    fun rainAndWindThresholds() {
        assertFalse(RideWeather.isRainy(w(10.0, rain = 49)))
        assertTrue(RideWeather.isRainy(w(10.0, rain = 50)))
        assertTrue(RideWeather.isRainy(w(10.0, rain = null, mm = 0.5)))
        assertFalse(RideWeather.isRainy(w(10.0, rain = null, mm = 0.4)))
        assertFalse(RideWeather.isWindy(w(10.0, gust = 49.9)))
        assertTrue(RideWeather.isWindy(w(10.0, gust = 50.0)))
        assertTrue(RideWeather.isWindy(w(10.0, wind = 65.0, gust = null)))
    }

    @Test
    fun coldWarningPicksTheColdestStop() {
        assertNull(RideWeather.cold(listOf(w(5.1), w(12.0))))
        assertNull(RideWeather.cold(emptyList()))
        val cold = assertNotNull(RideWeather.cold(listOf(w(12.0), w(5.0).copy(stop = 2), w(8.0))))
        assertEquals(2, cold.stop)
        assertFalse(cold.ice)
        val ice = assertNotNull(RideWeather.cold(listOf(w(4.0).copy(stop = 1), w(1.0).copy(stop = 3))))
        assertEquals(3, ice.stop)
        assertTrue(ice.ice)
        assertFalse(assertNotNull(RideWeather.cold(listOf(w(1.1)))).ice)
    }

    @Test
    fun keyChangesWithTheDayOrTimes() {
        val samples = RideWeather.samples(table, ride.stops, midnight, emptyList())
        val key = RideWeather.key(day, samples)
        assertEquals(key, RideWeather.key(day, RideWeather.samples(table, ride.stops, midnight, emptyList())))
        assertFalse(key == RideWeather.key(day + 1, samples))
        val later = RideWeather.samples(table, ride.stops, midnight + 2 * 3_600_000L, emptyList())
        assertFalse(key == RideWeather.key(day, later))
        val f = RideForecast(0, day, key, emptyList())
        assertEquals(key, f.key)
    }

    @Test
    fun shouldFetchByItself() {
        val samples = RideWeather.samples(table, ride.stops, midnight, emptyList())
        val key = RideWeather.key(day, samples)
        val now = utc("2026-12-12T10:00:00Z")
        val fresh = RideForecast(now - 3_600_000L, day, key, emptyList())
        // Nothing kept yet: ask.
        assertTrue(RideWeather.shouldFetch(null, key, now, hasSamples = true))
        // Nothing to ask (no stop within the forecast's reach): never, kept or not.
        assertFalse(RideWeather.shouldFetch(null, key, now, hasSamples = false))
        assertFalse(RideWeather.shouldFetch(fresh.copy(key = "other"), key, now, hasSamples = false))
        // Kept for this ride, day and times, and recent: no request.
        assertFalse(RideWeather.shouldFetch(fresh, key, now, hasSamples = true))
        // Another day (the day arrows) or other times or stops: ask again.
        assertTrue(RideWeather.shouldFetch(fresh, RideWeather.key(day + 1, samples), now, hasSamples = true))
        val later = RideWeather.samples(table, ride.stops, midnight + 2 * 3_600_000L, emptyList())
        assertTrue(RideWeather.shouldFetch(fresh, RideWeather.key(day, later), now, hasSamples = true))
        // Old: just before the threshold it is kept, from the threshold it is asked again.
        val at = now - RideWeather.REFRESH_AFTER_MILLIS
        assertFalse(RideWeather.shouldFetch(fresh.copy(fetchedAt = at + 1), key, now, hasSamples = true))
        assertTrue(RideWeather.shouldFetch(fresh.copy(fetchedAt = at), key, now, hasSamples = true))
        // Dated in the future (the clock moved back): ask again.
        assertTrue(RideWeather.shouldFetch(fresh.copy(fetchedAt = now + 60_000L), key, now, hasSamples = true))
        // Right after a fetch: no loop.
        assertFalse(RideWeather.shouldFetch(fresh.copy(fetchedAt = now), key, now, hasSamples = true))
    }
}
