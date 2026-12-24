package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Restoring a backup merges a bike with the same name into the local one instead of dropping it (#905). */
class BackupBikeMergeTest {
    private fun data(bikes: List<Bike>, rides: List<SavedRide> = emptyList(), defaultId: String? = bikes.firstOrNull()?.id) =
        ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), bikes = bikes, defaultBikeId = defaultId, rides = rides)

    private fun record(id: String, km: Int, at: Long) = MaintenanceRecord(id = id, task = MaintenanceTask.ENGINE_OIL, odometerKm = km, completedAt = at)

    private fun ride(id: String, bikeId: String?, outings: Map<Long, String> = emptyMap()) = SavedRide(
        id = id, name = id, savedAt = 1, km = 10.0, source = "GPX",
        stops = listOf(SavedStop("A", 45.0, 9.0), SavedStop("B", 45.1, 9.1)),
        ridden = outings.keys.toList(), riddenBikeIds = outings, bikeId = bikeId,
    )

    @Test
    fun sameNameDifferentIdsMergeIntoTheLocalBike() {
        val local = Bike(id = "local", name = "Tracer 7", odometerKm = 1000, maintenanceLog = listOf(record("a", 500, 10), record("shared", 900, 20)))
        val remote = Bike(
            id = "remote", name = " tracer 7 ", odometerKm = 12000,
            maintenance = listOf(MaintenanceRule(MaintenanceTask.SPARK_PLUGS, everyKm = 12000, lastKm = 8000, lastAt = 5)),
            maintenanceLog = listOf(record("shared", 900, 20), record("b", 11000, 30)),
        )
        val (merged, _) = data(listOf(local)).merge(data(listOf(remote)))
        assertEquals(1, merged.bikes.size)
        val bike = merged.bikes.single()
        assertEquals("local", bike.id)
        assertEquals(12000, bike.odometerKm)
        assertEquals(setOf("a", "shared", "b"), bike.maintenanceLog.map { it.id }.toSet())
        assertEquals(3, bike.maintenanceLog.size)
        assertTrue(bike.maintenance.any { it.task == MaintenanceTask.SPARK_PLUGS && it.lastKm == 8000 })
    }

    @Test
    fun theHigherOdometerStaysWhenTheLocalOneIsHigher() {
        val (merged, _) = data(listOf(Bike("l", "SH", odometerKm = 500))).merge(data(listOf(Bike("r", "SH", odometerKm = 100))))
        assertEquals(500, merged.bikes.single().odometerKm)
    }

    @Test
    fun ridesOfTheBackupPointAtTheLocalBike() {
        val local = data(listOf(Bike("local", "Tracer 7")), defaultId = "local")
        val backup = data(
            listOf(Bike("remote", "Tracer 7")),
            rides = listOf(ride("r1", bikeId = "remote", outings = mapOf(100L to "remote", 200L to "other"))),
            defaultId = "remote",
        )
        val (merged, added) = local.merge(backup)
        assertEquals(1, added)
        val r = merged.rides.single()
        assertEquals("local", r.bikeId)
        assertEquals(mapOf(100L to "local", 200L to "other"), r.riddenBikeIds)
        assertEquals("local", merged.defaultBikeId)
        assertEquals("Tracer 7", merged.defaultBike?.name)
    }

    @Test
    fun onboardingBikeThenRestoreKeepsTheBackupHistory() {
        // A new phone: the rider adds the bike at onboarding, then restores the backup.
        val onboarding = ProfileData.fresh(1).saveBike(Bike(id = "new", name = "Tracer 7"), default = true)
        val backup = data(
            listOf(Bike("old", "Tracer 7", odometerKm = 30000, maintenanceLog = listOf(record("x", 29000, 99)))),
            rides = listOf(ride("r1", bikeId = "old", outings = mapOf(100L to "old"))),
        )
        val (merged, _) = onboarding.merge(backup)
        assertEquals(1, merged.bikes.size)
        assertEquals("new", merged.defaultBikeId)
        assertEquals(30000, merged.bikes.single().odometerKm)
        assertEquals(listOf("x"), merged.bikes.single().maintenanceLog.map { it.id })
        assertEquals("new", merged.rides.single().bikeId)
        assertEquals("new", merged.rides.single().riddenBikeIds[100L])
        assertEquals("Tracer 7", merged.profile.bike)
    }

    @Test
    fun aDifferentBikeWithADifferentNameIsAdded() {
        val (merged, _) = data(listOf(Bike("l", "SH"))).merge(data(listOf(Bike("r", "Tracer 7"))))
        assertEquals(listOf("l", "r"), merged.bikes.map { it.id })
    }

    @Test
    fun sameNameButAnotherEngineKeepsBothBikes() {
        val local = Bike("l", "Runner", engine = Engine.OVER_150, finalDrive = FinalDrive.CHAIN)
        val remote = Bike("r", "Runner", engine = Engine.ELECTRIC)
        val (merged, _) = data(listOf(local)).merge(
            data(listOf(remote), rides = listOf(ride("r1", bikeId = "r"))),
        )
        assertEquals(listOf("l", "r"), merged.bikes.map { it.id })
        assertEquals("r", merged.rides.single().bikeId)
    }

    private fun mergeOne(local: Bike, remote: Bike) = data(listOf(local)).merge(data(listOf(remote))).first.bikes

    @Test
    fun aTaskStoppedOnEitherSideStaysStoppedEvenWithARule() {
        val rule = MaintenanceRule(MaintenanceTask.TIRES, everyKm = 10000)
        val local = Bike("l", "SH", maintenance = listOf(rule), maintenanceStopped = listOf(MaintenanceTask.TIRES))
        val remote = Bike("r", "SH", maintenance = listOf(rule, MaintenanceRule(MaintenanceTask.BRAKE_PADS, everyKm = 1)), maintenanceStopped = listOf(MaintenanceTask.BRAKE_PADS))
        val bike = mergeOne(local, remote).single()
        assertEquals(setOf(MaintenanceTask.TIRES, MaintenanceTask.BRAKE_PADS), bike.maintenanceStopped.toSet())
    }

    @Test
    fun odometerFromRidesKeepsTheLocalChoice() {
        val bike = mergeOne(Bike("l", "SH", odometerFromRides = false), Bike("r", "SH", odometerFromRides = true)).single()
        assertEquals(false, bike.odometerFromRides)
    }

    @Test
    fun aMopedOrSmallEngineBackupBikeIsNotMergedIntoAnotherClass() {
        val small = Bike("r", "Runner", engine = Engine.UP_TO_150, moped = true)
        val bikes = mergeOne(Bike("l", "Runner"), small)
        assertEquals(listOf("l", "r"), bikes.map { it.id })
        assertEquals(true, bikes[1].moped)
        // Same engine class but a different moped flag is kept apart too.
        assertEquals(2, mergeOne(Bike("l", "Runner", engine = Engine.UP_TO_150), small).size)
    }

    @Test
    fun ruleKeepsLocalIntervalAndTakesTheNewestLastDone() {
        val local = Bike("l", "SH", maintenance = listOf(MaintenanceRule(MaintenanceTask.TIRES, everyKm = 5000, everyMonths = 6, lastKm = 100, lastAt = 10, source = IntervalSource.OWN)))
        val remote = Bike("r", "SH", maintenance = listOf(
            MaintenanceRule(MaintenanceTask.TIRES, everyKm = 20000, lastKm = 900, lastAt = 50),
            MaintenanceRule(MaintenanceTask.BATTERY, everyMonths = 12, lastAt = 7),
        ))
        val bike = mergeOne(local, remote).single()
        val tires = bike.maintenance.single { it.task == MaintenanceTask.TIRES }
        assertEquals(5000, tires.everyKm)
        assertEquals(6, tires.everyMonths)
        assertEquals(IntervalSource.OWN, tires.source)
        assertEquals(900, tires.lastKm)
        assertEquals(50L, tires.lastAt)
        assertEquals(MaintenanceRule(MaintenanceTask.BATTERY, everyMonths = 12, lastAt = 7), bike.maintenance.single { it.task == MaintenanceTask.BATTERY })
    }

    @Test
    fun lastDoneFollowsTheMergedLog() {
        val local = Bike("l", "SH", maintenance = listOf(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6000, lastKm = 100, lastAt = 10)))
        val remote = Bike("r", "SH", maintenanceLog = listOf(record("n", 5000, 80)))
        val oil = mergeOne(local, remote).single().maintenance.single()
        assertEquals(5000, oil.lastKm)
        assertEquals(80L, oil.lastAt)
        assertEquals(6000, oil.everyKm)
    }

    @Test
    fun twoBackupBikesWithTheSameNameDoNotBothMergeIntoOneLocalBike() {
        val local = data(listOf(Bike("l", "SH", odometerKm = 10)))
        val backup = data(listOf(Bike("r1", "SH", odometerKm = 100), Bike("r2", "sh", odometerKm = 200)))
        val bikes = local.merge(backup).first.bikes
        assertEquals(listOf("l", "r2"), bikes.map { it.id })
        assertEquals(100, bikes[0].odometerKm)
        assertEquals(200, bikes[1].odometerKm)
    }

    @Test
    fun anIdMatchIsNeverTakenByAnEarlierNameMatch() {
        // "r" name-matches "l" first in the old order; the second backup bike carries "l"'s own id.
        val local = data(listOf(Bike("l", "SH", odometerKm = 10)))
        val backup = data(listOf(Bike("r", "SH", odometerKm = 100), Bike("l", "SH", odometerKm = 300)))
        val bikes = local.merge(backup).first.bikes
        assertEquals(listOf("l", "r"), bikes.map { it.id })
        assertEquals(300, bikes[0].odometerKm)
        assertEquals(100, bikes[1].odometerKm)
        assertEquals(2, bikes.map { it.name.lowercase() }.toSet().size)
    }

    @Test
    fun aKeptSameNameBikeGetsANumberedName() {
        val local = Bike("l", "Runner", engine = Engine.OVER_150)
        val bikes = mergeOne(local, Bike("r", "Runner", engine = Engine.ELECTRIC))
        assertEquals(listOf("Runner", "Runner (2)"), bikes.map { it.name })
        val three = data(listOf(Bike("l", "SH"))).merge(data(listOf(Bike("r1", "SH"), Bike("r2", "SH"), Bike("r3", "sh")))).first.bikes
        assertEquals(listOf("SH", "SH (2)", "sh (3)"), three.map { it.name })
    }

    @Test
    fun theBackupDefaultSurvivesWhenItWasMergedAndTheLocalHasNone() {
        val local = data(listOf(Bike("local", "Tracer 7")), defaultId = null)
        val backup = data(listOf(Bike("remote", "Tracer 7")), defaultId = "remote")
        assertEquals("local", local.merge(backup).first.defaultBikeId)
    }
}
