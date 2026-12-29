package io.github.nanunic9379.rideplan.profile

import kotlin.test.Test
import kotlin.test.assertEquals

class BikeFormTest {
    private val saved = Bike(
        id = "b", name = "V7", finalDrive = FinalDrive.SHAFT, cooling = Cooling.AIR, odometerKm = 12_000,
        maintenanceReminders = false,
        serviceJobs = listOf(ServiceJob(MaintenanceJob.OIL), ServiceJob(MaintenanceJob.VALVES, 4)),
        maintenanceLog = listOf(MaintenanceRecord("e", odometerKm = 9_000, completedAt = 1L)),
        lastRefuelKm = 11_900, lastRefuelAt = 2L,
    )

    private fun formOf(b: Bike) = BikeForm(
        b.name, b.type, b.engine, b.moped, b.finalDrive, b.cooling, b.cylinders, b.layout, null, b.tyres, b.plate, b.vin,
        b.registeredIn.orEmpty(), b.odometerFromRides, b.tankLitres, b.kmPerLitre, b.electricRangeKm, b.fuelEstimate,
        b.reserveOnWidget, b.reserveNotification, b.reserveLitres,
    )

    @Test
    fun savingTheFormKeepsWhatItDoesNotShow() {
        assertEquals(saved, formOf(saved).applyTo(saved))
    }

    @Test
    fun whatTheFormChangesIsSavedAndTheServiceStays() {
        val bike = formOf(saved).copy(name = " Stornello ", tyres = "Road 6").applyTo(saved)
        assertEquals(saved.copy(name = "Stornello", tyres = "Road 6"), bike)
    }

    @Test
    fun aRestoreBringsTheServiceToTheSameBikeThatHasNone() {
        val local = ProfileData(profile = Profile(id = "p", createdAt = 0)).saveBike(saved.copy(serviceJobs = null), default = true)
        val backup = ProfileData(profile = Profile(id = "p", createdAt = 0)).saveBike(saved, default = true)
        assertEquals(saved.serviceJobs, local.merge(backup).first.bikes.single().serviceJobs)
    }
}
