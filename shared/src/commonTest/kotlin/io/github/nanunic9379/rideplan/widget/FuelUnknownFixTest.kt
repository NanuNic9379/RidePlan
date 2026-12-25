package io.github.nanunic9379.rideplan.widget

import io.github.nanunic9379.rideplan.profile.FuelUnknownReason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FuelUnknownFixTest {
    @Test
    fun everyReasonOffersOneFix() {
        FuelUnknownReason.entries.forEach { assertEquals(1, it.fixes.size, it.name) }
    }

    @Test
    fun missingTankAsksForTheTankFirst() {
        assertEquals(listOf(FuelUnknownFix.SET_TANK), FuelUnknownReason.NO_TANK_CAPACITY.fixes)
        assertEquals(listOf(FuelUnknownFix.SET_TANK), FuelUnknownReason.NO_TANK_CAPACITY_AND_FILL_UP.fixes)
    }

    @Test
    fun missingFillUpOnlyOffersTheFillUp() {
        assertEquals(listOf(FuelUnknownFix.LOG_FILL_UP), FuelUnknownReason.NO_FILL_UP.fixes)
    }

    @Test
    fun otherFactsAreSetInTheGarage() {
        listOf(FuelUnknownReason.NO_CONSUMPTION, FuelUnknownReason.ODOMETER_NOT_FROM_RIDES, FuelUnknownReason.ODOMETER_UNKNOWN)
            .forEach { assertTrue(it.fixes == listOf(FuelUnknownFix.OPEN_GARAGE), it.name) }
    }
}
