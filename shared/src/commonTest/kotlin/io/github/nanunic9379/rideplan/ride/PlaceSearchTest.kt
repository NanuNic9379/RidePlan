package io.github.nanunic9379.rideplan.ride

import io.github.nanunic9379.rideplan.route.PlaceKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaceSearchTest {
    private val lecco = PlaceResult("Lecco", LatLon(45.8566, 9.3977), PlaceKind.CITY)
    private val online = PlaceResult("23900 Lecco LC, Italy", LatLon(45.8570, 9.3980))
    private val street = PlaceResult("Via Roma, 10, 23900 Lecco LC, Italy", LatLon(45.8565, 9.3975))

    private fun towns(n: Int) = List(n) { PlaceResult("Town $it", LatLon(44.0 + it, 9.0), PlaceKind.TOWN) }

    @Test
    fun aTownFoundOfflineStaysOnThePhone() {
        assertFalse(searchesOnline("Lecco", listOf(lecco), explicit = false))
    }

    @Test
    fun nothingOfflineOrAnAddressGoesOnline() {
        assertTrue(searchesOnline("Officina Rossi", emptyList(), explicit = false))
        assertTrue(searchesOnline("Via Roma 10 Lecco", listOf(lecco), explicit = false))
    }

    @Test
    fun aShortTextIsNotSentUnlessAsked() {
        assertFalse(searchesOnline("Le", emptyList(), explicit = false))
        assertTrue(searchesOnline("Le", emptyList(), explicit = true))
        assertTrue(searchesOnline("Lecco", listOf(lecco), explicit = true))
    }

    @Test
    fun theSamePlaceIsListedOnce() {
        assertEquals(listOf(lecco, street), shownPlaces("Lecco", listOf(lecco), listOf(online, street)))
        // The same name far away is another place.
        val far = PlaceResult("Lecco", LatLon(44.0, 9.0))
        assertEquals(listOf(lecco, far), shownPlaces("Lecco", listOf(lecco), listOf(far)))
    }

    @Test
    fun anAddressPutsOnlineResultsFirst() {
        assertEquals(listOf(street) + towns(5), shownPlaces("Via Roma 10", towns(8), listOf(street)))
    }

    @Test
    fun aFullOfflineListLeavesRoomForOnlineResults() {
        assertEquals(towns(5) + street, shownPlaces("Town", towns(8), listOf(street)))
        assertEquals(towns(6), shownPlaces("Town", towns(8), emptyList()))
    }
}
