package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.profile.Profile
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.ProfileStore
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.route.AvoidedRoad
import io.github.nanunic9379.rideplan.route.Curves
import io.github.nanunic9379.rideplan.route.RoadNotesAlong
import io.github.nanunic9379.rideplan.route.RouteOptions
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** #79: the ride day and the roads to avoid stay with the ride, in the file, the link, the QR and the GPX. */
class RideDateAvoidTest {
    /** 2026-11-29, a Sunday. */
    private val sunday = 20_786

    private val stelvio = AvoidedRoad("way/123", "Passo dello Stelvio", RoadNotesAlong.square(LatLon(46.5286, 10.4531), RoadNotesAlong.AVOID_HALF_M))
    private val gavia = AvoidedRoad("way/456", null, RoadNotesAlong.square(LatLon(46.3437, 10.4876), RoadNotesAlong.AVOID_HALF_M))

    private val ride = Ride(
        "Alps", emptyList(),
        listOf(Stop("Bormio", LatLon(46.47, 10.37)), Stop("Merano", LatLon(46.67, 11.16))),
        Ride.Source.PLANNED,
        date = sunday,
        avoid = listOf(stelvio, gavia),
    )

    private val empty = ProfileData(profile = Profile(id = "me", createdAt = 0L))

    private fun close(a: List<LatLon>, b: List<LatLon>) =
        a.size == b.size && a.zip(b).all { (p, q) -> distanceKm(p, q) < 0.002 }

    private fun sameRoads(sent: List<AvoidedRoad>, got: List<AvoidedRoad>) {
        assertEquals(sent.map { it.id to it.name }, got.map { it.id to it.name })
        assertTrue(sent.zip(got).all { (a, b) -> close(a.area, b.area) })
    }

    private fun fields(link: String): List<String> =
        Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(link.substringAfter('#')).decodeToString().split('\n')

    private fun linkOf(fields: List<String>) =
        RideLink.PREFIX + Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(fields.joinToString("\n").encodeToByteArray())

    // ---- The day ----

    @Test
    fun dayAsText() {
        assertEquals("2026-11-29", RideDate.iso(sunday))
        assertEquals(sunday, RideDate.parse("2026-11-29"))
        assertEquals(7, RideDate.weekday(sunday))
        assertEquals(4, RideDate.weekday(0)) // 1970-01-01 was a Thursday.
        for (bad in listOf("", "2026-02-30", "2026-13-01", "26-11-29", "2026-11-29T10:00", "1900-01-01", "abc")) {
            assertNull(RideDate.parse(bad), bad)
        }
    }

    // ---- Link and QR ----

    @Test
    fun linkCarriesDayAndAvoidedRoads() {
        val back = RideLink.decode(RideLink.encode(ride, RouteOptions(Curves.MORE))).ride
        assertEquals(sunday, back.date)
        sameRoads(ride.avoid, back.avoid)
        // Only the day: no clock time travels with it.
        assertEquals("2026-11-29", fields(RideLink.encode(ride))[RideLink.DATE_FIELD])
    }

    @Test
    fun linkWithoutThemStaysAsBefore() {
        val plain = ride.copy(date = null, avoid = emptyList())
        val link = RideLink.encode(plain)
        // Nothing is added at the end: the link is as long as before #79.
        assertTrue(fields(link).size <= RideLink.GROUP_FIELD)
        val back = RideLink.decode(link).ride
        assertNull(back.date)
        assertTrue(back.avoid.isEmpty())
    }

    @Test
    fun oldAppsStillReadTheFirstFields() {
        val f = fields(RideLink.encode(ride))
        assertEquals(RideLink.AVOID_FIELD + 1, f.size)
        // An older app reads what it knows and ignores the rest.
        val older = RideLink.decode(linkOf(f.take(RideLink.GROUP_FIELD + 1))).ride
        assertEquals(ride.stops.map { it.name }, older.stops.map { it.name })
        assertNull(older.date)
        assertTrue(older.avoid.isEmpty())
    }

    @Test
    fun brokenFieldsAreIgnored() {
        val f = fields(RideLink.encode(ride)).toMutableList()
        f[RideLink.DATE_FIELD] = "2026-02-31"
        f[RideLink.AVOID_FIELD] = "way/1\u001ename\u001e!!" + "\u001f" + "\u001e\u001e" + "\u001f" + RideLink.avoidCode(listOf(stelvio))
        val back = RideLink.decode(linkOf(f)).ride
        assertNull(back.date)
        sameRoads(listOf(stelvio), back.avoid)
    }

    @Test
    fun bigZoneIsSimplifiedForTheQr() {
        val ring = (0..200).map { i ->
            val a = i * 2 * kotlin.math.PI / 200
            LatLon(45.0 + 0.01 * kotlin.math.sin(a), 9.0 + 0.01 * kotlin.math.cos(a))
        }
        val back = RideLink.parseAvoid(RideLink.avoidCode(listOf(AvoidedRoad("ztl/1", "Centro", ring))))
        assertEquals(1, back.size)
        assertTrue(back[0].area.size in 3..RideLink.MAX_AVOID_POINTS)
    }

    // ---- GPX ----

    @Test
    fun gpxCarriesDayAndAvoidedRoads() {
        val gpx = GpxExport.write(ride, "x")
        assertTrue("<rideplan:ride date=\"2026-11-29\"/>" in gpx)
        val back = RideImport.parse(gpx)
        assertEquals(sunday, back.date)
        sameRoads(ride.avoid, back.avoid)
    }

    @Test
    fun gpxWithoutThem() {
        val gpx = GpxExport.write(ride.copy(date = null, avoid = emptyList()), "x")
        assertTrue("rideplan:ride" !in gpx && "rideplan:avoid" !in gpx)
        val back = RideImport.parse(gpx)
        assertNull(back.date)
        assertTrue(back.avoid.isEmpty())
    }

    // ---- Saved on the phone ----

    @Test
    fun savedAndReopened() {
        val back = SavedRide.from(ride, "x", 1L).toRide()
        assertEquals(sunday, back.date)
        assertEquals(ride.avoid, back.avoid)
    }

    @Test
    fun throughTheProfileFile() {
        val (data, id) = empty.save(ride, null, 5L)
        val back = ProfileStore.decode(ProfileStore.encode(data)).rides.first { it.id == id }.toRide()
        assertEquals(sunday, back.date)
        assertEquals(ride.avoid, back.avoid)
    }

    @Test
    fun olderFilesStillOpen() {
        val (data, id) = empty.save(ride.copy(date = null, avoid = emptyList()), null, 5L)
        val text = ProfileStore.encode(data).replace(",\"avoid\":[]", "")
        assertTrue("\"avoid\"" !in text)
        val back = ProfileStore.decode(text).rides.first { it.id == id }
        assertTrue(back.avoid.isEmpty())
        assertNull(back.date)
    }

    @Test
    fun resavingKeepsDayAndForecast() {
        val (data, id) = empty.save(ride, null, 5L)
        val forecast = RideForecast(fetchedAt = 5L, date = sunday, key = "k", stops = emptyList())
        val withForecast = data.setForecast(id, forecast)
        val (again, _) = withForecast.save(withForecast.rides.first().toRide(), id, 6L)
        val saved = again.rides.first { it.id == id }
        assertEquals(sunday, saved.date)
        assertEquals(forecast, saved.forecast)
    }

    @Test
    fun aNewDayOrRoadIsANewVersion() {
        val (data, id) = empty.save(ride, null, 5L)
        val first = data.rides.first().version!!.number
        // Opened again later: a change is a new version for the group.
        val opened = data.opened(id, 10L)
        val moved = opened.setRideDate(id, sunday + 7, 11L).rides.first { it.id == id }
        assertEquals(sunday + 7, moved.date)
        assertEquals(first + 1, moved.version!!.number)
        // The same day again changes nothing.
        val same = opened.setRideDate(id, sunday, 11L).rides.first { it.id == id }
        assertEquals(first, same.version!!.number)
        // Allowing the avoided pass again, from the map.
        val (allowed, _) = opened.save(opened.rides.first().toRide().copy(avoid = listOf(gavia)), id, 12L)
        assertEquals(first + 1, allowed.rides.first { it.id == id }.version!!.number)
    }

    @Test
    fun newerVersionFromAnOlderAppKeepsTheDay() {
        val (data, id) = empty.save(ride, null, 5L)
        val v = data.rides.first().version!!
        val newer = ride.copy(date = null, version = v.copy(number = v.number + 1, updatedAt = 50L))
        val (got, gotId) = data.receive(newer, 60L)
        assertEquals(id, gotId)
        assertEquals(sunday, got.rides.first { it.id == id }.date)
    }

    @Test
    fun receivedByQrShowsTheSameDay() {
        val sent = RideLink.encode(SharePreview.of(ride, emptyList(), trimEnds = false).ride)
        val (got, id) = empty.receive(RideLink.decode(sent).ride, 7L)
        assertEquals(sunday, got.rides.first { it.id == id }.toRide().date)
    }

    // ---- Privacy and the ride sheet ----

    @Test
    fun avoidedRoadInAPrivateZoneStaysHome() {
        val zone = PrivateZone("z", "Home", 46.5286, 10.4531, 500)
        val out = SharePreview.of(ride, listOf(zone), trimEnds = false).ride
        assertEquals(listOf(gavia), out.avoid)
        assertEquals(sunday, out.date)
    }

    @Test
    fun sheetTextHasDayAndAvoidedRoads() {
        val labels = RideSheet.Labels(
            title = { "" },
            distance = { k -> "${k.toInt()} km" },
            duration = { s -> "${(s / 60).toInt()} min" },
            totals = { r, t -> "riding $r, total $t" },
            purpose = { it.code },
            pause = { "$it min" },
            stop = { "Stop $it" },
            privatePlace = "Private place",
            start = "Start",
            finish = "Finish",
            approx = "~",
            late = "(late)",
            updated = { it },
            avoiding = { "The route avoids $it." },
            unnamedRoad = "A road on this ride",
        )
        val text = RideSheet.text(ride, "Alps", labels, km = 100.0, seconds = 7200.0, day = "Sunday, Nov 29, 2026")
        val lines = text.lines()
        assertEquals("Sunday, Nov 29, 2026", lines[1])
        assertTrue("The route avoids Passo dello Stelvio." in lines)
        assertTrue("The route avoids A road on this ride." in lines)
        val zone = PrivateZone("z", "Home", 46.5286, 10.4531, 500)
        assertTrue("Stelvio" !in RideSheet.text(ride, "Alps", labels, zones = listOf(zone)))
    }

    @Test
    fun twoWaysIntoOneZoneAreBothKept() {
        val west = AvoidedRoad("ztl/1", "Centro", listOf(LatLon(45.0, 9.0), LatLon(45.0, 9.001), LatLon(45.001, 9.001), LatLon(45.0, 9.0)))
        val north = AvoidedRoad("ztl/1", "Centro", listOf(LatLon(45.01, 9.0), LatLon(45.01, 9.001), LatLon(45.011, 9.001), LatLon(45.01, 9.0)))
        assertEquals(listOf(west, north), RideLink.parseAvoid(RideLink.avoidCode(listOf(west, north, west))))
    }
}
