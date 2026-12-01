package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.ride.GpxExport
import io.github.nanunic9379.rideplan.ride.RideLink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Tyres on the bike (#296): free text plus the fitting date from the maintenance log. */
class TyresTest {
    private val tyres = "Michelin Road 6"

    private fun record(id: String, task: MaintenanceTask, km: Int, at: Long) = MaintenanceRecord(id, task, km, at)

    @Test
    fun oldProfilesAndBackupsLoadWithNoTyres() {
        // A profile written before the field existed: the bike has no "tyres" key.
        val d = ProfileStore.decode(
            """{"version":${ProfileData.CURRENT_VERSION},"profile":{"id":"p","bike":"Tracer","createdAt":1},
               "bikes":[{"id":"b","name":"Tracer","odometerKm":12000,
                         "maintenanceLog":[{"id":"m","task":"TIRES","odometerKm":10000,"completedAt":5}]}],
               "defaultBikeId":"b"}""",
        )
        val bike = d.bikes.single()
        assertEquals("", bike.tyres)
        assertEquals(TyreFitting(at = 5, odometerKm = 10000, kmSince = 2000), bike.tyreFitting())
    }

    @Test
    fun tyresSurviveTheBackupAndARestore() {
        val bike = Bike(id = "b", name = "Tracer", tyres = tyres)
        val d = ProfileData.fresh(0).saveBike(bike, default = true)
        val text = ProfileStore(read = { ProfileStore.encode(d) }, write = {}, now = { 1 }).backupText()
        assertTrue(tyres in text)
        assertEquals(tyres, ProfileStore.decode(text).defaultBike?.tyres)
        // Restoring the backup on an empty phone brings the bike with its tyres.
        val (merged, _) = ProfileData.fresh(0).merge(ProfileStore.decode(text))
        assertEquals(tyres, merged.bikes.single().tyres)
    }

    @Test
    fun fittingIsTheLastTyreRecord() {
        val bike = Bike(
            id = "b", name = "Tracer", odometerKm = 21_500,
            maintenanceLog = listOf(
                record("1", MaintenanceTask.TIRES, 8_000, 100),
                record("2", MaintenanceTask.TIRES, 18_000, 300),
                record("3", MaintenanceTask.ENGINE_OIL, 20_000, 400),
            ),
        )
        assertEquals(TyreFitting(300, 18_000, 3_500), bike.tyreFitting())
        // On a day between the two changes, the first set was on.
        assertEquals(TyreFitting(100, 8_000, 13_500), bike.tyreFitting(at = 200))
        assertNull(bike.tyreFitting(at = 50))
        assertNull(Bike(id = "x", name = "New").tyreFitting())
        // An odometer typed lower than the record: no km rather than a negative number.
        assertNull(bike.copy(odometerKm = 17_000).tyreFitting()?.kmSince)
    }

    @Test
    fun tyresOnAnOutingOnlyWhenNotChangedSince() {
        val bike = Bike(
            id = "b", name = "Tracer", tyres = tyres,
            maintenanceLog = listOf(record("1", MaintenanceTask.TIRES, 8_000, 100)),
        )
        assertTrue(bike.tyresValidOn(150))
        assertTrue(bike.tyresValidOn(100))
        // Ridden before the change: the text may name the new tyres, so nothing is shown.
        assertFalse(bike.tyresValidOn(50))
        assertFalse(bike.copy(tyres = "  ").tyresValidOn(150))
        assertTrue(bike.copy(maintenanceLog = emptyList()).tyresValidOn(50))
    }

    @Test
    fun tyresNeverTravelWithASharedRide() {
        val ride = SavedRide(
            id = "r", name = "Stelvio", savedAt = 1, km = 40.0, source = "GPX",
            stops = listOf(SavedStop("Bormio", 46.47, 10.37), SavedStop("Prato", 46.62, 10.59)),
        )
        val d = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0), rides = listOf(ride))
            .saveBike(Bike(id = "b", name = "Tracer", tyres = tyres), default = true)
            .markRidden("r", 1_000)
        val saved = d.rides.single()
        assertEquals("Tracer", saved.riddenWith[1_000])
        val shared = saved.toRide()
        val link = RideLink.encode(shared)
        assertFalse("Michelin" in link)
        assertFalse("Michelin" in RideLink.decode(link).ride.toString())
        assertFalse("Michelin" in GpxExport.write(shared, "ride"))
    }
}
