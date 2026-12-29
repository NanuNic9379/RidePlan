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

    private val day = 86_400_000L
    private val chain = v7.copy(byHand = NewBike.ByHand(finalDrive = FinalDrive.CHAIN), odometer = "45000")
    private fun Bike.rule(task: MaintenanceTask) = maintenance.first { it.task == task }
    private fun service(id: String, km: Int, at: Long) = MaintenanceRecord(id = id, odometerKm = km, completedAt = at, preset = MaintenancePreset.SERVICE)
    private fun data(bike: Bike) =
        ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), bikes = listOf(bike), defaultBikeId = bike.id)

    @Test
    fun aServiceNotDoneYetSaysNothingOfTheChainAndTheTires() {
        val bike = chain.copy(odometer = "5500", last = NewBike.Last.NEVER).bike(catalog, Units.KM, now)
        assertTrue(bike.reminderStatuses(now).none { it.level == ReminderLevel.DUE && it.rule.task in setOf(MaintenanceTask.CHAIN_LUBE, MaintenanceTask.CHAIN_TENSION, MaintenanceTask.TIRES) })
        assertNull(bike.serviceRule.lastKm)
        assertEquals(5_500, bike.rule(MaintenanceTask.CHAIN_LUBE).lastKm)
    }

    @Test
    fun theLastServiceToldWhenAddingSurvivesTheLogbook() {
        val bike = chain.copy(last = NewBike.Last.AT, lastAt = "44000").bike(catalog, Units.KM, now)
        assertEquals(44_000, bike.withRecord(service("x", 45_000, now + day)).withoutRecord("x").serviceRule.lastKm)
        assertEquals(44_000, bike.withRecord(service("old", 20_000, now - 900 * day)).serviceRule.lastKm)
        assertEquals(46_000, bike.withRecord(service("new", 46_000, now + day)).serviceRule.lastKm)
        // Not told: the real one is worth more than the day the bike was added.
        val unknown = chain.copy(last = NewBike.Last.UNKNOWN).bike(catalog, Units.KM, now)
        assertEquals(36_000, unknown.withRecord(service("real", 36_000, now - 90 * day)).serviceRule.lastKm)
    }

    @Test
    fun aBackupIsWorthMoreThanTheDayTheBikeWasAdded() {
        val old = Bike(id = "old", name = "V7 Stone", finalDrive = FinalDrive.CHAIN, odometerKm = 44_000, maintenance = defaultMaintenanceRules(FinalDrive.CHAIN, Cooling.UNKNOWN))
            .withRecord(service("s", 36_000, now - 90 * day))
        fun restored(added: NewBike) = data(added.bike(catalog, Units.KM, now).copy(id = "new")).merge(data(old)).first.bikes.single()
        val unknown = restored(chain.copy(last = NewBike.Last.UNKNOWN))
        assertEquals(36_000 to now - 90 * day, unknown.serviceRule.lastKm to unknown.serviceRule.lastAt)
        // Told, and later than the one of the backup.
        assertEquals(44_000, restored(chain.copy(last = NewBike.Last.AT, lastAt = "44000")).serviceRule.lastKm)
        // Told, but the backup has a later one.
        assertEquals(36_000, restored(chain.copy(last = NewBike.Last.AT, lastAt = "30000")).serviceRule.lastKm)
        assertEquals(36_000, restored(chain.copy(last = NewBike.Last.NEVER)).serviceRule.lastKm)
    }

    @Test
    fun theLastServiceMustFitTheDistanceOfTheBike() {
        val at = NewBike(last = NewBike.Last.AT)
        assertEquals(
            listOf<Boolean?>(false, false, false, true, null),
            listOf(at, at.copy(lastAt = "10000"), at.copy(odometer = "9000", lastAt = "10000"), at.copy(odometer = "10000", lastAt = "10000"), NewBike()).map { it.lastFits },
        )
    }

    @Test
    fun aMopedIsOnlyASmallOne() {
        val hand = NewBike.ByHand(engine = Engine.UP_TO_150, moped = true)
        assertTrue(NewBike(name = "Vespa", byHand = hand).bike(catalog, Units.KM, now).moped)
        assertTrue(!NewBike(name = "Vespa", byHand = hand.copy(engine = Engine.OVER_150)).bike(catalog, Units.KM, now).moped)
    }
}
