package io.github.nanunic9379.rideplan.personal

import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.FuelUnits
import io.github.nanunic9379.rideplan.profile.ProfileData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TankSheetTest {
    @Test
    fun litresAreReadInTheRidersUnit() {
        assertEquals(17.0, tankLitresFrom("17", FuelUnits.METRIC))
        assertEquals(17.5, tankLitresFrom("17,5", FuelUnits.METRIC))
        assertEquals(10.0 * 3.785411784, tankLitresFrom("10", FuelUnits.US)!!, 0.001)
    }

    @Test
    fun nothingOrNonsenseIsNoTank() {
        listOf("", "abc", "0", "-3").forEach { assertNull(tankLitresFrom(it, FuelUnits.METRIC), it) }
    }

    @Test
    fun theTankIsSetOnTheDefaultBikeOnly() {
        val data = ProfileData.fresh(0).copy(bikes = listOf(Bike(id = "a", name = "A"), Bike(id = "b", name = "B")), defaultBikeId = "b").withTankLitres(16.0)
        assertNull(data.bikes[0].tankLitres)
        assertEquals(16.0, data.bikes[1].tankLitres)
    }

    @Test
    fun noBikeChangesNothing() {
        val empty = ProfileData.fresh(0)
        assertEquals(empty, empty.withTankLitres(16.0))
    }
}
