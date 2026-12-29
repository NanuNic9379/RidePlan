package io.github.nanunic9379.rideplan.profile

/**
 * The models of the catalogue (#1043), collected by this project from the manuals of the manufacturers. Every figure is
 * read twice. A model is added only with a manual to name; docs/DATA-SOURCES.md says how.
 */
internal val BIKE_MODELS: List<BikeModel> = guzziV7()

private fun every(n: Int, vararg jobs: MaintenanceJob) = jobs.map { ServiceJob(it, n) }

private fun guzziV7(): List<BikeModel> {
    val limits = ModelLimits(
        everyKm = 10_000,
        everyMonths = null,
        jobs = every(
            1, MaintenanceJob.OIL, MaintenanceJob.OIL_FILTER, MaintenanceJob.AIR_FILTER, MaintenanceJob.SPARK_PLUGS, MaintenanceJob.VALVES,
            MaintenanceJob.BRAKE_PADS, MaintenanceJob.CLUTCH,
        ) + every(2, MaintenanceJob.GEARBOX, MaintenanceJob.SHAFT, MaintenanceJob.FORK),
        others = listOf(MaintenanceRule(MaintenanceTask.BRAKE_FLUID, everyKm = 20_000, everyMonths = 24)),
        source = ManualSource("V7 Stone - V7 Special - V7 Racer", "2012-07", page = 42),
        halvedWhenHard = true,
    )
    return listOf("V7 Racer", "V7 Special", "V7 Stone").map { name ->
        BikeModel(
            "Moto Guzzi", name, 2012..2012, BikeType.NAKED, cc = 744, cylinders = 2, EngineLayout.V, FinalDrive.SHAFT, Cooling.AIR,
            tankLitres = 21.0, reserveLitres = 4.0, limits = limits,
        )
    }
}
