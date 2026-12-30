package io.github.nanunic9379.rideplan.personal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nanunic9379.rideplan.profile.ModelLimits
import io.github.nanunic9379.rideplan.profile.ManualSource
import io.github.nanunic9379.rideplan.profile.EngineLayout
import io.github.nanunic9379.rideplan.profile.BikeModel
import io.github.nanunic9379.rideplan.profile.BikeCatalog
import io.github.nanunic9379.rideplan.profile.Bike
import io.github.nanunic9379.rideplan.profile.BikeType
import io.github.nanunic9379.rideplan.profile.Cooling
import io.github.nanunic9379.rideplan.profile.FinalDrive
import io.github.nanunic9379.rideplan.profile.MaintenanceJob
import io.github.nanunic9379.rideplan.profile.ServiceJob
import io.github.nanunic9379.rideplan.profile.MaintenanceRecord
import io.github.nanunic9379.rideplan.profile.MaintenanceRule
import io.github.nanunic9379.rideplan.profile.MaintenanceTask
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.RideSelection
import io.github.nanunic9379.rideplan.ride.BikeTopic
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

/** The Garage with two of three bikes picked, the default one too; [dialog] adds the question. For the screenshot tests. */
@Composable
fun GarageSelectingPreview(dialog: Boolean) {
    val store = remember {
        fun Bike.jobs(n: Int) = copy(maintenanceLog = List(n) { MaintenanceRecord(id = "$id$it", odometerKm = 1_000 * it, completedAt = PREVIEW_NOW - it * DAY) })
        val (guzzi, vespa) = previewBikes()
        previewStore(listOf(guzzi.jobs(7), vespa.jobs(5), Bike("mt", "MT-07", type = BikeType.NAKED)))
    }
    val rides = remember { RideScreenState().apply { bikeSelection = RideSelection(setOf("v7", "vespa")) } }
    GaragePage(store, rides)
    if (dialog) DeleteBikesDialog(store.data, rides.bikeSelection.ids, onConfirm = {}, onDismiss = {})
}

/** The first bike with the jobs of its service chosen by the rider (#1043). */
private fun withService(bike: Bike): Bike = bike.copy(
    serviceJobs = listOf(
        ServiceJob(MaintenanceJob.OIL), ServiceJob(MaintenanceJob.OIL_FILTER, 2), ServiceJob(MaintenanceJob.SPARK_PLUGS, 2),
        ServiceJob(MaintenanceJob.AIR_FILTER, 4), ServiceJob(MaintenanceJob.VALVES, 4),
    ),
)

/**
 * The maintenance list of the first bike, for the screenshot tests (#611); [empty] shows the start screen and
 * [service] the bike with its service set (#1043).
 */
@Composable
fun MaintenanceListPreview(empty: Boolean = false, confirming: Boolean = false, service: Boolean = false) {
    val store = remember {
        previewStore(
            previewBikes().take(1).map {
                val bike = if (service) withService(it) else it
                if (empty) bike.copy(maintenanceStopped = MaintenanceTask.entries.toList()) else bike
            },
        )
    }
    val rides = remember { RideScreenState() }
    val confirm = if (service) MaintenanceTask.GENERAL_SERVICE else MaintenanceTask.ENGINE_OIL
    MaintenanceListPage(store, rides, "v7", { _, _ -> }, confirmFirst = if (confirming) confirm else null)
}

/** The page of a saved bike, or of one of its parts, for the screenshot tests (#1043). */
@Composable
fun BikePagePreview(topic: BikeTopic? = null) {
    val store = remember { previewStore(previewBikes().take(1).map { withService(it).copy(tyres = "Road 6", tankLitres = 21.0, kmPerLitre = 20.0) }) }
    val rides = remember { RideScreenState() }
    BikePage(store, rides, "v7", topic = topic)
}

/** A step of adding a bike (#1043), for the screenshot tests: [chosen] with a model of the catalogue, else by hand or empty. */
@Composable
fun AddBikePreview(step: AddBikeStep, chosen: Boolean = true) {
    val store = remember { previewStore(emptyList()) }
    val rides = remember {
        RideScreenState().apply {
            newBike = when {
                chosen -> NewBike("Moto Guzzi", "V7 Stone", 2012, odometer = "13300", last = NewBike.Last.AT, lastAt = "10000")
                step == AddBikeStep.MODEL -> NewBike()
                else -> NewBike(name = "Rosina", byHand = NewBike.ByHand(finalDrive = FinalDrive.CHAIN, cooling = Cooling.LIQUID), odometer = "13300")
            }
        }
    }
    AddBikePage(store, rides, step, catalog = PREVIEW_MODELS)
}

private val PREVIEW_MODELS = BikeCatalog(
    listOf(
        BikeModel(
            "Moto Guzzi", "V7 Stone", 2012..2012, BikeType.NAKED, cc = 744, cylinders = 2, EngineLayout.V, FinalDrive.SHAFT, Cooling.AIR,
            tankLitres = 21.0, reserveLitres = 4.0,
            limits = ModelLimits(
                everyKm = 10_000, everyMonths = null,
                jobs = listOf(
                    MaintenanceJob.OIL, MaintenanceJob.OIL_FILTER, MaintenanceJob.AIR_FILTER, MaintenanceJob.SPARK_PLUGS, MaintenanceJob.VALVES,
                    MaintenanceJob.BRAKE_PADS, MaintenanceJob.CLUTCH,
                ).map { ServiceJob(it) } + listOf(MaintenanceJob.GEARBOX, MaintenanceJob.SHAFT, MaintenanceJob.FORK).map { ServiceJob(it, 2) },
                others = listOf(MaintenanceRule(MaintenanceTask.BRAKE_FLUID, everyKm = 20_000, everyMonths = 24)),
                source = ManualSource("V7 Stone", "2012-07", page = 42),
                halvedWhenHard = true,
            ),
        ),
    ),
)

/** The list of the makes as the sheet lays it out, with more of them than the catalogue has, for the screenshot tests (#1043). */
@Composable
fun PickMakePreview() {
    val makes = listOf("Aprilia", "Benelli", "BMW", "CFMOTO", "Ducati", "Honda", "Kawasaki", "KTM", "Moto Guzzi", "Suzuki", "Triumph", "Yamaha")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PickList("Make", makes, "Moto Guzzi", makes.filter { it != "Aprilia" && it != "Benelli" && it != "CFMOTO" && it != "Triumph" }, { null }, null) {}
    }
}

/** The content of the sheet of one item, as the sheet lays it out (#1043). */
@Composable
fun LimitSheetPreview() {
    val store = remember { previewStore(previewBikes().take(1)) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LimitSheetContent(store.data.bikes.first(), MaintenanceTask.ENGINE_OIL, PREVIEW_NOW, {}, {}, {}, {})
    }
}

/** The service of a bike, for the screenshot tests (#1043). */
@Composable
fun ServicePagePreview() {
    val store = remember { previewStore(previewBikes().take(1).map(::withService)) }
    val rides = remember { RideScreenState() }
    ServicePage(store, rides, "v7")
}

/** The "add item" page of the first bike (valves, spark plugs and air filter with "check the manual"), for the screenshot tests (#611). */
@Composable
fun MaintenanceAddPreview() {
    val store = remember { previewStore(previewBikes().take(1)) }
    val rides = remember { RideScreenState() }
    MaintenanceAddPage(store, rides, "v7")
}
