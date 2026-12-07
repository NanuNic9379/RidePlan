package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.profile.Profile
import io.github.nanunic9379.rideplan.profile.ProfileData
import io.github.nanunic9379.rideplan.profile.SavedRide
import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.Ride
import io.github.nanunic9379.rideplan.ride.RideSheet
import io.github.nanunic9379.rideplan.ride.RoadMix
import io.github.nanunic9379.rideplan.ride.Stop
import io.github.nanunic9379.rideplan.ride.StopPlan
import io.github.nanunic9379.rideplan.ride.Timetable
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Stop times from the engine's own leg times (#83), toll and unpaved road on the sheet (#85). */
class LegTimesTest {
    // Three stops 50 km apart (about 0.45° of latitude), going north.
    private val a = LatLon(40.0, 16.0)
    private val b = LatLon(40.45, 16.0)
    private val c = LatLon(40.9, 16.0)
    private val region = RoutingRegion("r", listOf(15.0, 39.0, 17.0, 42.0), "r.tar.gz", 1, 3, "x", "2026-11-01", "3.9.2")

    private fun ride(vararg stops: Stop) = Ride("r", emptyList(), stops.toList(), Ride.Source.PLANNED)

    private fun startingAt(ride: Ride, minutes: Int) =
        ride.copy(stops = ride.stops.mapIndexed { i, s -> if (i == 0) s.copy(plan = StopPlan(time = minutes)) else s })

    /** A route response with one leg per pair of "break" stops: [legs] are (km, seconds). */
    private fun response(points: List<LatLon>, vararg legs: Pair<Double, Double>): String {
        val legsJson = legs.mapIndexed { i, (km, s) ->
            val shape = Polyline.encode(listOf(points[i], points[i + 1]), 6).replace("\\", "\\\\")
            """{"shape":"$shape","summary":{"length":$km,"time":$s}}"""
        }
        return """{"trip":{"summary":{"length":${legs.sumOf { it.first }},"time":${legs.sumOf { it.second }}},"legs":[${legsJson.joinToString(",")}]}}"""
    }

    private fun tolls(vararg m: Pair<Double, Double>) = RoadTolls.of(m.map { (f, t) -> TollStretch(f, t) })

    @Test
    fun theEngineLegTimesAreRead() {
        val r = ValhallaRoute.parse(response(listOf(a, b, c), 50.0 to 1800.0, 50.0 to 4500.0))
        assertEquals(listOf(1800.0, 4500.0), r.legSeconds)
        // An older response without per-leg summaries: no leg times, not wrong ones.
        val old = """{"trip":{"summary":{"length":10,"time":600},"legs":[{"shape":"${Polyline.encode(listOf(a, b), 6).replace("\\", "\\\\")}"}]}}"""
        assertTrue(ValhallaRoute.parse(old).legSeconds.isEmpty())
    }

    /** The "done when" of #83: a motorway leg and a pass leg of the same length get different times. */
    @Test
    fun aMotorwayLegAndAPassLegGetDifferentTimes() {
        // 50 km of motorway in 30 min, then 50 km of mountain pass in 75 min.
        val result = ValhallaRoute.parse(response(listOf(a, b, c), 50.0 to 1800.0, 50.0 to 4500.0))
        val routed = ride(Stop("Start", a), Stop("Bar", b), Stop("Finish", c)).routed(result, region)
        assertEquals(listOf(1800.0, 4500.0), routed.route?.legSeconds)
        val t = Timetable.of(startingAt(routed, 8 * 60))
        assertTrue(t.legTimes)
        assertFalse(t.roughSpeed)
        assertEquals(8 * 60 + 30, t.rows[1].arrival)
        assertEquals(8 * 60 + 105, t.rows[2].arrival)
        // The same ride split by distance (before #83): both legs 52.5 minutes.
        val split = Timetable.of(startingAt(routed, 8 * 60), legs = null)
        assertFalse(split.legTimes)
        assertEquals(8 * 60 + 53, split.rows[1].arrival)
        assertEquals(8 * 60 + 105, split.rows[2].arrival)
    }

    @Test
    fun aPassThroughPointSharesItsLegByDistance() {
        // The engine has one leg from a to c: the dragged point b is a "through" location.
        val stops = listOf(Stop("Start", a), Stop(null, b, Stop.Kind.VIA), Stop("Finish", c))
        assertEquals(listOf(0, 2), ValhallaRoute.breaks(stops))
        val legs = Timetable.stopLegSeconds(stops, listOf(a, b, c), listOf(6000.0))
        assertNotNull(legs)
        assertEquals(3000.0, legs[0], 1.0)
        assertEquals(3000.0, legs[1], 1.0)
        // Legs that do not match the stops: no leg times at all.
        assertNull(Timetable.stopLegSeconds(stops, listOf(a, b, c), listOf(3000.0, 3000.0)))
        assertNull(Timetable.stopLegSeconds(stops, listOf(a, b, c), emptyList()))
    }

    @Test
    fun legTimesThatDoNotMatchTheStopsFallBackToDistance() {
        val r = ride(Stop("Start", a, plan = StopPlan(time = 600)), Stop("Bar", b), Stop("Finish", c))
        val t = Timetable.of(r, km = 100.0, seconds = 6000.0, legs = listOf(1000.0))
        assertFalse(t.legTimes)
        assertEquals(650, t.rows[1].arrival)
        // A ride without a computed route keeps the rough speed.
        assertTrue(Timetable.of(r, km = 100.0, seconds = null, legs = null).roughSpeed)
    }

    @Test
    fun aHiddenJunctionDoesNotSplitALeg() {
        val p = (0..6).map { LatLon(45.0 + it * 0.01, 9.0) }
        val first = ValhallaRoute.Result(p.subList(0, 4), 3.0, 300.0, legSeconds = listOf(100.0, 200.0), tolls = tolls(0.0 to 1000.0), roadsWalked = true)
        val second = ValhallaRoute.Result(p.subList(3, 7), 3.0, 400.0, legSeconds = listOf(150.0, 250.0), tolls = tolls(0.0 to 500.0), roadsWalked = true)
        val joined = CrossArea.join(listOf(first, second), listOf(AreaLeg("it", 0, 1, after = p[3]), AreaLeg("alps", 2, 3, before = p[3])))
        assertEquals(listOf(100.0, 350.0, 250.0), joined.legSeconds)
        assertEquals(1500.0, joined.tolls.tollM, 1.0)
        assertTrue(joined.roadsWalked)
        // The area changes at a stop of the ride: two legs, nothing merged.
        val atStop = CrossArea.join(listOf(first, second), listOf(AreaLeg("it", 0, 2), AreaLeg("alps", 2, 4)))
        assertEquals(listOf(100.0, 200.0, 150.0, 250.0), atStop.legSeconds)
        // One part was not walked: its roads are unknown, so the whole ride's are.
        assertFalse(CrossArea.join(listOf(first, second.copy(roadsWalked = false)), listOf(AreaLeg("it", 0, 2), AreaLeg("alps", 2, 4))).roadsWalked)
        // One part without leg times: none at all.
        assertTrue(CrossArea.join(listOf(first, second.copy(legSeconds = emptyList())), listOf(AreaLeg("it", 0, 2), AreaLeg("alps", 2, 4))).legSeconds.isEmpty())
    }

    @Test
    fun tollAndUnpavedFollowTheRoute() {
        val surfaces = RoadSurfaces.of(listOf(RoughStretch(1000.0, 4000.0, Rough.GRAVEL)))
        val result = ValhallaRoute.Result(listOf(a, b, c), 100.0, 6000.0, surfaces = surfaces, tolls = tolls(10_000.0 to 44_000.0), roadsWalked = true)
        val info = ride(Stop("Start", a), Stop("Finish", c)).routed(result, region).route
        assertNotNull(info)
        assertEquals(34.0, info.tollKm!!, 0.001)
        assertEquals(3.0, info.unpavedKm!!, 0.001)
        // Walked, nothing found: zero, which is true.
        val clean = ride(Stop("Start", a), Stop("Finish", c)).routed(ValhallaRoute.Result(listOf(a, c), 100.0, 6000.0, roadsWalked = true), region).route
        assertEquals(0.0, clean?.tollKm)
        // Not walked: both unknown, never "0 km".
        val unwalked = ride(Stop("Start", a), Stop("Finish", c)).routed(result.copy(roadsWalked = false), region).route
        assertNull(unwalked?.tollKm)
        assertNull(unwalked?.unpavedKm)
        assertFalse(RoadAttributes.NONE.walked)
    }

    @Test
    fun percentForTheRider() {
        assertEquals("3", RoadMix.percentText(3.0, 100.0))
        assertEquals("<1", RoadMix.percentText(0.3, 100.0))
        assertEquals("0", RoadMix.percentText(0.0, 100.0))
        assertEquals("0", RoadMix.percentText(1.0, 0.0))
        assertEquals("100", RoadMix.percentText(101.0, 100.0))
    }

    private val labels = RideSheet.Labels(
        title = { "" },
        distance = { k -> "${k.toInt()} km" },
        duration = { s -> "${(s / 60).toInt()} min" },
        totals = { r, t -> "riding $r, total $t" },
        purpose = { it.code },
        pause = { "$it min stop" },
        stop = { "Stop $it" },
        privatePlace = "Private place",
        start = "Start",
        finish = "Finish",
        approx = "~",
        late = "(late)",
        updated = { it },
        toll = { d -> "Toll roads $d" },
        unpaved = { d, p -> "Unpaved $d ($p%)" },
    )

    /** The "done when" of #85: the sheet and its shared text say the toll km and the unpaved share. */
    @Test
    fun theSheetSaysTollAndUnpaved() {
        val r = ride(Stop("Start", a), Stop("Finish", c))
        val text = RideSheet.text(r, "R", labels, km = 100.0, seconds = 6000.0, tollKm = 34.0, unpavedKm = 3.0)
        assertTrue("Toll roads 34 km · Unpaved 3 km (3%)" in text.lines(), text)
        assertEquals("Toll roads 34 km · Unpaved 3 km (3%)", RideSheet.roadsLine(labels, 100.0, 34.0, 3.0))
        // A ride without the data (GPX, saved before #85, or the switch off): no line.
        val old = RideSheet.text(r, "R", labels, km = 100.0, seconds = 6000.0)
        assertFalse("Toll" in old || "Unpaved" in old, old)
        assertNull(RideSheet.roadsLine(labels, 100.0, null, null))
    }

    @Test
    fun savedRidesKeepTheDataAndOlderFilesStillOpen() {
        val result = ValhallaRoute.Result(
            listOf(a, b, c), 100.0, 6300.0, legSeconds = listOf(1800.0, 4500.0),
            surfaces = RoadSurfaces.of(listOf(RoughStretch(0.0, 3000.0, Rough.DIRT))), tolls = tolls(0.0 to 34_000.0), roadsWalked = true,
        )
        val routed = ride(Stop("Start", a), Stop("Bar", b), Stop("Finish", c)).routed(result, region)
        val saved = SavedRide.from(routed, "id", 1)
        assertEquals(listOf(1800.0, 4500.0), saved.legSeconds)
        assertEquals(34.0, saved.tollKm!!, 0.001)
        assertEquals(3.0, saved.unpavedKm!!, 0.001)
        // The saved ride sheet uses the leg times without the route.
        assertTrue(Timetable.of(saved.toRide(), saved.km, saved.seconds?.toDouble(), saved.legSeconds).legTimes)
        // Saved again after reopening, not routed again: the data stays.
        val (data, id) = ProfileData(profile = Profile(id = "me", createdAt = 0L)).save(routed, null, 1)
        val (again, _) = data.save(data.rides.single().toRide(), id, 2)
        assertEquals(listOf(1800.0, 4500.0), again.rides.single().legSeconds)
        assertEquals(34.0, again.rides.single().tollKm!!, 0.001)
        // A ride saved before #83/#85 has none of the fields.
        val json = Json { ignoreUnknownKeys = true }
        val older = json.decodeFromString(SavedRide.serializer(), """{"id":"x","name":null,"savedAt":1,"km":10.0,"source":"PLANNED","stops":[]}""")
        assertNull(older.legSeconds)
        assertNull(older.tollKm)
        assertNull(older.unpavedKm)
    }
}
