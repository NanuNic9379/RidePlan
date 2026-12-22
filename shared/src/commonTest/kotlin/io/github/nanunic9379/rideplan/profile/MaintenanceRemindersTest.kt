package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The maintenance list (#611): how far each item is, which notices are sent, and what "Done" and "Stop" do. */
class MaintenanceRemindersTest {
    private val day = 86_400_000L
    private val now = 1_800_000_000_000L

    private fun bike(km: Int = 14_820, rules: List<MaintenanceRule> = emptyList()) = Bike(
        id = "b", name = "Guzzi", finalDrive = FinalDrive.SHAFT, cooling = Cooling.AIR, odometerKm = km, maintenance = rules,
    )

    private fun data(bike: Bike, notices: Boolean = true) = ProfileData(
        version = ProfileData.CURRENT_VERSION,
        profile = Profile(id = "p", createdAt = 0),
        bikes = listOf(bike),
        settings = AppSettings(maintenanceNotifications = notices),
    )

    private fun oil(lastKm: Int?, everyKm: Int = 6000) = MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = everyKm, lastKm = lastKm)

    @Test
    fun farFromServiceIsOkWithTheKmLeft() {
        val s = oil(lastKm = 13_240).status(14_820, now)!!
        assertEquals(ReminderLevel.OK, s.level)
        assertEquals(4_420, s.kmLeft)
        assertNull(s.daysLeft)
    }

    @Test
    fun withinTenPercentIsSoonAndPastIsDue() {
        assertEquals(ReminderLevel.SOON, oil(lastKm = 8_900).status(14_820, now)!!.level)
        val due = oil(lastKm = 8_000).status(14_820, now)!!
        assertEquals(ReminderLevel.DUE, due.level)
        assertEquals(-820, due.kmLeft)
        assertEquals(1f, due.progress)
    }

    @Test
    fun warningDistanceIsTenPercentBetween100And500() {
        assertEquals(100, soonKm(800))
        assertEquals(500, soonKm(6000))
        assertEquals(500, soonKm(20_000))
        assertEquals(250, soonKm(2500))
    }

    @Test
    fun calendarIntervalCountsFromTheLastDate() {
        val rule = MaintenanceRule(MaintenanceTask.BRAKE_FLUID, everyMonths = 24, lastAt = now - 700 * day)
        val s = rule.status(10_000, now)!!
        assertEquals(ReminderLevel.SOON, s.level)
        assertTrue(s.daysLeft!! in 25..35)
        assertNull(s.kmLeft)
    }

    @Test
    fun withoutAnyIntervalThereIsNoStatus() {
        assertNull(MaintenanceRule(MaintenanceTask.SPARK_PLUGS).status(10_000, now))
    }

    @Test
    fun followedRulesLeaveOutStoppedAndIntervalLessItems() {
        val b = bike(rules = listOf(MaintenanceRule(MaintenanceTask.SPARK_PLUGS))).withoutRule(MaintenanceTask.TIRES)
        val tasks = b.followedRules.map { it.task }
        assertFalse(MaintenanceTask.TIRES in tasks)
        assertFalse(MaintenanceTask.SPARK_PLUGS in tasks)
        assertTrue(MaintenanceTask.ENGINE_OIL in tasks)
        // A shaft bike never follows the chain.
        assertFalse(MaintenanceTask.CHAIN_LUBE in tasks)
    }

    @Test
    fun anAddedItemIsFollowedAndStoppedOnesComeBack() {
        val added = bike().withRule(MaintenanceRule(MaintenanceTask.SPARK_PLUGS, everyKm = 12_000, lastKm = 10_000, source = IntervalSource.MANUAL))
        assertTrue(added.followedRules.any { it.task == MaintenanceTask.SPARK_PLUGS && it.source == IntervalSource.MANUAL })
        val stopped = added.withoutRule(MaintenanceTask.SPARK_PLUGS)
        assertFalse(stopped.followedRules.any { it.task == MaintenanceTask.SPARK_PLUGS })
        assertTrue(stopped.withRule(MaintenanceRule(MaintenanceTask.SPARK_PLUGS, everyKm = 12_000)).followedRules.any { it.task == MaintenanceTask.SPARK_PLUGS })
    }

    @Test
    fun genericValuesExistOnlyWhereTheyAreSafe() {
        assertEquals(24, genericRule(MaintenanceTask.FORK_OIL)!!.everyMonths)
        assertEquals(12, genericRule(MaintenanceTask.BATTERY)!!.everyMonths)
        assertEquals(12_000, genericRule(MaintenanceTask.SPARK_PLUGS)!!.everyKm)
        assertEquals(24_000, genericRule(MaintenanceTask.VALVES)!!.everyKm)
        assertEquals(12_000, genericRule(MaintenanceTask.AIR_FILTER)!!.everyKm)
        assertEquals(12, genericRule(MaintenanceTask.AIR_FILTER)!!.everyMonths)
        assertNull(genericRule(MaintenanceTask.SPARK_PLUGS)!!.everyMonths)
    }

    @Test
    fun valvesPlugsAndAirFilterNeedTheManualAndAreNotFollowedByDefault() {
        val manual = MaintenanceTask.entries.filter { it.needsManual }.toSet()
        assertEquals(setOf(MaintenanceTask.VALVES, MaintenanceTask.SPARK_PLUGS, MaintenanceTask.AIR_FILTER), manual)
        val followed = bike().followedRules.map { it.task }
        assertTrue(manual.none { it in followed })
    }

    @Test
    fun theGarageCardShowsTheThreeClosestServices() {
        val b = bike(
            rules = listOf(
                oil(lastKm = 13_240),
                MaintenanceRule(MaintenanceTask.TIRES, everyKm = 10_000, lastKm = 4_000),
                MaintenanceRule(MaintenanceTask.BRAKE_PADS, everyKm = 10_000, lastKm = 9_000),
            ),
        )
        val next = b.nextServices(now)
        assertEquals(3, next.size)
        assertEquals(next.sortedWith(compareByDescending<ReminderStatus> { it.level.ordinal }.thenByDescending { it.progress }), next)
        assertEquals(1, b.nextServices(now, limit = 1).size)
    }

    @Test
    fun theGarageCardIsEmptyWhenTheBikeRemindersAreOff() {
        assertTrue(bike().copy(maintenanceReminders = false).nextServices(now).isEmpty())
    }

    @Test
    fun doneTodayPreviewMovesTheStartingPointWithoutTouchingTheBike() {
        val b = bike(rules = listOf(oil(lastKm = 13_240)))
        val after = b.afterDone(MaintenanceTask.ENGINE_OIL, now)!!
        assertEquals(b.odometerKm, after.lastKm)
        assertEquals(now, after.lastAt)
        assertTrue(b.maintenanceLog.isEmpty())
    }

    @Test
    fun suggestedValuesBringBackStoppedItemsAndKeepWhatWasDone() {
        val changed = MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 9_000, lastKm = 5_000, lastAt = 7L, source = IntervalSource.OWN)
        val b = bike(rules = listOf(changed)).let { start ->
            start.copy(maintenanceStopped = start.followedRules.map { it.task })
        }
        assertTrue(b.followedRules.isEmpty())
        val back = b.withSuggestedValues()
        val oil = back.followedRules.first { it.task == MaintenanceTask.ENGINE_OIL }
        assertEquals(6_000, oil.everyKm)
        assertEquals(12, oil.everyMonths)
        assertEquals(5_000, oil.lastKm)
        assertEquals(7L, oil.lastAt)
        assertEquals(IntervalSource.GENERIC, oil.source)
        assertTrue(back.followedRules.size > 1)
    }

    @Test
    fun resetToSuggestedKeepsTheLastTimeAndIgnoresItemsWithoutSuggestion() {
        val own = MaintenanceRule(MaintenanceTask.VALVES, everyKm = 30_000, lastKm = 1_000, source = IntervalSource.MANUAL)
        val reset = own.resetToSuggested()
        assertEquals(24_000, reset.everyKm)
        assertEquals(1_000, reset.lastKm)
        val none = MaintenanceRule(MaintenanceTask.GENERAL_SERVICE, everyKm = 1)
        assertEquals(10_000, none.resetToSuggested().everyKm)
    }

    @Test
    fun theListIsSortedMostUrgentFirst() {
        val b = bike(
            rules = listOf(oil(lastKm = 13_240), MaintenanceRule(MaintenanceTask.TIRES, everyKm = 10_000, lastKm = 4_000)),
        )
        val levels = b.reminderStatuses(now).map { it.level }
        assertEquals(levels.sortedDescending(), levels)
        assertEquals(ReminderLevel.DUE, levels.first())
    }

    @Test
    fun doneRecordsAnEntryAndRestartsTheCount() {
        val b = bike(rules = listOf(oil(lastKm = 8_000)))
        val done = b.markedDone(MaintenanceTask.ENGINE_OIL, "e1", now)
        val rule = done.followedRules.single { it.task == MaintenanceTask.ENGINE_OIL }
        assertEquals(14_820, rule.lastKm)
        assertEquals(now, rule.lastAt)
        assertEquals(1, done.maintenanceLog.size)
        assertEquals(ReminderLevel.OK, rule.status(done.odometerKm, now)!!.level)
        // Undo puts the old starting point and the logbook back.
        val undone = done.undoDone(b)
        assertEquals(8_000, undone.followedRules.single { it.task == MaintenanceTask.ENGINE_OIL }.lastKm)
        assertTrue(undone.maintenanceLog.isEmpty())
    }

    @Test
    fun generalServiceDoneUsesTheServiceQuickStart() {
        val done = bike().markedDone(MaintenanceTask.GENERAL_SERVICE, "s1", now)
        assertEquals(MaintenancePreset.SERVICE, done.maintenanceLog.single().preset)
        assertEquals(14_820, done.followedRules.single { it.task == MaintenanceTask.GENERAL_SERVICE }.lastKm)
    }

    @Test
    fun noNoticeWhileTheSwitchIsOff() {
        val (notices, after) = data(bike(rules = listOf(oil(lastKm = 8_000))), notices = false).pendingMaintenanceNotices(now)
        assertTrue(notices.isEmpty())
        assertTrue(after.bikes.single().maintenanceNotified.isEmpty())
    }

    @Test
    fun aNoticeIsSentOncePerLevel() {
        val d = data(bike(rules = listOf(oil(lastKm = 8_900))))
        val (first, afterFirst) = d.pendingMaintenanceNotices(now)
        val oilNotice = first.single { it.task == MaintenanceTask.ENGINE_OIL }
        assertEquals(ReminderLevel.SOON, oilNotice.level)
        assertEquals(80, oilNotice.kmLeft)
        assertTrue(afterFirst.pendingMaintenanceNotices(now).first.none { it.task == MaintenanceTask.ENGINE_OIL })
        // It becomes overdue: one more notice, at the other level.
        val further = afterFirst.copy(bikes = afterFirst.bikes.map { it.copy(odometerKm = 15_000) })
        val (second, afterSecond) = further.pendingMaintenanceNotices(now)
        assertEquals(ReminderLevel.DUE, second.single { it.task == MaintenanceTask.ENGINE_OIL }.level)
        assertTrue(afterSecond.pendingMaintenanceNotices(now).first.none { it.task == MaintenanceTask.ENGINE_OIL })
    }

    @Test
    fun doingTheItemStartsTheNoticesAgain() {
        val (_, marked) = data(bike(rules = listOf(oil(lastKm = 8_000)))).pendingMaintenanceNotices(now)
        val doneBike = marked.bikes.single().markedDone(MaintenanceTask.ENGINE_OIL, "e", now)
        val d = marked.copy(bikes = listOf(doneBike))
        val (none, cleaned) = d.pendingMaintenanceNotices(now)
        assertTrue(none.none { it.task == MaintenanceTask.ENGINE_OIL })
        // The old marks of that item are forgotten.
        assertTrue(cleaned.bikes.single().maintenanceNotified.none { it.startsWith("ENGINE_OIL") })
        // Later it is due again and speaks again.
        val later = cleaned.copy(bikes = cleaned.bikes.map { it.copy(odometerKm = 21_000) })
        assertTrue(later.pendingMaintenanceNotices(now).first.any { it.task == MaintenanceTask.ENGINE_OIL && it.level == ReminderLevel.DUE })
    }

    @Test
    fun snoozeKeepsAnItemQuietForFiveHundredKm() {
        val d = data(bike(rules = listOf(oil(lastKm = 8_000)))).snoozeMaintenance("b", MaintenanceTask.ENGINE_OIL)
        assertTrue(d.pendingMaintenanceNotices(now).first.none { it.task == MaintenanceTask.ENGINE_OIL })
        val moved = d.copy(bikes = d.bikes.map { it.copy(odometerKm = 15_400) })
        assertTrue(moved.pendingMaintenanceNotices(now).first.any { it.task == MaintenanceTask.ENGINE_OIL })
    }

    @Test
    fun aBikeWithRemindersOffSendsNothingAndShowsNoBadge() {
        val off = bike(rules = listOf(oil(lastKm = 8_000))).copy(maintenanceReminders = false)
        assertTrue(data(off).pendingMaintenanceNotices(now).first.isEmpty())
        assertEquals(0, off.reminderCounts(now).total)
    }

    @Test
    fun theBadgeCountsOverdueAndComingUp() {
        val b = bike(rules = listOf(oil(lastKm = 8_000), MaintenanceRule(MaintenanceTask.TIRES, everyKm = 10_000, lastKm = 5_000)))
        val c = b.reminderCounts(now)
        assertTrue(c.due >= 1)
        assertEquals(c.due + c.soon, c.total)
    }

    @Test
    fun oldProfilesWithoutTheNewFieldsStillLoad() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val old = """{"id":"b","name":"Old","maintenance":[{"task":"ENGINE_OIL","everyKm":6000,"lastKm":100}]}"""
        val b = json.decodeFromString(Bike.serializer(), old)
        assertTrue(b.maintenanceReminders)
        assertEquals(IntervalSource.GENERIC, b.maintenance.single().source)
        assertTrue(b.maintenanceNotified.isEmpty())
    }

    @Test
    fun theNoticeSwitchIsOffByDefault() {
        assertFalse(AppSettings().maintenanceNotifications)
    }
}
