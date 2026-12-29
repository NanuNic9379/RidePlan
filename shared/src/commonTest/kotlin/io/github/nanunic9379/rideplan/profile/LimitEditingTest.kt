package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LimitEditingTest {
    private val now = 1_800_000_000_000L
    private val oil = MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6_000, everyMonths = 12, lastKm = 6_820, lastAt = 1_000L)

    private fun MaintenanceRule.saved(units: Units = Units.KM, odometer: Int = 12_480, change: LimitForm.() -> LimitForm = { this }) =
        LimitForm.of(this, units).change().rule(this, units, now, odometer)

    @Test
    fun stepsGrowWithTheNumber() {
        assertEquals(900, limitStep(800, up = true))
        assertEquals(2_000, limitStep(1_900, up = true))
        assertEquals(2_500, limitStep(2_000, up = true))
        assertEquals(1_900, limitStep(2_000, up = false))
        assertEquals(11_000, limitStep(10_000, up = true))
        assertEquals(9_500, limitStep(10_000, up = false))
    }

    @Test
    fun stepsSnapToMultiplesAndStopAtOneHundred() {
        assertEquals(900, limitStep(850, up = true))
        assertEquals(800, limitStep(850, up = false))
        assertEquals(100, limitStep(100, up = false))
        assertEquals(100, limitStep(0, up = true))
        assertEquals(100, limitStep(0, up = false))
    }

    @Test
    fun monthsStepStaysInRange() {
        assertEquals(1, monthsStep(1, up = false))
        assertEquals(1, monthsStep(0, up = true))
        assertEquals(MAX_LIMIT_MONTHS, monthsStep(MAX_LIMIT_MONTHS, up = true))
    }

    @Test
    fun presetsAreHalfSuggestedAndOneAndAHalf() {
        assertEquals(listOf(400, 800, 1_200), distancePresets(800))
        assertEquals(listOf(3_000, 6_000, 9_000), distancePresets(6_000))
        assertEquals(listOf(12_000, 24_000, 36_000), distancePresets(24_000))
        assertEquals(listOf(12, 24, 36), monthPresets(24))
        assertEquals(listOf(1, 2), monthPresets(1).plus(monthPresets(2)).distinct().take(2))
    }

    @Test
    fun savingWithoutChangesKeepsTheRuleInBothUnits() {
        val odd = oil.copy(everyKm = 6_437, lastKm = 6_821, source = IntervalSource.MANUAL)
        assertEquals(odd, odd.saved(Units.KM))
        assertEquals(odd, odd.saved(Units.MILES))
    }

    @Test
    fun aChangedIntervalIsTheRidersOwnAndKeepsTheDate() {
        val saved = oil.saved { copy(km = "8000") }
        assertEquals(8_000, saved.everyKm)
        assertEquals(IntervalSource.OWN, saved.source)
        assertEquals(1_000L, saved.lastAt)
    }

    @Test
    fun aNewLastTimeIsDatedToday() {
        val saved = oil.saved { copy(last = "9000") }
        assertEquals(9_000, saved.lastKm)
        assertEquals(now, saved.lastAt)
        assertEquals(IntervalSource.GENERIC, saved.source)
    }

    @Test
    fun startFromTodayTakesTheOdometerAndTheDateEvenWhenTheKmAreTheSame() {
        val saved = oil.saved(Units.MILES, odometer = 6_820) { startedToday(Units.MILES, 6_820) }
        assertEquals(6_820, saved.lastKm)
        assertEquals(now, saved.lastAt)
    }

    @Test
    fun aMonthsIntervalWithoutADateCountsFromNow() {
        val fluid = MaintenanceRule(MaintenanceTask.BRAKE_FLUID, everyMonths = 24)
        assertEquals(now, fluid.saved().lastAt)
        val km = MaintenanceRule(MaintenanceTask.TIRES, everyKm = 10_000)
        assertNull(km.saved().lastAt)
        assertEquals(now, km.saved { copy(monthsOn = true, months = "12") }.lastAt)
    }

    @Test
    fun switchingOffTheSecondLimitDropsIt() {
        assertNull(oil.saved { copy(monthsOn = false) }.everyMonths)
        val fluid = MaintenanceRule(MaintenanceTask.BRAKE_FLUID, everyMonths = 24)
        val both = fluid.saved { copy(kmOn = true, km = "10000") }
        assertEquals(10_000, both.everyKm)
        assertEquals(24, both.everyMonths)
    }

    @Test
    fun aDateItemHasNoDistance() {
        val insurance = MaintenanceRule(MaintenanceTask.INSURANCE, everyMonths = 12, lastAt = 5L)
        val saved = insurance.saved { copy(km = "100", kmOn = true) }
        assertNull(saved.everyKm)
        assertEquals(5L, saved.lastAt)
    }
}
