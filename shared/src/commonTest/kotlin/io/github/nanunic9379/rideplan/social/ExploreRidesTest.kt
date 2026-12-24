package io.github.nanunic9379.rideplan.social

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.SharePreview
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.route.Curves
import io.github.nanunic9379.rideplan.route.RidingMode
import io.github.nanunic9379.rideplan.route.RouteOptions
import io.github.nanunic9379.rideplan.route.Unpaved
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExploreRidesTest {
    private val lecco = LatLon(45.857, 9.397)
    private val bellagio = LatLon(45.986, 9.261)
    private val cortina = LatLon(46.537, 12.136)
    private val bolzano = LatLon(46.498, 11.355)
    private val author = "ab".repeat(32)

    private fun event(
        stops: List<LatLon>,
        id: String = "ride-1",
        pubkey: String = author,
        createdAt: Long = 1_700_000_000,
        title: String = "Lake loop",
        options: RouteOptions? = null,
        eventId: String = "e1",
    ): NostrEvent {
        val ride = Ride(title, emptyList(), stops.mapIndexed { i, p -> Stop("S$i", p) }, Ride.Source.PLANNED)
        val draft = RideEvent.draft(SharePreview.of(ride, emptyList(), trimEnds = false), id, options)
        return NostrEvent(eventId, pubkey, createdAt, draft.kind, draft.tags, draft.content, "")
    }

    private fun parsed(e: NostrEvent) = assertNotNull(ExploreRides.fromEvent(e))

    // --- geohash cells for the bounds

    @Test
    fun cellSizesMatchGeohash() {
        val (w3, h3) = ExploreArea.cellSize(3)
        assertEquals(1.40625, w3, 1e-9)
        assertEquals(1.40625, h3, 1e-9)
        val (w4, h4) = ExploreArea.cellSize(4)
        assertEquals(0.3515625, w4, 1e-9)
        assertEquals(0.17578125, h4, 1e-9)
    }

    @Test
    fun smallAreaOverLeccoUsesFineCells() {
        val bounds = GeoBounds(45.80, 9.33, 45.90, 9.46)
        val q = ExploreArea.query(bounds) as ExploreArea.Query.Cells
        assertEquals(4, q.precision)
        assertTrue(Geohash.encode(lecco, 4) in q.cells)
        assertTrue(q.cells.all { it.length == 4 })
        // Rides with too many fine cells carry only precision-3 ones: those are asked for too.
        assertTrue(Geohash.encode(lecco, 3) in q.parents)
        assertEquals(q.cells.map { it.take(3) }.distinct(), q.parents)
        assertEquals((q.cells + q.parents).distinct(), q.filterCells)
        assertEquals(q.cells.size, q.cells.distinct().size)
    }

    @Test
    fun everyPointOfTheBoundsIsInsideACoveredCell() {
        val bounds = GeoBounds(45.70, 9.10, 46.10, 9.70)
        val q = ExploreArea.query(bounds) as ExploreArea.Query.Cells
        for (lat in listOf(45.70, 45.9, 46.1)) for (lon in listOf(9.10, 9.4, 9.7)) {
            assertTrue(Geohash.encode(LatLon(lat, lon), q.precision) in q.cells, "$lat,$lon in ${q.cells}")
        }
    }

    @Test
    fun largerAreaFallsBackToCoarseCells() {
        // All of Lombardy north of the Po is too many precision-4 cells but a few of precision 3.
        val bounds = GeoBounds(45.4, 8.6, 46.4, 10.6)
        val q = ExploreArea.query(bounds) as ExploreArea.Query.Cells
        assertEquals(3, q.precision)
        assertTrue(Geohash.encode(lecco, 3) in q.cells)
        assertTrue(q.cells.size <= ExploreArea.MAX_CELLS)
        assertTrue(q.parents.isEmpty())
        assertEquals(q.cells, q.filterCells)
    }

    @Test
    fun hugeAreaIsTooWide() {
        assertEquals(ExploreArea.Query.TooWide, ExploreArea.query(GeoBounds(36.0, -10.0, 60.0, 30.0)))
        assertEquals(ExploreArea.Query.TooWide, ExploreArea.query(GeoBounds(-90.0, -180.0, 90.0, 180.0)))
    }

    @Test
    fun boundsCrossingTheAntimeridianAreSplit() {
        val bounds = GeoBounds(-17.0, 179.5, -16.5, -179.5)
        val q = ExploreArea.query(bounds) as ExploreArea.Query.Cells
        assertTrue(Geohash.encode(LatLon(-16.8, 179.9), q.precision) in q.cells)
        assertTrue(Geohash.encode(LatLon(-16.8, -179.9), q.precision) in q.cells)
        assertTrue(bounds.contains(LatLon(-16.8, 179.9)))
        assertTrue(bounds.contains(LatLon(-16.8, -179.9)))
        assertFalse(bounds.contains(LatLon(-16.8, 0.0)))
    }

    @Test
    fun longitudesPastTheEdgeWrap() {
        // The map repeats the world: a view can start west of -180.
        val bounds = GeoBounds(10.0, -181.0, 10.2, -180.6)
        assertTrue(bounds.contains(LatLon(10.1, 179.2)))
        assertNotNull(ExploreArea.cover(bounds, 4, 12))
    }

    @Test
    fun boundsIntersect() {
        val a = GeoBounds(45.0, 9.0, 46.0, 10.0)
        assertTrue(a.intersects(GeoBounds(45.5, 9.5, 47.0, 11.0)))
        assertFalse(a.intersects(GeoBounds(46.5, 9.5, 47.0, 11.0)))
        assertFalse(a.intersects(GeoBounds(45.5, 10.5, 46.0, 11.0)))
    }

    // --- event to ride

    @Test
    fun parsesAPublishedRide() {
        val r = parsed(event(listOf(lecco, bellagio), title = "Lake loop", options = RouteOptions(Curves.MAX)))
        assertEquals("Lake loop", r.title)
        assertEquals(author, r.pubkey)
        assertEquals(RideEvent.KIND, r.address.kind)
        assertEquals("ride-1", r.address.d)
        assertEquals(lecco, r.start)
        assertTrue(r.km > 10.0 && r.km < 30.0, "km=${r.km}")
        assertTrue(r.box.contains(lecco) && r.box.contains(bellagio))
        assertEquals(2, r.ride.stops.size)
    }

    @Test
    fun otherKindsAndBrokenEventsAreIgnored() {
        val good = event(listOf(lecco, bellagio))
        assertNull(ExploreRides.fromEvent(good.copy(kind = 1)))
        assertNull(ExploreRides.fromEvent(good.copy(content = "not a ride link")))
        assertNull(ExploreRides.fromEvent(good.copy(tags = good.tags.filter { it[0] != "d" })))
        assertNull(ExploreRides.fromEvent(good.copy(tags = good.tags.map { if (it[0] == "d") listOf("d", "") else it })))
    }

    @Test
    fun distanceTagWinsOverTheComputedLength() {
        val e = event(listOf(lecco, bellagio))
        val tagged = e.copy(tags = e.tags.map { if (it[0] == "distance") listOf("distance", "123.4") else it })
        assertEquals(123.4, parsed(tagged).km, 1e-9)
        val bad = e.copy(tags = e.tags.map { if (it[0] == "distance") listOf("distance", "abc") else it })
        assertTrue(parsed(bad).km < 50.0)
    }

    // --- dedupe

    @Test
    fun theSameRideFromSeveralRelaysCountsOnce() {
        val e = event(listOf(lecco, bellagio))
        val rides = ExploreRides.dedupe(listOf(parsed(e), parsed(e), parsed(e.copy(id = "e2"))))
        assertEquals(1, rides.size)
    }

    @Test
    fun theNewestVersionOfARideWins() {
        val old = parsed(event(listOf(lecco, bellagio), createdAt = 100, eventId = "old", title = "Old"))
        val new = parsed(event(listOf(lecco, bellagio), createdAt = 200, eventId = "new", title = "New"))
        val kept = ExploreRides.dedupe(listOf(old, new)).single()
        assertEquals("new", kept.eventId)
        assertEquals("new", ExploreRides.dedupe(listOf(new, old)).single().eventId)
    }

    @Test
    fun differentAuthorsWithTheSameRideIdStaySeparate() {
        val a = parsed(event(listOf(lecco, bellagio), pubkey = "aa".repeat(32)))
        val b = parsed(event(listOf(lecco, bellagio), pubkey = "bb".repeat(32)))
        assertEquals(2, ExploreRides.dedupe(listOf(a, b)).size)
    }

    @Test
    fun resultsAreNewestFirstAndCapped() {
        val many = (0 until ExploreRides.MAX_RIDES + 20).map { i ->
            parsed(event(listOf(lecco, bellagio), id = "r$i", createdAt = 1000L + i, eventId = "e$i"))
        }
        val out = ExploreRides.dedupe(many)
        assertEquals(ExploreRides.MAX_RIDES, out.size)
        assertTrue(out.zipWithNext().all { (a, b) -> a.createdAt >= b.createdAt })
    }

    @Test
    fun ridesOutsideTheVisibleAreaAreDropped() {
        val near = parsed(event(listOf(lecco, bellagio), id = "near"))
        val far = parsed(event(listOf(bolzano, cortina), id = "far"))
        val view = GeoBounds(45.7, 9.1, 46.1, 9.7)
        assertEquals(listOf("near"), ExploreRides.inArea(listOf(near, far), view).map { it.address.d })
    }

    // --- filters

    private fun ride(km: Double, options: RouteOptions? = null, stops: List<LatLon> = listOf(lecco, bellagio)): ExploreRide {
        val base = parsed(event(stops, options = options))
        return base.copy(km = km)
    }

    @Test
    fun noFilterKeepsEverything() {
        val list = listOf(ride(40.0), ride(400.0))
        assertEquals(list, ExploreRides.filter(list, ExploreFilter(), ExploreContext()))
        assertFalse(ExploreFilter().active)
    }

    @Test
    fun lengthBandsAreHalfOpen() {
        assertTrue(LengthBand.UP_TO_80.contains(79.9))
        assertFalse(LengthBand.UP_TO_80.contains(80.0))
        assertTrue(LengthBand.FROM_80_TO_150.contains(80.0))
        assertTrue(LengthBand.OVER_300.contains(300.0))
        val list = listOf(ride(40.0), ride(100.0), ride(200.0), ride(500.0))
        val f = ExploreFilter(length = LengthBand.FROM_80_TO_150)
        assertEquals(listOf(100.0), ExploreRides.filter(list, f, ExploreContext()).map { it.km })
    }

    @Test
    fun durationIsAnEstimateFromLengthAndStyle() {
        assertEquals(RideDuration.COUPLE_OF_HOURS, ExploreRides.durationOf(100.0, null))
        assertEquals(RideDuration.HALF_DAY, ExploreRides.durationOf(200.0, null))
        assertEquals(RideDuration.FULL_DAY, ExploreRides.durationOf(350.0, null))
        assertEquals(RideDuration.SEVERAL_DAYS, ExploreRides.durationOf(600.0, null))
        // The same distance takes longer on bendy roads.
        assertEquals(RideDuration.HALF_DAY, ExploreRides.durationOf(140.0, RouteOptions(Curves.MAX)))
        assertEquals(RideDuration.COUPLE_OF_HOURS, ExploreRides.durationOf(140.0, null))
        val list = listOf(ride(100.0), ride(200.0))
        assertEquals(listOf(200.0), ExploreRides.filter(list, ExploreFilter(duration = RideDuration.HALF_DAY), ExploreContext()).map { it.km })
    }

    @Test
    fun styleComesFromTheRouteSwitches() {
        assertNull(ExploreRides.styleOf(null))
        assertEquals(RideStyle.CURVES, ExploreRides.styleOf(RidingMode.CURVY.options))
        assertEquals(RideStyle.QUIET, ExploreRides.styleOf(RidingMode.TOURING.options))
        assertEquals(RideStyle.FAST, ExploreRides.styleOf(RidingMode.FAST.options))
        assertEquals(RideStyle.DIRT, ExploreRides.styleOf(RouteOptions(unpaved = Unpaved.PREFER)))
        assertNull(ExploreRides.styleOf(RidingMode.BALANCED.options))
        val list = listOf(ride(50.0, RidingMode.CURVY.options), ride(50.0, RidingMode.FAST.options), ride(50.0))
        assertEquals(1, ExploreRides.filter(list, ExploreFilter(style = RideStyle.CURVES), ExploreContext()).size)
    }

    @Test
    fun onlyWithPhotosNeedsAPhotoSpotAtAStop() {
        val withPhoto = ride(50.0, stops = listOf(lecco, bellagio))
        val without = ride(50.0, stops = listOf(bolzano, cortina))
        val cells = setOf(Geohash.encode(bellagio, ExploreRides.PHOTO_PRECISION))
        val f = ExploreFilter(onlyPhotos = true)
        val out = ExploreRides.filter(listOf(withPhoto, without), f, ExploreContext(photoCells = cells))
        assertEquals(listOf(withPhoto), out)
        assertTrue(ExploreRides.filter(listOf(withPhoto), f, ExploreContext()).isEmpty())
    }

    @Test
    fun suitsMyBikeHidesRidesBeyondTheRange() {
        val list = listOf(ride(120.0), ride(260.0))
        val f = ExploreFilter(suitsMyBike = true)
        assertEquals(listOf(120.0), ExploreRides.filter(list, f, ExploreContext(bikeRangeKm = 200.0)).map { it.km })
        // Range unknown: nothing can be said, nothing is hidden.
        assertEquals(2, ExploreRides.filter(list, f, ExploreContext(bikeRangeKm = null)).size)
    }

    @Test
    fun filtersCombine() {
        val list = listOf(ride(100.0, RidingMode.CURVY.options), ride(100.0), ride(400.0, RidingMode.CURVY.options))
        val f = ExploreFilter(length = LengthBand.FROM_80_TO_150, style = RideStyle.CURVES)
        assertEquals(1, ExploreRides.filter(list, f, ExploreContext()).size)
        assertTrue(f.active)
    }

    @Test
    fun ageInDays() {
        assertEquals(0, ExploreRides.ageDays(1_000, 1_000 + 3600))
        assertEquals(3, ExploreRides.ageDays(1_000, 1_000 + 3 * 86_400 + 5))
        assertEquals(0, ExploreRides.ageDays(2_000, 1_000))
    }

    @Test
    fun theFilterOfRelaysUsesTheGeohashTag() {
        val q = ExploreArea.query(GeoBounds(45.80, 9.33, 45.90, 9.46)) as ExploreArea.Query.Cells
        val json = NostrFilter(kinds = listOf(RideEvent.KIND), tags = mapOf("g" to q.filterCells), limit = 5).toJson()
        assertTrue(json.contains("\"kinds\":[30455]"))
        assertTrue(json.contains("\"#g\":[\"${q.cells.first()}\""))
    }
}
