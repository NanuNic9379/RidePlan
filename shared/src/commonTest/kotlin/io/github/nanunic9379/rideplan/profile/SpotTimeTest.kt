package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals

class SpotTimeTest {
    private val hour = 3_600_000L

    @Test
    fun clockInTwentyFourHours() {
        assertEquals("14:05", SpotTime.clock(14 * hour + 5 * 60_000, 0, true))
    }

    @Test
    fun clockFollowsTheOffset() {
        assertEquals("16:00", SpotTime.clock(14 * hour, 120, true))
        assertEquals("23:00", SpotTime.clock(1 * hour, -120, true))
    }

    @Test
    fun clockInTwelveHours() {
        assertEquals("2:05 pm", SpotTime.clock(14 * hour + 5 * 60_000, 0, false))
        assertEquals("12:00 am", SpotTime.clock(0, 0, false))
        assertEquals("12:30 pm", SpotTime.clock(12 * hour + 30 * 60_000, 0, false))
    }

    @Test
    fun spanRoundsUpAndNeverGoesNegative() {
        assertEquals("2 h 10 min", SpotTime.span(2 * hour + 10 * 60_000))
        assertEquals("1 min", SpotTime.span(1))
        assertEquals("1 h", SpotTime.span(hour))
        assertEquals("0 min", SpotTime.span(-5))
    }

    @Test
    fun windowStartsAfterTheChosenHours() {
        val (from, until) = SpotTime.window(1_000, 2, 3)
        assertEquals(1_000 + 2 * hour, from)
        assertEquals(from + 3 * hour, until)
    }
}
