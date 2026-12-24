package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.ride.GpxExport
import io.github.nanunic9379.rideplan.ride.RideLink
import io.github.nanunic9379.rideplan.ride.SharePreview
import io.github.nanunic9379.rideplan.social.RideEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Road surface (#296 D1) and the bike by id (#296 D2) of each outing. */
class OutingContextTest {
    private fun ride(id: String = "a") = SavedRide(
        id = id, name = "Passo $id", savedAt = 1, km = 80.0, source = "GPX",
        stops = listOf(SavedStop("Bormio", 46.47, 10.37), SavedStop("Prato", 46.62, 10.59)),
    )

    private fun data(vararg bikes: Bike) = ProfileData(
        version = ProfileData.CURRENT_VERSION,
        profile = Profile(id = "p", createdAt = 0),
        rides = listOf(ride()),
        bikes = bikes.toList(),
        defaultBikeId = bikes.firstOrNull()?.id,
    )

    private val tracer = Bike("b1", "Tracer 7")

    @Test
    fun anOutingWithoutSurfaceIsNotSpecified() {
        val d = data().markRidden("a", 100)
        assertNull(d.rides.single().surface(100))
        assertNull(RideStats.outings(d).single().surface)
        assertTrue(d.rides.single().riddenSurface.isEmpty())
    }

    @Test
    fun surfaceIsSavedAndEditableLater() {
        var d = data().markRidden("a", 100, surface = RoadSurface.WET).markRidden("a", 200)
        assertEquals(RoadSurface.WET, d.rides.single().surface(100))
        assertNull(d.rides.single().surface(200))
        d = d.setOutingSurface("a", 200, RoadSurface.MIXED)
        assertEquals(RoadSurface.MIXED, RideStats.outings(d).first { it.day == 200L }.surface)
        // Back to "Not specified": nothing is kept.
        d = d.setOutingSurface("a", 100, null)
        assertEquals(mapOf(200L to "MIXED"), d.rides.single().riddenSurface)
        // Not an outing of that ride: nothing changes.
        assertEquals(d, d.setOutingSurface("a", 300, RoadSurface.DRY))
    }

    @Test
    fun undoAndRestoreKeepSurfaceAndBike() {
        val marked = data(tracer).markRidden("a", 100, "Tracer 7", "rain", bikeId = "b1", surface = RoadSurface.DAMP)
        val undone = marked.undoRidden("a").rides.single()
        assertTrue(undone.riddenSurface.isEmpty())
        assertTrue(undone.riddenBikeIds.isEmpty())
        val saved = marked.rides.single()
        val restored = marked.undoRidden("a")
            .restoreRidden("a", 100, saved.riddenWith[100], saved.riddenNotes[100], bikeId = saved.riddenBikeIds[100], surface = saved.surface(100))
        assertEquals(marked.rides.single(), restored.rides.single())
    }

    @Test
    fun surfaceAndBikeIdGoInTheBackup() {
        val d = data(tracer).markRidden("a", 100, surface = RoadSurface.DRY)
        val back = ProfileStore.decode(ProfileStore.encode(d))
        assertEquals(RoadSurface.DRY, back.rides.single().surface(100))
        assertEquals("b1", back.rides.single().riddenBikeIds[100])
        // Restoring a backup on another phone adds them up like the other outing details.
        val (merged, _) = data(tracer).merge(back)
        assertEquals(RoadSurface.DRY, merged.rides.single().surface(100))
        assertEquals("b1", merged.rides.single().riddenBikeIds[100])
    }

    @Test
    fun anUnknownSurfaceFromANewerVersionReadsAsNotSpecified() {
        val r = ride().copy(ridden = listOf(100), riddenSurface = mapOf(100L to "ICY"))
        assertNull(r.surface(100))
    }

    @Test
    fun surfaceNeverGoesIntoASharedRide() {
        val plain = ride().copy(ridden = listOf(100), riddenWith = mapOf(100L to "Tracer 7"))
        val withContext = plain.copy(
            riddenSurface = mapOf(100L to RoadSurface.WET.name),
            riddenBikeIds = mapOf(100L to "b1"),
        )
        // Every way out of the phone starts from toRide(): the surface is not part of a Ride.
        assertEquals(plain.toRide(), withContext.toRide())
        val ride = withContext.toRide()
        // Link and QR code.
        assertEquals(RideLink.encode(plain.toRide()), RideLink.encode(ride))
        // Nostr (#7).
        val event = RideEvent.draft(SharePreview.of(ride, emptyList(), trimEnds = false), "a", null).toUnsignedJson(1_700_000_000)
        assertEquals(RideEvent.draft(SharePreview.of(plain.toRide(), emptyList(), trimEnds = false), "a", null).toUnsignedJson(1_700_000_000), event)
        assertFalse("WET" in event, event)
        assertFalse("Surface" in event || "surface" in event, event)
        // GPX file and "Export all rides".
        val gpx = GpxExport.write(ride, "Ride")
        assertEquals(GpxExport.write(plain.toRide(), "Ride"), gpx)
        assertFalse("WET" in gpx)
        assertFalse("WET" in RideExport.files(listOf(withContext), emptyList(), null) { "Ride" }.single().second)
    }

    /** A file written before the bike was linked by id: outings carry only the bike's name. */
    private val oldJson = """
        {"version":2,"profile":{"id":"abc","name":"Nico","bike":"Tracer 7","welcomed":true,"createdAt":1000},
         "bikes":[{"id":"b1","name":"Tracer 7"}],"defaultBikeId":"b1",
         "rides":[{"id":"r1","name":"Stelvio","savedAt":5,"km":47.0,"source":"GPX",
                   "stops":[{"name":"Bormio","lat":46.47,"lon":10.37},{"name":"Prato","lat":46.62,"lon":10.59}],
                   "ridden":[100,200],"riddenWith":{"100":"Tracer 7","200":"Old Vespa"},"riddenNotes":{"100":"fog"}}]}
    """.trimIndent()

    @Test
    fun anOldFileStillOpensAndItsOutingsShowTheirBikeByName() {
        val d = ProfileStore.decode(oldJson)
        val r = d.rides.single()
        assertTrue(r.riddenBikeIds.isEmpty())
        assertTrue(r.riddenSurface.isEmpty())
        assertEquals("Tracer 7", r.bikeName(100, d.bikes))
        // A bike that is not in the garage any more still shows by its name.
        assertEquals("Old Vespa", r.bikeName(200, d.bikes))
        assertEquals(listOf("Old Vespa", "Tracer 7"), RideStats.outings(d).map { it.bike })
        assertEquals(listOf("Tracer 7", "Old Vespa"), RideFilter.bikes(d))
        assertEquals(listOf("r1"), RideFilter.apply(d.rides, RideQuery(bike = "old vespa"), d.bikes).map { it.id })
        // And it is written back with the new fields, read again the same.
        assertEquals(d, ProfileStore.decode(ProfileStore.encode(d)))
    }

    @Test
    fun aRenamedBikeShowsItsCurrentNameOnOldOutings() {
        var d = data(tracer).markRidden("a", 100, "Tracer 7", bikeId = "b1")
        d = d.saveBike(tracer.copy(name = "Tracer 9 GT"), default = true)
        val r = d.rides.single()
        // The name of the day stays as a fallback; the garage gives the current one.
        assertEquals("Tracer 7", r.riddenWith[100])
        assertEquals("Tracer 9 GT", r.bikeName(100, d.bikes))
        assertEquals("Tracer 9 GT", RideStats.outings(d).single().bike)
        // Filtering by bike follows the rename: only the new name is offered, and it finds the outing.
        assertEquals(listOf("Tracer 9 GT"), RideFilter.bikes(d))
        assertEquals(listOf("a"), RideFilter.apply(d.rides, RideQuery(bike = "Tracer 9 GT"), d.bikes).map { it.id })
        assertTrue(RideFilter.apply(d.rides, RideQuery(bike = "Tracer 7"), d.bikes).isEmpty())
        // Deleted from the garage: the outing falls back to the name it was saved with.
        val deleted = d.deleteBike("b1")
        assertEquals("Tracer 7", deleted.rides.single().bikeName(100, deleted.bikes))
    }

    @Test
    fun markingByNameLinksTheGarageBike() {
        val d = data(tracer, Bike("b2", "SH 125")).markRidden("a", 100, "SH 125")
        assertEquals("b2", d.rides.single().riddenBikeIds[100])
        // The default bike, as "I rode it" on a chosen day does.
        assertEquals("b1", data(tracer).markRidden("a", 200).rides.single().riddenBikeIds[200])
        // A name not in the garage, or two bikes with the same name: only the name is kept.
        assertTrue(data(tracer).markRidden("a", 100, "Borrowed").rides.single().riddenBikeIds.isEmpty())
        val twins = data(tracer, Bike("b3", "Tracer 7")).markRidden("a", 100, "Tracer 7")
        assertTrue(twins.rides.single().riddenBikeIds.isEmpty())
        // An explicit id wins over the name.
        assertEquals("b3", data(tracer, Bike("b3", "Tracer 7")).markRidden("a", 100, "Tracer 7", bikeId = "b3").rides.single().riddenBikeIds[100])
    }
}
