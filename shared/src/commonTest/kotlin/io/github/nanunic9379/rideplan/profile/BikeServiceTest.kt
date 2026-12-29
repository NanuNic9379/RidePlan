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
    fun theSuggestedJobsAreOnesOfTheBike() {
        // The chain has a rhythm of its own: with it every service would be as frequent.
        assertTrue(MaintenanceJob.CHAIN !in plain.suggestedServiceJobs().map { it.job })
        assertTrue(MaintenanceJob.CHAIN in plain.serviceJobChoices())
        val electric = plain.copy(engine = Engine.ELECTRIC, finalDrive = FinalDrive.ELECTRIC, cooling = Cooling.ELECTRIC)
        assertEquals(listOf(MaintenanceJob.BRAKE_PADS, MaintenanceJob.BATTERY), electric.suggestedServiceJobs().map { it.job })
        assertTrue(electric.serviceJobChoices().none { it == MaintenanceJob.OIL || it == MaintenanceJob.INSURANCE })
    }
}
