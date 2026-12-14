package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.RideScreenState
import io.github.nanunic9379.rideplan.route.RidingMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SavedPlaceTest {
    private fun data() = ProfileData(version = ProfileData.CURRENT_VERSION, profile = Profile(id = "p", createdAt = 0))

    private fun place(id: String, name: String = id) = SavedPlace(id, name, 45.0, 9.0)

    private val here = LatLon(45.5, 9.5)

    @Test
    fun oldFileHasNoPlacesAndTheRowIsOn() {
        val json = """{"version":1,"profile":{"id":"abc","name":"Nico","bike":"","welcomed":true,"createdAt":1000}}"""
        val d = ProfileStore.decode(json)!!
        assertTrue(d.places.isEmpty())
        assertTrue(d.settings.quickPlaces)
    }

    @Test
    fun placesRoundTripThroughTheFile() {
        val d = data().savePlace(SavedPlace.of("a", "  Home  ", LatLon(45.123456, 9.654321), "Place"))
        val back = ProfileStore.decode(ProfileStore.encode(d))!!
        assertEquals(listOf(SavedPlace("a", "Home", 45.123456, 9.654321)), back.places)
    }

    @Test
    fun blankNameFallsBackAndLongNameIsCut() {
        assertEquals("Home", SavedPlace.of("a", "   ", here, "Home").name)
        assertEquals(SavedPlace.MAX_NAME, SavedPlace.of("a", "x".repeat(100), here, "Home").name.length)
    }

    @Test
    fun saveReplacesSameIdAndStopsAtTheLimit() {
        var d = data().savePlace(place("a", "Home")).savePlace(place("a", "House"))
        assertEquals(listOf("House"), d.places.map { it.name })
        for (i in 1..20) d = d.savePlace(place("p$i"))
        assertEquals(SavedPlace.MAX_PLACES, d.places.size)
        // A full list still lets you rename a place.
        assertEquals("Renamed", d.savePlace(place("a", "Renamed")).places.first { it.id == "a" }.name)
    }

    @Test
    fun deleteAndMoveUp() {
        val d = data().savePlace(place("a")).savePlace(place("b")).savePlace(place("c"))
        assertEquals(listOf("a", "b"), d.deletePlace("c").places.map { it.id })
        assertEquals(listOf("c", "a", "b"), d.movePlaceUp("c").movePlaceUp("c").places.map { it.id })
        assertEquals(d.places, d.movePlaceUp("a").places)
        assertEquals(d.places, d.movePlaceUp("missing").places)
    }

    @Test
    fun restoreAddsPlacesWithoutDuplicates() {
        val mine = data().savePlace(place("a")).savePlace(place("b"))
        val backup = data().savePlace(place("b")).savePlace(place("c"))
        val (merged, _) = mine.merge(backup)
        assertEquals(listOf("a", "b", "c"), merged.places.map { it.id })
    }

    @Test
    fun explorRowShowsTheFirstPlacesAndNothingWhenOff() {
        val places = (1..6).map { place("p$it") }
        assertEquals(SavedPlace.QUICK, QuickTrip.row(places, enabled = true).size)
        assertEquals(listOf("p1", "p2", "p3", "p4"), QuickTrip.row(places, enabled = true).map { it.id })
        assertTrue(QuickTrip.row(places, enabled = false).isEmpty())
    }

    @Test
    fun tripStartsHereAndEndsAtThePlace() {
        val draft = QuickTrip.draft(here, SavedPlace("a", "Work", 45.0, 9.0))
        assertEquals(listOf(here, LatLon(45.0, 9.0)), draft.points)
        assertTrue(draft.canFinish)
        val stops = draft.ride().stops
        assertNull(stops.first().name)
        assertEquals("Work", stops.last().name)
    }

    @Test
    fun quickTripIsFastAndNotKeptAndForgottenOnLeaving() {
        val rides = RideScreenState()
        rides.defaultOptions = RidingMode.CURVY.options
        rides.startQuickTrip(here, place("a", "Home"))
        assertEquals(RidingMode.FAST, rides.options.mode)
        assertTrue(rides.quickTrip)
        assertEquals(2, rides.plan?.points?.size)
        assertEquals(2, rides.ride?.stops?.size)
        // The next ordinary plan goes back to the rider's own settings and is kept like any ride.
        rides.startPlan()
        assertFalse(rides.quickTrip)
        assertEquals(RidingMode.CURVY, rides.options.mode)
        rides.startQuickTrip(here, place("a"))
        rides.goHome()
        assertFalse(rides.quickTrip)
        assertNull(rides.ride)
    }

    @Test
    fun aPlaceSavedBeforeIconsKeepsTheDefaultPin() {
        val json = """{"version":1,"profile":{"id":"abc","name":"Nico","bike":"","welcomed":true,"createdAt":1000},"places":[{"id":"a","name":"Home","lat":45.0,"lon":9.0}]}"""
        val d = ProfileStore.decode(json)!!
        assertEquals(PlaceIcon.PIN, d.places.single().pin)
    }

    @Test
    fun theChosenIconSurvivesTheFileAndAnUnknownKeyReadsAsThePin() {
        val d = data().savePlace(SavedPlace.of("a", "Garage", here, "Place", PlaceIcon.GARAGE)).savePlace(SavedPlace("b", "Odd", 1.0, 2.0, "from-the-future"))
        val back = ProfileStore.decode(ProfileStore.encode(d))!!
        assertEquals(PlaceIcon.GARAGE, back.places[0].pin)
        assertEquals(PlaceIcon.PIN, back.places[1].pin)
        assertEquals("from-the-future", back.places[1].icon)
    }

    @Test
    fun editingAPlaceKeepsItsIdAndPosition() {
        val d = data().savePlace(place("a")).savePlace(place("b"))
        val edited = d.savePlace(place("a").copy(name = "Work", icon = PlaceIcon.WORK.key))
        assertEquals(listOf("a", "b"), edited.places.map { it.id })
        assertEquals(PlaceIcon.WORK, edited.places.first().pin)
    }

    @Test
    fun everyIconHasItsOwnKey() {
        assertEquals(PlaceIcon.entries.size, PlaceIcon.entries.map { it.key }.toSet().size)
        PlaceIcon.entries.forEach { assertEquals(it, PlaceIcon.of(it.key)) }
    }
}
