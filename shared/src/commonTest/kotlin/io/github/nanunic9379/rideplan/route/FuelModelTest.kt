package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.profile.Bike
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FuelModelTest {
    // 20 L x 20 km/L = 400 km, usable 340; reserve 5 L = a quarter of the tank
    private val bike = Bike(id = "b", name = "B", tankLitres = 20.0, kmPerLitre = 20.0, reserveLitres = 5.0)

    @Test
    fun reserveTakesItsShareOfTheUsableRange() {
        assertEquals(85.0, FuelModel.reserveKm(bike))
        assertEquals(255.0, FuelModel.fullLegKm(bike))
        assertEquals(255.0, FuelModel.firstLegKm(bike))
    }

    @Test
    fun reserveStartsWhereTheRangeLeftMinusTheReserveRunsOut() {
        // 340 km usable, 85 of them reserve: 300 km left at km 50 means the reserve begins at km 265.
        assertEquals(265.0, FuelModel.reserveAlongKm(bike, 50.0, 300.0))
        // Already inside the reserve: behind the rider.
        assertTrue(FuelModel.reserveAlongKm(bike, 50.0, 60.0) < 50.0)
        // Without a tank figure the reserve is the empty point.
        assertEquals(110.0, FuelModel.reserveAlongKm(null, 50.0, 60.0))
    }

    @Test
    fun noRangeNoLegs() {
        val none = Bike(id = "b", name = "B")
        assertNull(FuelModel.fullLegKm(none))
        assertNull(FuelModel.firstLegKm(null))
        assertTrue(FuelModel.reserveKm(none) == 0.0)
    }
}
