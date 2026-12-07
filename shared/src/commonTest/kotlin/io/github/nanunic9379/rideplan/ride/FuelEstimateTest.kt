package io.github.nanunic9379.rideplan.ride

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FuelEstimateTest {
    @Test
    fun litresAndCost() {
        val e = FuelEstimate.of(200.0, 20.0, 1.8)!!
        assertEquals(10.0, e.litres, 1e-9)
        assertEquals(18.0, e.cost!!, 1e-9)
    }

    @Test
    fun noPriceMeansLitresOnly() {
        assertNull(FuelEstimate.of(100.0, 25.0, null)!!.cost)
        assertNull(FuelEstimate.of(100.0, 25.0, 0.0)!!.cost)
    }

    @Test
    fun unknownConsumptionOrDistanceGivesNothing() {
        assertNull(FuelEstimate.of(100.0, null, 1.8))
        assertNull(FuelEstimate.of(100.0, 0.0, 1.8))
        assertNull(FuelEstimate.of(0.0, 20.0, 1.8))
        assertNull(FuelEstimate.of(Double.NaN, 20.0, 1.8))
    }
}
