package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.profile.AppSettings
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.Profile
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.correctFuel
import io.github.nanunic9379.rideplan.profile.markRefuelled
import io.github.nanunic9379.rideplan.profile.markRefuelledEstimating
import io.github.nanunic9379.rideplan.profile.recordFillUpPaid
import io.github.nanunic9379.rideplan.profile.undoRefuel
import io.github.nanunic9379.rideplan.ride.LatLon
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The cost estimate of a fill-up (#933). */
class FillUpCostTest {
    private val here = LatLon(45.0, 9.0)
    private val today = "2026-12-25"

    /** About 111 m north of [here]. */
    private val near = StationPrice(7, LatLon(45.001, 9.0), 1.90, "2026-12-24", "Q8")
    private val far = StationPrice(8, LatLon(45.0015, 9.0), 1.50, "2026-12-24", "Agip") // ~167 m

    private fun input(
        fix: LatLon? = here, stations: List<StationPrice> = listOf(near), typed: Double? = null, before: Double? = 6.0,
        own: Double? = null, avg: Double? = null, rider: List<RiderStationPrice> = emptyList(),
    ) = FillUpInput(fix, stations, 16.0, before, typed, own, avg, rider, today)

    @Test
    fun stationPriceWinsAndFullTankIsTankMinusLeft() {
        val e = assertNotNull(FillUpCost.estimate(input(own = 1.0, avg = 1.0)))
        assertEquals(FillUpPriceTier.STATION, e.tier)
        assertEquals(7, e.stationId)
        assertEquals("Q8", e.stationName)
        assertEquals(10.0, e.litres)
        assertEquals(19.0, e.cost)
    }

    @Test
    fun riderOwnPriceBeforeAverage() {
        val e = assertNotNull(FillUpCost.estimate(input(stations = emptyList(), own = 1.8, avg = 1.7)))
        assertEquals(FillUpPriceTier.RIDER_OWN, e.tier)
        assertNull(e.stationId)
        assertEquals(18.0, e.cost)
    }

    @Test
    fun averageWhenNothingElse() {
        val e = assertNotNull(FillUpCost.estimate(input(stations = emptyList(), avg = 1.7)))
        assertEquals(FillUpPriceTier.AVERAGE, e.tier)
        assertEquals(17.0, e.cost)
    }

    @Test
    fun riderStationPriceComesRightAfterTheStationsOwn() {
        val typed = listOf(RiderStationPrice(7, 1.6, "2026-12-01"))
        val stale = near.copy(date = "2026-11-01")
        val e = assertNotNull(FillUpCost.estimate(input(stations = listOf(stale), rider = typed)))
        assertEquals(FillUpPriceTier.RIDER_STATION, e.tier)
        assertEquals(16.0, e.cost)
        // it beats an average and the rider's own price, but not a fresh published price
        assertEquals(FillUpPriceTier.RIDER_STATION, FillUpCost.estimate(input(stations = listOf(stale), rider = typed, avg = 1.7, own = 1.8))!!.tier)
        assertEquals(FillUpPriceTier.STATION, FillUpCost.estimate(input(rider = typed, avg = 1.7))!!.tier)
    }

    @Test
    fun radiusIs150Metres() {
        assertNull(FillUpCost.estimate(input(stations = listOf(far))))
        val e = assertNotNull(FillUpCost.estimate(input(stations = listOf(far, near))))
        assertEquals(7, e.stationId)
    }

    @Test
    fun partialFillUsesTypedLitres() {
        val e = assertNotNull(FillUpCost.estimate(input(typed = 4.0, before = null)))
        assertEquals(4.0, e.litres)
        assertEquals(7.6, e.cost)
    }

    @Test
    fun unknownLitresOrFullTankGiveNothing() {
        assertNull(FillUpCost.estimate(input(before = null)))
        assertNull(FillUpCost.estimate(input(before = 16.0)))
    }

    @Test
    fun noFixOrNoPriceGivesNull() {
        assertNull(FillUpCost.estimate(input(fix = null, avg = 1.7)))
        assertNull(FillUpCost.estimate(input(stations = emptyList())))
    }

    @Test
    fun recordsRiderPriceFromAmountAndLitres() {
        val p = FillUpCost.recordRiderPrice(listOf(RiderStationPrice(7, 1.0, "x")), 7, 20.0, 10.0, today)
        assertEquals(listOf(RiderStationPrice(7, 2.0, today)), p)
        assertEquals(p, FillUpCost.recordRiderPrice(p, 7, 0.0, 10.0, today))
        assertEquals(p, FillUpCost.recordRiderPrice(p, 7, 20.0, 0.0, today))
    }

    // --- the save path ---

    private fun data(flag: Boolean = true, own: Double? = null) = ProfileData(
        version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0),
        bikes = listOf(Bike(id = "b", name = "B", tankLitres = 16.0, kmPerLitre = 20.0, odometerKm = 1000, odometerFromRides = true)),
        defaultBikeId = "b", settings = AppSettings(estimateFillUpCost = flag, fuelPricePerLitre = own),
    )

    private fun save(d: ProfileData, fix: LatLon? = here, avg: Double? = null, added: Double? = null) =
        d.markRefuelledEstimating("b", 1_000L, fix, listOf(near), avg, today, added)

    @Test
    fun saveFillsTheEstimateWhenOn() {
        // First fill-up: litres before unknown -> nothing to estimate for a full tank.
        val first = save(data())
        assertNull(first.bikes[0].lastFillUp)
        // Then a full one after 100 km (5 L used).
        val second = first.copy(bikes = first.bikes.map { it.copy(odometerKm = 1100) })
            .markRefuelledEstimating("b", 2_000L, here, listOf(near), null, today)
        val f = assertNotNull(second.bikes[0].lastFillUp)
        assertEquals(5.0, f.litres)
        assertEquals(9.5, f.cost)
        // Undo restores the one before.
        assertNull(second.undoRefuel("b", 2_500L).bikes[0].lastFillUp)
    }

    @Test
    fun flagOffOrNoFixSavesAsToday() {
        val plain = data().markRefuelled("b", 1_000L, 4.0)
        assertEquals(plain.bikes, save(data(flag = false), added = 4.0).bikes)
        assertEquals(plain.bikes, save(data(), fix = null, added = 4.0).bikes)
        assertNotNull(save(data(), added = 4.0).bikes[0].lastFillUp)
    }

    @Test
    fun paidAmountBecomesTheStationPrice() {
        val d = save(data(), added = 10.0).recordFillUpPaid("b", 21.0, today)
        assertEquals(listOf(RiderStationPrice(7, 2.1, today)), d.riderStationPrices)
        assertEquals(21.0, d.bikes[0].lastFillUp!!.cost)
    }

    @Test
    fun oldJsonWithoutTheNewFieldsStillReads() {
        val json = Json { ignoreUnknownKeys = true }
        val text = json.encodeToString(ProfileData.serializer(), data())
        val old = text.replace(Regex("\"(lastFillUp|previousFillUp|riderStationPrices|estimateFillUpCost)\":[^,}]*,?"), "")
        val back = json.decodeFromString(ProfileData.serializer(), old)
        assertNull(back.bikes[0].lastFillUp)
        assertEquals(true, back.settings.estimateFillUpCost)
        assertEquals(emptyList(), back.riderStationPrices)
    }

    @Test
    fun correctingTheLitresKeepsTheLastFillUpCost() {
        val d = save(data(), added = 10.0)
        val cost = d.bikes[0].lastFillUp
        assertNotNull(cost)
        assertEquals(cost, d.correctFuel("b", 2L, 5.0).bikes[0].lastFillUp)
    }

    @Test
    fun restoringABackupKeepsTheNewerRiderPricePerStation() {
        val phone = data().copy(riderStationPrices = listOf(RiderStationPrice(7, 1.8, "2026-12-20"), RiderStationPrice(8, 1.7, "2026-12-01")))
        val backup = data().copy(riderStationPrices = listOf(RiderStationPrice(7, 1.9, "2026-12-10"), RiderStationPrice(9, 1.6, "2026-12-05"), RiderStationPrice(8, 1.75, "2026-12-15")))
        val merged = phone.merge(backup).first.riderStationPrices.sortedBy { it.stationId }
        assertEquals(listOf(RiderStationPrice(7, 1.8, "2026-12-20"), RiderStationPrice(8, 1.75, "2026-12-15"), RiderStationPrice(9, 1.6, "2026-12-05")), merged)
    }
}
