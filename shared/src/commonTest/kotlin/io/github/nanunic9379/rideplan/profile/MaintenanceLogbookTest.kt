package io.github.nanunic9379.rideplan.profile

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The service logbook: which jobs a bike has, the quick starts, and how entries drive the reminders. */
class MaintenanceLogbookTest {
    private fun jobs(drive: FinalDrive, cooling: Cooling) = jobsFor(drive, cooling).toSet()

    private fun entry(
        id: String,
        at: Long,
        km: Int,
        vararg items: MaintenanceItem,
        preset: MaintenancePreset? = null,
    ) = MaintenanceRecord(id = id, odometerKm = km, completedAt = at, items = items.toList(), preset = preset)

    private fun item(job: MaintenanceJob, vararg actions: MaintenanceAction) = MaintenanceItem(job, actions.toList())

    private fun bike(drive: FinalDrive = FinalDrive.CHAIN, cooling: Cooling = Cooling.LIQUID, km: Int = 10_000) = Bike(
        id = "b", name = "Moto", finalDrive = drive, cooling = cooling, odometerKm = km,
        maintenance = defaultMaintenanceRules(drive, cooling),
    )

    private fun Bike.rule(task: MaintenanceTask) = maintenance.single { it.task == task }

    // ---- applicability ----

    @Test
    fun chainShaftAndBeltJobsFollowTheFinalDrive() {
        assertTrue(MaintenanceJob.CHAIN in jobs(FinalDrive.CHAIN, Cooling.AIR))
        assertFalse(MaintenanceJob.SHAFT in jobs(FinalDrive.CHAIN, Cooling.AIR))
        assertFalse(MaintenanceJob.BELT in jobs(FinalDrive.CHAIN, Cooling.AIR))
        assertTrue(MaintenanceJob.SHAFT in jobs(FinalDrive.SHAFT, Cooling.AIR))
        assertFalse(MaintenanceJob.CHAIN in jobs(FinalDrive.SHAFT, Cooling.AIR))
        assertTrue(MaintenanceJob.BELT in jobs(FinalDrive.BELT, Cooling.AIR))
        assertFalse(MaintenanceJob.SHAFT in jobs(FinalDrive.BELT, Cooling.AIR))
        // An unknown drive offers all three: the rider knows which one the bike has.
        val unknown = jobs(FinalDrive.UNKNOWN, Cooling.AIR)
        assertTrue(MaintenanceJob.CHAIN in unknown && MaintenanceJob.SHAFT in unknown && MaintenanceJob.BELT in unknown)
    }

    @Test
    fun coolantOnlyWithLiquidCoolingOrWhenUnknown() {
        assertTrue(MaintenanceJob.COOLANT in jobs(FinalDrive.CHAIN, Cooling.LIQUID))
        assertTrue(MaintenanceJob.COOLANT in jobs(FinalDrive.CHAIN, Cooling.UNKNOWN))
        assertFalse(MaintenanceJob.COOLANT in jobs(FinalDrive.CHAIN, Cooling.AIR))
    }

    @Test
    fun electricBikesHideEngineJobsAndClutch() {
        val electric = jobs(FinalDrive.ELECTRIC, Cooling.ELECTRIC)
        for (hidden in listOf(
            MaintenanceJob.OIL, MaintenanceJob.OIL_FILTER, MaintenanceJob.AIR_FILTER, MaintenanceJob.SPARK_PLUGS,
            MaintenanceJob.VALVES, MaintenanceJob.COOLANT, MaintenanceJob.CLUTCH,
            MaintenanceJob.CHAIN, MaintenanceJob.SHAFT, MaintenanceJob.BELT,
        )) assertFalse(hidden in electric, "$hidden")
        for (shown in listOf(MaintenanceJob.BRAKE_PADS, MaintenanceJob.TYRES, MaintenanceJob.BATTERY, MaintenanceJob.FORK, MaintenanceJob.INSPECTION)) {
            assertTrue(shown in electric, "$shown")
        }
    }

    @Test
    fun everyJobHasChipsAndTheFirstIsTheDefault() {
        for (job in MaintenanceJob.entries) assertTrue(job.options.isNotEmpty(), "$job")
        val toggled = emptyList<MaintenanceItem>().toggleJob(MaintenanceJob.CHAIN)
        assertEquals(listOf(MaintenanceAction.NEW_KIT), toggled.single().actions)
    }

    @Test
    fun aJobAlwaysKeepsAtLeastOneChip() {
        var list = emptyList<MaintenanceItem>().toggleJob(MaintenanceJob.OIL)
        list = list.toggleAction(MaintenanceJob.OIL, MaintenanceAction.CHANGED)
        assertEquals(listOf(MaintenanceAction.CHANGED), list.single().actions)
        list = list.toggleAction(MaintenanceJob.OIL, MaintenanceAction.TOPPED_UP)
        assertEquals(listOf(MaintenanceAction.CHANGED, MaintenanceAction.TOPPED_UP), list.single().actions)
        list = list.toggleAction(MaintenanceJob.OIL, MaintenanceAction.CHANGED)
        assertEquals(listOf(MaintenanceAction.TOPPED_UP), list.single().actions)
    }

    // ---- quick starts ----

    @Test
    fun serviceSelectsTheUsualJobs() {
        val service = MaintenancePreset.SERVICE.items(FinalDrive.CHAIN, Cooling.LIQUID)
        assertEquals(
            listOf(MaintenanceJob.OIL, MaintenanceJob.OIL_FILTER, MaintenanceJob.AIR_FILTER, MaintenanceJob.BRAKE_PADS, MaintenanceJob.BATTERY),
            service.map { it.job },
        )
        assertEquals(listOf(MaintenanceAction.CHANGED), service.first { it.job == MaintenanceJob.OIL }.actions)
        assertEquals(listOf(MaintenanceAction.CHECKED_PL), service.first { it.job == MaintenanceJob.BRAKE_PADS }.actions)
        assertEquals(listOf(MaintenanceAction.CHECKED_F), service.first { it.job == MaintenanceJob.BATTERY }.actions)
        // An electric bike has no oil or air filter: only what it has.
        assertEquals(
            listOf(MaintenanceJob.BRAKE_PADS, MaintenanceJob.BATTERY),
            MaintenancePreset.SERVICE.items(FinalDrive.ELECTRIC, Cooling.ELECTRIC).map { it.job },
        )
    }

    @Test
    fun theDrivePresetFollowsTheFinalDrive() {
        assertEquals(listOf(MaintenancePreset.SERVICE, MaintenancePreset.TYRES, MaintenancePreset.CHAIN), presetsFor(FinalDrive.CHAIN, Cooling.AIR))
        assertEquals(listOf(MaintenancePreset.SERVICE, MaintenancePreset.TYRES, MaintenancePreset.CHAIN), presetsFor(FinalDrive.UNKNOWN, Cooling.AIR))
        assertEquals(MaintenancePreset.SHAFT, presetsFor(FinalDrive.SHAFT, Cooling.AIR).last())
        assertEquals(MaintenancePreset.BELT, presetsFor(FinalDrive.BELT, Cooling.AIR).last())
        assertEquals(listOf(MaintenancePreset.SERVICE, MaintenancePreset.TYRES), presetsFor(FinalDrive.ELECTRIC, Cooling.ELECTRIC))
        assertEquals(
            listOf(MaintenanceAction.FRONT, MaintenanceAction.REAR),
            MaintenancePreset.TYRES.items(FinalDrive.CHAIN, Cooling.AIR).single().actions,
        )
        assertEquals(
            listOf(MaintenanceAction.GREASED, MaintenanceAction.TENSIONED),
            MaintenancePreset.CHAIN.items(FinalDrive.CHAIN, Cooling.AIR).single().actions,
        )
    }

    @Test
    fun mergingAPresetKeepsWhatWasAlreadyChosen() {
        val have = listOf(item(MaintenanceJob.OIL, MaintenanceAction.TOPPED_UP), item(MaintenanceJob.FORK, MaintenanceAction.SEALS))
        val merged = mergePreset(have, MaintenancePreset.SERVICE, FinalDrive.CHAIN, Cooling.LIQUID)
        assertEquals(listOf(MaintenanceAction.TOPPED_UP), merged.first { it.job == MaintenanceJob.OIL }.actions)
        assertTrue(merged.any { it.job == MaintenanceJob.FORK })
        assertEquals(merged.map { it.job.ordinal }, merged.map { it.job.ordinal }.sorted())
    }

    // ---- reminders ----

    @Test
    fun savingAnEntryUpdatesTheLinkedReminders() {
        val saved = bike(km = 10_000).withRecord(
            entry(
                "e1", 5_000L, 12_000,
                item(MaintenanceJob.OIL, MaintenanceAction.CHANGED),
                item(MaintenanceJob.CHAIN, MaintenanceAction.GREASED),
                item(MaintenanceJob.BRAKE_PADS, MaintenanceAction.CHECKED_PL),
                item(MaintenanceJob.TYRES, MaintenanceAction.FRONT),
                item(MaintenanceJob.BRAKE_FLUID, MaintenanceAction.TOPPED_UP),
            ),
        )
        assertEquals(12_000, saved.rule(MaintenanceTask.ENGINE_OIL).lastKm)
        assertEquals(5_000L, saved.rule(MaintenanceTask.ENGINE_OIL).lastAt)
        assertEquals(12_000, saved.rule(MaintenanceTask.CHAIN_LUBE).lastKm)
        assertNull(saved.rule(MaintenanceTask.CHAIN_TENSION).lastKm)
        assertEquals(12_000, saved.rule(MaintenanceTask.BRAKE_PADS).lastKm)
        assertEquals(12_000, saved.rule(MaintenanceTask.TIRES).lastKm)
        // Topping up the brake fluid is not changing it.
        assertNull(saved.rule(MaintenanceTask.BRAKE_FLUID).lastKm)
        // The odometer rises to the entry's km.
        assertEquals(12_000, saved.odometerKm)
    }

    @Test
    fun theOdometerNeverGoesDownFromAnOlderEntry() {
        val saved = bike(km = 20_000).withRecord(entry("e1", 1L, 8_000, item(MaintenanceJob.OIL, MaintenanceAction.CHANGED)))
        assertEquals(20_000, saved.odometerKm)
        assertEquals(8_000, saved.rule(MaintenanceTask.ENGINE_OIL).lastKm)
    }

    @Test
    fun aNewChainKitResetsLubeAndTension() {
        val saved = bike().withRecord(entry("e1", 1L, 9_000, item(MaintenanceJob.CHAIN, MaintenanceAction.NEW_KIT)))
        assertEquals(9_000, saved.rule(MaintenanceTask.CHAIN_LUBE).lastKm)
        assertEquals(9_000, saved.rule(MaintenanceTask.CHAIN_TENSION).lastKm)
    }

    @Test
    fun shaftBeltCoolantAndServiceReminders() {
        val shaft = bike(FinalDrive.SHAFT, Cooling.LIQUID)
            .withRecord(entry("e1", 1L, 9_000, item(MaintenanceJob.SHAFT, MaintenanceAction.OIL_CHANGED), item(MaintenanceJob.COOLANT, MaintenanceAction.CHANGED), preset = MaintenancePreset.SERVICE))
        assertEquals(9_000, shaft.rule(MaintenanceTask.SHAFT_OIL).lastKm)
        assertEquals(9_000, shaft.rule(MaintenanceTask.COOLANT).lastKm)
        assertEquals(9_000, shaft.rule(MaintenanceTask.GENERAL_SERVICE).lastKm)
        val belt = bike(FinalDrive.BELT, Cooling.AIR).withRecord(entry("e2", 1L, 9_500, item(MaintenanceJob.BELT, MaintenanceAction.CHECKED_F)))
        assertEquals(9_500, belt.rule(MaintenanceTask.BELT_CHECK).lastKm)
    }

    @Test
    fun editingAnEntryRecomputesFromTheNewestRemainingOne() {
        val oil = item(MaintenanceJob.OIL, MaintenanceAction.CHANGED)
        var b = bike().withRecord(entry("old", 1_000L, 6_000, oil)).withRecord(entry("new", 2_000L, 12_000, oil))
        assertEquals(12_000, b.rule(MaintenanceTask.ENGINE_OIL).lastKm)
        // The newest one is edited to a top-up: the oil change before it counts again.
        b = b.withRecord(entry("new", 2_000L, 12_000, item(MaintenanceJob.OIL, MaintenanceAction.TOPPED_UP)))
        assertEquals(6_000, b.rule(MaintenanceTask.ENGINE_OIL).lastKm)
        assertEquals(1_000L, b.rule(MaintenanceTask.ENGINE_OIL).lastAt)
        // Edited back, with a new date and km.
        b = b.withRecord(entry("new", 3_000L, 13_000, oil))
        assertEquals(13_000, b.rule(MaintenanceTask.ENGINE_OIL).lastKm)
        assertEquals(2, b.maintenanceLog.size)
    }

    @Test
    fun deletingAnEntryRecomputesFromTheNewestRemainingOne() {
        val oil = item(MaintenanceJob.OIL, MaintenanceAction.CHANGED)
        val tyres = item(MaintenanceJob.TYRES, MaintenanceAction.FRONT, MaintenanceAction.REAR)
        var b = bike().withRecord(entry("old", 1_000L, 6_000, oil)).withRecord(entry("new", 2_000L, 12_000, oil, tyres))
        b = b.withoutRecord("new")
        assertEquals(6_000, b.rule(MaintenanceTask.ENGINE_OIL).lastKm)
        // Nothing covers the tyres any more.
        assertNull(b.rule(MaintenanceTask.TIRES).lastKm)
        assertNull(b.rule(MaintenanceTask.TIRES).lastAt)
        b = b.withoutRecord("old")
        assertNull(b.rule(MaintenanceTask.ENGINE_OIL).lastKm)
        assertTrue(b.maintenanceLog.isEmpty())
        // Deleting a missing entry changes nothing.
        assertEquals(b, b.withoutRecord("missing"))
    }

    @Test
    fun anUndoneDeleteRestoresTheReminders() {
        val oil = item(MaintenanceJob.OIL, MaintenanceAction.CHANGED)
        val e = entry("e", 2_000L, 12_000, oil)
        val b = bike().withRecord(e)
        assertEquals(b.rule(MaintenanceTask.ENGINE_OIL), b.withoutRecord("e").withRecord(e).rule(MaintenanceTask.ENGINE_OIL))
    }

    @Test
    fun theLogbookIsNewestFirst() {
        val b = bike()
            .withRecord(entry("a", 1_000L, 5_000, item(MaintenanceJob.OIL, MaintenanceAction.CHANGED)))
            .withRecord(entry("c", 3_000L, 9_000, item(MaintenanceJob.OIL, MaintenanceAction.CHANGED)))
            .withRecord(entry("b", 2_000L, 7_000, item(MaintenanceJob.OIL, MaintenanceAction.CHANGED)))
        assertEquals(listOf("c", "b", "a"), b.logbook.map { it.id })
    }

    // ---- old records ----

    @Test
    fun anOldSingleTaskRecordReadsAsAnEntryOfOneJob() {
        val old = MaintenanceRecord("r", MaintenanceTask.CHAIN_TENSION, 5_000, 1_000L, "tight")
        assertEquals(listOf(item(MaintenanceJob.CHAIN, MaintenanceAction.TENSIONED)), old.entryItems)
        assertEquals(setOf(MaintenanceTask.CHAIN_TENSION), old.resets)
        assertEquals(MaintenancePreset.SERVICE, MaintenanceRecord("g", MaintenanceTask.GENERAL_SERVICE, 5_000, 1_000L).entryPreset)
        assertTrue(MaintenanceRecord("g", MaintenanceTask.GENERAL_SERVICE, 5_000, 1_000L).covers(MaintenanceTask.GENERAL_SERVICE))
        assertEquals(MaintenanceJob.TYRES, MaintenanceRecord("t", MaintenanceTask.TIRES, 5_000, 1_000L).entryItems.single().job)
    }

    @Test
    fun oldProfilesWithTheOldLogLoadAndStillDriveTheTyres() {
        val json = """{"id":"b","name":"Old","finalDrive":"CHAIN","cooling":"AIR","odometerKm":9000,
            "maintenanceLog":[{"id":"r1","task":"TIRES","odometerKm":8000,"completedAt":1000,"note":"new"}]}"""
        val bike = Json { ignoreUnknownKeys = true }.decodeFromString(Bike.serializer(), json)
        val record = bike.maintenanceLog.single()
        assertEquals(MaintenanceTask.TIRES, record.task)
        assertEquals(DoneBy.SELF, record.doneBy)
        assertTrue(record.items.isEmpty())
        assertEquals(1_000L, bike.tyreFitting()?.at)
        assertEquals(1_000, bike.tyreFitting()?.kmSince)
        // An old record can be edited: saving it as an entry replaces it and keeps the reminder.
        val edited = bike.withRecord(record.copy(task = null, items = record.entryItems, cost = 340.0))
        assertEquals(1, edited.maintenanceLog.size)
        assertNull(edited.maintenanceLog.single().task)
        assertEquals(340.0, edited.maintenanceLog.single().cost)
        assertEquals(8_000, edited.tyreFitting()?.odometerKm)
    }

    @Test
    fun newEntriesSurviveTheBackupRoundTrip() {
        val e = entry(
            "e", 5_000L, 12_000,
            item(MaintenanceJob.CHAIN, MaintenanceAction.GREASED, MaintenanceAction.TENSIONED),
            preset = MaintenancePreset.CHAIN,
        ).copy(doneBy = DoneBy.SHOP, shopName = "Moto Rossi", cost = 285.5, note = "ok")
        val profile = ProfileData.fresh(0).saveBike(bike().withRecord(e), default = true)
        val back = ProfileStore.decode(ProfileStore.encode(profile)).defaultBike!!.maintenanceLog.single()
        assertEquals(e, back)
    }

    @Test
    fun tyreEntriesWithoutAWheelAreNotATyreChange() {
        val pressure = bike().withRecord(entry("p", 1_000L, 5_000, item(MaintenanceJob.TYRES, MaintenanceAction.PRESSURE)))
        assertNull(pressure.tyreFitting())
        val front = bike().withRecord(entry("f", 2_000L, 6_000, item(MaintenanceJob.TYRES, MaintenanceAction.FRONT)))
        assertEquals(6_000, front.tyreFitting()?.odometerKm)
    }
}
