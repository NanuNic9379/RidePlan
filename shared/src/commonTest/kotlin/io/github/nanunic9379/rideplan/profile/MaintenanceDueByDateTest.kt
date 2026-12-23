package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.cockpit.CockpitInput
import io.github.nanunic9379.rideplan.cockpit.CockpitSnapshotProvider
import io.github.nanunic9379.rideplan.cockpit.MaintenanceInfo
import io.github.nanunic9379.rideplan.nav.forRideDisplay
import io.github.nanunic9379.rideplan.widget.WidgetEmpty
import io.github.nanunic9379.rideplan.widget.WidgetSlot
import io.github.nanunic9379.rideplan.widget.WidgetSummaries
import io.github.nanunic9379.rideplan.widget.WidgetValue
import io.github.nanunic9379.rideplan.widget.WidgetValues
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Items due by date (insurance, road tax, the inspection) are named by days, like the others by km (#611). */
class MaintenanceDueByDateTest {
    private val day = 86_400_000L
    private val now = 1_800_000_000_000L

    /** A bike that follows only [rules]: the standard items are stopped so they do not compete. */
    private fun bike(km: Int = 18_240, vararg rules: MaintenanceRule): Bike = Bike(
        id = "b", name = "Guzzi", finalDrive = FinalDrive.CHAIN, cooling = Cooling.AIR, odometerKm = km,
        maintenance = rules.toList(),
        maintenanceStopped = defaultMaintenanceRules(FinalDrive.CHAIN, Cooling.AIR).map { it.task } - rules.map { it.task }.toSet(),
    )

    /** A date rule that is [daysLeft] days (and a half) from its end, so the whole-day count is unambiguous. */
    private fun dated(task: MaintenanceTask, daysLeft: Int, months: Int = 12) =
        MaintenanceRule(task, everyMonths = months, lastAt = now - ((months * 30.4375 - daysLeft - 0.5) * day).toLong())

    private fun left(b: Bike) = b.nextServiceLeft(now)?.limit

    private fun widgetBike(b: Bike) = WidgetSummaries.from(ProfileData.fresh(1L).copy(bikes = listOf(b)), now, { 0 }, miles = false)

    private fun widgetValue(b: Bike) = WidgetValues.valueOf(WidgetSlot.NEXT_SERVICE, widgetBike(b), 0)

    private fun info(b: Bike): MaintenanceInfo? =
        CockpitSnapshotProvider.build(CockpitInput(now, bike = b)).nextMaintenance.value

    @Test
    fun `a date item says days left`() {
        val b = bike(rules = arrayOf(dated(MaintenanceTask.INSPECTION, 12, 24)))
        assertEquals(ServiceLimit.Days(12), left(b))
        assertEquals(WidgetValue.Service(MaintenanceTask.INSPECTION, ServiceLimit.Days(12)), widgetValue(b))
        val cockpit = info(b)!!
        assertNull(cockpit.kmLeft)
        assertEquals(12, cockpit.daysLeft)
        assertEquals(ServiceLimit.Days(12), cockpit.limit)
    }

    @Test
    fun `a date item due today is zero days and not overdue`() {
        val b = bike(rules = arrayOf(dated(MaintenanceTask.ROAD_TAX, 0)))
        assertEquals(ServiceLimit.Days(0), left(b))
        assertFalse((widgetValue(b) as WidgetValue.Service).overdue)
    }

    @Test
    fun `a date item overdue says how many days ago`() {
        val b = bike(rules = arrayOf(dated(MaintenanceTask.INSURANCE, -3)))
        assertEquals(ServiceLimit.Days(-3), left(b))
        val v = widgetValue(b) as WidgetValue.Service
        assertTrue(v.overdue)
        assertEquals(ReminderLevel.DUE, info(b)!!.level)
    }

    @Test
    fun `a km item says km left and how late when overdue`() {
        val coming = bike(rules = arrayOf(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6000, lastKm = 14_000)))
        assertEquals(ServiceLimit.Km(1_760), left(coming))
        assertEquals(1_760, info(coming)!!.kmLeft)
        val late = bike(rules = arrayOf(MaintenanceRule(MaintenanceTask.CHAIN_LUBE, everyKm = 800, lastKm = 17_160)))
        assertEquals(ServiceLimit.Km(-280), left(late))
        assertTrue((widgetValue(late) as WidgetValue.Service).overdue)
    }

    @Test
    fun `with both limits the one that comes first wins`() {
        // Plenty of km left, but the date is 5 days away: days.
        val byDate = bike(rules = arrayOf(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6000, everyMonths = 12, lastKm = 18_000, lastAt = now - ((365.25 - 5.5) * day).toLong())))
        assertEquals(ServiceLimit.Days(5), left(byDate))
        // The date is far, the km are near.
        val byKm = bike(rules = arrayOf(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6000, everyMonths = 12, lastKm = 12_300, lastAt = now - 30 * day)))
        assertEquals(ServiceLimit.Km(60), left(byKm))
    }

    @Test
    fun `no items at all is the empty state, a bike with a date item is not`() {
        val none = bike()
        assertNull(left(none))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_SERVICE), widgetValue(none))
        assertNull(info(none))
        assertNotNull(left(bike(rules = arrayOf(dated(MaintenanceTask.INSURANCE, 40)))))
    }

    @Test
    fun `without an odometer a date item still counts and a km item does not`() {
        val date = bike(km = 0, rules = arrayOf(dated(MaintenanceTask.INSURANCE, 9)))
        assertEquals(ServiceLimit.Days(9), left(date))
        assertEquals(WidgetValue.Service(MaintenanceTask.INSURANCE, ServiceLimit.Days(9)), widgetValue(date))
        val km = bike(km = 0, rules = arrayOf(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6000, lastKm = 0)))
        assertNull(left(km))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_BIKE), widgetValue(km))
        assertNull(info(km))
    }

    @Test
    fun `a date item with no date yet has nothing to count`() {
        val b = bike(rules = arrayOf(MaintenanceRule(MaintenanceTask.INSURANCE, everyMonths = 12)))
        assertNull(left(b))
        assertEquals(WidgetValue.Empty(WidgetEmpty.NO_SERVICE), widgetValue(b))
    }

    @Test
    fun `the ride display line is only for overdue and coming up`() {
        val ok = info(bike(rules = arrayOf(dated(MaintenanceTask.INSPECTION, 200, 24))))!!
        assertEquals(ReminderLevel.OK, ok.level)
        assertNull(ok.forRideDisplay(enabled = true))
        val soon = info(bike(rules = arrayOf(dated(MaintenanceTask.INSPECTION, 12, 24))))!!
        assertEquals(ReminderLevel.SOON, soon.level)
        assertEquals(soon, soon.forRideDisplay(enabled = true))
        assertNull(soon.forRideDisplay(enabled = false))
        val late = info(bike(rules = arrayOf(dated(MaintenanceTask.INSURANCE, -3))))!!
        assertEquals(late, late.forRideDisplay(enabled = true))
    }

    @Test
    fun `the switch for the ride display is on by default`() {
        assertTrue(AppSettings().maintenanceOnRideDisplay)
    }

    @Test
    fun `insurance and road tax are date items followed only when added, for every bike`() {
        for (task in listOf(MaintenanceTask.INSURANCE, MaintenanceTask.ROAD_TAX)) {
            assertTrue(task.dateOnly)
            assertEquals(12, genericRule(task)!!.everyMonths)
            assertNull(genericRule(task)!!.everyKm)
            for (drive in FinalDrive.entries) for (cooling in Cooling.entries) {
                assertTrue(task.appliesTo(drive, cooling))
                assertTrue(defaultMaintenanceRules(drive, cooling).none { it.task == task })
            }
        }
    }

    @Test
    fun `marking insurance done moves it forward a year`() {
        val b = bike(rules = arrayOf(dated(MaintenanceTask.INSURANCE, -3)))
        val done = b.markedDone(MaintenanceTask.INSURANCE, "r1", now)
        val rule = done.followedRules.first { it.task == MaintenanceTask.INSURANCE }
        assertEquals(now, rule.lastAt)
        assertEquals(ServiceLimit.Days(365), done.nextServiceLeft(now)?.limit)
    }

    @Test
    fun `a profile with the new items round trips`() {
        val b = bike(rules = arrayOf(dated(MaintenanceTask.INSURANCE, 30), dated(MaintenanceTask.ROAD_TAX, 5)))
            .markedDone(MaintenanceTask.ROAD_TAX, "r1", now)
        val profile = ProfileData.fresh(1L).saveBike(b, default = true)
        val restored = ProfileStore.decode(ProfileStore.encode(profile)).defaultBike!!
        assertEquals(b.followedRules, restored.followedRules)
        assertEquals(b.maintenanceLog, restored.maintenanceLog)
        assertTrue(restored.followedRules.any { it.task == MaintenanceTask.INSURANCE })
        assertEquals(setOf(MaintenanceTask.ROAD_TAX), restored.maintenanceLog.single().resets)
    }
}
