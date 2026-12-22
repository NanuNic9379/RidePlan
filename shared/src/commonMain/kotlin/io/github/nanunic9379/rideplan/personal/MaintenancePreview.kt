package io.github.nanunic9379.rideplan.personal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.BikeType
import io.github.nanunic9379.rideplan.profile.Cooling
import io.github.nanunic9379.rideplan.profile.FinalDrive
import io.github.nanunic9379.rideplan.profile.MaintenanceRule
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.ride.RideScreenState

private const val PREVIEW_NOW = 1_797_940_000_000L
private const val DAY = 86_400_000L

private fun previewStore(bikes: List<Bike>): ProfileStore {
    val store = ProfileStore(read = { null }, write = {}, now = { PREVIEW_NOW })
    store.update { it.copy(bikes = bikes, defaultBikeId = bikes.firstOrNull()?.id) }
    return store
}

/** A V7 with one item overdue, one coming up and others on track, and a second bike all on track (#611). */
private fun previewBikes(): List<Bike> = listOf(
    Bike(
        id = "v7", name = "Moto Guzzi V7", type = BikeType.NAKED, finalDrive = FinalDrive.SHAFT, cooling = Cooling.AIR, odometerKm = 12_480,
        maintenance = listOf(
            MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6_000, everyMonths = 12, lastKm = 6_820, lastAt = PREVIEW_NOW - 120 * DAY),
            MaintenanceRule(MaintenanceTask.BRAKE_FLUID, everyMonths = 24, lastKm = 4_000, lastAt = PREVIEW_NOW - 790 * DAY),
            MaintenanceRule(MaintenanceTask.TIRES, everyKm = 10_000, lastKm = 6_680),
            MaintenanceRule(MaintenanceTask.SHAFT_OIL, everyKm = 20_000, lastKm = 6_780),
            MaintenanceRule(MaintenanceTask.BRAKE_PADS, everyKm = 10_000, lastKm = 9_380),
            MaintenanceRule(MaintenanceTask.GENERAL_SERVICE, everyKm = 10_000, everyMonths = 12, lastKm = 9_000, lastAt = PREVIEW_NOW - 60 * DAY),
        ),
    ),
    Bike(
        id = "vespa", name = "Vespa GTS", type = BikeType.SCOOTER, finalDrive = FinalDrive.UNKNOWN, cooling = Cooling.LIQUID, odometerKm = 4_200,
        maintenance = listOf(
            MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6_000, everyMonths = 12, lastKm = 3_100, lastAt = PREVIEW_NOW - 40 * DAY),
            MaintenanceRule(MaintenanceTask.TIRES, everyKm = 10_000, lastKm = 1_000),
            MaintenanceRule(MaintenanceTask.BRAKE_PADS, everyKm = 10_000, lastKm = 800),
            MaintenanceRule(MaintenanceTask.BRAKE_FLUID, everyMonths = 24, lastKm = 800, lastAt = PREVIEW_NOW - 200 * DAY),
        ),
    ),
)

/** The Garage with the maintenance cards, for the screenshot tests (#611). */
@Composable
fun GarageMaintenancePreview() {
    val store = remember { previewStore(previewBikes()) }
    val rides = remember { RideScreenState() }
    GaragePage(store, rides)
}

/** The maintenance list of the first bike, for the screenshot tests (#611); [empty] shows the start screen. */
@Composable
fun MaintenanceListPreview(empty: Boolean = false, confirming: Boolean = false) {
    val store = remember {
        previewStore(
            previewBikes().take(1).map {
                if (empty) it.copy(maintenanceStopped = MaintenanceTask.entries.toList()) else it
            },
        )
    }
    val rides = remember { RideScreenState() }
    MaintenanceListPage(store, rides, "v7", { _, _ -> }, confirmFirst = if (confirming) MaintenanceTask.ENGINE_OIL else null)
}

/** The "add item" page of the first bike (valves, spark plugs and air filter with "check the manual"), for the screenshot tests (#611). */
@Composable
fun MaintenanceAddPreview() {
    val store = remember { previewStore(previewBikes().take(1)) }
    val rides = remember { RideScreenState() }
    MaintenanceAddPage(store, rides, "v7")
}
