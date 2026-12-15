package io.github.nanunic9379.rideplan.ride

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WeatherReadingTest {
    private fun w(
        stop: Int, t: Double, rain: Int? = 0, mm: Double = 0.0, wind: Double = 10.0, gust: Double? = 20.0, code: Int? = null,
    ) = StopWeather(stop = stop, at = 0, tempC = t, rainChance = rain, rainMm = mm, windKmh = wind, gustKmh = gust, code = code)

    @Test
    fun groupsTheWmoCodes() {
        assertEquals(WeatherGroup.CLEAR, WeatherReading.group(0))
        assertEquals(WeatherGroup.CLEAR, WeatherReading.group(1))
        assertEquals(WeatherGroup.PARTLY_CLOUDY, WeatherReading.group(2))
        assertEquals(WeatherGroup.CLOUDY, WeatherReading.group(3))
        assertEquals(WeatherGroup.FOG, WeatherReading.group(48))
        assertEquals(WeatherGroup.RAIN, WeatherReading.group(53))
        assertEquals(WeatherGroup.RAIN, WeatherReading.group(65))
        assertEquals(WeatherGroup.RAIN, WeatherReading.group(81))
        assertEquals(WeatherGroup.SNOW, WeatherReading.group(73))
        assertEquals(WeatherGroup.SNOW, WeatherReading.group(86))
        assertEquals(WeatherGroup.STORM, WeatherReading.group(95))
        assertEquals(WeatherGroup.STORM, WeatherReading.group(99))
        assertNull(WeatherReading.group(null))
        assertNull(WeatherReading.group(42))
    }

    @Test
    fun summaryOfADryRide() {
        val s = WeatherReading.summary(listOf(w(0, 4.0, wind = 12.0, code = 1), w(1, 14.0, wind = 35.0, code = 3), w(3, 9.0, code = 2)))!!
        assertEquals(4.0, s.tempMinC)
        assertEquals(14.0, s.tempMaxC)
        assertNull(s.rainStop)
        assertEquals(35.0, s.windKmh)
        assertEquals(1, s.windStop)
        assertEquals(WeatherGroup.CLOUDY, s.group)
    }

    @Test
    fun summaryNamesTheWettestStop() {
        val s = WeatherReading.summary(listOf(w(0, 10.0, rain = 60, code = 3), w(2, 8.0, rain = 80, code = 3), w(3, 9.0, rain = 10)))!!
        assertEquals(2, s.rainStop)
        assertEquals(WeatherGroup.RAIN, s.group)
    }

    @Test
    fun dryRideIsNotDrawnUnderRain() {
        // Drizzle code but a low chance and no mm: dry, shown cloudy.
        val s = WeatherReading.summary(listOf(w(0, 10.0, rain = 10, code = 51)))!!
        assertNull(s.rainStop)
        assertEquals(WeatherGroup.CLOUDY, s.group)
    }

    @Test
    fun oldForecastsWithoutCodesHaveNoGroup() {
        assertNull(WeatherReading.summary(listOf(w(0, 10.0)))!!.group)
        assertNull(WeatherReading.summary(emptyList()))
    }

    @Test
    fun chipsAppearForColdGustsAndRain() {
        assertEquals(emptyList(), WeatherReading.chips(listOf(w(0, 12.0))))
        assertEquals(listOf(WeatherChip.COLD), WeatherReading.chips(listOf(w(0, 5.0))))
        assertEquals(listOf(WeatherChip.ICE), WeatherReading.chips(listOf(w(0, 1.0), w(1, 4.0))))
        assertEquals(listOf(WeatherChip.GUSTS), WeatherReading.chips(listOf(w(0, 12.0, gust = 50.0))))
        assertEquals(emptyList(), WeatherReading.chips(listOf(w(0, 12.0, gust = 49.0))))
        assertEquals(listOf(WeatherChip.RAIN), WeatherReading.chips(listOf(w(0, 12.0, rain = 50))))
        assertEquals(
            listOf(WeatherChip.ICE, WeatherChip.GUSTS, WeatherChip.RAIN),
            WeatherReading.chips(listOf(w(0, 0.0, rain = 70, gust = 80.0))),
        )
    }

    @Test
    fun adviceFollowsTheColdestNeed() {
        assertEquals(WeatherAdvice.ICE, WeatherReading.advice(w(0, 1.0, rain = 90)))
        assertEquals(WeatherAdvice.COLD_LAYER, WeatherReading.advice(w(0, 5.0)))
        assertEquals(WeatherAdvice.RAIN_GEAR, WeatherReading.advice(w(0, 12.0, rain = 55)))
        assertNull(WeatherReading.advice(w(0, 12.0)))
    }

    @Test
    fun ageIsInWholeMinutesAndNeverNegative() {
        assertEquals(0, WeatherReading.ageMinutes(1_000_000, 1_030_000))
        assertEquals(5, WeatherReading.ageMinutes(0, 5 * 60_000L + 59_000))
        assertEquals(0, WeatherReading.ageMinutes(10 * 60_000L, 0))
    }
}
