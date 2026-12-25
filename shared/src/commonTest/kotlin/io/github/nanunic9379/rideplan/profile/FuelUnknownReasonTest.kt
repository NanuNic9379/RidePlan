package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Why the fuel left is unknown (#920). */
class FuelUnknownReasonTest {
    private val now = 1_800_000_000_000L

    private fun bike(
        tank: Double? = 16.0, consumption: Double? = 20.0, km: Int = 10_000, fromRides: Boolean = true,
        engine: Engine = Engine.OVER_150, estimate: Boolean = true,
    ) = Bike(
        id = "b", name = "Test", engine = engine, tankLitres = tank, kmPerLitre = consumption,
        odometerKm = km, odometerFromRides = fromRides, fuelEstimate = estimate,
    )

    private fun Bike.filledUp(): Bike {
        val data = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), bikes = listOf(this), defaultBikeId = id)
        return data.markRefuelled(null, now).bikes[0]
    }

    @Test
    fun knownEstimateHasNoReason() {
        val b = bike().filledUp()
        assertNotNull(b.tankEstimate)
        assertNull(b.fuelUnknownReason)
    }

    @Test
    fun noTankSize() {
        // Filled up while a tank size was set, then the size was cleared.
        assertEquals(FuelUnknownReason.NO_TANK_CAPACITY, bike().filledUp().copy(tankLitres = null).fuelUnknownReason)
        assertEquals(FuelUnknownReason.NO_TANK_CAPACITY, bike().filledUp().copy(tankLitres = 0.0).fuelUnknownReason)
        // A fill-up saved with no tank size has no litres either.
        assertEquals(FuelUnknownReason.NO_TANK_CAPACITY_AND_FILL_UP, bike(tank = null).filledUp().fuelUnknownReason)
    }

    @Test
    fun noFillUp() {
        assertEquals(FuelUnknownReason.NO_FILL_UP, bike().fuelUnknownReason)
    }

    @Test
    fun noTankSizeAndNoFillUp() {
        assertEquals(FuelUnknownReason.NO_TANK_CAPACITY_AND_FILL_UP, bike(tank = null).fuelUnknownReason)
    }

    @Test
    fun noConsumption() {
        assertEquals(FuelUnknownReason.NO_CONSUMPTION, bike(consumption = null).filledUp().fuelUnknownReason)
    }

    @Test
    fun odometerNotFromRides() {
        assertEquals(FuelUnknownReason.ODOMETER_NOT_FROM_RIDES, bike(fromRides = false).filledUp().fuelUnknownReason)
    }

    @Test
    fun odometerNotSet() {
        val b = bike(km = 0).filledUp()
        assertNull(b.tankEstimate)
        assertEquals(FuelUnknownReason.ODOMETER_UNKNOWN, b.fuelUnknownReason)
    }

    @Test
    fun nothingToExplainWhenOffOrElectric() {
        assertNull(bike(tank = null, estimate = false).fuelUnknownReason)
        assertNull(bike(tank = null, engine = Engine.ELECTRIC).fuelUnknownReason)
    }
}
