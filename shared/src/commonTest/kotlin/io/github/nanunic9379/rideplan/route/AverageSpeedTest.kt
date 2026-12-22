package io.github.nanunic9379.rideplan.route

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.distanceKm
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AverageSpeedTest {
    /** A straight motorway along latitude 45, one point every 0.001 degrees of longitude (about 79 m). */
    private val line = (0..300).map { LatLon(45.0, 9.0 + it * 0.001) }
    private val italy: (LatLon) -> String? = { "IT" }
    private fun at(lon: Double, lat: Double = 45.0001) = LatLon(lat, lon)

    private val section = AverageSpeedSection("r10", from = at(9.05), to = at(9.15), maxspeedKmh = 130)

    @Test
    fun readsTheSectionsOfTheFileAndSkipsBrokenOnes() {
        val notes = RoadNotes.parse(
            """{"format":1,"osmDate":"x","closures":[],"cameras":[],"averageSpeed":[
              {"id":"r10","from":[9.05,45.0],"to":[9.15,45.0],"maxspeed":"130"},
              {"id":"r11","from":[9.05,45.0],"to":[9.15,45.0]},
              {"id":"r12","from":[9.05],"to":[9.15,45.0]}]}""",
        )
        val sections = assertNotNull(notes.averageSpeed)
        assertEquals(listOf("r10", "r11"), sections.map { it.id })
        assertEquals(130, sections[0].maxspeedKmh)
        assertNull(sections[1].maxspeedKmh)
        assertEquals(LatLon(45.0, 9.05), sections[0].from)
    }

    @Test
    fun aFileWithoutTheKeyKnowsNothingAboutThem() {
        assertNull(RoadNotes.parse("""{"format":1,"osmDate":"x","closures":[],"cameras":[]}""").averageSpeed)
    }

    @Test
    fun findsTheSectionOnTheRideBetweenTheTwoGantries() {
        val found = AverageSpeedAlong.onRide(line, listOf(section), countryOf = italy).single()
        assertEquals(130, found.limit)
        assertEquals(3.9, found.fromKm, 0.1)
        assertEquals(11.8, found.toKm, 0.1)
        assertEquals(section.from, found.stretch.first())
        assertEquals(section.to, found.stretch.last())
        assertTrue(found.stretch.size > 50)
    }

    @Test
    fun ridingTheOtherWayIsAnotherCarriageway() {
        assertTrue(AverageSpeedAlong.onRide(line.reversed(), listOf(section), countryOf = italy).isEmpty())
    }

    @Test
    fun gantriesOffTheRideAreNotOnIt() {
        val far = section.copy(from = at(9.05, 45.01), to = at(9.15, 45.01))
        assertTrue(AverageSpeedAlong.onRide(line, listOf(far), countryOf = italy).isEmpty())
        // Only one of the two gantries on the ride: not a section of this ride.
        val half = section.copy(to = at(9.15, 45.01))
        assertTrue(AverageSpeedAlong.onRide(line, listOf(half), countryOf = italy).isEmpty())
    }

    @Test
    fun onlyWhereSpeedWarningsAreAllowed() {
        assertTrue(AverageSpeedAlong.onRide(line, listOf(section), countryOf = { "CH" }).isEmpty())
        assertTrue(AverageSpeedAlong.onRide(line, listOf(section), countryOf = { null }).isEmpty())
    }

    @Test
    fun theRideKmFollowTheTotalLengthGiven() {
        val found = AverageSpeedAlong.onRide(line, listOf(section), totalKm = 50.0, countryOf = italy).single()
        assertEquals(50.0 / line.zipWithNext { a, b -> distanceKm(a, b) }.sum() * 3.9, found.fromKm, 0.3)
    }

    private fun onRide(from: Double, to: Double) =
        AverageSpeedOnRide(section, from, to, listOf(section.from, section.to))

    @Test
    fun watchSaysTheStartOnceAndThenTheEnd() {
        val watch = AverageSpeedWatch(listOf(onRide(10.0, 15.0)))
        assertNull(watch.update(8_000.0))
        val first = assertNotNull(watch.update(9_600.0))
        assertTrue(!first.inside && first.announce)
        assertEquals(400.0, first.distanceM, 0.01)
        assertTrue(!assertNotNull(watch.update(9_800.0)).announce)
        // Inside, far from the end: shown, not said.
        val inside = assertNotNull(watch.update(11_000.0))
        assertTrue(inside.inside && !inside.announce)
        assertEquals(4_000.0, inside.distanceM, 0.01)
        val end = assertNotNull(watch.update(14_600.0))
        assertTrue(end.inside && end.announce)
        assertEquals(400.0, end.distanceM, 0.01)
        assertTrue(!assertNotNull(watch.update(14_800.0)).announce)
        // Just past the end the GPS may lag: still shown; later nothing.
        assertEquals(0.0, assertNotNull(watch.update(15_005.0)).distanceM, 0.01)
        assertNull(watch.update(15_100.0))
    }

    @Test
    fun watchDoesNotSayTheEndRightAfterTheStartOfAShortSection() {
        val watch = AverageSpeedWatch(listOf(onRide(10.0, 10.4)))
        assertTrue(assertNotNull(watch.update(9_700.0)).announce)
        val inside = assertNotNull(watch.update(10_050.0))
        assertTrue(inside.inside && !inside.announce)
        assertTrue(assertNotNull(watch.update(10_250.0)).announce)
    }

    @Test
    fun watchPicksTheNextSectionOfSeveral() {
        val watch = AverageSpeedWatch(listOf(onRide(30.0, 32.0), onRide(10.0, 12.0)))
        assertEquals(10.0, assertNotNull(watch.update(9_700.0)).section.fromKm, 0.0)
        assertNull(watch.update(15_000.0))
        assertEquals(30.0, assertNotNull(watch.update(29_800.0)).section.fromKm, 0.0)
    }
}
