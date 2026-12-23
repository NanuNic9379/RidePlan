package io.github.nanunic9379.rideplan.widget

import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.Engine
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.profile.epochDay
import io.github.nanunic9379.rideplan.ride.FuelEstimate
import io.github.nanunic9379.rideplan.route.FuelRange
import io.github.nanunic9379.rideplan.route.FuelReport
import io.github.nanunic9379.rideplan.route.PriceBooks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** The sheet, the widget and navigation read one fuel range (FuelRange): the same bike and route, the same verdict. */
class FuelSingleSourceTest {
    private val today = epochDay(2024, 12, 14).toInt()
    private val now = today * 86_400_000L + 12 * 3_600_000L

    private fun bike(engine: Engine = Engine.OVER_150) =
        Bike(id = "b", name = "Guzzi", engine = engine, tankLitres = 16.0, kmPerLitre = 20.0, electricRangeKm = 150.0)

    private fun widgetNeedsStop(bike: Bike, km: Double): Boolean? {
        val ride = SavedRide(id = "r", name = null, savedAt = 1L, km = km, source = "test", stops = emptyList(), date = today)
        val data = ProfileData.fresh(1L).copy(rides = listOf(ride), bikes = listOf(bike))
        val summary = WidgetSummaries.from(data, now, { 0 }, miles = false)
        return (WidgetValues.valueOf(WidgetSlot.REFUEL_STOP, summary, today) as? WidgetValue.RefuelStop)?.needed
    }

    private fun sheetOver(bike: Bike, km: Double): Boolean = FuelRange.overRange(FuelReport(emptyList(), km), bike).isNotEmpty()

    private fun navOver(bike: Bike, km: Double): Boolean? = FuelRange.rangeLeft(bike)?.let { km > it.leftKm }

    @Test
    fun `sheet widget and navigation agree on a ride around the usable range`() {
        val b = bike()
        assertEquals(272.0, FuelRange.usableKm(b))
        for (km in listOf(100.0, 271.0, 272.0, 272.4, 273.0, 320.0, 500.0)) {
            val expected = km > 272.0
            assertEquals(expected, sheetOver(b, km), "sheet at $km km")
            assertEquals(expected, widgetNeedsStop(b, km), "widget at $km km")
            assertEquals(expected, navOver(b, km), "navigation at $km km")
            assertEquals(expected, FuelRange.needsRefuel(b, km), "needsRefuel at $km km")
        }
    }

    @Test
    fun `an electric bike gets the same range verdict everywhere and no fuel output`() {
        val e = bike(Engine.ELECTRIC)
        assertEquals(150.0, FuelRange.rangeKm(e))
        assertEquals(128.0, FuelRange.usableKm(e))
        assertEquals(128.0, FuelRange.startLeft(e))
        for (km in listOf(50.0, 127.0, 128.0, 129.0, 500.0)) {
            val expected = km > 128.0
            assertEquals(expected, sheetOver(e, km), "sheet at $km km")
            assertEquals(expected, widgetNeedsStop(e, km), "widget at $km km")
            assertEquals(expected, navOver(e, km), "navigation at $km km")
        }
        assertNull(FuelRange.fuelKm(e))
        assertNull(FuelEstimate.forBike(100.0, e, 1.8, null))
        assertEquals(272.0, FuelRange.fuelKm(bike())?.let(FuelRange::usable))
    }

    @Test
    fun `the start range is the tank estimate when there is one else a full tank`() {
        val b = bike()
        assertEquals(272.0, FuelRange.startLeft(b))
        assertEquals(272.0, FuelRange.rangeLeft(b)?.leftKm)
        assertNull(FuelRange.startLeft(bike().copy(kmPerLitre = null)))
    }

    @Test
    fun `the typed price wins and the average is only looked up without one`() {
        var looked = 0
        assertNull(PriceBooks.averageFor(1.9, PriceBooks.BUILT_IN) { looked++; mapOf("IT" to 10.0) })
        assertEquals(0, looked)
        val average = PriceBooks.averageFor(null, PriceBooks.BUILT_IN) { mapOf("IT" to 10.0) }
        assertEquals(1.893, average?.perLitre)
        assertEquals(1.893 * 5.0, FuelEstimate.forBike(100.0, bike(), null, average)?.cost ?: 0.0, 1e-9)
        assertEquals(10.0, FuelEstimate.forBike(100.0, bike(), 2.0, average)?.cost ?: 0.0, 1e-9)
    }
}
