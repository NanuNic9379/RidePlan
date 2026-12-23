package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.RouteInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DayTownsTest {
    private fun at(km: Double, off: Double = 0.0) = LatLon(off / KM_PER_DEG, 10.0 + km / KM_PER_DEG)

    private fun ride(km: Double, hours: Double, stopsKm: List<Double> = listOf(0.0, km)) = Ride(
        name = "Modugno - Albino",
        track = (0..(km / 5).toInt()).map { at(it * 5.0) } + at(km),
        stops = stopsKm.mapIndexed { i, k -> Stop("S$i", at(k), Stop.Kind.STOP) },
        source = Ride.Source.PLANNED,
        route = RouteInfo(km, hours * 3600, "it", "2026-12-01", "valhalla"),
    )

    private fun index(vararg places: Triple<String, Double, String>, off: Double = 0.0): Sequence<String> =
        (listOf("#rideplan-places 1\ttest") + places.map { (name, km, kind) -> at(km, off).let { "${it.lat}\t${it.lon}\t$kind\t\t$name" } }).asSequence()

    private fun towns(r: Ride, vararg places: Triple<String, Double, String>) = DayTowns.along(listOf(index(*places)), r)

    @Test
    fun townsNearTheRoadAreKeptAndOthersLeftOut() {
        val r = ride(300.0, 5.0)
        val near = DayTowns.along(
            listOf(sequenceOf("#rideplan-places 1", "${at(100.0, 2.0).lat}\t${at(100.0, 2.0).lon}\ttown\t\tAlpha", "${at(150.0, 9.0).lat}\t${at(150.0, 9.0).lon}\ttown\t\tFar", "${at(200.0).lat}\t${at(200.0).lon}\tpeak\t\tMonte", "${at(250.0).lat}\t${at(250.0).lon}\thamlet\t\tTiny")),
            r,
        )
        assertEquals(listOf("Alpha"), near.map { it.name })
        assertEquals(100.0, near.single().km, 1.0)
        assertTrue(near.single().offKm in 1.5..2.5)
    }

    @Test
    fun unreadableOrMissingDataGivesNoTowns() {
        val r = ride(300.0, 5.0)
        assertTrue(DayTowns.along(emptyList(), r).isEmpty())
        assertTrue(DayTowns.along(listOf(sequenceOf("#not-places")), r).isEmpty())
        assertTrue(DayTowns.along(listOf(sequenceOf("#rideplan-places 1")), r).isEmpty())
    }

    @Test
    fun theSameTownInTwoIndexesIsOne() {
        val r = ride(300.0, 5.0)
        val one = DayTowns.along(listOf(index(Triple("Foggia", 100.0, "city")), index(Triple("Foggia", 100.5, "town"))), r)
        assertEquals(1, one.size)
    }

    @Test
    fun aLongRideEndsEachDayInANamedTown() {
        val r = ride(1214.0, 15 + 47 / 60.0)
        val t = towns(r, Triple("Foggia", 404.0, "city"), Triple("Roma", 100.0, "city"), Triple("Bologna", 808.0, "city"), Triple("Imola", 1000.0, "town"))
        val stages = Stages.split(r, SplitSuggestion.capFor(r, 3), t)
        assertEquals(3, stages.size)
        assertEquals("Foggia", stages[0].endTown)
        assertEquals("Bologna", stages[1].endTown)
        assertEquals("Foggia", stages[1].startTown)
        // The day ends at the town: a stop named after it, on the road.
        assertEquals("Foggia", stages[0].stops.last().name)
        assertNull(stages[0].endStop)
        assertEquals(404.0, stages[0].endKm, 1.0)
    }

    @Test
    fun aSavedStopWithinAShortWalkOfTheTownIsTheEnd() {
        val r = ride(900.0, 12.0, listOf(0.0, 431.0, 480.0, 900.0))
        val t = towns(r, Triple("Foggia", 430.0, "town"))
        val stages = Stages.split(r, SplitSuggestion.capFor(r, 2), t)
        assertEquals(1, stages[0].endStop)
        assertEquals("Foggia", stages[0].endTown)
        assertEquals("S1", stages[0].stops.last().name)
    }

    @Test
    fun withoutTownsTheSplitIsAsBefore() {
        val r = ride(900.0, 12.0, listOf(0.0, 400.0, 480.0, 900.0))
        val cap = SplitSuggestion.capFor(r, 2)
        val before = Stages.split(r, cap)
        val far = towns(r, Triple("Elsewhere", 10.0, "city")) // a town outside the window
        val after = Stages.split(r, cap, far)
        assertEquals(before.map { it.endKm }, after.map { it.endKm })
        assertEquals(before.map { it.endStop }, after.map { it.endStop })
        assertNull(Stages.split(r, cap).first().endTown)
    }

    @Test
    fun finishAndStartAreNamedWhenATownIsThere() {
        val r = ride(300.0, 5.0)
        val t = towns(r, Triple("Start", 0.5, "city"), Triple("End", 299.0, "city"))
        val stages = Stages.split(r, DayCap(DayCap.Unit.KM, 400.0), t)
        assertEquals("Start", stages.single().startTown)
        assertEquals("End", stages.single().endTown)
    }

    @Test
    fun moveTheEndOffersTownsBeforeAndAfterWithKm() {
        val r = ride(900.0, 12.0, listOf(0.0, 900.0))
        val t = towns(r, Triple("Prima", 400.0, "town"), Triple("Meta", 450.0, "city"), Triple("Dopo", 520.0, "village"), Triple("Troppo", 800.0, "city"))
        val withCap = r.copy(dayCap = SplitSuggestion.capFor(r, 2))
        val stages = Stages.split(withCap, towns = t)
        assertEquals("Meta", stages[0].endTown)
        val c = DayMoves.candidates(withCap, stages, 1, listOf(0.0, 900.0), t)
        assertEquals(listOf("Prima", "Meta", "Dopo"), c.map { it.town })
        assertTrue(c.all { it.index == null })
        assertEquals(listOf(false, true, false), c.map { it.current })
        assertTrue(c.zipWithNext().all { (a, b) -> a.km < b.km })
        // Pick the earlier town: it becomes an overnight stop, and the split ends there.
        val moved = DayMoves.moved(withCap, stages, 1, c.first())
        assertEquals(3, moved.stops.size)
        assertEquals("Prima", moved.stops[1].name)
        assertTrue(moved.stops[1].overnight)
        val again = Stages.split(moved, towns = t)
        assertEquals(2, again.size)
        assertEquals(400.0, again[0].endKm, 1.0)
        assertEquals("Prima", again[0].endTown)
    }

    @Test
    fun aTownAtAStopIsOfferedOnceAsTheStop() {
        val stopKm = listOf(0.0, 450.0, 900.0)
        val r = ride(900.0, 12.0, stopKm).let { it.copy(dayCap = SplitSuggestion.capFor(it, 2)) }
        val t = towns(r, Triple("Meta", 450.5, "city"))
        val stages = Stages.split(r, towns = t)
        val c = DayMoves.candidates(r, stages, 1, stopKm, t)
        val one = assertNotNull(c.singleOrNull())
        assertEquals(1, one.index)
        assertEquals("Meta", one.town)
        assertFalse(one.insertAt >= 0)
    }

    private companion object {
        const val KM_PER_DEG = 111.19508
    }
}
