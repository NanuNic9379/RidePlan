package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.Profile
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SavedRide
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** #88: short and long variants survive save, link and GPX, and old data still opens. */
class VariantTest {
    private val short = Variant(
        "a1", "Short", 1, 3,
        listOf(Stop("Valley bar", LatLon(46.2, 10.1)), Stop(null, LatLon(46.25, 10.2))),
    )
    private val long = Variant("a2", "Long & high", 0, 2, listOf(Stop("Pass", LatLon(46.4, 10.0))))

    private val ride = Ride(
        "Alps",
        emptyList(),
        listOf(
            Stop("Como", LatLon(45.81, 9.08)),
            Stop("Bormio", LatLon(46.47, 10.37)),
            Stop("Hotel", LatLon(46.5, 10.6), overnight = true),
            Stop("Merano", LatLon(46.67, 11.16)),
        ),
        Ride.Source.PLANNED,
        variants = listOf(short, long),
    )

    private val empty = ProfileData(profile = Profile(id = "me", createdAt = 0L))
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun fieldsOf(link: String): List<String> =
        Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(link.substringAfter('#')).decodeToString().split('\n')

    private fun sameVariants(a: List<Variant>, b: List<Variant>) {
        assertEquals(a.map { it.id }, b.map { it.id })
        a.zip(b).forEach { (x, y) ->
            assertEquals(x.label, y.label)
            assertEquals(x.fromStop, y.fromStop)
            assertEquals(x.toStop, y.toStop)
            assertEquals(x.stops.map { it.name }, y.stops.map { it.name })
            x.stops.zip(y.stops).forEach { (p, q) ->
                assertEquals(p.point.lat, q.point.lat, 1e-5)
                assertEquals(p.point.lon, q.point.lon, 1e-5)
            }
        }
    }

    @Test
    fun saveRoundTrip() {
        sameVariants(ride.variants, SavedRide.from(ride, "x", 1L).toRide().variants)
        val (data, id) = empty.save(ride, null, 5L)
        val back = ProfileStore.decode(ProfileStore.encode(data)).rides.first { it.id == id }.toRide()
        sameVariants(ride.variants, back.variants)
    }

    @Test
    fun oldSavedRidesHaveNoVariants() {
        val old = """{"id":"a","name":"Old","savedAt":1,"km":12.5,"source":"GPX","stops":[{"name":"A","lat":1.0,"lon":2.0},{"name":"B","lat":1.5,"lon":2.5}]}"""
        assertTrue(json.decodeFromString(SavedRide.serializer(), old).toRide().variants.isEmpty())
    }

    @Test
    fun linkRoundTrip() {
        val back = RideLink.decode(RideLink.encode(ride)).ride
        sameVariants(ride.variants, back.variants)
        assertEquals(listOf(false, false, true, false), back.stops.map { it.overnight })
    }

    @Test
    fun rideWithoutVariantsKeepsTheOldLinkShape() {
        val link = RideLink.encode(ride.copy(variants = emptyList()))
        assertTrue(fieldsOf(link).size <= RideLink.VARIANTS_FIELD)
        assertTrue(RideLink.decode(link).ride.variants.isEmpty())
    }

    @Test
    fun olderAppReadsTheFieldsItKnows() {
        val fields = fieldsOf(RideLink.encode(ride))
        assertEquals(RideLink.VARIANTS_FIELD + 1, fields.size)
        // An older app stops before our field: the same link without it is the old link.
        val older = RideLink.PREFIX + Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
            .encode(fields.take(RideLink.VARIANTS_FIELD).joinToString("\n").encodeToByteArray())
        val back = RideLink.decode(older).ride
        assertEquals(4, back.stops.size)
        assertTrue(back.variants.isEmpty())
    }

    @Test
    fun brokenOrOutOfRangeVariantsAreDropped() {
        val sub = "\u001e"
        assertTrue(RideLink.parseVariants("garbage", 4).isEmpty())
        // Rejoins after the last stop; rejoins before it leaves.
        assertTrue(RideLink.parseVariants(listOf("a1", "0", "9", "X", "_p~iF~ps|U", "").joinToString(sub), 4).isEmpty())
        assertTrue(RideLink.parseVariants(listOf("a1", "2", "1", "X", "_p~iF~ps|U", "").joinToString(sub), 4).isEmpty())
        assertEquals(1, RideLink.parseVariants(listOf("a1", "0", "2", "X", "_p~iF~ps|U", "").joinToString(sub), 4).size)
    }

    @Test
    fun atMostThreeVariants() {
        val many = (1..5).map { short.copy(id = "v$it") }
        val r = ride.copy(variants = many)
        assertEquals(3, RideLink.decode(RideLink.encode(r)).ride.variants.size)
        assertEquals(3, SavedRide.from(r, "x", 1L).toRide().variants.size)
        assertEquals(3, Variant.sanitize(many, 4).size)
    }

    @Test
    fun variantsNeverCarryOvernightsOrPlans() {
        val v = short.copy(stops = listOf(Stop("Night", LatLon(46.2, 10.1), overnight = true, plan = StopPlan(note = "x"))))
        val kept = Variant.sanitize(listOf(v), 4).single().stops.single()
        assertEquals(false, kept.overnight)
        assertNull(kept.plan)
    }

    @Test
    fun gpxRoundTrip() {
        val gpx = GpxExport.write(ride, "x")
        assertTrue(gpx.contains("<rideplan:variant"))
        assertTrue(gpx.contains("Alps - Short"))
        val back = RideImport.parse(gpx)
        sameVariants(ride.variants, back.variants)
        // The variants' points are not stops of the main ride.
        assertEquals(ride.stops.map { it.name }, back.stops.map { it.name })
    }

    @Test
    fun gpxWithTrackKeepsVariantsOutOfTheStops() {
        val track = listOf(LatLon(45.81, 9.08), LatLon(46.0, 9.5), LatLon(46.67, 11.16))
        val back = RideImport.parse(GpxExport.write(ride.copy(track = track), "x"))
        sameVariants(ride.variants, back.variants)
        assertEquals(4, back.stops.size)
    }

    @Test
    fun foreignGpxWithPlainRoutesHasNoVariants() {
        val gpx = """<gpx version="1.1"><rte><name>A</name><rtept lat="1" lon="2"/><rtept lat="1.5" lon="2.5"/></rte></gpx>"""
        assertTrue(RideImport.parse(gpx).variants.isEmpty())
    }

    @Test
    fun gpxWithoutVariantsStillOpens() {
        val back = RideImport.parse(GpxExport.write(ride.copy(variants = emptyList()), "x"))
        assertTrue(back.variants.isEmpty())
        assertEquals(4, back.stops.size)
    }

    @Test
    fun privateZoneTakesAVariantOut() {
        val zone = PrivateZone("z", "home", 46.2, 10.1, 500)
        val out = PrivateZones.apply(ride, listOf(zone))
        assertEquals(listOf("a2"), out.variants.map { it.id })
    }

    // ---- Editing the stops keeps the variants on their stops (#88) ----

    /** Main stops 0..3 and one variant leaving at 1 and rejoining at 3. */
    private val one = ride.copy(variants = listOf(short))

    private fun span(r: Ride) = r.variants.map { it.fromStop to it.toStop }

    @Test
    fun insertBeforeInsideAndAfter() {
        assertEquals(listOf(2 to 4), span(one.copy(variants = Variant.afterInsert(one.variants, 0))))
        assertEquals(listOf(2 to 4), span(one.copy(variants = Variant.afterInsert(one.variants, 1))))
        assertEquals(listOf(1 to 4), span(one.copy(variants = Variant.afterInsert(one.variants, 2))))
        assertEquals(listOf(1 to 3), span(one.copy(variants = Variant.afterInsert(one.variants, 4))))
    }

    @Test
    fun addingAStopOnTheMapKeepsTheVariantOnItsStops() {
        val added = one.withStopAdded(LatLon(45.9, 9.2))
        assertEquals(5, added.stops.size)
        val v = added.variants.single()
        assertEquals("Bormio", added.stops[v.fromStop].name)
        assertEquals("Merano", added.stops[v.toStop].name)
    }

    @Test
    fun removeAnAnchorDropsTheVariant() {
        assertTrue(one.withStopRemoved(1).variants.isEmpty())
        assertTrue(one.withStopRemoved(3).variants.isEmpty())
    }

    @Test
    fun removeANonAnchorShifts() {
        assertEquals(listOf(1 to 2), span(one.withStopRemoved(2)))
        assertEquals(listOf(0 to 2), span(one.withStopRemoved(0)))
    }

    @Test
    fun moveAStopInTheOrder() {
        assertEquals(listOf(2 to 3), span(one.withStopReordered(2, 0)))
        assertEquals(listOf(0 to 2), span(one.withStopReordered(0, 3)))
        assertEquals(listOf(1 to 2), span(one.withStopReordered(2, 3)))
        // The leaving anchor goes behind the rejoining one: it no longer makes sense.
        assertTrue(one.withStopReordered(1, 3).variants.isEmpty())
    }

    @Test
    fun draggingAStopOnTheMapKeepsTheVariant() {
        assertEquals(listOf(1 to 3), span(one.withStopMoved(2, LatLon(46.0, 10.5))))
    }

    @Test
    fun privateZoneOnAMainStopShiftsTheVariants() {
        // The hotel (stop 2) is cut out: the short variant (1..3) now rejoins at 2, the long one (0..2) lost its anchor.
        val out = PrivateZones.apply(ride, listOf(PrivateZone("z", "hotel", 46.5, 10.6, 500)))
        assertEquals(3, out.stops.size)
        assertEquals(listOf("a1"), out.variants.map { it.id })
        assertEquals(1 to 2, out.variants.single().let { it.fromStop to it.toStop })
    }

    @Test
    fun privateZoneOnTheStartMergesStopsAndKeepsVariants() {
        // The start is snapped onto Bormio, which is merged with it: both variants follow.
        val out = PrivateZones.apply(ride, listOf(PrivateZone("z", "home", 45.81, 9.08, 500)))
        assertEquals(3, out.stops.size)
        assertEquals(listOf(0 to 2, 0 to 1), out.variants.map { it.fromStop to it.toStop })
    }
}
