package io.github.nanunic9379.rideplan.profile

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The service made of jobs (#1043). */
class BikeServiceTest {
    private val day = 86_400_000L
    private val now = 1_000 * day

    /** The manual of a Yamaha MT-07: oil every 10,000 km, filter and plugs every 20,000, air filter and valves every 40,000. */
    private val manual = listOf(
        ServiceJob(MaintenanceJob.OIL), ServiceJob(MaintenanceJob.OIL_FILTER, 2), ServiceJob(MaintenanceJob.SPARK_PLUGS, 2),
        ServiceJob(MaintenanceJob.AIR_FILTER, 4), ServiceJob(MaintenanceJob.VALVES, 4),
    )
    private val plain = Bike("b", "MT-07", finalDrive = FinalDrive.CHAIN, cooling = Cooling.LIQUID, odometerKm = 13_300)
    private val bike = plain.withService(MaintenanceRule(MaintenanceTask.GENERAL_SERVICE, everyKm = 10_000, lastKm = 10_000), manual)

    private fun garage(bike: Bike) = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), bikes = listOf(bike), defaultBikeId = bike.id)
    private fun Bike.next() = nextServiceJobs().map { it.job }
    private fun Bike.serviceAt(km: Int) = copy(odometerKm = km).markedDone(MaintenanceTask.GENERAL_SERVICE, "s$km", now + km * 1000L)

    @Test
    fun anOldProfileChangesNothing() {
        val read = Json.decodeFromString<Bike>("""{"id":"b","name":"Old","finalDrive":"CHAIN","cooling":"LIQUID"}""")
        assertNull(read.serviceJobs)
        assertEquals(defaultMaintenanceRules(FinalDrive.CHAIN, Cooling.LIQUID), read.followedRules)
        val items = read.markedDone(MaintenanceTask.GENERAL_SERVICE, "x", now).maintenanceLog.single().items
        assertEquals(MaintenancePreset.SERVICE.items(FinalDrive.CHAIN, Cooling.LIQUID), items)
    }

    @Test
    fun theJobsOfTheServiceHaveNoReminderOfTheirOwn() {
        val tasks = bike.followedRules.map { it.task }
        assertFalse(MaintenanceTask.ENGINE_OIL in tasks)
        assertTrue(tasks.containsAll(listOf(MaintenanceTask.GENERAL_SERVICE, MaintenanceTask.CHAIN_LUBE, MaintenanceTask.TIRES, MaintenanceTask.BRAKE_FLUID)))
    }

    @Test
    fun aServiceNoLongerFollowedGivesTheJobsTheirRemindersBack() {
        assertTrue(bike.withoutRule(MaintenanceTask.GENERAL_SERVICE).followedRules.any { it.task == MaintenanceTask.ENGINE_OIL })
        assertTrue(bike.copy(serviceJobs = manual.drop(1)).followedRules.any { it.task == MaintenanceTask.ENGINE_OIL })
    }

    @Test
    fun eachServiceHasItsOwnJobs() {
        val two = listOf(MaintenanceJob.OIL, MaintenanceJob.OIL_FILTER, MaintenanceJob.SPARK_PLUGS)
        // Nothing recorded: the km say which service comes next.
        assertEquals(two, bike.next())
        val at20 = bike.serviceAt(20_100)
        assertEquals(listOf(MaintenanceJob.OIL), at20.next())
        val at30 = at20.serviceAt(30_000)
        assertEquals(MaintenanceJob.entries.filter { j -> manual.any { it.job == j } }.toSet(), at30.next().toSet())
        assertEquals(listOf(MaintenanceJob.OIL), at30.serviceAt(40_000).next())
    }

    @Test
    fun aJobDoneOnItsOwnCountsFromThere() {
        val plugs = MaintenanceRecord("p", odometerKm = 13_000, completedAt = now, items = listOf(MaintenanceItem(MaintenanceJob.SPARK_PLUGS, listOf(MaintenanceAction.CHANGED_PL))))
        assertFalse(MaintenanceJob.SPARK_PLUGS in bike.withRecord(plugs).next())
        val topUp = MaintenanceRecord("t", odometerKm = 13_000, completedAt = now, items = listOf(MaintenanceItem(MaintenanceJob.OIL, listOf(MaintenanceAction.TOPPED_UP))))
        assertTrue(MaintenanceJob.OIL in bike.withRecord(topUp).next())
    }

    @Test
    fun serviceDoneIsOneEntryWithTheJobsDueAndStartsAgain() {
        val done = bike.serviceAt(20_000)
        val entry = done.maintenanceLog.single()
        assertEquals(MaintenancePreset.SERVICE, entry.preset)
        assertEquals(listOf(MaintenanceJob.OIL, MaintenanceJob.OIL_FILTER, MaintenanceJob.SPARK_PLUGS), entry.items.map { it.job })
        assertEquals(20_000, done.serviceRule.lastKm)
        assertEquals(bike.maintenance, done.undoDone(bike).maintenance)
    }

    @Test
    fun aServiceByMonthsCountsItsEntries() {
        val yearly = plain.withService(MaintenanceRule(MaintenanceTask.GENERAL_SERVICE, everyMonths = 12), listOf(ServiceJob(MaintenanceJob.OIL), ServiceJob(MaintenanceJob.BRAKE_FLUID, 2)))
        assertEquals(listOf(MaintenanceJob.OIL), yearly.next())
        assertEquals(listOf(MaintenanceJob.OIL, MaintenanceJob.BRAKE_FLUID), yearly.serviceAt(14_000).next())
    }

    @Test
    fun theProposedIntervalNeverPutsAJobOff() {
        // Oil every 6,000 km today, the service every 10,000.
        val rule = plain.serviceRuleFor(listOf(ServiceJob(MaintenanceJob.OIL)))
        assertEquals(6_000 to 12, rule.everyKm to rule.everyMonths)
        // Brake fluid every 24 months, at every service: once in two is enough for a yearly one.
        assertEquals(12, plain.serviceRuleFor(listOf(ServiceJob(MaintenanceJob.BRAKE_FLUID, 2))).everyMonths)
        assertEquals(10_000, plain.serviceRuleFor(emptyList()).everyKm)
    }

    @Test
    fun aBikeAddedWithItsKmIsNotAtItsFirstService() {
        val old = plain.copy(odometerKm = 40_000).withService(MaintenanceRule(MaintenanceTask.GENERAL_SERVICE, everyKm = 10_000), manual)
        assertTrue(MaintenanceJob.VALVES in old.next())
    }

    @Test
    fun aJobLeftOutOfItsServiceStaysDue() {
        val at30 = bike.serviceAt(20_100).serviceAt(30_000)
        assertTrue(MaintenanceJob.VALVES in at30.next())
        // The workshop did the oil only.
        val oil = MaintenanceRecord("w", odometerKm = 40_000, completedAt = now * 2, preset = MaintenancePreset.SERVICE, items = listOf(MaintenanceItem(MaintenanceJob.OIL, listOf(MaintenanceAction.CHANGED))))
        assertTrue(MaintenanceJob.VALVES in at30.copy(odometerKm = 40_000).withRecord(oil).next())
    }

    @Test
    fun aBatteryCheckedAtAServiceIsDone() {
        val withBattery = bike.copy(serviceJobs = listOf(ServiceJob(MaintenanceJob.OIL), ServiceJob(MaintenanceJob.BATTERY, 2)))
            .withRecord(MaintenanceRecord("n", odometerKm = 9_000, completedAt = now - day, items = listOf(MaintenanceItem(MaintenanceJob.BATTERY, listOf(MaintenanceAction.NEW_F)))))
        val second = withBattery.serviceAt(20_000)
        assertTrue(MaintenanceJob.BATTERY in second.next())
        assertFalse(MaintenanceJob.BATTERY in second.serviceAt(30_000).next())
    }

    @Test
    fun littleRidingWithAServiceEveryYearStillReachesTheSecondOne() {
        val yearly = plain.copy(odometerKm = 0).withService(MaintenanceRule(MaintenanceTask.GENERAL_SERVICE, everyKm = 10_000, everyMonths = 12), listOf(ServiceJob(MaintenanceJob.OIL), ServiceJob(MaintenanceJob.BRAKE_FLUID, 2)))
        assertEquals(listOf(MaintenanceJob.OIL), yearly.next())
        assertEquals(listOf(MaintenanceJob.OIL, MaintenanceJob.BRAKE_FLUID), yearly.serviceAt(2_000).next())
    }

    @Test
    fun theProposedServiceStartsFromTheJobDoneBeforeIt() {
        val oil = ServiceJob(MaintenanceJob.OIL)
        val b = plain.withRule(MaintenanceRule(MaintenanceTask.GENERAL_SERVICE, everyKm = 10_000, everyMonths = 12, lastKm = 7_000, lastAt = now))
            .withRule(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6_000, everyMonths = 12, lastKm = 2_000, lastAt = now - 90 * day))
        val rule = b.serviceRuleFor(listOf(oil))
        assertEquals(listOf<Any?>(6_000, 2_000, now - 90 * day), listOf(rule.everyKm, rule.lastKm, rule.lastAt))
        // Oil done after the last service: the service keeps its own start.
        assertEquals(7_000, b.withRule(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6_000, lastKm = 9_000, lastAt = now)).serviceRuleFor(listOf(oil)).lastKm)
    }

    @Test
    fun suggestedValuesKeepTheChosenJobsInTime() {
        val b = plain.withService(MaintenanceRule(MaintenanceTask.GENERAL_SERVICE, everyKm = 6_000), listOf(ServiceJob(MaintenanceJob.OIL)))
        val again = b.copy(maintenanceStopped = MaintenanceTask.entries).withSuggestedValues()
        assertEquals(6_000, again.serviceRule.everyKm)
        assertEquals(b.serviceJobs, again.serviceJobs)
    }

    @Test
    fun aRestoredServiceComesWithItsInterval() {
        val there = plain.withService(MaintenanceRule(MaintenanceTask.GENERAL_SERVICE, everyKm = 6_000, lastKm = 11_000, lastAt = now), listOf(ServiceJob(MaintenanceJob.OIL)))
        val here = plain.withRule(MaintenanceRule(MaintenanceTask.GENERAL_SERVICE, everyKm = 10_000))
        val merged = garage(here).merge(garage(there)).first.bikes.single()
        assertEquals(6_000 to 11_000, merged.serviceRule.everyKm to merged.serviceRule.lastKm)
        // The rider's own service stays as it is.
        val own = here.withService(here.serviceRule, listOf(ServiceJob(MaintenanceJob.BATTERY)))
        assertEquals(10_000, garage(own).merge(garage(there)).first.bikes.single().serviceRule.everyKm)
    }

    @Test
    fun aDateWithNoKmDoesNotHideWhenTheOilWasDone() {
        val here = plain.withRule(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6_000, everyMonths = 12, lastAt = now))
        val there = plain.withRule(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6_000, everyMonths = 12, lastKm = 11_000, lastAt = now - 30 * day))
        val oil = garage(here).merge(garage(there)).first.bikes.single().maintenance.single { it.task == MaintenanceTask.ENGINE_OIL }
        assertEquals(11_000 to now - 30 * day, oil.lastKm to oil.lastAt)
    }

    @Test
    fun theSuggestedJobsAreOnesOfTheBike() {
        // The chain has a rhythm of its own: with it every service would be as frequent.
        assertTrue(MaintenanceJob.CHAIN !in plain.suggestedServiceJobs().map { it.job })
        assertTrue(MaintenanceJob.CHAIN in plain.serviceJobChoices())
        val electric = plain.copy(engine = Engine.ELECTRIC, finalDrive = FinalDrive.ELECTRIC, cooling = Cooling.ELECTRIC)
        assertEquals(listOf(MaintenanceJob.BRAKE_PADS, MaintenanceJob.BATTERY), electric.suggestedServiceJobs().map { it.job })
        assertTrue(electric.serviceJobChoices().none { it == MaintenanceJob.OIL || it == MaintenanceJob.INSURANCE })
    }
}
