package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.cockpit.CockpitInput
import io.github.nanunic9379.rideplan.cockpit.CockpitSnapshotProvider
import io.github.nanunic9379.rideplan.cockpit.MaintenanceInfo
import io.github.nanunic9379.rideplan.widget.WidgetSummaries
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The Garage card, the widget and the cockpit name the same next service with the same km left. */
class NextServiceSingleSourceTest {
    private val day = 86_400_000L
    private val now = 1_800_000_000_000L

    private fun bike(
        km: Int = 14_820,
        rules: List<MaintenanceRule> = emptyList(),
        reminders: Boolean = true,
        stopped: List<MaintenanceTask> = emptyList(),
        snoozed: Map<String, Int> = emptyMap(),
    ) = Bike(
        id = "b", name = "Guzzi", finalDrive = FinalDrive.SHAFT, cooling = Cooling.AIR, odometerKm = km,
        maintenance = rules, maintenanceReminders = reminders, maintenanceStopped = stopped, maintenanceSnoozedUntilKm = snoozed,
    )

    private fun widget(b: Bike) =
        WidgetSummaries.from(ProfileData.fresh(1L).copy(bikes = listOf(b)), now, { 0 }, miles = false).bike

    private fun widgetKm(b: Bike): Int? = widget(b)?.serviceKmLeft

    private fun cockpit(b: Bike): MaintenanceInfo? =
        CockpitSnapshotProvider.build(CockpitInput(now, bike = b)).nextMaintenance.value

    private fun check(b: Bike) {
        val garage = b.nextServices(now).firstOrNull()
        assertEquals(garage, b.nextService(now))
        val left = b.nextServiceLeft(now)
        assertEquals(left?.status?.rule?.task, widget(b)?.serviceTask)
        assertEquals((left?.limit as? ServiceLimit.Km)?.left, widgetKm(b))
        assertEquals((left?.limit as? ServiceLimit.Days)?.left, widget(b)?.serviceDaysLeft)
        assertEquals(left?.status?.rule?.task, cockpit(b)?.task)
        assertEquals(left?.limit, cockpit(b)?.limit)
        assertEquals(garage?.daysLeft?.takeIf { left?.limit is ServiceLimit.Days }, cockpit(b)?.daysLeft)
    }

    @Test
    fun `default rules never edited are counted`() {
        val b = bike()
        check(b)
        assertEquals(true, b.nextService(now) != null)
    }

    @Test
    fun `an edited rule and the defaults agree`() {
        check(bike(rules = listOf(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6000, lastKm = 14_000))))
    }

    @Test
    fun `reminders off shows nothing anywhere`() {
        val b = bike(reminders = false, rules = listOf(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6000, lastKm = 14_000)))
        check(b)
        assertNull(b.nextService(now))
        assertNull(widgetKm(b))
        assertNull(cockpit(b))
    }

    @Test
    fun `a stopped task is skipped everywhere`() {
        val rules = listOf(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6000, lastKm = 10_000))
        val b = bike(rules = rules, stopped = listOf(MaintenanceTask.ENGINE_OIL))
        check(b)
        assertEquals(true, b.nextService(now)?.rule?.task != MaintenanceTask.ENGINE_OIL)
    }

    @Test
    fun `a snoozed task stays the same on every surface`() {
        val rules = listOf(MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6000, lastKm = 8_000))
        check(bike(rules = rules, snoozed = mapOf(MaintenanceTask.ENGINE_OIL.name to 15_320)))
    }

    @Test
    fun `a months based rule that is due wins and has no km`() {
        val rules = listOf(
            MaintenanceRule(MaintenanceTask.BRAKE_FLUID, everyMonths = 24, lastAt = now - 900 * day),
            MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6000, lastKm = 14_000),
        )
        val b = bike(rules = rules, stopped = defaultMaintenanceRules(FinalDrive.SHAFT, Cooling.AIR).map { it.task } - MaintenanceTask.BRAKE_FLUID - MaintenanceTask.ENGINE_OIL)
        check(b)
        assertEquals(MaintenanceTask.BRAKE_FLUID, b.nextService(now)?.rule?.task)
        assertNull(widgetKm(b))
        assertEquals(true, (widget(b)?.serviceDaysLeft ?: 0) < 0)
    }
}
