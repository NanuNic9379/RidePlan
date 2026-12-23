package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The fuel left estimate, the fill-up, its Undo and the reserve (#878). */
class FuelTankTest {
    private val now = 1_800_000_000_000L

    /** 16 L tank, 20 km/L: a full tank is 320 km, 272 km at the cautious 85%. */
    private fun bike(km: Int = 10_000, fromRides: Boolean = true) = Bike(
        id = "b", name = "Guzzi", tankLitres = 16.0, kmPerLitre = 20.0, odometerKm = km, odometerFromRides = fromRides,
    )

    private fun data(b: Bike) = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), bikes = listOf(b), defaultBikeId = b.id)

    private fun filled(km: Int = 10_000) = data(bike(km)).markRefuelled(null, now)

    private fun ridden(d: ProfileData, km: Int) = d.copy(bikes = d.bikes.map { it.copy(odometerKm = it.odometerKm + km) })

    // --- the estimate ---

    @Test
    fun aFullTankAfterAFillUpIsTheWholeTank() {
        val e = assertNotNull(filled().bikes[0].tankEstimate)
        assertEquals(16.0, e.litresLeft, 1e-9)
        assertEquals(272, e.kmLeft)
        assertEquals(1.0, e.fraction, 1e-9)
    }

    @Test
    fun theKmSinceTheFillUpAreTakenOffAtTheBikesConsumption() {
        val e = assertNotNull(ridden(filled(), 100).bikes[0].tankEstimate)
        // 100 km at 20 km/L = 5 L used.
        assertEquals(11.0, e.litresLeft, 1e-9)
        assertEquals(187, e.kmLeft)
    }

    @Test
    fun theLitresAreClampedBetweenZeroAndTheTank() {
        val e = assertNotNull(ridden(filled(), 900).bikes[0].tankEstimate)
        assertEquals(0.0, e.litresLeft, 1e-9)
        assertEquals(0, e.kmLeft)
        // An odometer that went backwards has no estimate, it is not a tank over full.
        assertNull(ridden(filled(), -50).bikes[0].tankEstimate)
    }

    @Test
    fun aMissingTankConsumptionFillUpOrOdometerGivesNoEstimate() {
        val full = filled().bikes[0]
        assertNotNull(full.tankEstimate)
        assertNull(full.copy(tankLitres = null).tankEstimate)
        assertNull(full.copy(kmPerLitre = null).tankEstimate)
        assertNull(full.copy(kmPerLitre = 0.0).tankEstimate)
        assertNull(full.copy(lastRefuelKm = null).tankEstimate)
        assertNull(full.copy(litresAfterRefuel = null).tankEstimate)
        assertNull(bike().tankEstimate)
        // Without the odometer there is nothing to count from: no fill-up km and no estimate, never a guess.
        assertNull(data(bike(km = 0)).markRefuelled(null, now).bikes[0].tankEstimate)
    }

    @Test
    fun withTheOdometerFromRidesOffTheEstimateStaysEmpty() {
        val off = data(bike(fromRides = false)).markRefuelled(null, now).bikes[0]
        assertNull(off.tankEstimate)
    }

    @Test
    fun anElectricBikeAndTheSwitchOffHaveNoEstimate() {
        assertNull(filled().bikes[0].copy(engine = Engine.ELECTRIC).tankEstimate)
        assertNull(filled().bikes[0].copy(fuelEstimate = false).tankEstimate)
    }

    // --- the fill-up and Undo ---

    @Test
    fun aFillUpWithNoOdometerStillSavesTheTimeAndTheLitresButNoKm() {
        val b = data(bike(km = 0)).markRefuelled(null, now).bikes[0]
        assertNull(b.lastRefuelKm)
        assertEquals(now, b.lastRefuelAt)
        assertEquals(16.0, b.litresAfterRefuel)
    }

    @Test
    fun aFillUpWithNoTankKeepsTheLitresUnknown() {
        val b = data(bike().copy(tankLitres = null)).markRefuelled(null, now).bikes[0]
        assertNull(b.litresAfterRefuel)
    }

    @Test
    fun aPartialFillAddsToTheEstimateUpToTheTank() {
        val used = ridden(filled(), 200) // 10 L used: 6 L left
        val partial = used.markRefuelled(null, now + 1, addedLitres = 4.0).bikes[0]
        assertEquals(10.0, partial.litresAfterRefuel!!, 1e-9)
        assertEquals(10.0, assertNotNull(partial.tankEstimate).litresLeft, 1e-9)
        assertEquals(16.0, used.markRefuelled(null, now + 1, addedLitres = 30.0).bikes[0].litresAfterRefuel!!, 1e-9)
    }

    @Test
    fun aPartialFillWithNoEstimateDoesNotInventTheLitres() {
        assertNull(data(bike()).markRefuelled(null, now, addedLitres = 5.0).bikes[0].litresAfterRefuel)
    }

    @Test
    fun theRiderCanFixTheEstimateInTheApp() {
        val fixed = ridden(filled(), 100).correctFuel(null, now + 5, litres = 7.5).bikes[0]
        assertEquals(7.5, assertNotNull(fixed.tankEstimate).litresLeft, 1e-9)
        assertEquals(16.0, ridden(filled(), 100).correctFuel(null, now, litres = 99.0).bikes[0].litresAfterRefuel!!, 1e-9)
    }

    @Test
    fun undoBringsBackTheFillUpBeforeWithinTwoMinutes() {
        val first = ridden(filled(), 100) // 11 L left, first fill-up at `now`
        val second = first.markRefuelled(null, now + 60_000)
        val undone = second.undoRefuel(null, now + 60_000 + 119_000).bikes[0]
        assertEquals(now, undone.lastRefuelAt)
        assertEquals(10_000, undone.lastRefuelKm)
        assertEquals(16.0, undone.litresAfterRefuel)
        assertNull(undone.previousRefuel)
        assertEquals(11.0, assertNotNull(undone.tankEstimate).litresLeft, 1e-9)
    }

    @Test
    fun undoOfTheVeryFirstFillUpLeavesNoFillUp() {
        val undone = filled().undoRefuel(null, now + 1_000).bikes[0]
        assertNull(undone.lastRefuelAt)
        assertNull(undone.lastRefuelKm)
        assertNull(undone.tankEstimate)
    }

    @Test
    fun undoAfterTwoMinutesOrTwiceChangesNothing() {
        val d = filled()
        assertEquals(d, d.undoRefuel(null, now + REFUEL_UNDO_MS + 1))
        val once = d.undoRefuel(null, now + 10)
        assertEquals(once, once.undoRefuel(null, now + 20))
        assertTrue(d.bikes[0].canUndoRefuel(now + REFUEL_UNDO_MS))
        assertFalse(d.bikes[0].canUndoRefuel(now + REFUEL_UNDO_MS + 1))
        assertFalse(d.bikes[0].canUndoRefuel(now - 1))
    }

    // --- the reserve ---

    @Test
    fun theReserveIsFifteenPercentOfTheTankUnlessTheRiderSetsIt() {
        assertEquals(2.4, assertNotNull(bike().reserveLevel), 1e-9)
        assertEquals(3.0, assertNotNull(bike().copy(reserveLitres = 3.0).reserveLevel), 1e-9)
        assertEquals(16.0, assertNotNull(bike().copy(reserveLitres = 50.0).reserveLevel), 1e-9)
        assertNull(bike().copy(tankLitres = null).reserveLevel)
    }

    @Test
    fun theTankIsInReserveAtOrBelowTheLevelOnly() {
        // The reserve is 2.4 L: 260 km use 13 L (3 L left), 280 km use 14 L (2 L left).
        assertFalse(assertNotNull(ridden(filled(), 260).bikes[0].tankEstimate).inReserve)
        assertTrue(assertNotNull(ridden(filled(), 280).bikes[0].tankEstimate).inReserve)
        assertTrue(ridden(filled(), 280).bikes[0].copy(reserveLitres = 2.0).tankEstimate!!.inReserve)
    }

    @Test
    fun theWidgetWarningHasItsOwnSwitch() {
        val low = ridden(filled(), 290).bikes[0]
        assertTrue(low.reserveShown)
        assertFalse(low.copy(reserveOnWidget = false).reserveShown)
        assertFalse(filled().bikes[0].reserveShown)
        assertFalse(bike().reserveShown)
    }

    @Test
    fun theNoticeIsOffByDefaultAndSentOncePerTank() {
        val low = ridden(filled(), 290)
        assertTrue(low.pendingReserveNotices().first.isEmpty())
        val on = low.copy(bikes = low.bikes.map { it.copy(reserveNotification = true) })
        val (due, told) = on.pendingReserveNotices()
        assertEquals(listOf("b"), due)
        assertTrue(told.pendingReserveNotices().first.isEmpty())
        // A new fill-up opens the next notice.
        val next = ridden(told.markRefuelled(null, now + 10_000), 290)
        assertEquals(listOf("b"), next.pendingReserveNotices().first)
    }

    @Test
    fun noNoticeWhileTheTankIsNotInReserveOrUnknown() {
        val on = filled().let { it.copy(bikes = it.bikes.map { b -> b.copy(reserveNotification = true) }) }
        assertTrue(on.pendingReserveNotices().first.isEmpty())
        val unknown = data(bike().copy(reserveNotification = true))
        assertTrue(unknown.pendingReserveNotices().first.isEmpty())
    }
}
