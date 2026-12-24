package io.github.nanunic9379.rideplan.profile

import io.github.nanunic9379.rideplan.ride.LatLon
import io.github.nanunic9379.rideplan.ride.PlaceResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaceInputStateTest {
    private val centre = LatLon(45.4642, 9.1900)
    private val result = PlaceResult("Via Roma 1", LatLon(45.47, 9.19))
    private val saved = SavedPlace("a", "Home", 45.5, 9.2)

    @Test
    fun nothingPickedMeansNoPoint() {
        val s = PlaceInputState()
        assertNull(s.point)
        assertFalse(s.coordsInvalid)
    }

    @Test
    fun searchResultIsThePoint() {
        val s = PlaceInputState()
        s.pickSearch(result)
        assertEquals(result.point, s.point)
    }

    @Test
    fun hereHasNoPointUntilLocated() {
        val s = PlaceInputState()
        s.pickHere()
        assertNull(s.point)
        s.here = centre
        assertEquals(centre, s.point)
    }

    @Test
    fun savedPlaceIsThePoint() {
        val s = PlaceInputState()
        s.pickSaved(saved)
        assertEquals(saved.point, s.point)
    }

    @Test
    fun lastChoiceWins() {
        val s = PlaceInputState()
        s.pickSearch(result)
        s.pickSaved(saved)
        assertEquals(saved.point, s.point)
        s.typeCoords("45.4642, 9.1900")
        assertEquals(centre, s.point)
        s.pickSearch(result)
        assertEquals(result.point, s.point)
    }

    @Test
    fun badCoordinatesGiveNoPointAndAnError() {
        val s = PlaceInputState()
        s.typeCoords("Milan")
        assertNull(s.point)
        assertTrue(s.coordsInvalid)
        s.typeCoords("95.0, 9.0")
        assertNull(s.point)
        s.typeCoords("")
        assertFalse(s.coordsInvalid)
    }

    @Test
    fun openingCoordinatesKeepsTheChoiceUntilTyped() {
        val s = PlaceInputState()
        s.pickSearch(result)
        s.openCoords()
        assertEquals(result.point, s.point)
        s.typeCoords("45.4642, 9.1900")
        s.closeCoords()
        assertNull(s.point)
    }

    @Test
    fun editingTheSearchDropsTheResult() {
        val s = PlaceInputState()
        s.pickSearch(result)
        s.clearSearch()
        assertNull(s.point)
        s.pickHere()
        s.here = centre
        s.clearSearch()
        assertEquals(centre, s.point)
    }
}
