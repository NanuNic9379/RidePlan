package io.github.nanunic9379.rideplan.personal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.BikeType
import io.github.nanunic9379.rideplan.profile.Cooling
import io.github.nanunic9379.rideplan.profile.DoneBy
import io.github.nanunic9379.rideplan.profile.FinalDrive
import io.github.nanunic9379.rideplan.profile.MaintenanceAction
import io.github.nanunic9379.rideplan.profile.MaintenanceItem
import io.github.nanunic9379.rideplan.profile.MaintenanceJob
import io.github.nanunic9379.rideplan.profile.MaintenanceRecord
import io.github.nanunic9379.rideplan.profile.MaintenanceRule
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.OfficialCheck
import io.github.nanunic9379.rideplan.profile.OfficialCheckKind
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.ride.RideScreenState

private const val NOW = 1_797_940_000_000L
private const val DAY = 86_400_000L

/** A V7 with a workshop service, a rider entry added later and an official inspection, for the screenshots. */
private fun historyBike() = Bike(
    id = "v7", name = "Moto Guzzi V7", type = BikeType.NAKED, finalDrive = FinalDrive.SHAFT, cooling = Cooling.AIR,
    odometerKm = 18_240, plate = "AB 12345", registeredIn = "IT",
    maintenance = listOf(
        MaintenanceRule(MaintenanceTask.INSPECTION, everyMonths = 24, lastKm = 16_420, lastAt = NOW - 280 * DAY),
        MaintenanceRule(MaintenanceTask.ENGINE_OIL, everyKm = 6_000, everyMonths = 12, lastKm = 17_900, lastAt = NOW - 60 * DAY),
    ),
    maintenanceLog = listOf(
        MaintenanceRecord(
            "r1", odometerKm = 17_900, completedAt = NOW - 60 * DAY, doneBy = DoneBy.SHOP, shopName = "Moto Rossi", savedAt = NOW - 60 * DAY,
            items = listOf(MaintenanceItem(MaintenanceJob.OIL, listOf(MaintenanceAction.CHANGED))),
        ),
        MaintenanceRecord(
            "r2", odometerKm = 12_800, completedAt = NOW - 420 * DAY, doneBy = DoneBy.SELF, savedAt = NOW - 300 * DAY,
            items = listOf(MaintenanceItem(MaintenanceJob.CHAIN, listOf(MaintenanceAction.NEW_KIT))),
        ),
    ),
    officialChecks = listOf(
        OfficialCheck("c1", OfficialCheckKind.INSPECTION, checkedAt = NOW - 30 * DAY, resultDate = NOW - 280 * DAY, result = "Passed", km = 16_420, source = "it-portale-revisioni"),
    ),
)

private fun store() = ProfileStore(read = { null }, write = {}, now = { NOW }).also { s ->
    s.update { it.copy(bikes = listOf(historyBike()), defaultBikeId = "v7") }
}

/** The history page, for the screenshot tests. */
@Composable
fun BikeHistoryPreview() {
    val store = remember { store() }
    val rides = remember { RideScreenState() }
    BikeHistoryPage(store, rides, "v7", "IT", {}, canExport = true)
}

/** Writing down an inspection read on the official site, for the screenshot tests. */
@Composable
fun OfficialCheckPreview() {
    val store = remember { store() }
    val rides = remember { RideScreenState() }
    OfficialCheckPage(store, rides, "v7", OfficialCheckKind.INSPECTION, "IT", {})
}

/** The export options of the history PDF, for the screenshot tests. */
@Composable
fun BikeHistoryExportPreview() {
    val store = remember { store() }
    val rides = remember { RideScreenState() }
    BikeHistoryExportPage(store, rides, "v7", "IT", BikeHistoryPdfActions(create = { _, _ -> null }, save = {}, share = {}))
}
