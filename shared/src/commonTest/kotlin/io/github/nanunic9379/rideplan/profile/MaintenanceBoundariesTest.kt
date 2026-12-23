package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.route.RangeLeft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The edges of "Refuelled" (#695) and of the service reminders (#611): exact intervals and no odometer. */
class MaintenanceBoundariesTest {
    private val day = 86_400_000L
    private val now = 1_800_000_000_000L

    private fun bike(km: Int = 0, refuelKm: Int? = null) = Bike(id = "b", name = "Guzzi", odometerKm = km, lastRefuelKm = refuelKm)

    private fun data(vararg bikes: Bike, defaultId: String? = null) = ProfileData(
        version = ProfileData.CURRENT_VERSION,
        profile = Profile(id = "p", createdAt = 0),
        bikes = bikes.toList(),
        defaultBikeId = defaultId,
    )

    private fun chain(lastKm: Int?, everyKm: Int = 800) = MaintenanceRule(MaintenanceTask.CHAIN_LUBE, everyKm = everyKm, lastKm = lastKm)

    // --- Refuel ---

    @Test
    fun refuelSavesTheOdometerAndTheTimeOnTheNamedBike() {
        val d = data(bike(12_000).copy(id = "a"), bike(5_000).copy(id = "b")).markRefuelled("b", now)
        assertNull(d.bikes[0].lastRefuelKm)
        assertEquals(5_000, d.bikes[1].lastRefuelKm)
        assertEquals(now, d.bikes[1].lastRefuelAt)
    }

    @Test
    fun anUnknownOrMissingBikeIdFallsBackToTheDefaultBike() {
        val two = data(bike(12_000).copy(id = "a"), bike(5_000).copy(id = "b"), defaultId = "b")
        assertEquals(5_000, two.markRefuelled(null, now).bikes[1].lastRefuelKm)
        assertEquals(5_000, two.markRefuelled("gone", now).bikes[1].lastRefuelKm)
        // Without a default, the first bike.
        assertEquals(12_000, data(bike(12_000).copy(id = "a"), bike(5_000).copy(id = "b")).markRefuelled(null, now).bikes[0].lastRefuelKm)
    }

    @Test
    fun withoutBikesNothingChanges() {
        val d = data()
        assertEquals(d, d.markRefuelled("b", now))
    }

    @Test
    fun anOdometerNeverSetIsNotSavedAsZeroButTheTimeIs() {
        val d = data(bike(0)).markRefuelled("b", now)
        assertNull(d.bikes.single().lastRefuelKm)
        assertEquals(now, d.bikes.single().lastRefuelAt)
        assertNull(d.bikes.single().kmSinceRefuel)
    }

    @Test
    fun tappingRefuelAgainMovesTheStartingPoint() {
        val first = data(bike(10_000)).markRefuelled("b", now)
        val moved = first.copy(bikes = first.bikes.map { it.copy(odometerKm = 10_180) })
        assertEquals(180, moved.bikes.single().kmSinceRefuel)
        val second = moved.markRefuelled("b", now + day)
        assertEquals(0, second.bikes.single().kmSinceRefuel)
        assertEquals(10_180, second.bikes.single().lastRefuelKm)
    }

    @Test
    fun kmSinceRefuelEdges() {
        assertEquals(0, bike(10_000, refuelKm = 10_000).kmSinceRefuel)
        assertEquals(1, bike(10_001, refuelKm = 10_000).kmSinceRefuel)
        // The odometer was corrected downwards: no negative number, no guess.
        assertNull(bike(9_999, refuelKm = 10_000).kmSinceRefuel)
        // The odometer was cleared, or the refuel never saved.
        assertNull(bike(0, refuelKm = 10_000).kmSinceRefuel)
        assertNull(bike(10_000, refuelKm = null).kmSinceRefuel)
    }

    @Test
    fun theRangeLeftUsesEightyFiveToHundredOfTheTankAndNeverGoesBelowZero() {
        val range = RangeLeft(200.0)
        assertEquals(170.0, range.leftKm, 1e-9)
        range.add(70.0)
        assertEquals(100.0, range.leftKm, 1e-9)
        range.add(-50.0)
        range.add(0.0)
        range.add(Double.NaN)
        assertEquals(100.0, range.leftKm, 1e-9)
        range.add(500.0)
        assertEquals(0.0, range.leftKm, 0.0)
        range.refuel()
        assertEquals(170.0, range.leftKm, 1e-9)
        assertEquals(0.0, range.riddenKm, 0.0)
    }

    @Test
    fun manySmallStepsAddUpWithoutDriftingOffTheRounding() {
        val range = RangeLeft(200.0)
        repeat(1_000) { range.add(0.1) }
        assertEquals(100.0, range.riddenKm, 1e-6)
        assertEquals(70.0, range.leftKm, 1e-6)
    }

    // --- service due: the km edge ---

    @Test
    fun dueExactlyAtTheIntervalAndNotOneKmBefore() {
        assertFalse(chain(lastKm = 1_200).isDue(1_999, now))
        assertTrue(chain(lastKm = 1_200).isDue(2_000, now))
        assertTrue(chain(lastKm = 1_200).isDue(2_001, now))
    }

    @Test
    fun theStatusAgreesWithIsDueAtTheEdge() {
        assertEquals(ReminderLevel.SOON, chain(lastKm = 1_200).status(1_999, now)!!.level)
        val exact = chain(lastKm = 1_200).status(2_000, now)!!
        assertEquals(ReminderLevel.DUE, exact.level)
        assertEquals(0, exact.kmLeft)
        assertEquals(1f, exact.progress)
        assertEquals(-1, chain(lastKm = 1_200).status(2_001, now)!!.kmLeft)
    }

    @Test
    fun theSoonWindowEndsExactlyAtTheWarningDistance() {
        val soon = soonKm(800)
        val rule = chain(lastKm = 0)
        assertEquals(ReminderLevel.SOON, rule.status(800 - soon, now)!!.level)
        assertEquals(ReminderLevel.OK, rule.status(800 - soon - 1, now)!!.level)
    }

    @Test
    fun aVeryLargeOdometerAndIntervalDoNotOverflowTheDueCheck() {
        val rule = chain(lastKm = Int.MAX_VALUE - 10, everyKm = 100)
        assertFalse(rule.isDue(Int.MAX_VALUE, now))
    }

    // --- service due: the calendar edge ---

    @Test
    fun aCalendarIntervalIsDueAtTheExactMonthLengthAndNotOneMillisecondBefore() {
        val rule = MaintenanceRule(MaintenanceTask.BRAKE_FLUID, everyMonths = 12, lastAt = 0L)
        val interval = (12 * 30.4375 * 86_400_000.0).toLong()
        assertFalse(rule.isDue(0, interval - 1))
        assertTrue(rule.isDue(0, interval))
    }

    @Test
    fun withBothIntervalsEitherOneMakesItDue() {
        val rule = MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6_000, everyMonths = 12, lastKm = 0, lastAt = now - 400 * day)
        assertTrue(rule.isDue(100, now), "the year is over, the km are not")
        assertTrue(rule.copy(lastAt = now - 10 * day).isDue(6_000, now), "the km are over, the year is not")
        assertFalse(rule.copy(lastAt = now - 10 * day).isDue(5_999, now))
    }

    // --- service due: a missing odometer ---

    @Test
    fun withoutAnOdometerNothingIsDueByKmWhateverTheLastService() {
        assertFalse(chain(lastKm = 5_000).isDue(0, now))
        assertFalse(chain(lastKm = null).isDue(0, now))
        assertTrue(chain(lastKm = null).isDue(800, now))
    }

    @Test
    fun withoutAnOdometerTheStatusShowsFullIntervalsAndNoDue() {
        val s = chain(lastKm = null).status(0, now)!!
        assertEquals(ReminderLevel.OK, s.level)
        assertEquals(800, s.kmLeft)
        assertEquals(0f, s.progress)
    }

    @Test
    fun withoutAnOdometerACalendarIntervalCanStillBeDue() {
        val rule = MaintenanceRule(MaintenanceTask.BRAKE_FLUID, everyMonths = 24, lastAt = now - 800 * day)
        assertTrue(rule.isDue(0, now))
        assertEquals(ReminderLevel.DUE, rule.status(0, now)!!.level)
    }

    @Test
    fun aNeverRecordedCalendarRuleIsNeverDueAndHasNoDaysLeft() {
        val rule = MaintenanceRule(MaintenanceTask.BRAKE_FLUID, everyMonths = 24)
        assertFalse(rule.isDue(50_000, now))
        val s = assertNotNull(rule.status(50_000, now))
        assertNull(s.daysLeft)
        assertEquals(ReminderLevel.OK, s.level)
    }

    @Test
    fun aBikeWithoutAnOdometerSendsNoKmNotice() {
        val bike = Bike(
            id = "b", name = "Guzzi", finalDrive = FinalDrive.SHAFT, cooling = Cooling.AIR, odometerKm = 0,
            maintenance = listOf(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6000, lastKm = 8_000)),
        )
        val d = data(bike).copy(settings = AppSettings(maintenanceNotifications = true))
        assertTrue(d.pendingMaintenanceNotices(now).first.none { it.task == MaintenanceTask.ENGINE_OIL })
    }
}
