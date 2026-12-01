package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class MaintenanceTest {
    @Test
    fun drivetrainAndCoolingOnlyShowApplicableItems() {
        val chain = defaultMaintenanceRules(FinalDrive.CHAIN, Cooling.LIQUID).map { it.task }.toSet()
        assertTrue(MaintenanceTask.CHAIN_LUBE in chain)
        assertTrue(MaintenanceTask.COOLANT in chain)
        assertFalse(MaintenanceTask.SHAFT_OIL in chain)
        assertFalse(MaintenanceTask.BELT_CHECK in chain)

        val shaft = defaultMaintenanceRules(FinalDrive.SHAFT, Cooling.AIR).map { it.task }.toSet()
        assertTrue(MaintenanceTask.SHAFT_OIL in shaft)
        assertFalse(MaintenanceTask.CHAIN_LUBE in shaft)
        assertFalse(MaintenanceTask.COOLANT in shaft)

        val electric = defaultMaintenanceRules(FinalDrive.ELECTRIC, Cooling.ELECTRIC).map { it.task }.toSet()
        assertFalse(MaintenanceTask.ENGINE_OIL in electric)
        assertFalse(MaintenanceTask.COOLANT in electric)
        assertTrue(MaintenanceTask.BRAKE_FLUID in electric)
    }

    @Test
    fun mileageAndCalendarIntervalsBecomeDue() {
        val mileage = MaintenanceRule(MaintenanceTask.CHAIN_LUBE, everyKm = 800, lastKm = 1200, lastAt = 1_000L)
        assertFalse(mileage.isDue(1999, 1_000L))
        assertTrue(mileage.isDue(2000, 1_000L))

        val timed = MaintenanceRule(MaintenanceTask.BRAKE_FLUID, everyMonths = 24, lastKm = 500, lastAt = 0L)
        assertFalse(timed.isDue(500, 730L * 86_400_000L))
        assertTrue(timed.isDue(500, 731L * 86_400_000L))
        assertFalse(MaintenanceRule(MaintenanceTask.CHAIN_LUBE).isDue(99_999, 99_999L))
    }

    /** A new bike starts with nothing to do; a service never recorded counts from 0 km (#300). */
    @Test
    fun neverRecordedServicesCountFromZero() {
        val rules = defaultMaintenanceRules(FinalDrive.CHAIN, Cooling.LIQUID)
        assertEquals(0, rules.count { it.isDue(0, 1_000L) })
        assertEquals(0, rules.count { it.isDue(799, 1_000L) })
        assertEquals(listOf(MaintenanceTask.CHAIN_LUBE), rules.filter { it.isDue(800, 1_000L) }.map { it.task })
        assertFalse(MaintenanceRule(MaintenanceTask.BRAKE_FLUID, everyMonths = 24).isDue(50_000, Long.MAX_VALUE / 2))
    }

    /** Intervals in miles read like a manual: 6000 km is 3700 mi, not 3728 (#300). */
    @Test
    fun milesIntervalsAreRounded() {
        assertEquals(6000, intervalShown(6000, Units.KM))
        assertEquals(3700, intervalShown(6000, Units.MILES))
        assertEquals(500, intervalShown(800, Units.MILES))
        assertEquals(12400, intervalShown(20000, Units.MILES))
        assertEquals(50, intervalShown(10, Units.MILES))
    }

    @Test
    fun maintenanceAndOdometerSurviveProfileBackupRoundTrip() {
        val bike = Bike(
            id = "bike-1", name = "Moto", finalDrive = FinalDrive.SHAFT, cooling = Cooling.LIQUID,
            odometerKm = 42_000,
            maintenance = defaultMaintenanceRules(FinalDrive.SHAFT, Cooling.LIQUID).map {
                if (it.task == MaintenanceTask.SHAFT_OIL) it.copy(lastKm = 40_000, lastAt = 2_000L) else it
            },
            maintenanceLog = listOf(MaintenanceRecord("entry-1", MaintenanceTask.SHAFT_OIL, 40_000, 2_000L, "gear oil")),
        )
        val profile = ProfileData.fresh(0).saveBike(bike, default = true)
        val restored = ProfileStore.decode(ProfileStore.encode(profile)).defaultBike!!
        assertEquals(42_000, restored.odometerKm)
        assertEquals(FinalDrive.SHAFT, restored.finalDrive)
        assertEquals(20_000, restored.maintenance.single { it.task == MaintenanceTask.SHAFT_OIL }.everyKm)
        assertEquals(1, restored.maintenanceLog.size)
    }

    @Test
    fun cylindersAndLayoutRoundTripAndOldProfilesLoad() {
        val bike = Bike(id = "bike-1", name = "Moto", cylinders = 2, layout = EngineLayout.V)
        val restored = ProfileStore.decode(ProfileStore.encode(ProfileData.fresh(0).saveBike(bike, default = true))).defaultBike!!
        assertEquals(2, restored.cylinders)
        assertEquals(EngineLayout.V, restored.layout)

        val old = Json { ignoreUnknownKeys = true }.decodeFromString(
            Bike.serializer(),
            """{"id":"b","name":"Old","type":"NAKED","engine":"OVER_150","finalDrive":"CHAIN","cooling":"AIR"}""",
        )
        assertEquals(null, old.cylinders)
        assertEquals(EngineLayout.UNKNOWN, old.layout)
        assertEquals(FinalDrive.CHAIN, old.finalDrive)
    }
}
