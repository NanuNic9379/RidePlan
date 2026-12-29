package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.personal.NewBike
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The catalogue of models and the bike it makes (#1043). */
class BikeCatalogTest {
    private val now = 1_800_000_000_000L
    private val catalog = BikeCatalog.BUILT_IN
    private val v7 = NewBike(make = "Moto Guzzi", model = "V7 Stone", year = 2012, odometer = "13300", last = NewBike.Last.AT, lastAt = "10000")

    @Test
    fun everyModelCanBeChosenAndItsFiguresAreSound() {
        for (make in catalog.makes) for (model in catalog.models(make)) for (year in catalog.years(make, model)) {
            val m = assertNotNull(catalog.find(make, model, year), "$make $model $year")
            assertTrue(m.cc in 49..2_500 && m.cylinders in 1..6, "$m")
            assertTrue(m.finalDrive != FinalDrive.UNKNOWN && m.cooling != Cooling.UNKNOWN, "$m")
            assertTrue((m.reserveLitres ?: 0.0) < (m.tankLitres ?: 1.0), "$m")
            val limits = m.limits ?: continue
            assertTrue(limits.everyKm != null || limits.everyMonths != null, "$m")
            assertTrue(limits.everyKm?.let { it in 1_000..60_000 } != false && limits.source.page > 0, "$m")
            assertTrue(Regex("""\d{4}-\d{2}""").matches(limits.source.edition), "$m")
            assertTrue(limits.jobs.all { it.job.appliesTo(m.finalDrive, m.cooling) && it.every in SERVICE_JOB_EVERY }, "$m")
            assertTrue(limits.jobs.map { it.job }.let { it.size == it.toSet().size }, "$m")
            assertTrue(limits.others.all { it.task.appliesTo(m.finalDrive, m.cooling) }, "$m")
        }
    }

    @Test
    fun aModelOfTheCatalogueFillsInTheBikeAndTheLimitsOfItsManual() {
        val bike = v7.bike(catalog, Units.KM, now)
        assertEquals(listOf<Any?>("V7 Stone", FinalDrive.SHAFT, Cooling.AIR, 2, 21.0, 13_300), listOf(bike.name, bike.finalDrive, bike.cooling, bike.cylinders, bike.tankLitres, bike.odometerKm))
        assertEquals(10_000 to 10_000, bike.serviceRule.everyKm to bike.serviceRule.lastKm)
        assertEquals(IntervalSource.MANUAL, bike.serviceRule.source)
        // At 20,000 km it is the second service: the jobs of every other one too.
        val next = bike.nextServiceJobs().map { it.job }
        assertTrue(next.containsAll(listOf(MaintenanceJob.OIL, MaintenanceJob.VALVES, MaintenanceJob.GEARBOX, MaintenanceJob.SHAFT, MaintenanceJob.FORK)))
        // Saving it changes nothing.
        val data = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0))
        val saved = data.saveBike(bike.copy(id = "b"), true).bikes.single()
        assertEquals(bike.serviceRule, saved.serviceRule)
        assertEquals(bike.maintenance.toSet(), saved.maintenance.toSet())
    }

    @Test
    fun aBikeWithManyKmDoesNotStartOverdue() {
        for (last in listOf(NewBike.Last.UNKNOWN, NewBike.Last.AT)) for (hand in listOf(null, NewBike.ByHand(finalDrive = FinalDrive.CHAIN, cooling = Cooling.LIQUID))) {
            val bike = v7.copy(byHand = hand, odometer = "45000", last = last, lastAt = "44000").bike(catalog, Units.KM, now)
            assertTrue(bike.reminderStatuses(now).none { it.level == ReminderLevel.DUE }, "$last $hand")
        }
        // Never serviced: that is due.
        assertTrue(v7.copy(last = NewBike.Last.NEVER).bike(catalog, Units.KM, now).reminderStatuses(now).any { it.level == ReminderLevel.DUE })
    }

    @Test
    fun aCorrectedDriveIsNoLongerTheBikeOfTheManual() {
        val hand = NewBike.ByHand(BikeType.CUSTOM, Engine.OVER_150, FinalDrive.SHAFT, Cooling.AIR)
        assertNotNull(v7.copy(byHand = hand).bike(catalog, Units.KM, now).serviceJobs)
        val chain = v7.copy(byHand = hand.copy(finalDrive = FinalDrive.CHAIN)).bike(catalog, Units.KM, now)
        assertNull(chain.serviceJobs)
        assertTrue(chain.followedRules.any { it.task == MaintenanceTask.CHAIN_LUBE } && chain.followedRules.none { it.source == IntervalSource.MANUAL })
    }

    @Test
    fun milesAreStoredAsKmAndTheLastServiceIsNeverAheadOfTheOdometer() {
        val bike = v7.copy(odometer = "1000", lastAt = "9000").bike(catalog, Units.MILES, now)
        assertEquals(1609, bike.odometerKm)
        assertEquals(1609, bike.serviceRule.lastKm)
    }
}
