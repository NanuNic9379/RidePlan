package io.github.nanunic9379.rideplan.profile

/**
 * What the bike form edits, in stored units. It is laid over the saved bike with [applyTo], so what the form does not
 * show (the service, the logbook, the fill-ups, the official checks...) is never lost, now or when a field is added.
 */
data class BikeForm(
    val name: String,
    val type: BikeType,
    val engine: Engine,
    val moped: Boolean,
    val finalDrive: FinalDrive,
    val cooling: Cooling,
    val cylinders: Int?,
    val layout: EngineLayout,
    /** Null for a saved bike: its odometer is changed on its own, and by the rides meanwhile. */
    val odometerKm: Int?,
    val tyres: String,
    val plate: String,
    val vin: String,
    val registeredIn: String,
    val odometerFromRides: Boolean,
    val tankLitres: Double?,
    val kmPerLitre: Double?,
    val electricRangeKm: Double?,
    val fuelEstimate: Boolean,
    val reserveOnWidget: Boolean,
    val reserveNotification: Boolean,
    val reserveLitres: Double?,
) {
    /** [old] with the values of the form; a new bike (with an empty id) when there is none. */
    fun applyTo(old: Bike?): Bike {
        val base = old ?: Bike(id = "", name = "")
        return base.copy(
            name = name.trim(),
            type = type,
            engine = engine,
            moped = moped && engine == Engine.UP_TO_150,
            finalDrive = finalDrive,
            cooling = cooling,
            cylinders = cylinders.takeIf { engine != Engine.ELECTRIC },
            layout = if (engine != Engine.ELECTRIC && (cylinders ?: 0) >= 2) layout else EngineLayout.UNKNOWN,
            odometerKm = odometerKm ?: base.odometerKm,
            // The reminders of parts the bike no longer has are dropped.
            maintenance = base.maintenance.filter { it.task.appliesTo(finalDrive, cooling) },
            tyres = tyres.trim(),
            plate = plate.trim(),
            vin = vin.trim(),
            registeredIn = registeredIn.trim().takeIf { it.length == 2 },
            odometerFromRides = odometerFromRides,
            tankLitres = tankLitres,
            kmPerLitre = kmPerLitre,
            electricRangeKm = electricRangeKm,
            fuelEstimate = fuelEstimate,
            reserveOnWidget = reserveOnWidget,
            reserveNotification = reserveNotification,
            reserveLitres = reserveLitres,
        )
    }
}
