package io.github.nanunic9379.rideplan.ride

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** #231: the lapse-rate correction, the presets, the verdict of each day and the 25 km cold hint. */
class ColdWarningsTest {
    private val day = 86_400_000L
    private val minute = 60_000L

    // ---- the lapse rate -------------------------------------------------------------------

    private fun wx(stop: Int, temp: Double, grid: Double? = null, point: Double? = null, at: Long = 0) =
        StopWeather(stop = stop, at = at, tempC = temp, elevationM = grid, pointElevationM = point)

    @Test
    fun aHigherStopThanItsGridPointIsColderBySixPointFiveDegreesPerKilometre() {
        assertEquals(3.5, RideWeather.correct(10.0, 500.0, 1500.0), 1e-9)
    }

    @Test
    fun aLowerStopIsWarmer() {
        assertEquals(13.25, RideWeather.correct(10.0, 1000.0, 500.0), 1e-9)
    }

    @Test
    fun withoutBothHeightsTheForecastIsUsedAsItIs() {
        assertEquals(4.0, RideWeather.tempAt(wx(1, 4.0, grid = 800.0, point = null)), 1e-9)
        assertEquals(4.0, RideWeather.tempAt(wx(1, 4.0, grid = null, point = 2000.0)), 1e-9)
        assertEquals(4.0, RideWeather.tempAt(wx(1, 4.0)), 1e-9)
        assertFalse(RideWeather.corrected(wx(1, 4.0, grid = 800.0)))
        assertTrue(RideWeather.corrected(wx(1, 4.0, grid = 800.0, point = 900.0)))
    }

    @Test
    fun theColdWarningUsesTheCorrectedTemperature() {
        // 8 degrees at a 400 m grid point is 8 - 6.5 * 1.5 = -1.75 on a 1900 m pass: ice.
        val pass = wx(2, 8.0, grid = 400.0, point = 1900.0)
        val valley = wx(1, 6.0)
        val cold = assertNotNull(RideWeather.cold(listOf(valley, pass)))
        assertEquals(2, cold.stop)
        assertEquals(-1.75, cold.tempC, 1e-9)
        assertTrue(cold.ice)
    }

    @Test
    fun theColdWarningFallsBackToTheRawForecastWithoutHeights() {
        val cold = assertNotNull(RideWeather.cold(listOf(wx(1, 4.0), wx(2, 9.0))))
        assertEquals(1, cold.stop)
        assertEquals(4.0, cold.tempC, 1e-9)
        assertFalse(cold.ice)
    }

    @Test
    fun pickCarriesTheStopHeightAndTheGridHeight() {
        val sample = RideWeather.Sample(1, 46.0, 11.0, 0L, pointElevationM = 2000.0)
        val series = RideWeather.Series(
            times = longArrayOf(0L), temp = doubleArrayOf(10.0), rainChance = doubleArrayOf(0.0), rainMm = doubleArrayOf(0.0),
            wind = doubleArrayOf(0.0), gust = doubleArrayOf(0.0), elevation = 500.0,
        )
        val w = RideWeather.pick(listOf(sample), listOf(series)).single()
        assertEquals(500.0, w.elevationM)
        assertEquals(2000.0, w.pointElevationM)
        assertEquals(10.0 - 6.5 * 1.5, RideWeather.tempAt(w), 1e-9)
    }

    // ---- the presets ----------------------------------------------------------------------

    @Test
    fun defaultsAreWhatTheWarningsDidBefore() {
        val th = WarnThresholds()
        assertEquals(5, th.coldC)
        assertEquals(0, th.darkLeadMinutes)
        assertEquals(RideWeather.COLD_C, th.coldC.toDouble())
    }

    @Test
    fun onlyThePresetsAreKept() {
        assertEquals(listOf(3, 5, 8), WarnThresholds.COLD_PRESETS)
        assertEquals(listOf(0, 15, 30), WarnThresholds.DARK_PRESETS)
        assertEquals(WarnThresholds(8, 30), WarnThresholds.of(8, 30))
        assertEquals(WarnThresholds(3, 15), WarnThresholds.of(3, 15))
        assertEquals(WarnThresholds(5, 0), WarnThresholds.of(4, 10))
    }

    @Test
    fun theColdPresetMovesTheWarning() {
        val stops = listOf(wx(1, 6.0))
        assertNull(RideWeather.cold(stops, 3.0))
        assertNull(RideWeather.cold(stops, 5.0))
        assertNotNull(RideWeather.cold(stops, 8.0))
        // Ice stays at 1 degree whatever the preset.
        assertFalse(assertNotNull(RideWeather.cold(listOf(wx(1, 2.0)), 3.0)).ice)
        assertTrue(assertNotNull(RideWeather.cold(listOf(wx(1, 1.0)), 3.0)).ice)
    }

    @Test
    fun theDarkLeadCountsDuskAsDark() {
        // Equator, 15 December: the sun sets about 17:30 UTC at 10 degrees east.
        val firstDate = 20_800
        val midnight = firstDate * day
        val point = LatLon(0.0, 10.0)
        val stops = listOf(Stop(null, point), Stop(null, point))
        val sunset = assertNotNull(SolarTimes.sunset(midnight + day / 2, point))
        val arrival = ((sunset - midnight) / minute).toInt() - 20
        val arrivals = mapOf(0 to 0, 1 to arrival)
        assertNull(SunsetWatch.forArrivals(arrivals, stops, midnight, leadMinutes = 0))
        assertNull(SunsetWatch.forArrivals(arrivals, stops, midnight, leadMinutes = 15))
        assertNotNull(SunsetWatch.forArrivals(arrivals, stops, midnight, leadMinutes = 30))
    }

    // ---- leaving earlier ------------------------------------------------------------------

    @Test
    fun leaveEarlierRoundsUpToFifteenMinutes() {
        val sunset = 1_000L * day
        assertEquals(45, LeaveEarlier.minutes(sunset + 34 * minute, sunset, 0))
        assertEquals(15, LeaveEarlier.minutes(sunset + 1 * minute, sunset, 0))
        assertEquals(30, LeaveEarlier.minutes(sunset + 15 * minute, sunset, 15))
        assertNull(LeaveEarlier.minutes(sunset, sunset, 0))
        assertNull(LeaveEarlier.minutes(sunset - 40 * minute, sunset, 30))
        assertEquals(LeaveEarlier.MAX_MINUTES, LeaveEarlier.minutes(sunset + 180 * minute, sunset, 0))
        assertNull(LeaveEarlier.minutes(sunset + 181 * minute, sunset, 0))
    }

    @Test
    fun movingTimesWrapsAndUndoRestoresThem() {
        assertEquals(12 * 60 + 45, LeaveEarlier.shifted(13 * 60 + 30, -45))
        assertEquals(23 * 60 + 30, LeaveEarlier.shifted(30, -60))
        assertEquals(30, LeaveEarlier.shifted(LeaveEarlier.shifted(30, -60), 60))
    }

    // ---- a day of the ride ----------------------------------------------------------------

    private val firstDate = 20_800
    private val midnight = firstDate * day
    private fun at(km: Double) = LatLon(0.0, 10.0 + km / 111.19508)
    private fun track(km: Double) = (0..(km / 5).toInt()).map { at(it * 5.0) }

    /** A ride along the equator at 50 km/h (no route time): 200 km take 4 hours. */
    private fun ride(vararg stops: Triple<Double, Int?, Boolean>, cap: DayCap? = null): Ride {
        val last = stops.maxOf { it.first }
        return Ride(
            "Tour", track(last),
            stops.mapIndexed { i, (km, time, night) ->
                Stop("S$i", at(km), Stop.Kind.STOP, overnight = night, plan = time?.let { StopPlan(time = it) })
            },
            Ride.Source.GPX, dayCap = cap,
        )
    }

    private fun verdicts(ride: Ride, forecast: List<StopWeather> = emptyList(), th: WarnThresholds = WarnThresholds()): List<DayVerdict> =
        DayVerdicts.of(DayPlan.of(ride, Timetable.of(ride)), ride.stops, midnight, firstDate, 0, forecast, th)

    @Test
    fun aDayInDaylightIsQuiet() {
        val v = verdicts(ride(Triple(0.0, 9 * 60, false), Triple(100.0, null, false)))
        assertEquals(1, v.size)
        assertFalse(v.single().isDark)
        assertNull(v.single().leaveEarlierMinutes)
        assertNotNull(v.single().sunsetMillis)
        assertNotNull(v.single().lightLeftMinutes)
    }

    @Test
    fun aLateArrivalIsDarkAndLeavingEarlierFixesIt() {
        // 200 km at 50 km/h arrive 30 minutes after the sunset there.
        val start = startForArrival(30)
        val r = ride(Triple(0.0, start, false), Triple(200.0, null, false))
        val v = verdicts(r).single()
        assertTrue(v.isDark)
        assertTrue(v.darkMinutes!! in 25..35, "dark minutes: ${v.darkMinutes}")
        val shift = assertNotNull(v.leaveEarlierMinutes)
        assertEquals(0, shift % 15)
        // Moving the start by that much makes the verdict quiet.
        val moved = verdicts(ride(Triple(0.0, start - shift, false), Triple(200.0, null, false))).single()
        assertFalse(moved.isDark, "still dark after leaving $shift minutes earlier")
    }

    /** The start (minutes) that puts the arrival of a 200 km ride [offset] minutes after the sunset there. */
    private fun startForArrival(offset: Int): Int {
        val sunset = assertNotNull(SolarTimes.sunset(midnight + day / 2, at(200.0)))
        return ((sunset - midnight) / minute).toInt() + offset - 4 * 60
    }

    @Test
    fun theDarkLeadMakesTheVerdictStricter() {
        // Arrival 20 minutes before sunset: quiet at sunset and 15 min before it, dark 30 min before it.
        val r = ride(Triple(0.0, startForArrival(-20), false), Triple(200.0, null, false))
        assertFalse(verdicts(r).single().isDark)
        assertFalse(verdicts(r, th = WarnThresholds(5, 15)).single().isDark)
        val dusk = verdicts(r, th = WarnThresholds(5, 30)).single()
        assertTrue(dusk.isDark)
        assertTrue(dusk.darkMinutes!! < 0, "arrival is before the sunset itself")
    }

    @Test
    fun noTimesNoSunsetVerdict() {
        val v = verdicts(ride(Triple(0.0, null, false), Triple(200.0, null, false))).single()
        assertFalse(v.plan.hasTimes)
        assertFalse(v.isDark)
        assertNull(v.arriveMillis)
    }

    @Test
    fun theColdStopOfTheDayIsFoundAtTheChosenThreshold() {
        val r = ride(Triple(0.0, 9 * 60, false), Triple(100.0, null, false), Triple(200.0, null, false))
        val forecast = listOf(wx(0, 7.0), wx(1, 4.0), wx(2, 9.0))
        assertEquals(1, verdicts(r, forecast).single().cold?.stop)
        assertNull(verdicts(r, forecast, WarnThresholds(3, 0)).single().cold)
        assertEquals(1, verdicts(r, forecast, WarnThresholds(8, 0)).single().cold?.stop)
        assertEquals(4.0, verdicts(r, forecast).single().lowestC)
    }

    // ---- multi-day trips ------------------------------------------------------------------

    private fun trip(startDay2: Int?) = ride(
        Triple(0.0, 9 * 60, false), Triple(200.0, startDay2, true), Triple(400.0, null, true), Triple(600.0, null, false),
    )

    @Test
    fun everyDayHasItsOwnClockAndDate() {
        val r = trip(startDay2 = 14 * 60)
        val plans = DayPlan.of(r, Timetable.of(r))
        assertEquals(3, plans.size)
        assertEquals(9 * 60, plans[0].startMinutes)
        assertEquals(13 * 60, plans[0].arriveMinutes)
        assertEquals(14 * 60, plans[1].startMinutes)
        assertEquals(18 * 60, plans[1].arriveMinutes)
        // The third day has no time of its own: it leaves when the second did.
        assertEquals(14 * 60, plans[2].startMinutes)
        // Minutes after the first day's midnight carry the day: stop 2 is reached on day 2.
        assertEquals(1440 + 18 * 60, plans[1].minutes[2])
        assertEquals(13 * 60, plans[0].minutes[1])
    }

    @Test
    fun theVerdictIsPerDayAgainstEachDaysOwnSunset() {
        val r = trip(startDay2 = 14 * 60)
        val v = verdicts(r)
        assertEquals(listOf(firstDate, firstDate + 1, firstDate + 2), v.map { it.dateDay })
        assertFalse(v[0].isDark)
        assertTrue(v[1].isDark)
        assertTrue(v[2].isDark)
        // Each day's sunset is its own, about a day apart.
        val gap = v[1].sunsetMillis!! - v[0].sunsetMillis!!
        assertTrue(abs(gap - day) < 15 * minute, "sunset gap: ${gap / minute} min")
        assertEquals(2, v.first { it.isDark }.day)
        assertEquals(v[1], DayVerdicts.worst(v))
    }

    @Test
    fun theDayWithTheMostToFixIsTheOneToChange() {
        val r = trip(startDay2 = 14 * 60)
        // Ice on day 1 only, and day 2 is both dark and cold: day 2 has more to fix.
        val forecast = listOf(wx(0, 8.0), wx(1, 0.0), wx(2, 3.0), wx(3, 9.0))
        val v = verdicts(r, forecast)
        assertTrue(v[0].isCold)
        assertFalse(v[0].isDark)
        assertEquals(2, DayVerdicts.worst(v)?.day)
        assertNull(DayVerdicts.worst(verdicts(ride(Triple(0.0, 9 * 60, false), Triple(100.0, null, false)))))
    }

    @Test
    fun theColdOfEachDayStaysWithItsDay() {
        val r = trip(startDay2 = 9 * 60)
        // Stop 1 is the end of day 1, stop 2 the end of day 2.
        val forecast = listOf(wx(0, 8.0), wx(1, 7.0), wx(2, 0.0), wx(3, 9.0))
        val v = verdicts(r, forecast)
        assertNull(v[0].cold)
        assertEquals(2, v[1].cold?.stop)
        assertTrue(v[1].cold!!.ice)
        assertNull(v[2].cold)
    }

    @Test
    fun movingADayMovesOnlyItsStops() {
        val r = trip(startDay2 = 14 * 60)
        val plans = DayPlan.of(r, Timetable.of(r))
        assertEquals(listOf(0), plans[0].shiftable)
        assertEquals(listOf(1), plans[1].shiftable)
    }

    @Test
    fun aRideWithoutOvernightsOrCapIsOneDay() {
        val r = ride(Triple(0.0, 9 * 60, false), Triple(300.0, null, false))
        assertEquals(1, DayPlan.of(r, Timetable.of(r)).size)
    }

    // ---- the segments ---------------------------------------------------------------------

    @Test
    fun segmentsCarryTimesDistanceTemperatureAndDarkness() {
        val r = ride(Triple(0.0, 14 * 60, false), Triple(100.0, null, false), Triple(200.0, null, false))
        val forecast = listOf(wx(0, 6.0), wx(1, 2.0), wx(2, 3.0))
        val v = verdicts(r, forecast).single()
        val segments = DaySegments.of(v.plan, r.stops, midnight, v.sunsetMillis, Timetable.legKm(r), 200.0, forecast, 0)
        assertEquals(2, segments.size)
        assertEquals(100.0, segments[0].km, 1.0)
        assertEquals(6.0, segments[0].tempFromC)
        assertEquals(2.0, segments[0].minC)
        assertNull(segments[0].darkFromMillis)
        assertNotNull(segments[1].darkFromMillis)
        assertEquals(segments[0].endMillis, segments[1].startMillis)
    }

    // ---- the hint in navigation -----------------------------------------------------------

    private val along = mapOf(1 to 30.0, 2 to 80.0)
    private fun pick(forecast: List<StopWeather>, at: Double, coldC: Double = 5.0) =
        ColdAhead.pick(forecast, at, { along[it] }, coldC)

    @Test
    fun theHintShowsWithin25KilometresAhead() {
        val cold = listOf(wx(1, 0.0))
        assertNull(pick(cold, 4.0), "26 km ahead is too far")
        assertEquals(25.0, assertNotNull(pick(cold, 5.0)).km, 1e-9)
        assertEquals(12.0, assertNotNull(pick(cold, 18.0)).km, 1e-9)
        assertTrue(assertNotNull(pick(cold, 18.0)).ice)
    }

    @Test
    fun theHintGoesOncePassedAndNeverForAWarmStop() {
        assertNull(pick(listOf(wx(1, 0.0)), 31.0), "the cold point is behind")
        assertNull(pick(listOf(wx(1, 9.0)), 20.0))
        assertNull(pick(listOf(wx(7, 0.0)), 20.0), "a stop the road does not know")
    }

    @Test
    fun theNearestColdStopWinsAndThePresetApplies() {
        val forecast = listOf(wx(1, 4.0), wx(2, 0.0))
        assertEquals(1, pick(forecast, 20.0)?.stop)
        assertEquals(2, pick(forecast, 60.0)?.stop)
        assertNull(pick(listOf(wx(1, 4.0)), 20.0, coldC = 3.0))
        val hint = assertNotNull(pick(listOf(wx(1, 4.0)), 20.0, coldC = 8.0))
        assertFalse(hint.ice)
    }

    @Test
    fun theHintUsesTheCorrectedTemperature() {
        val pass = wx(1, 8.0, grid = 400.0, point = 1900.0)
        assertTrue(assertNotNull(pick(listOf(pass), 20.0)).ice)
    }

    // ---- what the card says ---------------------------------------------------------------

    private fun status(
        coldOn: Boolean = true,
        weatherOn: Boolean = true,
        canFetch: Boolean = true,
        rideDay: Int = 100,
        today: Int = 100,
        current: Boolean = false,
        loading: Boolean = false,
        failed: Boolean = false,
        stale: Boolean = false,
    ) = ColdStatus.of(coldOn, weatherOn, canFetch, rideDay, today, current, loading, failed, stale)

    @Test
    fun theStatusFollowsTheSwitchesFirst() {
        assertEquals(ColdStatus.OFF, status(coldOn = false, current = true))
        assertEquals(ColdStatus.WEATHER_OFF, status(weatherOn = false))
        assertEquals(ColdStatus.WEATHER_OFF, status(canFetch = false))
    }

    @Test
    fun aRideTooFarAheadSaysWhenItCanBeChecked() {
        assertEquals(ColdStatus.TOO_FAR, status(rideDay = 100 + RideWeather.HORIZON_DAYS))
        assertEquals(ColdStatus.LOADING, status(rideDay = 100 + RideWeather.HORIZON_DAYS - 1))
        // A forecast kept for today does not stand in for a ride on a day beyond the horizon.
        assertEquals(ColdStatus.TOO_FAR, status(rideDay = 140, current = true))
        assertEquals(125, ColdStatus.checkableFrom(140))
    }

    @Test
    fun offlineWithAKeptForecastShowsItsAgeAndWithoutOneSaysSo() {
        assertEquals(ColdStatus.KEPT, status(current = true, failed = true))
        assertEquals(ColdStatus.KEPT, status(current = true, stale = true))
        assertEquals(ColdStatus.CHECKED, status(current = true, stale = true, loading = true))
        assertEquals(ColdStatus.CHECKED, status(current = true))
        assertEquals(ColdStatus.UNAVAILABLE, status(failed = true))
        assertEquals(ColdStatus.LOADING, status(loading = true))
    }
}
